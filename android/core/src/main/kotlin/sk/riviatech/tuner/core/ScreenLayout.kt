package sk.riviatech.tuner.core

import kotlin.math.max
import kotlin.math.min

/**
 * All in dp. Phone: dial 350, keys full width. Wider screens: dial ≈ 62 % (≤ 520), keys ≈ 74 % (≤ 620).
 * The dial shrinks further when the window is too low for it: a phone on its side, split screen.
 */
public class ScreenLayout(width: Float, height: Float) {
    private val isWide = width >= 600

    public val keysWidth: Float = if (isWide) min(width * 0.74f, 620f) else max(0f, width - 40)
    public val keyHeight: Float = if (isWide && height >= 600) 72f else 64f
    public val dialWidth: Float = min(
        if (isWide) min(width * 0.62f, 520f) else min(350f, keysWidth),
        max(MIN_DIAL, (height - keyHeight - FIXED_HEIGHT) * DIAL_WIDTH / DIAL_HEIGHT)
    )
    public val dialScale: Float = dialWidth / DIAL_WIDTH

    public companion object {
        public const val DIAL_WIDTH: Float = 350f
        public const val DIAL_HEIGHT: Float = 236f
        private const val MIN_DIAL = 120f

        /** Toolbar, status line, gaps and margins. */
        private const val FIXED_HEIGHT = 158f
    }
}
