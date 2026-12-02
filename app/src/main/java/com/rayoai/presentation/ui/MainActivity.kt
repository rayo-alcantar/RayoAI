package com.rayoai.presentation.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.rayoai.domain.repository.UserPreferencesRepository
import com.rayoai.presentation.ui.navigation.AppNavigation
import com.rayoai.presentation.ui.navigation.Screen
import com.rayoai.presentation.ui.screens.whatsnew.WHATS_NEW_TOUR_VERSION
import com.rayoai.presentation.ui.theme.RayoAITheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_CAPTURE_ID = "com.rayoai.extra.CAPTURE_ID"
        const val EXTRA_VIDEO_ID = "com.rayoai.extra.VIDEO_ID"
        const val EXTRA_VIDEO_URL = "com.rayoai.extra.VIDEO_URL"
        const val EXTRA_SHARED_IMAGE_URIS = "com.rayoai.extra.SHARED_IMAGE_URIS"
        const val EXTRA_SHARED_IMAGE_TRUNCATED_COUNT = "com.rayoai.extra.SHARED_IMAGE_TRUNCATED_COUNT"
    }

    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository

    private var textToSpeech: TextToSpeech? = null
    private var textToSpeechState by mutableStateOf<TextToSpeech?>(null)

    /**
     * Helper function para obtener Parcelable de manera compatible con todas las versiones de Android.
     * En Android 13+ (API 33), getParcelableExtra(String) está deprecado y puede causar crashes.
     */
    private inline fun <reified T : Parcelable> Intent.getParcelableExtraCompat(key: String): T? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                getParcelableExtra(key, T::class.java)
            } else {
                @Suppress("DEPRECATION")
                getParcelableExtra(key)
            }
        } catch (e: Exception) {
            Log.e("MainActivity", "Error getting parcelable extra: $key", e)
            null
        }
    }

    private inline fun <reified T : Parcelable> Intent.getParcelableArrayListExtraCompat(key: String): ArrayList<T>? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                getParcelableArrayListExtra(key, T::class.java)
            } else {
                @Suppress("DEPRECATION")
                getParcelableArrayListExtra(key)
            }
        } catch (e: Exception) {
            Log.e("MainActivity", "Error getting parcelable list extra: $key", e)
            null
        }
    }

    private fun initGoogleTextToSpeech() {
        val googleEngine = "com.google.android.tts"
        val isGoogleTtsAvailable = try {
            packageManager.getPackageInfo(googleEngine, 0) != null
        } catch (_: Exception) {
            false
        }
        val targetEngine = if (isGoogleTtsAvailable) googleEngine else null

        textToSpeech = TextToSpeech(this, { status ->
            if (status == TextToSpeech.SUCCESS) {
                val preferredLocale = Locale.getDefault().takeIf { loc -> loc.language.isNotBlank() } ?: Locale("es", "ES")
                val result = textToSpeech?.setLanguage(preferredLocale)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    textToSpeech?.setLanguage(Locale("es", "ES"))
                }
                try {
                    val matchingVoices = textToSpeech?.voices?.filter { voice ->
                        voice.locale.language == preferredLocale.language && !voice.features.contains("notInstalled")
                    }
                    val bestVoice = matchingVoices?.maxByOrNull { it.quality }
                        ?: matchingVoices?.firstOrNull()
                    if (bestVoice != null) {
                        textToSpeech?.voice = bestVoice
                    }
                } catch (_: Exception) {}
                textToSpeech?.setSpeechRate(1.0f)
                textToSpeech?.setPitch(1.0f)
                textToSpeechState = textToSpeech
            } else if (targetEngine != null) {
                Log.w("TTS", "No se pudo iniciar motor Google TTS ($targetEngine). Reintentando con motor por defecto.")
                textToSpeech = TextToSpeech(this) { fallbackStatus ->
                    if (fallbackStatus == TextToSpeech.SUCCESS) {
                        val preferredLocale = Locale.getDefault().takeIf { loc -> loc.language.isNotBlank() } ?: Locale("es", "ES")
                        val result = textToSpeech?.setLanguage(preferredLocale)
                        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                            textToSpeech?.setLanguage(Locale("es", "ES"))
                        }
                        textToSpeechState = textToSpeech
                    }
                }
            }
        }, targetEngine)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        initGoogleTextToSpeech()

        // Obtener URIs de manera segura usando la función helper compatible
        val isPdf = intent?.getBooleanExtra("EXTRA_IS_PDF", false) == true
        val isVideo = intent?.getBooleanExtra("EXTRA_IS_VIDEO", false) == true
        val isVideoUrl = intent?.getBooleanExtra("EXTRA_IS_VIDEO_URL", false) == true
        
        val imageUri: Uri? = if (isPdf || isVideo) null 
            else intent?.getParcelableExtraCompat(Intent.EXTRA_STREAM)
        val sharedImageUris = intent?.getParcelableArrayListExtraCompat<Uri>(EXTRA_SHARED_IMAGE_URIS).orEmpty()
        val sharedImageTruncatedCount = intent?.getIntExtra(EXTRA_SHARED_IMAGE_TRUNCATED_COUNT, 0) ?: 0
        
        val pdfUri: Uri? = if (isPdf) 
            intent?.getParcelableExtraCompat(Intent.EXTRA_STREAM) else null
        
        val videoUri: Uri? = if (isVideo) 
            intent?.getParcelableExtraCompat(Intent.EXTRA_STREAM) else null
        val captureId = intent?.getLongExtra(EXTRA_CAPTURE_ID, -1L)?.takeIf { it > 0L }
        val videoId = intent?.getLongExtra(EXTRA_VIDEO_ID, -1L)?.takeIf { it > 0L }
        val videoUrl = if (isVideoUrl) intent?.getStringExtra(EXTRA_VIDEO_URL) else null

        setContent {
            val tts = textToSpeechState ?: textToSpeech
            CompositionLocalProvider(LocalTextToSpeech provides tts) {
                RayoAITheme {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        var startDestination by remember { mutableStateOf<String?>(null) }
                        var showWhatsNew by remember { mutableStateOf(false) }
                        LaunchedEffect(captureId, videoId, videoUrl) {
                            startDestination = withContext(Dispatchers.IO) {
                                val isFirstRun = userPreferencesRepository.isFirstRun.first()
                                val apiKey = userPreferencesRepository.apiKey.first()
                                // El recorrido de novedades no interrumpe contenido compartido
                                // ni accesos directos: se mostrará en el siguiente inicio normal.
                                val hasIncomingContent = imageUri != null || sharedImageUris.isNotEmpty() ||
                                    pdfUri != null || videoUri != null || captureId != null ||
                                    videoId != null || videoUrl != null
                                val needsWelcome = isFirstRun || apiKey.isNullOrEmpty()
                                // La Bienvenida decide por su cuenta si abrir el recorrido después.
                                showWhatsNew = !needsWelcome && !hasIncomingContent &&
                                    userPreferencesRepository.lastSeenWhatsNewVersion.first() < WHATS_NEW_TOUR_VERSION
                                if (needsWelcome) {
                                    Screen.Welcome.route
                                } else if (captureId != null) {
                                    Screen.Home.createRoute(captureId)
                                } else if (videoId != null || videoUrl != null) {
                                    Screen.Tools.route
                                } else {
                                    Screen.Home.route
                                }
                            }
                        }
                        startDestination?.let { destination ->
                            AppNavigation(
                                imageUri = imageUri,
                                sharedImageUris = sharedImageUris,
                                sharedImageTruncatedCount = sharedImageTruncatedCount,
                                startDestination = destination,
                                showWhatsNewOnStart = showWhatsNew,
                                pdfUri = pdfUri,
                                videoUri = videoUri,
                                videoUrl = videoUrl,
                                openVideoId = videoId
                            )
                        }
                    }
                }
            }

            DisposableEffect(Unit) {
                onDispose {
                    textToSpeech?.stop()
                    textToSpeech?.shutdown()
                }
            }
        }
    }
}
