package sk.riviatech.tuner.ui

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView

/** The whole app. The activity only forwards its lifecycle to the model. */
@Composable
public fun TunerApp(model: TunerModel) {
    TunerTheme(model.appearance) {
        SystemBars(dark = palette.isDark)
        KeepScreenOn(model.keepAwake)
        if (model.showsTuner) {
            Tuner(model)
        } else {
            MicrophoneAccess(model)
        }
    }
}

@Composable
private fun Tuner(model: TunerModel) {
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
    TunerScreen(model, onTuning = { sheet = Sheet.TUNING }, onSettings = { sheet = Sheet.SETTINGS })
    sheet?.let { SheetHost(it, model, onClosed = { sheet = null }) }
}

@Composable
private fun MicrophoneAccess(model: TunerModel) {
    val context = LocalContext.current
    val request = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
        model::micPermissionResult
    )
    val denied = model.micAccess == MicAccess.DENIED
    MicrophoneScreen(
        denied,
        onPrimary = {
            if (denied) {
                val app = Uri.fromParts("package", context.packageName, null)
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
            } else {
                request.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        onNotNow = { model.micSkipped = true }
    )
}

/** Status bar icons follow the app's own appearance setting, not the system one. */
@Composable
private fun SystemBars(dark: Boolean) {
    val activity = LocalActivity.current as? ComponentActivity
    LaunchedEffect(activity, dark) {
        val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
        activity?.enableEdgeToEdge(style, style)
    }
}

@Composable
private fun KeepScreenOn(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}
