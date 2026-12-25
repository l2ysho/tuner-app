package sk.riviatech.tuner

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import sk.riviatech.tuner.audio.NativeTunerEngine
import sk.riviatech.tuner.core.DemoSignal
import sk.riviatech.tuner.ui.TunerApp
import sk.riviatech.tuner.ui.TunerModel

class MainActivity : ComponentActivity() {
    private val holder by viewModels<ModelHolder> {
        viewModelFactory { initializer { ModelHolder(application, demoSignal()) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TunerApp(holder.model) }
    }

    override fun onStart() {
        super.onStart()
        holder.model.onStart()
    }

    override fun onStop() {
        holder.model.onStop()
        super.onStop()
    }

    /** `adb shell am start … --es state flat`: a synthetic tone instead of the microphone. */
    private fun demoSignal(): DemoSignal? =
        if (BuildConfig.DEBUG) intent.getStringExtra("state")?.let(DemoSignal::named) else null
}

/** Keeps the tuner alive while the activity is recreated. */
internal class ModelHolder(app: Application, demo: DemoSignal?) : ViewModel() {
    val model = TunerModel(
        prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE),
        engine = if (demo == null) NativeTunerEngine.microphone(app) else NativeTunerEngine.demo(demo),
        hasMicPermission = {
            app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        },
        needsMicrophone = demo == null
    )

    override fun onCleared() = model.close()
}
