package sk.riviatech.tuner.ui

import org.junit.Test

class MicrophoneScreenTest : Snapshots() {
    private fun check(name: String, denied: Boolean, fontScale: Float = 1f) {
        val model = model(micGranted = false).apply { if (denied) micPermissionResult(granted = false) }
        snapshot(name, fontScale) { TunerApp(model) }
    }

    @Test
    fun firstLaunch() {
        device(PHONE)
        check("microphone", denied = false)
    }

    @Test
    fun firstLaunchDark() {
        device(PHONE_DARK)
        check("microphone-dark", denied = false)
    }

    @Test
    fun denied() {
        device(PHONE)
        check("microphoneDenied", denied = true)
    }

    @Test
    fun deniedDark() {
        device(PHONE_DARK)
        check("microphoneDenied-dark", denied = true)
    }

    @Test
    fun deniedOnItsSide() {
        device("w891dp-h411dp-land-xxhdpi")
        check("microphoneDenied-landscape", denied = true)
    }

    @Test
    fun deniedWithTheLargestText() {
        device(PHONE)
        check("microphoneDenied-largestText", denied = true, fontScale = 2f)
    }
}
