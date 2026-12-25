package sk.riviatech.tuner.core

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicTest {
    @Test
    fun noteNamesUseSharpsOrFlats() {
        assertEquals(NoteName.of(69, Accidentals.SHARPS), NoteName.of(69, Accidentals.FLATS))
        assertEquals("C♯", NoteName.of(61, Accidentals.SHARPS).letter)
        assertEquals("D♭", NoteName.of(61, Accidentals.FLATS).letter)
        assertEquals(2, NoteName.of(40, Accidentals.SHARPS).octave)
        assertEquals(0, NoteName.of(23, Accidentals.SHARPS).octave)
    }

    @Test
    fun presetsCoverEveryInstrument() {
        Instrument.entries.forEach { assertTrue(it.name, Tuning.presets(it).isNotEmpty()) }
        assertEquals(Tuning.all.size, Tuning.all.map { it.id }.toSet().size)
        assertEquals("EADGBE", Tuning.standard.compactLetters(Accidentals.SHARPS))
        assertEquals("E♭ A♭ D♭ G♭ B♭ E♭", Tuning.withId("guitar.halfDown")?.spacedLetters(Accidentals.SHARPS))
    }

    @Test
    fun frequenciesFollowTheReference() {
        assertEquals(82.4069f, Tuning.standard.frequencies(440f)[0], 0.001f)
        assertEquals(329.628f * 432 / 440, Tuning.standard.frequencies(432f)[5], 0.01f)
    }

    @Test
    fun theDetectorReachesTwoSemitonesUnderTheLowestString() {
        assertEquals(50f, Tuning.standard.minHz(440f), 0f)
        assertEquals(28f, Tuning.chromatic.minHz(440f), 0f)
        assertEquals(midiToHz(21), requireNotNull(Tuning.withId("bass.fiveString")).minHz(440f), 0.001f)
    }

    @Test
    fun editableRangeDoesNotDriftWithEdits() {
        val edited = Tuning.custom("1", "", Instrument.BASS, listOf(21, 28, 33, 38, 45))
        assertEquals(21..35, edited.editableRange(0))
        assertEquals(31..55, edited.editableRange(4))
    }

    @Test
    fun customTuningRoundTripsThroughJson() {
        val tuning = Tuning.custom("1", "Open D", Instrument.GUITAR, listOf(38, 45, 50, 54, 57, 62))
        assertTrue(tuning.isCustom)
        assertFalse(Tuning.standard.isCustom)
        val decoded = Json.decodeFromString<List<Tuning>>(Json.encodeToString(listOf(tuning)))
        assertEquals(listOf(tuning), decoded)
        assertEquals("D A D F♯ A D", decoded[0].spacedLetters(Accidentals.SHARPS))
        assertEquals("D A D G♭ A D", decoded[0].spacedLetters(Accidentals.FLATS))
    }

    @Test
    fun layoutFollowsTheLargeScreenRule() {
        val phone = ScreenLayout(390f)
        assertEquals(350f, phone.dialWidth, 0f)
        assertEquals(350f, phone.keysWidth, 0f)
        val tablet = ScreenLayout(1194f)
        assertEquals(520f, tablet.dialWidth, 0f)
        assertEquals(620f, tablet.keysWidth, 0f)
        assertEquals(834 * 0.62f, ScreenLayout(834f).dialWidth, 0.01f)
    }
}
