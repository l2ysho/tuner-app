package sk.riviatech.tuner.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import sk.riviatech.tuner.core.ScreenLayout
import sk.riviatech.tuner.core.TuneState
import sk.riviatech.tuner.core.TunerDisplay

@Composable
internal fun TunerScreen(model: TunerModel, onTuning: () -> Unit, onSettings: () -> Unit) {
    val display = model.display
    val tint by animateColorAsState(palette.screenTint(display.state), tween(250), label = "tint")
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(tint) }
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val layout = ScreenLayout(maxWidth.value, maxHeight.value)
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(
                Modifier.weight(1f),
                Arrangement.spacedBy(12.dp * layout.dialScale, Alignment.CenterVertically),
                Alignment.CenterHorizontally
            ) {
                Dial(
                    display,
                    width = layout.dialWidth.dp,
                    strobe = model.strobe && !prefersReducedMotion(),
                    spoken = model.spokenStatusOverride ?: display.spokenLabel
                )
                StatusLine(model, display, scale = max(layout.dialScale, 0.7f))
            }
            Column(Modifier.width(layout.keysWidth.dp), Arrangement.spacedBy(18.dp)) {
                if (model.tuning.isChromatic) {
                    Spacer(Modifier.height(layout.keyHeight.dp))
                } else {
                    StringKeys(
                        names = model.tuning.noteNames(model.accidentals),
                        active = display.activeString,
                        pinned = model.manualString,
                        tuned = model.tunedStrings,
                        height = layout.keyHeight.dp,
                        onTap = model::toggleManualString
                    )
                }
                ControlBar(
                    model.a4,
                    model.tuning,
                    model.accidentals,
                    onTuning,
                    onSettings,
                    Modifier.padding(bottom = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun StatusLine(model: TunerModel, display: TunerDisplay, scale: Float) {
    val style = Typeface.mono(18, FontWeight.SemiBold)
    val autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 18.sp * scale)
    val override = model.statusOverride
    if (override != null) {
        val hint = if (model.micAccess == MicAccess.DENIED) "show how to turn it on" else "try again"
        Box(
            Modifier
                .heightIn(min = 48.dp)
                .clickable(onClickLabel = hint, role = Role.Button, onClick = model::resolveMissingAudio)
                .padding(horizontal = 12.dp),
            Alignment.Center
        ) {
            Text(
                override,
                Modifier.semantics { contentDescription = model.spokenStatusOverride.orEmpty() },
                color = palette.mutedText,
                autoSize = autoSize,
                textDecoration = TextDecoration.Underline,
                maxLines = 1,
                style = style
            )
        }
        return
    }
    val celebrating = display.state == TuneState.IDLE && model.allTuned
    // TalkBack users cannot watch the dial; tell them when a string reaches pitch.
    val announcement = when {
        model.allTuned -> "All strings tuned"
        display.state == TuneState.IN_TUNE -> "In tune"
        else -> null
    }
    Text(
        display.status,
        Modifier.clearAndSetSemantics {
            if (announcement != null) {
                liveRegion = LiveRegionMode.Polite
                contentDescription = announcement
            }
        },
        color = if (celebrating) palette.inTuneText else palette.text(display.state),
        autoSize = autoSize,
        maxLines = 1,
        style = style
    )
}
