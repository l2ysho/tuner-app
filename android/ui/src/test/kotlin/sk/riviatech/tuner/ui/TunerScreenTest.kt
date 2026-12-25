package sk.riviatech.tuner.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Test
import sk.riviatech.tuner.core.TunerReading
import sk.riviatech.tuner.core.Tuning

class TunerScreenTest : Snapshots() {
    private val flat = reading(midi = 45, string = 1, cents = -12f)

    private fun state(name: String): TunerModel = when (name) {
        "flat" -> model().apply { onReading(flat) }

        "sharp" -> model().apply { onReading(reading(55, 3, 18f)) }

        "inTune" -> model().apply { onReading(reading(50, 2, 1f, locked = true)) }

        "idle" -> model()

        "allTuned" -> model().apply {
            tuning.notes.indices.forEach {
                onReading(TunerReading.idle)
                onReading(lockedReading(tuning.notes, it))
            }
            onReading(TunerReading.idle)
        }

        "chromatic" -> model(Tuning.chromatic.id).apply { onReading(reading(61, -1, 7f)) }

        "strobe" -> model().apply {
            strobe = true
            onReading(flat)
        }

        "halfStepDown" -> model("guitar.halfDown").apply { onReading(reading(44, 1, 100f)) }

        else -> error(name)
    }

    private fun check(state: String, suffix: String = "", fontScale: Float = 1f) {
        val model = state(state)
        snapshot("main-$state$suffix", fontScale) { TunerApp(model) }
    }

    private fun light(state: String) {
        device(PHONE)
        check(state)
    }

    private fun dark(state: String) {
        device(PHONE_DARK)
        check(state, "-dark")
    }

    @Test fun flat() = light("flat")

    @Test fun flatDark() = dark("flat")

    @Test fun sharp() = light("sharp")

    @Test fun sharpDark() = dark("sharp")

    @Test fun inTune() = light("inTune")

    @Test fun inTuneDark() = dark("inTune")

    @Test fun idle() = light("idle")

    @Test fun idleDark() = dark("idle")

    @Test fun allTuned() = light("allTuned")

    @Test fun chromatic() = light("chromatic")

    @Test fun strobe() = light("strobe")

    @Test fun halfStepDown() = light("halfStepDown")

    @Test
    fun largestText() {
        device(PHONE)
        check("flat", "-largestText", fontScale = 2f)
    }

    @Test
    fun smallPhone() {
        device("w320dp-h533dp-xhdpi")
        check("sharp", "-small")
    }

    @Test
    fun phoneOnItsSide() {
        device("w891dp-h411dp-land-xxhdpi")
        check("flat", "-landscape")
    }

    @Test
    fun tablet() {
        device("w1280dp-h800dp-land-xhdpi")
        check("inTune", "-tablet")
    }

    @Test
    fun openFoldable() {
        device("w841dp-h701dp-xhdpi")
        check("sharp", "-foldable")
    }

    @Test
    fun tappingAKeyPinsTheString() {
        device(PHONE)
        val model = model()
        compose.setContent { TunerApp(model) }
        compose.onNodeWithContentDescription("String D 3").performClick()
        assertEquals(2, model.manualString)
        compose.onNodeWithContentDescription("String D 3").assertIsSelected()
    }

    @Test
    fun theDialIsReadAloud() {
        device(PHONE)
        val model = model().apply { onReading(flat) }
        compose.setContent { TunerApp(model) }
        compose.onNodeWithContentDescription("A 2, 12 cents flat, tune up").assertIsDisplayed()
    }

    @Test
    fun aMissingMicrophoneIsExplainedAndLeadsBack() {
        device(PHONE)
        val model = model(micGranted = false).apply { micPermissionResult(granted = false) }
        compose.setContent { TunerApp(model) }
        compose.onNodeWithText("Not now").performClick()
        compose.onNodeWithText("MICROPHONE OFF").performClick()
        compose.onNodeWithText("Open Settings").assertIsDisplayed()
    }
}
