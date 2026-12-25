package sk.riviatech.tuner.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import sk.riviatech.tuner.core.PipelineConfig
import sk.riviatech.tuner.core.TunerEngine
import sk.riviatech.tuner.core.TunerReading

internal class FakeEngine : TunerEngine {
    override var listener: TunerEngine.Listener? = null
    var busy = false
    var starts = 0
    var running = false
    var smoothingResets = 0
    var config: PipelineConfig? = null

    override fun start() {
        starts += 1
        running = !busy
        if (busy) listener?.onStartFailed() else listener?.onStarted()
    }

    override fun stop() {
        running = false
    }

    override fun apply(config: PipelineConfig) {
        this.config = config
    }

    override fun resetSmoothing() {
        smoothingResets += 1
    }

    override fun close() = stop()
}

internal fun testPrefs(): SharedPreferences =
    ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("test", Context.MODE_PRIVATE)

internal fun lockedReading(tuning: List<Int>, string: Int) = TunerReading(
    midi = tuning[string],
    stringIndex = string,
    hz = 0f,
    cents = 0f,
    rmsDb = -20f,
    voiced = true,
    locked = true,
    idle = false
)
