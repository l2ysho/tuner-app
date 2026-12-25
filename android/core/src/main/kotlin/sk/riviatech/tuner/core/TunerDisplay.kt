package sk.riviatech.tuner.core

import kotlin.math.abs
import kotlin.math.roundToInt

public enum class TuneState { IDLE, FLAT, SHARP, IN_TUNE }

/** Everything the main screen shows, derived from one reading. Pure, so it is unit-tested. */
public data class TunerDisplay(
    val state: TuneState,
    val letter: String,
    val octave: String,
    val cents: Int,
    val status: String,
    val ticks: List<Tick>,
    val activeString: Int?,
    val spokenLabel: String
) {
    /** `index` runs from -10 to 10. */
    public data class Tick(val index: Int, val lit: Boolean) {
        val isCentre: Boolean get() = index == 0
        val degrees: Float get() = index * DEGREES_PER_TICK
    }

    public companion object {
        public const val DEGREES_PER_TICK: Float = 8f
        private const val CENTS_PER_TICK = 5f
        private const val SIDE_TICKS = 10

        /** `allTuned`: every string of the tuning has locked this session; shown while idle. */
        public fun of(
            reading: TunerReading,
            tuning: Tuning,
            accidentals: Accidentals,
            manualString: Int?,
            allTuned: Boolean = false
        ): TunerDisplay {
            val idle = reading.idle || reading.midi < 0
            val clamped = reading.cents.coerceIn(-50f, 50f)
            val state = when {
                idle -> TuneState.IDLE
                reading.locked -> TuneState.IN_TUNE
                clamped < 0 -> TuneState.FLAT
                else -> TuneState.SHARP
            }
            val name = NoteName.of(reading.midi, tuning.spelling(accidentals)).takeUnless { idle }
            val cents = if (idle) 0 else clamped.roundToInt()
            // The dial ends at ±50; do not pass that off as the real distance.
            val offDial = abs(reading.cents) > 50.5f

            return TunerDisplay(
                state = state,
                letter = name?.letter ?: "–",
                octave = name?.octave?.toString().orEmpty(),
                cents = cents,
                status = when (state) {
                    TuneState.IDLE -> idleStatus(tuning, allTuned)
                    TuneState.IN_TUNE -> "IN TUNE"
                    TuneState.FLAT -> (if (offDial) ">50¢" else "−${abs(cents)}¢") + "  ▲"
                    TuneState.SHARP -> (if (offDial) ">50¢" else "+$cents¢") + "  ▼"
                },
                ticks = ticks(state, clamped),
                activeString = manualString ?: reading.stringIndex.takeIf { !idle && it in tuning.notes.indices },
                spokenLabel = spokenLabel(
                    state,
                    name,
                    if (offDial) "more than 50" else "${abs(cents)}",
                    tuning,
                    allTuned
                )
            )
        }

        private fun idleStatus(tuning: Tuning, allTuned: Boolean) = when {
            allTuned -> "ALL TUNED"
            tuning.isChromatic -> "PLAY A NOTE"
            else -> "PLAY A STRING"
        }

        private fun ticks(state: TuneState, cents: Float) = (-SIDE_TICKS..SIDE_TICKS).map { i ->
            val v = i * CENTS_PER_TICK
            val lit = when (state) {
                TuneState.IDLE -> false
                TuneState.IN_TUNE -> i == 0
                else -> (cents < 0 && v < 0 && v >= cents - 2) || (cents > 0 && v > 0 && v <= cents + 2)
            }
            Tick(i, lit)
        }

        private fun spokenLabel(state: TuneState, name: NoteName?, cents: String, tuning: Tuning, allTuned: Boolean) =
            when (state) {
                TuneState.IDLE -> when {
                    allTuned -> "All strings tuned."
                    tuning.isChromatic -> "No note. Play a note."
                    else -> "No note. Play a string."
                }

                TuneState.IN_TUNE -> "${name?.letter} ${name?.octave}, in tune"

                TuneState.FLAT -> "${name?.letter} ${name?.octave}, $cents cents flat, tune up"

                TuneState.SHARP -> "${name?.letter} ${name?.octave}, $cents cents sharp, tune down"
            }
    }
}
