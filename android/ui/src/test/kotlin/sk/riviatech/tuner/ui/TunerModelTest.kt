package sk.riviatech.tuner.ui

import android.os.Looper
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import sk.riviatech.tuner.core.Accidentals
import sk.riviatech.tuner.core.Instrument
import sk.riviatech.tuner.core.IntonationCheck
import sk.riviatech.tuner.core.TuneState
import sk.riviatech.tuner.core.TunerReading
import sk.riviatech.tuner.core.Tuning

@RunWith(RobolectricTestRunner::class)
class TunerModelTest {
    private val prefs = testPrefs()
    private val engine = FakeEngine()
    private var granted = true
    private var time = 0.0
    private val openD = Tuning.custom("1", "Open D", Instrument.GUITAR, listOf(38, 45, 50, 54, 57, 62))

    private fun makeModel() = TunerModel(prefs, engine, hasMicPermission = { granted }, clock = { time })

    /** A lock counts when it begins, so every string starts from idle. */
    private fun TunerModel.lock(string: Int) {
        onReading(TunerReading.idle)
        onReading(lockedReading(tuning.notes, string))
    }

    private fun allTunedModel() = makeModel().apply { repeat(6) { lock(it) } }

    @Test
    fun settingsSurviveARelaunch() {
        with(makeModel()) {
            a4 = 442
            toleranceCents = 1
            accidentals = Accidentals.FLATS
            strobe = true
            keepAwake = true
            appearance = Appearance.DARK
            saveCustomTuning(openD)
            tuningId = openD.id
        }
        with(makeModel()) {
            assertEquals(442, a4)
            assertEquals(1, toleranceCents)
            assertEquals(Accidentals.FLATS, accidentals)
            assertTrue(strobe)
            assertTrue(keepAwake)
            assertEquals(Appearance.DARK, appearance)
            assertEquals(listOf(openD), customTunings)
            assertEquals(openD, tuning)
        }
    }

    @Test
    fun damagedCustomTuningsDoNotCrash() {
        prefs.edit().putString("customTunings", "{").apply()
        assertEquals(emptyList<Tuning>(), makeModel().customTunings)
    }

    @Test
    fun settingsReachTheEngine() {
        val model = makeModel()
        model.a4 = 432
        model.toleranceCents = 5
        model.toggleManualString(2)
        val config = requireNotNull(engine.config)
        assertEquals(432f, config.a4, 0f)
        assertEquals(Tuning.standard.frequencies(432f), config.strings)
        assertEquals(5f, config.tolerance, 0f)
        assertEquals(2, config.manualString)
        model.toggleManualString(2)
        assertEquals(-1, engine.config?.manualString)
    }

    @Test
    fun changingTheTuningClearsTunedStringsAndThePin() {
        val model = makeModel()
        model.lock(0)
        model.toggleManualString(2)
        model.tuningId = Tuning.chromatic.id
        assertTrue(model.tunedStrings.isEmpty())
        assertNull(model.manualString)
    }

    @Test
    fun editingTheActiveCustomTuningClearsTunedStringsAndThePin() {
        val model = makeModel()
        model.saveCustomTuning(openD)
        model.tuningId = openD.id
        model.lock(5)
        model.toggleManualString(5)
        model.saveCustomTuning(openD.copy(notes = openD.notes.dropLast(1) + 64))
        assertTrue(model.tunedStrings.isEmpty())
        assertNull(model.manualString)
        assertEquals(64, model.tuning.notes[5])
        assertEquals(1, model.customTunings.size)
    }

    @Test
    fun deletingTheSelectedCustomTuningFallsBackToStandard() {
        val model = makeModel()
        model.saveCustomTuning(openD)
        model.tuningId = openD.id
        model.deleteCustomTuning(openD)
        assertEquals(Tuning.standard, model.tuning)
        assertTrue(model.customTunings.isEmpty())
    }

    @Test
    fun closingTheIntonationCheckGivesBackThePinnedString() {
        val model = makeModel()
        model.toggleManualString(2)
        model.startIntonation(0)
        model.startIntonation(4)
        assertEquals(4, model.manualString)
        model.endIntonation()
        assertEquals(2, model.manualString)
    }

    @Test
    fun theIntonationCheckCapturesWithoutMarkingStringsTuned() {
        val model = makeModel()
        model.startIntonation(1)
        repeat(100) {
            model.onReading(lockedReading(model.tuning.notes, 1).copy(hz = it.toFloat()))
            time += 0.01
        }
        assertEquals(IntonationCheck.Step.FRETTED, model.intonation?.step)
        assertEquals(1, engine.smoothingResets)
        assertTrue(model.tunedStrings.isEmpty())
    }

