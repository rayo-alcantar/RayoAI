package com.rayoai.accessibility

import android.accessibilityservice.AccessibilityButtonController
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.TakeScreenshotCallback
import android.accessibilityservice.AccessibilityService.ScreenshotResult
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.media.MediaPlayer
import android.os.Build
import android.view.Display
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.rayoai.R
import com.rayoai.core.ResultWrapper
import com.rayoai.data.local.ImageStorageManager
import com.rayoai.domain.model.ChatMessage
import com.rayoai.domain.model.GeminiModelConfig
import com.rayoai.domain.model.VideoPromptBuilder
import com.rayoai.domain.repository.UserPreferencesRepository
import com.rayoai.domain.repository.VideoRepository
import com.rayoai.domain.usecase.DescribeImageUseCase
import com.rayoai.domain.usecase.SaveCaptureUseCase
import com.rayoai.domain.usecase.video.SaveVideoDocumentUseCase
import com.rayoai.presentation.ui.AccessibilityCaptureModeActivity
import com.rayoai.presentation.ui.AccessibilityCaptureResultActivity
import com.rayoai.presentation.ui.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import javax.inject.Inject

@AndroidEntryPoint
class RayoAccessibilityService : AccessibilityService() {

    @Inject lateinit var userPreferencesRepository: UserPreferencesRepository
    @Inject lateinit var describeImageUseCase: DescribeImageUseCase
    @Inject lateinit var videoRepository: VideoRepository
    @Inject lateinit var saveCaptureUseCase: SaveCaptureUseCase
    @Inject lateinit var saveVideoDocumentUseCase: SaveVideoDocumentUseCase
    @Inject lateinit var imageStorageManager: ImageStorageManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val isProcessing = AtomicBoolean(false)
    private val volumeSequence = ArrayDeque<Int>()
    private val volumeSequenceTimes = ArrayDeque<Long>()
    private var accessibilityButtonCallback: AccessibilityButtonController.AccessibilityButtonCallback? = null
    private var lastAccessibilityFocusBounds: Rect? = null
    private var pendingFocusedElementBounds: Rect? = null
    private var captureModeReceiverRegistered = false
    private val captureModeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_DISABLE_SERVICE) {
                // Turns the system service off so apps that refuse to run while a
                // non-allowlisted accessibility service is enabled (some banks) work again.
                disableSelf()
                return
            }
            if (intent?.action != AccessibilityCaptureModeActivity.ACTION_CAPTURE_MODE_SELECTED) return
            val mode = intent.getStringExtra(AccessibilityCaptureModeActivity.EXTRA_MODE)
            val videoUrl = intent.getStringExtra(AccessibilityCaptureModeActivity.EXTRA_VIDEO_URL)
            serviceScope.launch {
                handleCaptureMode(mode, videoUrl)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        registerAccessibilityButton()
        registerCaptureModeReceiver()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED) {
            event.source?.let { node ->
                lastAccessibilityFocusBounds = node.extractVisibleBounds()
                // extractVisibleBounds recycles node
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        accessibilityButtonCallback?.let { accessibilityButtonController.unregisterAccessibilityButtonCallback(it) }
        accessibilityButtonCallback = null
        unregisterCaptureModeReceiver()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_UP) return false
        if (event.keyCode != KeyEvent.KEYCODE_VOLUME_UP && event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) {
            clearVolumeSequence()
            return false
        }

        val matched = recordVolumeKey(event.keyCode, event.eventTime)
        if (matched) {
            requestQuickCapture()
            return true
        }
        return false
    }

    private fun registerAccessibilityButton() {
        val callback = object : AccessibilityButtonController.AccessibilityButtonCallback() {
            override fun onClicked(controller: AccessibilityButtonController) {
                requestQuickCapture()
            }
        }
        accessibilityButtonController.registerAccessibilityButtonCallback(callback)
        accessibilityButtonCallback = callback
    }

    private fun recordVolumeKey(keyCode: Int, eventTime: Long): Boolean {
        volumeSequence.addLast(keyCode)
        volumeSequenceTimes.addLast(eventTime)
        while (volumeSequence.size > REQUIRED_VOLUME_SEQUENCE_SIZE) {
            volumeSequence.removeFirst()
            volumeSequenceTimes.removeFirst()
        }

        val firstTime = volumeSequenceTimes.firstOrNull() ?: return false
        if (eventTime - firstTime > VOLUME_SEQUENCE_WINDOW_MS) {
            clearVolumeSequence()
            volumeSequence.addLast(keyCode)
            volumeSequenceTimes.addLast(eventTime)
            return false
        }

        val matched = volumeSequence.size == REQUIRED_VOLUME_SEQUENCE_SIZE &&
            volumeSequence.count { it == KeyEvent.KEYCODE_VOLUME_UP } == REQUIRED_VOLUME_KEY_REPEATS &&
            volumeSequence.count { it == KeyEvent.KEYCODE_VOLUME_DOWN } == REQUIRED_VOLUME_KEY_REPEATS
        if (matched) clearVolumeSequence()
        return matched
    }

    private fun clearVolumeSequence() {
        volumeSequence.clear()
        volumeSequenceTimes.clear()
    }

    private fun requestQuickCapture() {
        serviceScope.launch {
            val enabled = userPreferencesRepository.accessibilityQuickCaptureEnabled.first()
            if (!enabled) {
                showToast(getString(R.string.accessibility_quick_capture_disabled))
                return@launch
            }
            if (!isProcessing.compareAndSet(false, true)) {
                showToast(getString(R.string.accessibility_capture_already_running))
                return@launch
            }
            pendingFocusedElementBounds = findAccessibilityFocusBounds()
            openCaptureModeChooser()
        }
    }

    private suspend fun handleCaptureMode(mode: String?, videoUrl: String?) {
        when (mode) {
            AccessibilityCaptureModeActivity.MODE_FULL_SCREEN -> {
                pendingFocusedElementBounds = null
                withContext(Dispatchers.Main) {
                    captureAndDescribeScreen(null)
                }
            }
            AccessibilityCaptureModeActivity.MODE_FOCUSED_ELEMENT -> {
                val bounds = pendingFocusedElementBounds ?: findAccessibilityFocusBounds()
                if (bounds == null) {
                    pendingFocusedElementBounds = null
                    isProcessing.set(false)
                    showToast(getString(R.string.accessibility_capture_no_focused_element))
                    return
                }
                pendingFocusedElementBounds = null
                withContext(Dispatchers.Main) {
                    captureAndDescribeScreen(bounds)
                }
            }
            AccessibilityCaptureModeActivity.MODE_VIDEO_URL -> {
                pendingFocusedElementBounds = null
                describeVideoFromUrl(videoUrl.orEmpty())
            }
            else -> {
                pendingFocusedElementBounds = null
                isProcessing.set(false)
            }
        }
    }

    private fun captureAndDescribeScreen(focusedBounds: Rect?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            isProcessing.set(false)
            showToast(getString(R.string.accessibility_capture_requires_android_11))
            return
        }

        serviceScope.launch captureLaunch@{
            delay(CAPTURE_CHOOSER_DISMISS_DELAY_MS)
            showToast(getString(R.string.accessibility_capture_starting))

            val bitmap = when (val outcome = captureScreenBitmap()) {
                is CaptureOutcome.Captured -> outcome.bitmap
                is CaptureOutcome.Failed -> {
                    isProcessing.set(false)
                    showToast(screenshotErrorMessage(outcome.errorCode))
                    return@captureLaunch
                }
            }
            val imageForDescription = if (focusedBounds != null) {
                val cropped = cropBitmapToBounds(bitmap, focusedBounds)
                if (cropped == null) {
                    isProcessing.set(false)
                    showToast(getString(R.string.accessibility_capture_invalid_focused_element))
                    return@captureLaunch
                }
                cropped
            } else {
                bitmap
            }
            describeScreenshot(imageForDescription)
        }
    }

    /**
     * Captures the whole screen in screen coordinates. The display screenshot is preferred;
     * on Android 14+ a blank result (TalkBack screen curtain) or a failure falls back to
     * composing every visible window. The window holding TalkBack focus is never used on its
     * own: tapping the accessibility button moves focus to the navigation bar, and capturing
     * only that window described just the system buttons over a black background.
     */
    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun captureScreenBitmap(): CaptureOutcome {
        val display = takeDisplayScreenshot()
        if (ScreenCapturePolicy.strategy(Build.VERSION.SDK_INT) == ScreenCapturePolicy.Strategy.DISPLAY_ONLY) {
            return display
        }
        if (display is CaptureOutcome.Captured && !display.bitmap.looksBlank()) return display
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return display

        val composite = try {
            captureWindowComposite()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (composite == null) return display
        if (display is CaptureOutcome.Captured) display.bitmap.recycle()
        return CaptureOutcome.Captured(composite)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun takeDisplayScreenshot(): CaptureOutcome = suspendCancellableCoroutine { cont ->
        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(screenshot: ScreenshotResult) {
                val bitmap = screenshot.toBitmapCopy()
                if (cont.isActive) {
                    cont.resume(
                        bitmap?.let { CaptureOutcome.Captured(it) }
                            ?: CaptureOutcome.Failed(ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR)
                    )
                } else {
                    bitmap?.recycle()
                }
            }

            override fun onFailure(errorCode: Int) {
                if (cont.isActive) cont.resume(CaptureOutcome.Failed(errorCode))
            }
        })
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private suspend fun captureWindowComposite(): Bitmap? {
        val candidates = windows.mapNotNull { window ->
            val bounds = Rect()
            window.getBoundsInScreen(bounds)
            val ownApp = window.root?.packageName?.toString() == packageName
            ScreenCapturePolicy.WindowCandidate(
                id = window.id,
                type = window.type,
                layer = window.layer,
                left = bounds.left,
                top = bounds.top,
                right = bounds.right,
                bottom = bounds.bottom,
                isOwnApp = ownApp
            )
        }
        val toDraw = ScreenCapturePolicy.windowsToCompose(candidates)
        val size = ScreenCapturePolicy.canvasSize(toDraw) ?: return null
        val output = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.BLACK)
        var drawn = 0
        for (window in toDraw) {
            val shot = takeWindowScreenshot(window.id) ?: continue
            canvas.drawBitmap(shot, window.left.toFloat(), window.top.toFloat(), null)
            shot.recycle()
            drawn++
        }
        if (drawn == 0) {
            output.recycle()
            return null
        }
        return output
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private suspend fun takeWindowScreenshot(windowId: Int): Bitmap? {
        repeat(WINDOW_SCREENSHOT_ATTEMPTS) { attempt ->
            val result = suspendCancellableCoroutine<Pair<Bitmap?, Int?>> { cont ->
                takeScreenshotOfWindow(windowId, mainExecutor, object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val bitmap = screenshot.toBitmapCopy()
                        if (cont.isActive) cont.resume(bitmap to null) else bitmap?.recycle()
                    }

                    override fun onFailure(errorCode: Int) {
                        if (cont.isActive) cont.resume(null to errorCode)
                    }
                })
            }
            result.first?.let { return it }
            if (result.second != ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT) return null
            if (attempt < WINDOW_SCREENSHOT_ATTEMPTS - 1) delay(WINDOW_SCREENSHOT_RETRY_DELAY_MS)
        }
        return null
    }

    private fun Bitmap.looksBlank(): Boolean {
        if (width <= 0 || height <= 0) return true
        val samples = IntArray(BLANK_SAMPLE_COLUMNS * BLANK_SAMPLE_ROWS)
        var index = 0
        for (row in 0 until BLANK_SAMPLE_ROWS) {
            val y = ((row + 0.5f) * height / BLANK_SAMPLE_ROWS).toInt().coerceIn(0, height - 1)
            for (column in 0 until BLANK_SAMPLE_COLUMNS) {
                val x = ((column + 0.5f) * width / BLANK_SAMPLE_COLUMNS).toInt().coerceIn(0, width - 1)
                samples[index++] = getPixel(x, y)
            }
        }
        return ScreenCapturePolicy.isMostlyBlank(samples)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun ScreenshotResult.toBitmapCopy(): Bitmap? {
        val buffer = hardwareBuffer
        return try {
            Bitmap.wrapHardwareBuffer(buffer, colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
        } finally {
            buffer.close()
        }
    }

    private suspend fun describeScreenshot(bitmap: Bitmap) {
        try {
            showToast(getString(R.string.accessibility_capture_analyzing))
            val apiKey = userPreferencesRepository.apiKey.first()
            if (apiKey.isNullOrBlank()) {
                isProcessing.set(false)
                showToast(getString(R.string.accessibility_capture_missing_api_key))
                openMainActivity(null)
                return
            }

            val (scaledBitmap, imageUri) = withContext(Dispatchers.IO) {
                val scaled = imageStorageManager.scaleBitmapForProcessing(bitmap)
                scaled to imageStorageManager.saveBitmapAndGetUri(scaled)
            }
            if (imageUri == null) {
                isProcessing.set(false)
                showToast(getString(R.string.accessibility_capture_save_failed))
                return
            }
            playCaptureSound()

            val userMessage = ChatMessage(getString(R.string.accessibility_capture_chat_user_message), true)
            val prompt = getString(R.string.accessibility_capture_prompt)
            val model = userPreferencesRepository.defaultModel.first().ifBlank { GeminiModelConfig.DEFAULT_MODEL }
            val descriptionDetail = userPreferencesRepository.imageDescriptionDetail.first()
            val languageCode = Locale.getDefault().language

            withContext(Dispatchers.IO) {
                describeImageUseCase(
                    apiKey = apiKey,
                    image = scaledBitmap,
                    userPrePrompt = prompt,
                    history = emptyList(),
                    languageCode = languageCode,
                    model = model,
                    descriptionDetail = descriptionDetail
                ).collect { result ->
                    when (result) {
                        ResultWrapper.Loading -> Unit
                        is ResultWrapper.Success -> {
                            val messages = listOf(userMessage, ChatMessage(result.data, false))
                            val captureId = saveCaptureUseCase(listOf(imageUri.toString()), messages)
                            withContext(Dispatchers.Main) {
                                showToast(getString(R.string.accessibility_capture_ready))
                                openCaptureResult(captureId, result.data)
                            }
                        }
                        is ResultWrapper.Error -> {
                            withContext(Dispatchers.Main) {
                                showToast(getString(R.string.accessibility_capture_error, result.message))
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            showToast(getString(R.string.accessibility_capture_unexpected_error))
        } finally {
            isProcessing.set(false)
        }
    }

    private suspend fun describeVideoFromUrl(rawUrl: String) {
        try {
            showToast(getString(R.string.video_link_resolving))
            val supportedUrl = com.rayoai.domain.model.VideoLinkValidator.extractSupportedUrl(rawUrl)
            if (supportedUrl == null) {
                showToast(getString(R.string.video_link_unsupported))
                return
            }
            val apiKey = userPreferencesRepository.apiKey.first()
            if (apiKey.isNullOrBlank()) {
                showToast(getString(R.string.accessibility_capture_missing_api_key))
                openMainActivity(null)
                return
            }

            val languageCode = Locale.getDefault().language
            val descriptionDetail = userPreferencesRepository.videoDescriptionDetail.first()
            val systemPrompt = VideoPromptBuilder.systemPrompt(languageCode, descriptionDetail)
            val result = videoRepository.analyzeVideoFromUrl(
                url = supportedUrl,
                context = this,
                systemPrompt = systemPrompt,
                onStatus = { status ->
                    serviceScope.launch { showToast(status) }
                }
            )
            when (result) {
                is ResultWrapper.Success -> {
                    val data = result.data
                    val videoId = saveVideoDocumentUseCase(
                        name = data.displayName,
                        uri = data.sourceUri,
                        content = data.description,
                        timestamp = System.currentTimeMillis(),
                        durationSeconds = data.durationSeconds,
                        sizeBytes = data.sizeBytes
                    )
                    showToast(getString(R.string.accessibility_video_ready))
                    openVideoResult(videoId, data.description)
                }
                is ResultWrapper.Error -> {
                    showToast(getString(R.string.accessibility_video_error, result.message))
                }
                ResultWrapper.Loading -> Unit
            }
        } catch (e: Exception) {
            showToast(getString(R.string.accessibility_video_error, e.message))
        } finally {
            isProcessing.set(false)
        }
    }

    private fun openMainActivity(captureId: Long?) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            captureId?.let { putExtra(MainActivity.EXTRA_CAPTURE_ID, it) }
        }
        startActivity(intent)
    }

    private fun openCaptureResult(captureId: Long, description: String) {
        val intent = Intent(this, AccessibilityCaptureResultActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra(AccessibilityCaptureResultActivity.EXTRA_CAPTURE_ID, captureId)
            putExtra(AccessibilityCaptureResultActivity.EXTRA_DESCRIPTION, description)
        }
        startActivity(intent)
    }

    private fun openVideoResult(videoId: Long, description: String) {
        val intent = Intent(this, AccessibilityCaptureResultActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra(AccessibilityCaptureResultActivity.EXTRA_VIDEO_ID, videoId)
            putExtra(AccessibilityCaptureResultActivity.EXTRA_DESCRIPTION, description)
            putExtra(AccessibilityCaptureResultActivity.EXTRA_TITLE, getString(R.string.accessibility_video_result_title))
        }
        startActivity(intent)
    }

    private fun openCaptureModeChooser() {
        val intent = Intent(this, AccessibilityCaptureModeActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
    }

    private fun findAccessibilityFocusBounds(): Rect? {
        return try {
            val focusedNode = findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
                ?: rootInActiveWindow?.let { root ->
                    val focus = root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
                    root.recycle()
                    focus
                }

            focusedNode?.let { node ->
                node.extractVisibleBounds()
            } ?: lastAccessibilityFocusBounds
        } catch (_: Exception) {
            lastAccessibilityFocusBounds
        }
    }

    private fun AccessibilityNodeInfo.extractVisibleBounds(): Rect? {
        val bounds = Rect()
        return try {
            getBoundsInScreen(bounds)
            bounds.takeIf { it.width() > 0 && it.height() > 0 }
        } finally {
            recycle()
        }
    }

    private fun cropBitmapToBounds(bitmap: Bitmap, bounds: Rect): Bitmap? {
        val safeBounds = Rect(bounds)
        val imageBounds = Rect(0, 0, bitmap.width, bitmap.height)
        if (!safeBounds.intersect(imageBounds)) return null
        if (safeBounds.width() <= 0 || safeBounds.height() <= 0) return null
        return Bitmap.createBitmap(
            bitmap,
            safeBounds.left,
            safeBounds.top,
            safeBounds.width(),
            safeBounds.height()
        )
    }

    private fun registerCaptureModeReceiver() {
        if (captureModeReceiverRegistered) return
        val filter = IntentFilter(AccessibilityCaptureModeActivity.ACTION_CAPTURE_MODE_SELECTED).apply {
            addAction(ACTION_DISABLE_SERVICE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(captureModeReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            ContextCompat.registerReceiver(
                this,
                captureModeReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
        captureModeReceiverRegistered = true
    }

    private fun unregisterCaptureModeReceiver() {
        if (!captureModeReceiverRegistered) return
        unregisterReceiver(captureModeReceiver)
        captureModeReceiverRegistered = false
    }

    private fun screenshotErrorMessage(errorCode: Int): String {
        return when (errorCode) {
            ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT -> getString(R.string.accessibility_capture_too_soon)
            ERROR_TAKE_SCREENSHOT_INVALID_DISPLAY -> getString(R.string.accessibility_capture_invalid_display)
            ERROR_TAKE_SCREENSHOT_NO_ACCESSIBILITY_ACCESS -> getString(R.string.accessibility_capture_no_access)
            ERROR_TAKE_SCREENSHOT_SECURE_WINDOW -> getString(R.string.accessibility_capture_secure_window)
            else -> getString(R.string.accessibility_capture_failed)
        }
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun playCaptureSound() {
        try {
            val mediaPlayer = MediaPlayer.create(this, R.raw.send)
            mediaPlayer.start()
            mediaPlayer.setOnCompletionListener { it.release() }
        } catch (_: Exception) {
            // Audio feedback is helpful, but capture processing should not fail if playback fails.
        }
    }

    companion object {
        /** Package-local broadcast that asks the running service to disable itself. */
        const val ACTION_DISABLE_SERVICE = "com.rayoai.accessibility.ACTION_DISABLE_SERVICE"

        private const val VOLUME_SEQUENCE_WINDOW_MS = 2200L
        private const val CAPTURE_CHOOSER_DISMISS_DELAY_MS = 350L
        private const val REQUIRED_VOLUME_SEQUENCE_SIZE = 4
        private const val REQUIRED_VOLUME_KEY_REPEATS = 2
        private const val WINDOW_SCREENSHOT_ATTEMPTS = 3
        private const val WINDOW_SCREENSHOT_RETRY_DELAY_MS = 120L
        private const val BLANK_SAMPLE_COLUMNS = 24
        private const val BLANK_SAMPLE_ROWS = 48
    }

    private sealed interface CaptureOutcome {
        data class Captured(val bitmap: Bitmap) : CaptureOutcome
        data class Failed(val errorCode: Int) : CaptureOutcome
    }
}
