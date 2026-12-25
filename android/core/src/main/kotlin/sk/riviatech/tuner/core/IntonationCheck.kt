package sk.riviatech.tuner.core

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min

/**
 * 12th-fret intonation check: capture the harmonic, then the fretted note, and compare.
 * A fretted note sharp of the harmonic means the speaking length is too short.
 */
public class IntonationCheck {
    public enum class Step { HARMONIC, FRETTED, DONE }

    public enum class Verdict {
        OK,

        /** Fretted note is sharp: lengthen the string, saddle away from the neck. */
        MOVE_SADDLE_BACK,

        /** Fretted note is flat: shorten the string, saddle toward the neck. */
        MOVE_SADDLE_FORWARD
    }

    /** What the screen shows; changes a few times per capture, not on every reading. */
    public data class Status(
        val step: Step = Step.HARMONIC,
        val harmonicCents: Float? = null,
        val frettedCents: Float? = null,
        /** 0…1 in tenths while a note is being captured. */
        val progress: Float = 0f,
        /** After a capture the string has to go quiet before the next one starts. */
        val waitingForSilence: Boolean = false,
        /** The last note was not this string's note, so it was not captured. */
        val offTarget: Boolean = false
    ) {
        val difference: Float?
            get() = if (harmonicCents != null && frettedCents != null) frettedCents - harmonicCents else null

        val verdict: Verdict?
            get() = difference?.let {
                when {
                    abs(it) <= OK_CENTS -> Verdict.OK
                    it > 0 -> Verdict.MOVE_SADDLE_BACK
                    else -> Verdict.MOVE_SADDLE_FORWARD
                }
            }
    }

    public var status: Status = Status()
        private set

    private var voicedSince: Double? = null
    private var silentSince: Double? = null
    private var sum = 0f
    private var count = 0
    private var captureMidi: Int? = null
    private var harmonicMidi: Int? = null

    /** `midi` is the matched note: in chromatic mode both captures must be the same one. */
    public fun push(cents: Float, midi: Int, voiced: Boolean, timeSec: Double) {
        if (status.step == Step.DONE) return
        if (!voiced) {
            val since = silentSince ?: timeSec
            silentSince = since
            if (timeSec - since >= SILENCE_SEC) status = status.copy(waitingForSilence = false)
            resetCapture()
            return
        }
        silentSince = null
        if (status.waitingForSilence) return
        if (abs(cents) > MAX_CENTS || midi != (harmonicMidi ?: captureMidi ?: midi)) {
            resetCapture()
            status = status.copy(offTarget = true)
            return
        }
        captureMidi = midi
        val since = voicedSince ?: timeSec
        voicedSince = since
        val elapsed = timeSec - since - SETTLE_SEC
        status = status.copy(offTarget = false)
        if (elapsed < 0) return
        sum += cents
        count += 1
        status = status.copy(progress = min(1.0, floor(elapsed / CAPTURE_SEC * 10) / 10).toFloat())
        if (elapsed >= CAPTURE_SEC) finishCapture(midi)
    }

    /** Audio stopped (background, interruption): a capture must not span the gap. */
    public fun interrupt() {
        silentSince = null
        resetCapture()
    }

    private fun finishCapture(midi: Int) {
        val mean = sum / count
        if (status.step == Step.HARMONIC) {
            harmonicMidi = midi
            status = status.copy(step = Step.FRETTED, harmonicCents = mean, waitingForSilence = true)
        } else {
            status = status.copy(step = Step.DONE, frettedCents = mean)
        }
        resetCapture()
    }

    private fun resetCapture() {
        voicedSince = null
        captureMidi = null
        sum = 0f
        count = 0
        status = status.copy(progress = 0f)
    }

    private companion object {
        const val SETTLE_SEC = 0.3
        const val CAPTURE_SEC = 0.6
        const val OK_CENTS = 2f

        /** Further off than this it is another string or an untuned one, not an intonation error. */
        const val MAX_CENTS = 45f

        /** One unvoiced hop inside a ringing note is not silence. */
        const val SILENCE_SEC = 0.2
    }
}
