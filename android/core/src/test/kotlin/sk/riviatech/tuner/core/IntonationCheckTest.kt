package sk.riviatech.tuner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import sk.riviatech.tuner.core.IntonationCheck.Step
import sk.riviatech.tuner.core.IntonationCheck.Verdict

class IntonationCheckTest {
    private val check = IntonationCheck()
    private var time = 0.0

    private fun feed(seconds: Double, cents: Float, midi: Int, voiced: Boolean) {
        val end = time + seconds
        while (time < end) {
            check.push(cents, midi, voiced, time)
            time += HOP
        }
    }

    private fun play(cents: Float, seconds: Double = 1.0, midi: Int = 40) = feed(seconds, cents, midi, voiced = true)

    private fun silence(seconds: Double = 0.3) = feed(seconds, 0f, 0, voiced = false)

    @Test
    fun capturesHarmonicThenFrettedAndCompares() {
        play(1f)
        assertEquals(Step.FRETTED, check.status.step)
        assertEquals(1f, requireNotNull(check.status.harmonicCents), 0.01f)
        silence()
        play(6f)
        assertEquals(Step.DONE, check.status.step)
        assertEquals(5f, requireNotNull(check.status.difference), 0.01f)
        assertEquals(Verdict.MOVE_SADDLE_BACK, check.status.verdict)
    }

    @Test
    fun aRingingHarmonicIsNotTakenAsTheFrettedNote() {
        play(0f, seconds = 3.0)
        assertEquals(Step.FRETTED, check.status.step)
        assertNull(check.status.frettedCents)
        assertTrue(check.status.waitingForSilence)
    }

    @Test
    fun aFlatFrettedNoteMovesTheSaddleForward() {
        play(0f)
        silence()
        play(-4f)
        assertEquals(Verdict.MOVE_SADDLE_FORWARD, check.status.verdict)
    }

    @Test
    fun aSmallDifferenceIsOk() {
        play(0f)
        silence()
        play(1.5f)
        assertEquals(Verdict.OK, check.status.verdict)
    }

    @Test
    fun aShortNoteDoesNotCapture() {
        play(0f, seconds = 0.5)
        silence()
        assertEquals(Step.HARMONIC, check.status.step)
        assertEquals(0f, check.status.progress, 0f)
    }

    @Test
    fun oneDropOutInARingingHarmonicIsNotSilence() {
        play(0f)
        silence(HOP)
        play(0f)
        assertEquals(Step.FRETTED, check.status.step)
        assertNull(check.status.frettedCents)
    }

    @Test
    fun anInterruptionRestartsTheCapture() {
        play(0f, seconds = 0.6)
        check.interrupt()
        time += 30
        play(0f, seconds = HOP)
        assertEquals(Step.HARMONIC, check.status.step)
        assertEquals(0f, check.status.progress, 0f)
    }

    @Test
    fun anotherStringIsNotCaptured() {
        play(500f, seconds = 2.0)
        assertEquals(Step.HARMONIC, check.status.step)
        assertNull(check.status.harmonicCents)
        assertTrue(check.status.offTarget)
        silence()
        play(3f)
        assertEquals(Step.FRETTED, check.status.step)
        assertFalse(check.status.offTarget)
    }

    @Test
    fun chromaticModeComparesTheSameNoteOnly() {
        play(0f, midi = 52)
        silence()
        play(4f, midi = 57)
        assertEquals(Step.FRETTED, check.status.step)
        assertTrue(check.status.offTarget)
        silence()
        play(4f, midi = 52)
        assertEquals(Verdict.MOVE_SADDLE_BACK, check.status.verdict)
    }

    private companion object {
        const val HOP = 0.01
    }
}
