package sk.riviatech.tuner.core

import kotlin.math.max
import kotlin.math.min

/** All in dp. Phone: dial 350, keys full width. Wider screens: dial ≈ 62 % (≤ 520), keys ≈ 74 % (≤ 620). */
public class ScreenLayout(width: Float) {
    private val isWide = width >= 600

    public val keysWidth: Float = if (isWide) min(width * 0.74f, 620f) else max(0f, width - 40)
    public val dialWidth: Float = if (isWide) min(width * 0.62f, 520f) else min(350f, keysWidth)
    public val keyHeight: Float = if (isWide) 72f else 64f
    public val dialScale: Float = dialWidth / 350
}