    @Test
    fun allTunedNeedsEveryString() {
        val model = makeModel()
        repeat(5) { model.lock(it) }
        assertFalse(model.allTuned)
        model.lock(5)
        assertTrue(model.allTuned)
        model.onReading(TunerReading.idle)
        assertEquals("ALL TUNED", model.display.status)
    }

    @Test
    fun aNewReferencePitchClearsTunedStrings() {
        val model = allTunedModel()
        model.a4 += 1
        assertTrue(model.tunedStrings.isEmpty())
    }

    @Test
    fun steppingPastTheLimitKeepsTunedStrings() {
        val model = makeModel()
        model.a4 = TunerModel.a4Range.last
        model.lock(0)
        model.a4 += 1
        assertEquals(TunerModel.a4Range.last, model.a4)
        assertEquals(setOf(0), model.tunedStrings)
    }

    @Test
    fun onlyATighterToleranceClearsTunedStrings() {
        val model = allTunedModel()
        model.toleranceCents = 5
        assertTrue(model.allTuned)
        model.toleranceCents = 1
        assertTrue(model.tunedStrings.isEmpty())
    }

    @Test
    fun tunedStringsSurviveAShortBreakOnly() {
        val model = allTunedModel()
        model.onStart()
        model.onStop()
        time += 60
        model.onStart()
        assertTrue(model.allTuned)
        model.onStop()
        time += TunerModel.TUNED_STRINGS_LIFETIME_SEC + 1
        model.onStart()
        assertTrue(model.tunedStrings.isEmpty())
    }

    @Test
    fun leavingTheAppStopsTheMicrophoneAndShowsIdle() {
        val model = makeModel()
        model.onStart()
        assertTrue(engine.running)
        model.lock(1)
        assertEquals(TuneState.IN_TUNE, model.display.state)
        model.onStop()
        assertFalse(engine.running)
        assertEquals(TuneState.IDLE, model.display.state)
    }

    @Test
    fun aBusyMicrophoneIsRetried() {
        engine.busy = true
        val model = makeModel()
        model.onStart()
        assertEquals("NO MICROPHONE INPUT", model.statusOverride)
        assertEquals("No microphone input", model.spokenStatusOverride)
        engine.busy = false
        shadowOf(Looper.getMainLooper()).idleFor(TunerModel.AUDIO_RETRY_MS, TimeUnit.MILLISECONDS)
        assertNull(model.statusOverride)
        assertTrue(engine.running)
    }

    @Test
    fun aRetryDoesNotStartAudioInTheBackground() {
        engine.busy = true
        val model = makeModel()
        model.onStart()
        model.onStop()
        engine.busy = false
        shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.MINUTES)
        assertEquals(1, engine.starts)
        assertFalse(engine.running)
    }

    @Test
    fun tappingTheStatusLineRetriesAtOnce() {
        engine.busy = true
        val model = makeModel()
        model.onStart()
        engine.busy = false
        model.resolveMissingAudio()
        assertNull(model.statusOverride)
    }

    @Test
    fun aLostInputRestarts() {
        val model = makeModel()
        model.onStart()
        model.lock(0)
        model.onInputLost()
        assertEquals(2, engine.starts)
        assertEquals(TuneState.IDLE, model.display.state)
    }

    @Test
    fun aRefusedPermissionShowsTheOffScreenUntilItIsGranted() {
        granted = false
        val model = makeModel()
        model.onStart()
        assertEquals(MicAccess.UNDETERMINED, model.micAccess)
        assertFalse(engine.running)

        model.micPermissionResult(granted = false)
        assertEquals(MicAccess.DENIED, model.micAccess)
        assertFalse(model.showsTuner)
        model.micSkipped = true
        assertTrue(model.showsTuner)
        assertEquals("MICROPHONE OFF", model.statusOverride)
        assertEquals(MicAccess.DENIED, makeModel().micAccess)

        granted = true
        model.onStart()
        assertEquals(MicAccess.GRANTED, model.micAccess)
        assertTrue(engine.running)
    }

    @Test
    fun anExpiredOneTimePermissionCanBeAskedForAgain() {
        granted = false
        makeModel().micPermissionResult(granted = false)
        granted = true
        makeModel().micPermissionResult(granted = true)
        granted = false
        assertEquals(MicAccess.UNDETERMINED, makeModel().micAccess)
    }
}
