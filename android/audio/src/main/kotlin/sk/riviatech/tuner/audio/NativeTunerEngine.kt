package sk.riviatech.tuner.audio

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import sk.riviatech.tuner.core.DemoSignal
import sk.riviatech.tuner.core.DemoTone
import sk.riviatech.tuner.core.PipelineConfig
import sk.riviatech.tuner.core.TunerEngine
import sk.riviatech.tuner.core.TunerReading

/**
 * Audio thread → lock-free ring → analysis thread → [listener] on the main thread.
 *
 * The native session, its ticker and `config` belong to the analysis thread.
 */
public class NativeTunerEngine private constructor(private val openInput: (minHz: Float) -> Input?) : TunerEngine {
    /** `pump` runs before each poll: demo mode writes its samples there. */
    private class Input(val session: NativeSession, val pump: () -> Unit = {})

    override var listener: TunerEngine.Listener? = null

    private val main = Handler(Looper.getMainLooper())
    private val thread = HandlerThread("tuner-analysis", Process.THREAD_PRIORITY_AUDIO).apply { start() }
    private val analysis = Handler(thread.looper)

    /** Main thread. Bumped by [stop]; callbacks from an older run are stale and get dropped. */
    private var run = 0

    // Analysis thread.
    private var input: Input? = null
    private var config: PipelineConfig? = null
    private var lastSent: TunerReading? = null
    private var inputRun = 0
    private val tick = Runnable { tick() }

    override fun start() {
        stop()
        val run = run
        analysis.post { open(run) }
    }

    override fun stop() {
        run += 1
        analysis.post { closeInput() }
    }

    override fun apply(config: PipelineConfig) {
        analysis.post {
            this.config = config
            input?.session?.apply(config)
        }
    }

    override fun resetSmoothing() {
        analysis.post { input?.session?.reset() }
    }

    override fun close() {
        stop()
        thread.quitSafely()
    }

    private fun open(run: Int) {
        val opened = openInput(config?.minHz ?: DEFAULT_MIN_HZ)
        config?.let { opened?.session?.apply(it) }
        if (opened == null || !opened.session.start()) {
            opened?.session?.close()
            send(run) { onStartFailed() }
            return
        }
        input = opened
        inputRun = run
        send(run) { onStarted() }
        tick()
    }

    private fun closeInput() {
        analysis.removeCallbacks(tick)
        input?.session?.close()
        input = null
        lastSent = null
    }

    private fun tick() {
        val input = input ?: return
        input.pump()
        when (input.session.poll()) {
            NativeSession.Poll.NOTHING -> Unit

            NativeSession.Poll.READING -> {
                val reading = input.session.reading
                if (reading != lastSent) {
                    lastSent = reading
                    send(inputRun) { onReading(reading) }
                }
            }

            NativeSession.Poll.LOST -> {
                closeInput()
                send(inputRun) { onInputLost() }
                return
            }
        }
        analysis.postDelayed(tick, TICK_MS)
    }

    private fun send(run: Int, event: TunerEngine.Listener.() -> Unit) {
        main.post { if (run == this.run) listener?.event() }
    }

    public companion object {
        private const val TICK_MS = 5L
        private const val DEFAULT_MIN_HZ = 50f
        private const val DEMO_SAMPLE_RATE = 48_000

        /** Needs the RECORD_AUDIO permission by the time [start] runs. */
        public fun microphone(context: Context): NativeTunerEngine {
            val audio = context.getSystemService(AudioManager::class.java)
            val unprocessed = audio.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
            return NativeTunerEngine { minHz -> NativeSession.microphone(minHz, unprocessed)?.let { Input(it) } }
        }

        public fun demo(signal: DemoSignal): NativeTunerEngine = NativeTunerEngine { minHz ->
            NativeSession.manual(minHz, DEMO_SAMPLE_RATE.toFloat())?.let { session ->
                val tone = DemoTone(signal, DEMO_SAMPLE_RATE)
                val buffer = FloatArray(DEMO_SAMPLE_RATE / 10)
                val start = SystemClock.elapsedRealtimeNanos()
                Input(session) {
                    val elapsed = (SystemClock.elapsedRealtimeNanos() - start) / 1e9
                    session.write(buffer, tone.fill(elapsed, buffer))
                }
            }
        }
    }
}
