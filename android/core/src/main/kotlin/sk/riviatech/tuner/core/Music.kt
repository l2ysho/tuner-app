package sk.riviatech.tuner.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlinx.serialization.Serializable

@Serializable
public enum class Accidentals { SHARPS, FLATS }

public data class NoteName(
    /** Letter plus accidental, e.g. "C♯" or "E♭". */
    val letter: String,
    val octave: Int
) {
    public companion object {
        private val sharpNames = listOf("C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B")
        private val flatNames = listOf("C", "D♭", "D", "E♭", "E", "F", "G♭", "G", "A♭", "A", "B♭", "B")

        public fun of(midi: Int, accidentals: Accidentals): NoteName {
            val names = if (accidentals == Accidentals.SHARPS) sharpNames else flatNames
            return NoteName(names[midi.mod(12)], midi.floorDiv(12) - 1)
        }
    }
}

public fun midiToHz(midi: Int, a4: Float = 440f): Float = a4 * 2.0.pow((midi - 69) / 12.0).toFloat()

@Serializable
public enum class Instrument(
    public val title: String,
    /** Bass needs a longer lag range; chromatic covers both. [Tuning.minHz] goes lower for custom tunings. */
    internal val defaultMinHz: Float
) {
    GUITAR("Guitar", 50f),
    BASS("Bass", 28f),
    UKULELE("Ukulele", 50f),
    CHROMATIC("Chromatic", 28f)
}

@Serializable
public data class Tuning(
    val id: String,
    val name: String,
    val instrument: Instrument,
    /** MIDI notes, lowest-pitched string first (re-entrant ukulele keeps playing order). */
    val notes: List<Int>,
    /** Flat names read more naturally for down-tuned presets. */
    val accidentals: Accidentals = Accidentals.SHARPS
) {
    /** No strings: the tuner names the nearest note instead of matching a string. */
    val isChromatic: Boolean get() = notes.isEmpty()

    val isCustom: Boolean get() = id.startsWith(CUSTOM_PREFIX)

    public fun frequencies(a4: Float): List<Float> = notes.map { midiToHz(it, a4) }

    /**
     * Down-tuned presets are always spelled with flats (nobody calls E♭ tuning "D♯"); every other
     * tuning follows the user's setting. One rule, so the dial, keys and labels agree.
     */
    public fun spelling(setting: Accidentals): Accidentals =
        if (accidentals == Accidentals.FLATS) Accidentals.FLATS else setting

    public fun noteNames(setting: Accidentals): List<NoteName> = notes.map { NoteName.of(it, spelling(setting)) }

    /** "E A D G B E" style label. */
    public fun spacedLetters(setting: Accidentals): String = noteNames(setting).joinToString(" ") { it.letter }

    /** "EADGBE" style label. */
    public fun compactLetters(setting: Accidentals): String = noteNames(setting).joinToString("") { it.letter }

    /** Lowest pitch the detector looks for: two semitones under the lowest string, so a slack string still reads. */
    public fun minHz(a4: Float): Float {
        val lowest = notes.minOrNull() ?: return instrument.defaultMinHz
        return min(instrument.defaultMinHz, midiToHz(lowest - 2, a4))
    }

    /**
     * Notes the editor offers for one string: an octave around the instrument's own tuning, but
     * nothing the detector cannot hear.
     */
    public fun editableRange(string: Int): IntRange {
        val base = presets(instrument).firstOrNull { it.notes.size == notes.size } ?: this
        val reference = base.notes[string]
        return max(LOWEST_NOTE, reference - 12)..(reference + 12)
    }

    public companion object {
        /** A0. Below it the ~85 ms analysis window holds too few periods. */
        public const val LOWEST_NOTE: Int = 21
        private const val CUSTOM_PREFIX = "custom."

        public val standard: Tuning = guitar("standard", "Standard", 40, 45, 50, 55, 59, 64)
        public val chromatic: Tuning = Tuning("chromatic", "Chromatic", Instrument.CHROMATIC, emptyList())

        public val all: List<Tuning> = listOf(
            standard,
            guitar("dropD", "Drop D", 38, 45, 50, 55, 59, 64),
            guitar("halfDown", "Half Step Down", 39, 44, 49, 54, 58, 63).copy(accidentals = Accidentals.FLATS),
            guitar("fullDown", "Full Step Down", 38, 43, 48, 53, 57, 62),
            guitar("dropC", "Drop C", 36, 43, 48, 53, 57, 62),
            guitar("dadgad", "DADGAD", 38, 45, 50, 55, 57, 62),
            guitar("openG", "Open G", 38, 43, 50, 55, 59, 62),
            Tuning("bass.standard", "Standard", Instrument.BASS, listOf(28, 33, 38, 43)),
            Tuning("bass.dropD", "Drop D", Instrument.BASS, listOf(26, 33, 38, 43)),
            Tuning("bass.halfDown", "Half Step Down", Instrument.BASS, listOf(27, 32, 37, 42), Accidentals.FLATS),
            Tuning("bass.fiveString", "5-String", Instrument.BASS, listOf(23, 28, 33, 38, 43)),
            Tuning("ukulele.standard", "Standard", Instrument.UKULELE, listOf(67, 60, 64, 69)),
            Tuning("ukulele.lowG", "Low G", Instrument.UKULELE, listOf(55, 60, 64, 69)),
            Tuning("ukulele.baritone", "Baritone", Instrument.UKULELE, listOf(50, 55, 59, 64)),
            chromatic
        )

        public fun presets(instrument: Instrument): List<Tuning> = all.filter { it.instrument == instrument }

        public fun withId(id: String): Tuning? = all.firstOrNull { it.id == id }

        /** `uuid` keeps ids unique across edits and deletes. */
        public fun custom(
            uuid: String,
            name: String,
            instrument: Instrument,
            notes: List<Int>,
            accidentals: Accidentals = Accidentals.SHARPS
        ): Tuning = Tuning(CUSTOM_PREFIX + uuid, name, instrument, notes, accidentals)

        private fun guitar(id: String, name: String, vararg notes: Int) =
            Tuning("guitar.$id", name, Instrument.GUITAR, notes.toList())
    }
}
