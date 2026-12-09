package com.rayoai.accessibility

import com.rayoai.accessibility.ScreenCapturePolicy.WindowCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenCapturePolicyTest {

    private val app = WindowCandidate(10, ScreenCapturePolicy.WINDOW_TYPE_APPLICATION, 1, 0, 0, 1080, 2400, false)
    private val statusBar = WindowCandidate(11, ScreenCapturePolicy.WINDOW_TYPE_SYSTEM, 5, 0, 0, 1080, 80, false)
    private val navBar = WindowCandidate(12, ScreenCapturePolicy.WINDOW_TYPE_SYSTEM, 6, 0, 2270, 1080, 2400, false)
    private val curtain = WindowCandidate(13, ScreenCapturePolicy.WINDOW_TYPE_ACCESSIBILITY_OVERLAY, 9, 0, 0, 1080, 2400, false)
    private val magnifier = WindowCandidate(14, ScreenCapturePolicy.WINDOW_TYPE_MAGNIFICATION_OVERLAY, 8, 0, 0, 1080, 2400, false)
    private val rayoChooser = WindowCandidate(15, ScreenCapturePolicy.WINDOW_TYPE_APPLICATION, 7, 0, 0, 1080, 2400, true)
    private val keyboard = WindowCandidate(16, ScreenCapturePolicy.WINDOW_TYPE_INPUT_METHOD, 4, 0, 1500, 1080, 2270, false)

    @Test
    fun androidFourteenAndLaterNeverCaptureOnlyTheFocusedWindow() {
        assertEquals(ScreenCapturePolicy.Strategy.DISPLAY_THEN_WINDOW_COMPOSITE, ScreenCapturePolicy.strategy(34))
        assertEquals(ScreenCapturePolicy.Strategy.DISPLAY_THEN_WINDOW_COMPOSITE, ScreenCapturePolicy.strategy(36))
        assertEquals(ScreenCapturePolicy.Strategy.DISPLAY_ONLY, ScreenCapturePolicy.strategy(33))
        assertEquals(ScreenCapturePolicy.Strategy.DISPLAY_ONLY, ScreenCapturePolicy.strategy(30))
    }

    @Test
    fun compositeKeepsTheAppAndSystemBarsNotJustTheNavigationBar() {
        val result = ScreenCapturePolicy.windowsToCompose(listOf(navBar, curtain, app, statusBar, keyboard))
        assertEquals(listOf(app.id, keyboard.id, statusBar.id, navBar.id), result.map { it.id })
    }

    @Test
    fun compositeSkipsCurtainMagnifierAndRayoOwnWindows() {
        val result = ScreenCapturePolicy.windowsToCompose(listOf(curtain, magnifier, rayoChooser, app))
        assertEquals(listOf(app.id), result.map { it.id })
    }

    @Test
    fun compositeSkipsEmptyWindows() {
        val empty = app.copy(id = 20, right = 0)
        assertTrue(ScreenCapturePolicy.windowsToCompose(listOf(empty)).isEmpty())
    }

    @Test
    fun canvasCoversEveryComposedWindowFromScreenOrigin() {
        val size = ScreenCapturePolicy.canvasSize(listOf(statusBar, navBar))
        assertEquals(ScreenCapturePolicy.CanvasSize(1080, 2400), size)
        assertNull(ScreenCapturePolicy.canvasSize(emptyList()))
    }

    @Test
    fun blankDetectionFlagsCurtainButNotRealContent() {
        val black = 0xFF000000.toInt()
        val white = 0xFFFFFFFF.toInt()
        val darkThemeSurface = 0xFF121212.toInt()

        assertTrue(ScreenCapturePolicy.isMostlyBlank(IntArray(100) { black }))
        // A small toast or focus highlight over the curtain still counts as blank.
        assertTrue(ScreenCapturePolicy.isMostlyBlank(IntArray(100) { if (it < 5) white else black }))
        assertFalse(ScreenCapturePolicy.isMostlyBlank(IntArray(100) { if (it < 30) white else black }))
        assertFalse(ScreenCapturePolicy.isMostlyBlank(IntArray(100) { darkThemeSurface }))
        assertTrue(ScreenCapturePolicy.isMostlyBlank(IntArray(0)))
    }
}
