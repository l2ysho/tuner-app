package sk.riviatech.tuner.ui

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import sk.riviatech.tuner.core.Accidentals
import sk.riviatech.tuner.core.IntonationCheck
import sk.riviatech.tuner.core.PipelineConfig
import sk.riviatech.tuner.core.TunerDisplay
import sk.riviatech.tuner.core.TunerEngine
import sk.riviatech.tuner.core.TunerReading
import sk.riviatech.tuner.core.Tuning

public enum class Appearance { SYSTEM, LIGHT, DARK }

public enum class MicAccess {
    /** Not granted, but the system will show its prompt. */
    UNDETERMINED,
    GRANTED,

    /** The last request was refused; only the system settings can turn the microphone on. */
    DENIED
}

/**
 * State behind every screen. Main thread only.
 *
 * `needsMicrophone` is false in demo mode. `clock` counts seconds, sleep included.
 */
public class TunerModel(
    private val prefs: SharedPreferences,
    private val engine: TunerEngine,
    private val hasMicPermission: () -> Boolean,
    private val needsMicrophone: Boolean = true,
    private val clock: () -> Double = { SystemClock.elapsedRealtime() / 1000.0 }
) : TunerEngine.Listener {
    // Settings (persisted)

    private val tuningIdState = mutableStateOf(prefs.getString(Keys.TUNING, null) ?: Tuning.standard.id)
    internal var tuningId: String
        get() = tuningIdState.value
        set(value) {
            tuningIdState.value = value
            prefs.edit { putString(Keys.TUNING, value) }
            targetsChanged(clearPin = true)
        }

    private val a4State = mutableIntStateOf(prefs.getInt(Keys.A4, 440))
    internal var a4: Int
        get() = a4State.intValue
        set(value) {
            val clamped = value.coerceIn(a4Range)
            if (clamped == a4) return
            a4State.intValue = clamped
            prefs.edit { putInt(Keys.A4, clamped) }
            targetsChanged()
        }

    private val toleranceState = mutableIntStateOf(prefs.getInt(Keys.TOLERANCE, 3))
    internal var toleranceCents: Int
        get() = toleranceState.intValue
        set(value) {
            if (value < toleranceCents) tunedStrings = emptySet()
            toleranceState.intValue = value
            prefs.edit { putInt(Keys.TOLERANCE, value) }
            pushConfig()
        }

    private val accidentalsState = mutableStateOf(prefs.getEnum(Keys.ACCIDENTALS, Accidentals.SHARPS))
    internal var accidentals: Accidentals
        get() = accidentalsState.value
        set(value) {
            accidentalsState.value = value
            prefs.edit { putString(Keys.ACCIDENTALS, value.name) }
        }

    private val appearanceState = mutableStateOf(prefs.getEnum(Keys.APPEARANCE, Appearance.SYSTEM))
    internal var appearance: Appearance
        get() = appearanceState.value
        set(value) {
            appearanceState.value = value
            prefs.edit { putString(Keys.APPEARANCE, value.name) }
        }

    private val strobeState = mutableStateOf(prefs.getBoolean(Keys.STROBE, false))
    internal var strobe: Boolean
        get() = strobeState.value
        set(value) {
            strobeState.value = value
            prefs.edit { putBoolean(Keys.STROBE, value) }
        }

    private val keepAwakeState = mutableStateOf(prefs.getBoolean(Keys.KEEP_AWAKE, false))
    internal var keepAwake: Boolean
        get() = keepAwakeState.value
        set(value) {
            keepAwakeState.value = value
            prefs.edit { putBoolean(Keys.KEEP_AWAKE, value) }
        }

    internal var customTunings: List<Tuning> by mutableStateOf(loadCustomTunings())
        private set

    // Runtime state

    /**
     * Only reassigned when the screen would change: the analyzer delivers ~94 readings a second, and
     * every write recomposes the tuner screen.
     */
    private var reading by mutableStateOf(TunerReading.idle)
    private var latest = TunerReading.idle
    internal var manualString: Int? by mutableStateOf(null)
        private set
    internal var tunedStrings: Set<Int> by mutableStateOf(emptySet())
        private set
    internal var micAccess: MicAccess by mutableStateOf(MicAccess.UNDETERMINED)
        private set
    internal var micSkipped: Boolean by mutableStateOf(false)
    internal var audioUnavailable: Boolean by mutableStateOf(false)
        private set

    /** Non-null while the intonation check is open. */
    internal var intonation: IntonationCheck.Status? by mutableStateOf(null)
        private set
    private var intonationCheck: IntonationCheck? = null

    /** The main screen's pin, given back when the intonation check closes. */
    private var pinnedBeforeIntonation: Int? = null

    private var isActive = false
    private var leftAt: Double? = null
    private val retryHandler = Handler(Looper.getMainLooper())

    internal val tuning: Tuning
        get() = Tuning.withId(tuningId) ?: customTunings.firstOrNull { it.id == tuningId } ?: Tuning.standard
    internal val allTuned: Boolean get() = !tuning.isChromatic && tunedStrings.size == tuning.notes.size
    internal val display: TunerDisplay get() = displayOf(reading)
    internal val showsTuner: Boolean
        get() = !needsMicrophone || micAccess == MicAccess.GRANTED || (micAccess == MicAccess.DENIED && micSkipped)

    init {
        engine.listener = this
        refreshMicAccess()
        pushConfig()
    }

    // Lifecycle

    public fun onStart() {
        isActive = true
        // After a long break the strings have drifted and the green dots mean nothing.
        leftAt?.let { if (clock() - it > TUNED_STRINGS_LIFETIME_SEC) tunedStrings = emptySet() }
        leftAt = null
        refreshMicAccess()
        startAudio()
    }

    public fun onStop() {
        isActive = false
        leftAt = clock()
        retryHandler.removeCallbacksAndMessages(null)
        engine.stop()
        interruptIntonation()
        resetReading()
    }

    public fun close() {
        retryHandler.removeCallbacksAndMessages(null)
        engine.close()
    }

    internal fun micPermissionResult(granted: Boolean) {
        prefs.edit { putBoolean(Keys.MIC_DENIED, !granted) }
        micSkipped = false
        refreshMicAccess()
        if (isActive) startAudio()
    }

    // Actions

    internal fun toggleManualString(index: Int) {
        manualString = if (manualString == index) null else index
        pushConfig()
    }

    /** Tap on the status line while it says why there is no audio. */
    internal fun resolveMissingAudio() {
        if (micAccess == MicAccess.DENIED) micSkipped = false else startAudio()
    }

    internal fun saveCustomTuning(tuning: Tuning) {
        val index = customTunings.indexOfFirst { it.id == tuning.id }
        storeCustomTunings(
            if (index < 0) customTunings + tuning else customTunings.toMutableList().also { it[index] = tuning }
        )
        if (tuning.id == tuningId) targetsChanged(clearPin = true)
    }

    internal fun deleteCustomTuning(tuning: Tuning) {
        storeCustomTunings(customTunings.filterNot { it.id == tuning.id })
        if (tuningId == tuning.id) tuningId = Tuning.standard.id
    }

    /** Pins `string` (null in chromatic mode) so the harmonic and the fretted note share one target. */
    internal fun startIntonation(string: Int?) {
        if (intonationCheck == null) pinnedBeforeIntonation = manualString
        intonationCheck = IntonationCheck().also { intonation = it.status }
        manualString = string
        pushConfig()
    }

    internal fun endIntonation() {
        intonationCheck = null
        intonation = null
        manualString = pinnedBeforeIntonation
        pinnedBeforeIntonation = null
        pushConfig()
    }

    // Missing audio

    /** Replaces the status line when no audio can arrive. */
    internal val statusOverride: String?
        get() = when {
            !needsMicrophone -> null
            micAccess == MicAccess.DENIED -> "MICROPHONE OFF"
            audioUnavailable -> "NO MICROPHONE INPUT"
            else -> null
        }

    /** Spoken instead of "No note. Play a string." while no audio can arrive. */
    internal val spokenStatusOverride: String?
        get() = when {
            statusOverride == null -> null
            micAccess == MicAccess.DENIED -> "Microphone is off"
            else -> "No microphone input"
        }

    // TunerEngine.Listener

    override fun onStarted() {
        audioUnavailable = false
    }

    override fun onStartFailed() {
        audioUnavailable = true
        // The system does not say when a busy input is free again.
        retryHandler.postDelayed({ startAudio() }, AUDIO_RETRY_MS)
    }

    override fun onInputLost() {
        interruptIntonation()
        resetReading()
        startAudio()
    }

    override fun onReading(reading: TunerReading) {
        intonationCheck?.let { check ->
            val step = check.status.step
            check.push(reading.cents, reading.midi, reading.voiced, clock())
            // The fretted note must not inherit the harmonic's smoothed value.
            if (check.status.step != step) engine.resetSmoothing()
            intonation = check.status
        }
        // A fretted note in the intonation check says nothing about the open string.
        if (reading.locked && !latest.locked && reading.stringIndex >= 0 && intonationCheck == null) {
            tunedStrings += reading.stringIndex
        }
        latest = reading
        if (displayOf(reading) != display) this.reading = reading
    }

    // Private

    private fun startAudio() {
        retryHandler.removeCallbacksAndMessages(null)
        if (isActive && (!needsMicrophone || micAccess == MicAccess.GRANTED)) engine.start()
    }

    private fun displayOf(reading: TunerReading) = TunerDisplay.of(reading, tuning, accidentals, manualString, allTuned)

    private fun resetReading() {
        latest = TunerReading.idle
        reading = TunerReading.idle
    }

    private fun refreshMicAccess() {
        micAccess = when {
            hasMicPermission() -> MicAccess.GRANTED
            prefs.getBoolean(Keys.MIC_DENIED, false) -> MicAccess.DENIED
            else -> MicAccess.UNDETERMINED
        }
        // A permission granted "only this time" expires; the next launch must be able to ask again.
        if (micAccess == MicAccess.GRANTED) prefs.edit { remove(Keys.MIC_DENIED) }
    }

    private fun targetsChanged(clearPin: Boolean = false) {
        if (clearPin) manualString = null
        tunedStrings = emptySet()
        pushConfig()
    }

    private fun pushConfig() {
        val a4 = a4.toFloat()
        engine.apply(
            PipelineConfig(tuning.frequencies(a4), a4, toleranceCents.toFloat(), manualString ?: -1, tuning.minHz(a4))
        )
    }

    private fun interruptIntonation() {
        val check = intonationCheck ?: return
        check.interrupt()
        intonation = check.status
    }

    private fun storeCustomTunings(tunings: List<Tuning>) {
        customTunings = tunings
        prefs.edit { putString(Keys.CUSTOM_TUNINGS, Json.encodeToString(tunings)) }
    }

    private fun loadCustomTunings(): List<Tuning> = try {
        Json.decodeFromString(prefs.getString(Keys.CUSTOM_TUNINGS, null) ?: "[]")
    } catch (_: SerializationException) {
        emptyList()
    }

    internal companion object {
        val a4Range = 415..466
        val toleranceOptions = listOf(1, 3, 5)
        const val TUNED_STRINGS_LIFETIME_SEC = 10 * 60
        const val AUDIO_RETRY_MS = 2_000L

        private inline fun <reified E : Enum<E>> SharedPreferences.getEnum(key: String, default: E): E =
            enumValues<E>().firstOrNull { it.name == getString(key, null) } ?: default
    }

    private object Keys {
        const val TUNING = "tuning"
        const val A4 = "a4"
        const val TOLERANCE = "tolerance"
        const val ACCIDENTALS = "accidentals"
        const val APPEARANCE = "appearance"
        const val STROBE = "strobe"
        const val KEEP_AWAKE = "keepAwake"
        const val CUSTOM_TUNINGS = "customTunings"
        const val MIC_DENIED = "micDenied"
    }
}
