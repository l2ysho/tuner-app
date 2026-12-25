package sk.riviatech.tuner.audio

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import sk.riviatech.tuner.core.PipelineConfig
import sk.riviatech.tuner.core.TunerReading
import sk.riviatech.tuner.core.Tuning
import sk.riviatech.tuner.core.midiToHz

/** The detector itself is tested in core/tests; these check the JNI bridge and the NDK build of it. */
class NativeSessionTest {
    private fun config(tuning: Tuning, a4: Float = 440f, manualString: Int = -1) =
        PipelineConfig(tuning.frequencies(a4), a4, tolerance = 3f, manualString, tuning.minHz(a4))

    /** One second: the display filter needs that long to settle within a fraction of a cent. */
    private fun string(hz: Double) = FloatArray(SAMPLE_RATE) { i ->
        (0.05 * (1..8).sumOf { k -> sin(2 * PI * hz * k * i / SAMPLE_RATE) / k }).toFloat()
    }

    private fun NativeSession.feed(samples: FloatArray): TunerReading? {
        var latest: TunerReading? = null
        for (start in 0..samples.size - HOP step HOP) {
            write(samples.copyOfRange(start, start + HOP))
            if (poll() == NativeSession.Poll.READING) latest = reading
        }
        return latest
    }

    private fun session(minHz: Float) = requireNotNull(NativeSession.manual(minHz, SAMPLE_RATE.toFloat()))

    @Test
    fun stringsReadWithinOneCent() {
        for (tuning in listOf(Tuning.standard, requireNotNull(Tuning.withId("bass.fiveString")))) {
            tuning.notes.forEachIndexed { index, note ->
                session(tuning.minHz(440f)).use { session ->
                    session.apply(config(tuning))
                    val r = requireNotNull(session.feed(string(midiToHz(note).toDouble())))
                    assertTrue("${tuning.id} $note: $r", r.voiced && r.locked && !r.idle)
                    assertEquals("${tuning.id} $note", index, r.stringIndex)
                    assertEquals("${tuning.id} $note", note, r.midi)
                    assertEquals("${tuning.id} $note", 0f, r.cents, 1f)
                }
            }
        }
    }

    @Test
    fun aConfigChangeReachesARunningSession() {
        session(50f).use { session ->
            session.apply(config(Tuning.standard))
            val hz = 110 * 2.0.pow(-10.0 / 1200)
            assertEquals(-10f, requireNotNull(session.feed(string(hz))).cents, 0.5f)
            session.apply(config(Tuning.standard, manualString = 2))
            assertEquals(2, requireNotNull(session.feed(string(hz))).stringIndex)
            session.apply(config(Tuning.chromatic))
            val chromatic = requireNotNull(session.feed(string(hz)))
            assertEquals(-1, chromatic.stringIndex)
            assertEquals(45, chromatic.midi)
        }
    }

    @Test
    fun silenceIsIdle() {
        session(50f).use { session ->
            assertEquals(NativeSession.Poll.NOTHING, session.poll())
            val r = requireNotNull(session.feed(FloatArray(SAMPLE_RATE / 2)))
            assertTrue(r.idle)
            assertFalse(r.voiced)
        }
    }

    private companion object {
        const val SAMPLE_RATE = 48_000
        const val HOP = 512
    }
}
