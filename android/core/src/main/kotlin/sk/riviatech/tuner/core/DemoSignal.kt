package sk.riviatech.tuner.core

import kotlin.math.PI
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** Synthetic input for the emulator, screenshots and UI checks: `just screenshot-android state=<name>`. */
public data class DemoSignal(
    /** 0 = silence. */
    val hz: Double,
    /** Peak detune of a slow sine sweep, in cents (0 = steady). */
    val sweepCents: Double = 0.0
) {
    public companion object {
        public fun named(name: String): DemoSignal? {
            fun note(midi: Int, cents: Double) = midiToHz(midi) * 2.0.pow(cents / 1200)
            return when (name) {
                "flat" -> DemoSignal(note(45, -12.0))
                "sharp" -> DemoSignal(note(55, 18.0))
                "intune" -> DemoSignal(note(50, 1.0))
                "idle" -> DemoSignal(0.0)
                "sweep" -> DemoSignal(note(40, 0.0), sweepCents = 30.0)
                else -> null
            }
        }
    }
}

/** Renders a [DemoSignal] as a saw-like tone, one block after another. */
public class DemoTone(private val signal: DemoSignal, private val sampleRate: Int) {
    private var produced = 0L
    private var phase = 0.0

    /** Writes the samples due `elapsedSec` after the start and returns how many; at most one buffer per call. */
    public fun fill(elapsedSec: Double, buffer: FloatArray): Int {
        val count = min((elapsedSec * sampleRate).toLong() - produced, buffer.size.toLong()).toInt()
        for (i in 0 until count) buffer[i] = nextSample()
        return count.coerceAtLeast(0)
    }

    private fun nextSample(): Float {
        val detune = signal.sweepCents * sin(2 * PI * produced / sampleRate / SWEEP_PERIOD_SEC)
        phase = (phase + 2 * PI * signal.hz * 2.0.pow(detune / 1200) / sampleRate) % (2 * PI)
        produced += 1
        return (0.1 * (1..HARMONICS).sumOf { sin(it * phase) / it }).toFloat()
    }

    private companion object {
        const val SWEEP_PERIOD_SEC = 8.0
        const val HARMONICS = 8
    }
}
