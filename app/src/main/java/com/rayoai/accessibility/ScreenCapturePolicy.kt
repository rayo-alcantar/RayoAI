package com.rayoai.accessibility

/**
 * Pure decisions for the accessibility quick capture. Kept free of Android types so the
 * rules that caused the "only the navigation bar is described" regression stay covered
 * by plain JVM unit tests.
 */
internal object ScreenCapturePolicy {

    // Values of android.view.accessibility.AccessibilityWindowInfo.TYPE_*.
    const val WINDOW_TYPE_APPLICATION = 1
    const val WINDOW_TYPE_INPUT_METHOD = 2
    const val WINDOW_TYPE_SYSTEM = 3
    const val WINDOW_TYPE_ACCESSIBILITY_OVERLAY = 4
    const val WINDOW_TYPE_SPLIT_SCREEN_DIVIDER = 5
    const val WINDOW_TYPE_MAGNIFICATION_OVERLAY = 6

    private const val SDK_UPSIDE_DOWN_CAKE = 34

    /** Luminance at or below this value counts as "black" for blank detection. */
    private const val BLANK_LUMINANCE_THRESHOLD = 16

    /** Share of sampled pixels that must be black to treat a capture as blank. */
    private const val BLANK_PIXEL_RATIO = 0.9

    enum class Strategy {
        /** Single display screenshot; the only option before Android 14. */
        DISPLAY_ONLY,

        /**
         * Display screenshot first; if it comes back blank (TalkBack screen curtain), rebuild
         * the screen from every visible window. Never limited to the window that held focus.
         */
        DISPLAY_THEN_WINDOW_COMPOSITE
    }

    data class WindowCandidate(
        val id: Int,
        val type: Int,
        val layer: Int,
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
        val isOwnApp: Boolean
    ) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
    }

    data class CanvasSize(val width: Int, val height: Int)

    /**
     * The capture never depends on which window TalkBack focus was in: focus is on the
     * navigation bar when the user taps the accessibility button, and capturing that window
     * alone produced descriptions of only the system buttons over a black background.
     */
    fun strategy(sdkInt: Int): Strategy =
        if (sdkInt >= SDK_UPSIDE_DOWN_CAKE) Strategy.DISPLAY_THEN_WINDOW_COMPOSITE else Strategy.DISPLAY_ONLY

    /**
     * Windows to draw, bottom to top. Accessibility overlays (screen curtain, focus
     * highlights) and magnification overlays are skipped, as are RayoAI's own windows
     * (the capture mode chooser and Live floating controls).
     */
    fun windowsToCompose(candidates: List<WindowCandidate>): List<WindowCandidate> =
        candidates
            .filter { it.type != WINDOW_TYPE_ACCESSIBILITY_OVERLAY }
            .filter { it.type != WINDOW_TYPE_MAGNIFICATION_OVERLAY }
            .filter { !it.isOwnApp }
            .filter { it.width > 0 && it.height > 0 }
            .sortedBy { it.layer }

    /** Canvas covering every composed window, anchored at the screen origin. */
    fun canvasSize(windows: List<WindowCandidate>): CanvasSize? {
        if (windows.isEmpty()) return null
        val width = windows.maxOf { it.right }
        val height = windows.maxOf { it.bottom }
        if (width <= 0 || height <= 0) return null
        return CanvasSize(width, height)
    }

    /**
     * True when sampled ARGB pixels are almost entirely black, as happens when the TalkBack
     * screen curtain covers the display screenshot.
     */
    fun isMostlyBlank(argbSamples: IntArray): Boolean {
        if (argbSamples.isEmpty()) return true
        val dark = argbSamples.count { pixel ->
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            // Integer approximation of Rec. 601 luma.
            (r * 299 + g * 587 + b * 114) / 1000 <= BLANK_LUMINANCE_THRESHOLD
        }
        return dark.toDouble() / argbSamples.size >= BLANK_PIXEL_RATIO
    }
}
