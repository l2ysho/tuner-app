package sk.riviatech.tuner.core

/** One analysed hop: the tuner state plus the raw level, ready for the UI. */
public data class TunerReading(
    val midi: Int,
    /** Index into the active tuning, or -1 in chromatic mode. */
    val stringIndex: Int,
    val hz: Float,
    val cents: Float,
    val rmsDb: Float,
    val voiced: Boolean,
    val locked: Boolean,
    val idle: Boolean
) {
    public companion object {
        public val idle: TunerReading = TunerReading(
            midi = -1,
            stringIndex = -1,
            hz = 0f,
            cents = 0f,
            rmsDb = -120f,
            voiced = false,
            locked = false,
            idle = true
        )
    }
}

public data class PipelineConfig(
    val strings: List<Float>,
    val a4: Float,
    val tolerance: Float,
    /** -1 = auto string detection. */
    val manualString: Int,
    val minHz: Float
)

/** Audio input plus analysis. Call it, and get every callback, on the main thread. */
public interface TunerEngine {
    public interface Listener {
        public fun onReading(reading: TunerReading)

        /** The input was torn down (route change, audio server restart); start again. */
        public fun onInputLost()
    }

    public var listener: Listener?

    /** False when the input cannot be opened, e.g. another app holds it. */
    public fun start(): Boolean

    /** No reading arrives after this returns. */
    public fun stop()

    public fun apply(config: PipelineConfig)

    /** Drops the smoothing history so the next note does not start from the last one. */
    public fun resetSmoothing()
}
