package sk.riviatech.tuner.audio

import sk.riviatech.tuner.core.PipelineConfig
import sk.riviatech.tuner.core.TunerReading

/** Owns one C++ session (ring, analyzer, microphone). Not thread-safe: use one thread. */
internal class NativeSession private constructor(private val handle: Long) : AutoCloseable {
    enum class Poll { NOTHING, READING, LOST }

    private val values = FloatArray(READING_FIELDS)
    private var config: PipelineConfig? = null

    /** The newest reading, valid after [poll] returned [Poll.READING]. */
    val reading: TunerReading
        get() = TunerReading(
            midi = values[0].toInt(),
            stringIndex = values[1].toInt(),
            hz = values[2],
            cents = values[3],
            rmsDb = values[4],
            voiced = values[5] != 0f,
            locked = values[6] != 0f,
            idle = values[7] != 0f
        )

    fun start(): Boolean = start(handle)

    fun poll(): Poll = Poll.entries[poll(handle, values)]

    fun write(samples: FloatArray, count: Int = samples.size) = write(handle, samples, count)

    fun apply(new: PipelineConfig) {
        val old = config
        config = new
        check(setMinHz(handle, new.minHz)) { "out of memory" }
        if (old?.a4 != new.a4) setReference(handle, new.a4)
        if (old?.tolerance != new.tolerance) setTolerance(handle, new.tolerance)
        val newStrings = old?.strings != new.strings
        if (newStrings) setTuning(handle, new.strings.toFloatArray())
        if (newStrings || old.manualString != new.manualString) setManualString(handle, new.manualString)
    }

    fun reset() = reset(handle)

    override fun close() = close(handle)

    companion object {
        private const val READING_FIELDS = 8

        init {
            System.loadLibrary("tuner_jni")
        }

        fun microphone(minHz: Float, unprocessed: Boolean): NativeSession? = wrap(openMicrophone(minHz, unprocessed))

        /** Fed through [write]. */
        fun manual(minHz: Float, sampleRate: Float): NativeSession? = wrap(openManual(minHz, sampleRate))

        private fun wrap(handle: Long) = if (handle == 0L) null else NativeSession(handle)

        @JvmStatic private external fun openMicrophone(minHz: Float, unprocessed: Boolean): Long

        @JvmStatic private external fun openManual(minHz: Float, sampleRate: Float): Long

        @JvmStatic private external fun close(handle: Long)

        @JvmStatic private external fun start(handle: Long): Boolean

        @JvmStatic private external fun write(handle: Long, samples: FloatArray, count: Int)

        @JvmStatic private external fun poll(handle: Long, out: FloatArray): Int

        @JvmStatic private external fun setMinHz(handle: Long, minHz: Float): Boolean

        @JvmStatic private external fun setTuning(handle: Long, strings: FloatArray)

        @JvmStatic private external fun setReference(handle: Long, a4: Float)

        @JvmStatic private external fun setTolerance(handle: Long, cents: Float)

        @JvmStatic private external fun setManualString(handle: Long, index: Int)

        @JvmStatic private external fun reset(handle: Long)
    }
}
