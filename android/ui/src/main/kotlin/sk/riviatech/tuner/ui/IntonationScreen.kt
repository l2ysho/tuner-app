package sk.riviatech.tuner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import sk.riviatech.tuner.core.IntonationCheck

/** Compares the 12th-fret harmonic with the fretted 12th-fret note on one string. */
@Composable
internal fun IntonationScreen(model: TunerModel, onBack: () -> Unit) {
    var string by remember { mutableIntStateOf(model.display.activeString ?: 0) }
    fun restart() = model.startIntonation(string.takeUnless { model.tuning.isChromatic })
    DisposableEffect(model) {
        restart()
        onDispose { model.endIntonation() }
    }

    val status = model.intonation ?: IntonationCheck.Status()
    SheetPage(
        "Intonation check",
        start = { BackButton(onBack) },
        end = { RoundButton(R.drawable.ic_again, "Start again", ::restart) }
    ) {
        if (!model.tuning.isChromatic) {
            SectionLabel("STRING")
            StringKeys(
                names = model.tuning.noteNames(model.accidentals),
                active = string,
                pinned = null,
                tuned = emptySet(),
                height = 56.dp,
                onTap = {
                    string = it
                    restart()
                },
                Modifier.padding(top = 6.dp)
            )
        }
        SectionLabel("STEPS")
        StepRow(
            number = 1,
            title = "Play the 12th-fret harmonic",
            cents = status.harmonicCents,
            active = status.step == IntonationCheck.Step.HARMONIC,
            progress = status.progress
        )
        StepRow(
            number = 2,
            title = if (status.waitingForSilence) "Mute the string, then fret the 12th fret" else "Fret the 12th fret",
            cents = status.frettedCents,
            active = status.step == IntonationCheck.Step.FRETTED,
            progress = if (status.waitingForSilence) 0f else status.progress
        )
        if (status.step == IntonationCheck.Step.DONE) Result(status)
        Text(
            if (status.offTarget) {
                "That is not this string’s note. Check the string and tune it open first."
            } else {
                "Tune the open string first. Hold each note steady until its bar fills."
            },
            Modifier.padding(top = 20.dp).semantics { liveRegion = LiveRegionMode.Polite },
            color = if (status.offTarget) palette.sharpText else palette.mutedText,
            style = Typeface.ui(14)
        )
    }
}

@Composable
private fun StepRow(number: Int, title: String, cents: Float?, active: Boolean, progress: Float) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 14.dp).semantics(mergeDescendants = true) {},
        Arrangement.spacedBy(8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            LimitedFontScale {
                Box(
                    Modifier.size(24.dp).background(if (active) palette.ink else palette.body, CircleShape),
                    Alignment.Center
                ) {
                    Text(
                        "$number",
                        color = if (active) palette.panel else palette.ink,
                        style = Typeface.mono(13, FontWeight.SemiBold)
                    )
                }
            }
            RowTitle(title, Modifier.weight(1f), if (active) FontWeight.SemiBold else FontWeight.Medium)
            if (cents != null) {
                Text(signed(cents), color = palette.ink, maxLines = 1, style = Typeface.mono(15, FontWeight.SemiBold))
            }
        }
        if (active) {
            LinearProgressIndicator(
                progress = { progress },
                Modifier.fillMaxWidth(),
                color = palette.inTuneMark,
                trackColor = palette.switchOff,
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                drawStopIndicator = {}
            )
        }
    }
    Hairline()
}

@Composable
private fun Result(status: IntonationCheck.Status) {
    val (title, detail, color) = when (status.verdict) {
        IntonationCheck.Verdict.OK ->
            Triple("Intonation OK", "Within ±2¢. No change needed.", palette.inTuneText)

        IntonationCheck.Verdict.MOVE_SADDLE_BACK ->
            Triple("Fretted note is sharp", "Move the saddle back, away from the neck.", palette.sharpText)

        IntonationCheck.Verdict.MOVE_SADDLE_FORWARD ->
            Triple("Fretted note is flat", "Move the saddle forward, toward the neck.", palette.flatText)

        null -> return
    }
    Column(
        Modifier.padding(top = 22.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), color, style = Typeface.ui(20, FontWeight.Bold))
            Text(signed(status.difference ?: 0f), color = color, style = Typeface.mono(20, FontWeight.SemiBold))
        }
        Text(detail, color = palette.ink, style = Typeface.ui(15))
    }
}

private fun signed(cents: Float): String {
    val tenths = (cents * 10).roundToInt()
    val sign = if (tenths > 0) {
        "+"
    } else if (tenths < 0) {
        "−"
    } else {
        "±"
    }
    return sign + String.format(Locale.ROOT, "%.1f¢", abs(tenths) / 10f)
}
