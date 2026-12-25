package sk.riviatech.tuner.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import sk.riviatech.tuner.core.TunerReading
import sk.riviatech.tuner.core.Tuning

/** Reference images live in src/test/snapshots; `just record-android-snapshots` rewrites them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class Snapshots {
    @get:Rule
    val compose = createComposeRule()

    protected fun device(qualifiers: String) = RuntimeEnvironment.setQualifiers(qualifiers)

    internal fun model(tuningId: String = Tuning.standard.id, micGranted: Boolean = true): TunerModel {
        val prefs = testPrefs()
        prefs.edit().clear().commit()
        return TunerModel(prefs, FakeEngine(), hasMicPermission = { micGranted }, clock = { 0.0 })
            .apply { this.tuningId = tuningId }
    }

    internal fun snapshot(name: String, fontScale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale), content = content)
        }
        capture(name)
    }

    @OptIn(ExperimentalRoborazziApi::class)
    protected fun capture(name: String) {
        // Two dial ticks are ~0.03 % of the screen; a change of their colour must fail.
        val compare = RoborazziOptions.CompareOptions(changeThreshold = 0.0001f)
        compose.onRoot().captureRoboImage(
            "src/test/snapshots/$name.png",
            RoborazziOptions(
                compareOptions = compare,
                recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5)
            )
        )
    }

    protected companion object {
        const val PHONE = "w411dp-h891dp-xxhdpi"
        const val PHONE_DARK = "w411dp-h891dp-night-xxhdpi"

        internal fun reading(midi: Int, string: Int, cents: Float, locked: Boolean = false) =
            TunerReading(midi, string, hz = 0f, cents, rmsDb = -20f, voiced = true, locked, idle = false)
    }
}
