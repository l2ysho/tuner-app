package sk.riviatech.tuner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenLayoutTest {
    @Test
    fun aPhoneUsesTheCanvasSizes() {
        val layout = ScreenLayout(411f, 860f)
        assertEquals(350f, layout.dialWidth, 0f)
        assertEquals(371f, layout.keysWidth, 0f)
        assertEquals(64f, layout.keyHeight, 0f)
    }

    @Test
    fun aTabletGrowsUpToTheLimits() {
        val layout = ScreenLayout(1280f, 760f)
        assertEquals(520f, layout.dialWidth, 0f)
        assertEquals(620f, layout.keysWidth, 0f)
        assertEquals(72f, layout.keyHeight, 0f)
    }

    @Test
    fun aPortraitTabletFollowsItsWidth() {
        val layout = ScreenLayout(834f, 1100f)
        assertEquals(834 * 0.62f, layout.dialWidth, 0.01f)
        assertEquals(834 * 0.74f, layout.keysWidth, 0.01f)
    }

    @Test
    fun aLowWindowShrinksTheDialToFit() {
        val layout = ScreenLayout(860f, 380f)
        assertTrue(layout.dialWidth < 350)
        val dialHeight = ScreenLayout.DIAL_HEIGHT * layout.dialScale
        assertTrue(dialHeight + layout.keyHeight < 380)
    }

    @Test
    fun aZeroSizeWindowDoesNotGoNegative() {
        val layout = ScreenLayout(0f, 0f)
        assertEquals(0f, layout.keysWidth, 0f)
        assertEquals(0f, layout.dialWidth, 0f)
    }
}
