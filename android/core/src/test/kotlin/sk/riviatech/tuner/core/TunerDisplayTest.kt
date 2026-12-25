package sk.riviatech.tuner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TunerDisplayTest {
    private fun reading(cents: Float, midi: Int = 45, string: Int = 1, locked: Boolean = false) =
        TunerReading(midi, string, 110f, cents, -20f, voiced = true, locked = locked, idle = false)

    private fun display(
        reading: TunerReading,
        tuning: Tuning = Tuning.standard,
        accidentals: Accidentals = Accidentals.SHARPS,
        manual: Int? = null,
        allTuned: Boolean = false
    ) = TunerDisplay.of(reading, tuning, accidentals, manual, allTuned)

    private val TunerDisplay.lit get() = ticks.filter { it.lit }.map { it.index }

    @Test
    fun idleShowsADashAndNoLitTicks() {
        val d = display(TunerReading.idle)
        assertEquals(TuneState.IDLE, d.state)
        assertEquals("–", d.letter)
        assertEquals("", d.octave)
        assertEquals("PLAY A STRING", d.status)
        assertEquals(emptyList<Int>(), d.lit)
        assertNull(d.activeString)
    }

    @Test
    fun flatLightsTicksFromTheCentreToTheReading() {
        val d = display(reading(-12f))
        assertEquals(TuneState.FLAT, d.state)
        assertEquals("A", d.letter)
        assertEquals("2", d.octave)
        assertEquals("−12¢  ▲", d.status)
        assertEquals(listOf(-2, -1), d.lit)
        assertEquals(1, d.activeString)
    }

    @Test
    fun sharpLightsTicksOnTheRight() {
        val d = display(reading(18f))
        assertEquals(TuneState.SHARP, d.state)
        assertEquals("+18¢  ▼", d.status)
        assertEquals(listOf(1, 2, 3, 4), d.lit)
    }

    @Test
    fun lockedLightsOnlyTheCentre() {
        val d = display(reading(1f, locked = true))
        assertEquals(TuneState.IN_TUNE, d.state)
        assertEquals("IN TUNE", d.status)
        assertEquals(listOf(0), d.lit)
    }

    @Test
    fun centsAreClampedToTheDial() {
        val d = display(reading(-80f))
        assertEquals(10, d.lit.size)
        assertEquals(">50¢  ▲", d.status)
        assertEquals("A 2, more than 50 cents flat, tune up", d.spokenLabel)
        assertEquals("+50¢  ▼", display(reading(50f)).status)
        assertEquals(">50¢  ▼", display(reading(300f)).status)
    }

    @Test
    fun aPinnedStringStaysActiveWhenIdle() {
        assertEquals(4, display(TunerReading.idle, manual = 4).activeString)
    }

    @Test
    fun flatsSettingRenamesNotes() {
        assertEquals("B♭", display(reading(5f, midi = 46), accidentals = Accidentals.FLATS).letter)
        assertEquals("A♯", display(reading(5f, midi = 46)).letter)
    }

    @Test
    fun flatTuningsAreSpelledTheSameEverywhere() {
        val halfDown = requireNotNull(Tuning.withId("guitar.halfDown"))
        assertEquals("A♭", display(reading(5f, midi = 44), tuning = halfDown).letter)
        assertEquals("A♭", halfDown.noteNames(Accidentals.SHARPS)[1].letter)
    }

    @Test
    fun ticksCoverEightyDegreesEachWay() {
        val ticks = display(TunerReading.idle).ticks
        assertEquals(21, ticks.size)
        assertEquals(-80f, ticks.first().degrees, 0f)
        assertEquals(80f, ticks.last().degrees, 0f)
    }

    @Test
    fun chromaticNamesTheNearestNote() {
        assertEquals("PLAY A NOTE", display(TunerReading.idle, tuning = Tuning.chromatic).status)
        val d = display(reading(4f, midi = 61, string = -1), tuning = Tuning.chromatic)
        assertEquals("C♯", d.letter)
        assertEquals("4", d.octave)
        assertNull(d.activeString)
    }

    @Test
    fun allTunedShowsWhileIdleOnly() {
        assertEquals("ALL TUNED", display(TunerReading.idle, allTuned = true).status)
        assertNotEquals("ALL TUNED", display(reading(-12f), allTuned = true).status)
        assertTrue(display(TunerReading.idle, allTuned = true).spokenLabel.startsWith("All"))
    }
}
