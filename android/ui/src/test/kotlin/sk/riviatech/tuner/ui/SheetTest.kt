package sk.riviatech.tuner.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import sk.riviatech.tuner.core.Accidentals
import sk.riviatech.tuner.core.Instrument
import sk.riviatech.tuner.core.TunerReading
import sk.riviatech.tuner.core.Tuning

class SheetTest : Snapshots() {
    private val openD = Tuning.custom("1", "Open D", Instrument.GUITAR, listOf(38, 45, 50, 54, 57, 62))

    @Composable
    private fun Page(name: String, model: TunerModel) = TunerTheme(model.appearance) {
        when (name) {
            "settings" -> SettingsScreen(model, onIntonation = {}, onClose = {})

            "tuningPicker" ->
                TuningPicker(model, model.tuningId, Instrument.GUITAR, onSelect = {}, onInstrument = {}, {}, {})

            "tuningEditor" ->
                TuningEditor(TuningEdit(Tuning.standard, isNew = true), Accidentals.SHARPS, onBack = {}, onSave = {})

            "intonation" -> IntonationScreen(model, onBack = {})

            else -> error(name)
        }
    }

    private fun check(name: String, suffix: String = "", qualifiers: String = PHONE, fontScale: Float = 1f) {
        device(qualifiers)
        val model = model().apply { saveCustomTuning(openD) }
        snapshot(name + suffix, fontScale) { Page(name, model) }
    }

    private fun checkDark(name: String) = check(name, "-dark", PHONE_DARK)

    private fun checkLargestText(name: String) = check(name, "-largestText", fontScale = 2f)

    @Test fun settings() = check("settings")

    @Test fun settingsDark() = checkDark("settings")

    @Test fun settingsLargestText() = checkLargestText("settings")

    @Test fun picker() = check("tuningPicker")

    @Test fun pickerDark() = checkDark("tuningPicker")

    @Test fun pickerLargestText() = checkLargestText("tuningPicker")

    @Test fun editor() = check("tuningEditor")

    @Test fun editorDark() = checkDark("tuningEditor")

    @Test fun editorLargestText() = checkLargestText("tuningEditor")

    @Test fun intonation() = check("intonation")

    @Test fun intonationDark() = checkDark("intonation")

    @Test fun intonationLargestText() = checkLargestText("intonation")

    @Test
    fun intonationResult() {
        device(PHONE)
        var time = 0.0
        val model = TunerModel(testPrefs(), FakeEngine(), hasMicPermission = { true }, clock = { time })
        compose.setContent { Page("intonation", model) }
        compose.waitForIdle()

        fun play(cents: Float) = repeat(100) {
            model.onReading(reading(40, 0, cents))
            time += 0.01
        }
        play(0f)
        repeat(30) {
            model.onReading(TunerReading.idle)
            time += 0.01
        }
        play(6.5f)
        compose.onNodeWithText("Fretted note is sharp").assertIsDisplayed()
        capture("intonation-result")
    }

    @Test
    fun aNewTuningIsAppliedOnlyOnDone() {
        device(PHONE)
        val model = model()
        compose.setContent { TunerApp(model) }
        compose.onNodeWithContentDescription("Tuning, Guitar Standard").performClick()
        compose.onNodeWithContentDescription("Done").assertIsNotEnabled()
        compose.onNodeWithText("Drop D").performClick()
        assertEquals(Tuning.standard, model.tuning)
        compose.onNodeWithContentDescription("Done").assertIsEnabled().performClick()
        compose.waitForIdle()
        assertEquals("guitar.dropD", model.tuningId)
        compose.onNodeWithContentDescription("Tuning, Guitar Drop D").assertIsDisplayed()
    }

    @Test
    fun aCustomTuningCanBeCreatedEditedAndDeleted() {
        device(PHONE)
        val model = model()
        compose.setContent { TunerApp(model) }
        compose.onNodeWithContentDescription("Tuning, Guitar Standard").performClick()
        compose.onNodeWithText("New tuning").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Done").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Name").performTextInput("Mine")
        compose.onNodeWithContentDescription("Lower string 6").performClick()
        compose.onNodeWithContentDescription("Done").performClick()
        assertEquals(listOf("Mine"), model.customTunings.map { it.name })
        assertEquals(39, model.customTunings.single().notes[0])

        compose.onNodeWithText("Mine").performScrollTo().performTouchInput { longClick() }
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithContentDescription("Raise string 1").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Done").performClick()
        assertEquals(65, model.customTunings.single().notes[5])

        compose.onNodeWithText("Mine").performScrollTo().performTouchInput { longClick() }
        compose.onNodeWithText("Delete").performClick()
        assertTrue(model.customTunings.isEmpty())
    }

    @Test
    fun settingsChangeTheModel() {
        device(PHONE)
        val model = model()
        compose.setContent { TunerApp(model) }
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithContentDescription("Raise A4").performClick()
        compose.onNodeWithText("±1¢").performClick()
        compose.onNodeWithText("Strobe").performScrollTo().performClick()
        compose.onNodeWithText("Keep screen awake").performScrollTo().performClick()
        assertEquals(441, model.a4)
        assertEquals(1, model.toleranceCents)
        assertTrue(model.strobe)
        assertTrue(model.keepAwake)
    }

    @Test
    fun holdingAStepButtonRepeatsAndTheReleaseDoesNotCount() {
        device(PHONE)
        val model = model()
        compose.setContent { Page("settings", model) }
        compose.mainClock.autoAdvance = false
        val button = compose.onNodeWithContentDescription("Raise A4")
        button.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1_000)
        val held = model.a4
        assertTrue("$held", held in 444..448)
        button.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(held, model.a4)
    }

    @Test
    fun leavingTheIntonationCheckEndsIt() {
        device(PHONE)
        val model = model()
        compose.setContent { TunerApp(model) }
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Intonation check").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(0, model.manualString)
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        assertNull(model.intonation)
        assertNull(model.manualString)
    }
}
