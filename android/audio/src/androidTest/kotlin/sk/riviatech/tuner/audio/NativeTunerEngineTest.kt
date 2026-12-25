package sk.riviatech.tuner.audio

import android.Manifest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import sk.riviatech.tuner.core.DemoSignal
import sk.riviatech.tuner.core.PipelineConfig
import sk.riviatech.tuner.core.TunerEngine
import sk.riviatech.tuner.core.TunerReading
import sk.riviatech.tuner.core.Tuning

@RunWith(AndroidJUnit4::class)
class NativeTunerEngineTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val events = LinkedBlockingQueue<Any>()
    private lateinit var engine: TunerEngine

    private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private fun launch(create: () -> TunerEngine) = onMain {
        engine = create()
        engine.listener = object : TunerEngine.Listener {
            override fun onReading(reading: TunerReading) = events.put(reading)

            override fun onStarted() = events.put("started")

            override fun onStartFailed() = events.put("failed")

            override fun onInputLost() = events.put("lost")
        }
        val standard = Tuning.standard
        engine.apply(PipelineConfig(standard.frequencies(440f), 440f, 3f, -1, standard.minHz(440f)))
        engine.start()
    }

    @After
    fun close() = onMain { engine.close() }

    @Test
    fun theDemoToneArrivesOnTheMainThreadAndStops() {
        launch { NativeTunerEngine.demo(requireNotNull(DemoSignal.named("intune"))) }
        assertEquals("started", events.poll(5, TimeUnit.SECONDS))
        val locked = generateSequence { events.poll(5, TimeUnit.SECONDS) }.first { (it as TunerReading).locked }
        assertEquals(50, (locked as TunerReading).midi)

        onMain {
            engine.stop()
            events.clear()
        }
        assertNull(events.poll(300, TimeUnit.MILLISECONDS))
    }

    @Test
    fun theMicrophoneOpensAndDelivers() {
        val context = instrumentation.targetContext
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.RECORD_AUDIO)
        launch { NativeTunerEngine.microphone(context) }
        assertEquals("started", events.poll(5, TimeUnit.SECONDS))
        assertTrue(events.poll(5, TimeUnit.SECONDS) is TunerReading)
    }
}
