package sk.riviatech.tuner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlin.math.min
import kotlin.math.roundToInt
import sk.riviatech.tuner.core.Accidentals
import sk.riviatech.tuner.core.Tuning

/** Floating trio: A4 circle · tuning pill · settings circle. */
@Composable
internal fun ControlBar(
    a4: Int,
    tuning: Tuning,
    accidentals: Accidentals,
    onTuning: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    LimitedFontScale {
        Row(modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            BarItem("Reference pitch, $a4 hertz", onSettings, Modifier.size(HEIGHT)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(a4.toString(), color = palette.ink, style = Typeface.mono(13, FontWeight.SemiBold))
                    Text("A4", color = palette.mutedText, style = Typeface.mono(8).copy(letterSpacing = 0.1.em))
                }
            }
            BarItem(
                "Tuning, ${tuning.instrument.title} ${tuning.name}",
                onTuning,
                Modifier.weight(1f).height(HEIGHT)
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp).shrinkToFit(),
                    Arrangement.spacedBy(10.dp),
                    Alignment.CenterVertically
                ) {
                    Text(
                        tuning.name,
                        Modifier.widthIn(max = 200.dp),
                        color = palette.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = Typeface.ui(16, FontWeight.SemiBold)
                    )
                    if (!tuning.isChromatic) {
                        Text(
                            tuning.compactLetters(accidentals),
                            color = palette.mutedText,
                            maxLines = 1,
                            style = Typeface.mono(12).copy(letterSpacing = 0.06.em)
                        )
                    }
                    Icon(painterResource(R.drawable.ic_expand), null, Modifier.size(16.dp), palette.ink)
                }
            }
            BarItem("Settings", onSettings, Modifier.size(HEIGHT)) {
                Icon(painterResource(R.drawable.ic_sliders), null, Modifier.size(21.dp), palette.ink)
            }
        }
    }
}

@Composable
private fun BarItem(label: String, onClick: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
    val shadow = Color.Black.copy(alpha = 0.35f)
    Box(
        modifier
            .shadow(6.dp, CircleShape, ambientColor = shadow, spotColor = shadow)
            .clip(CircleShape)
            .background(palette.panel)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        Alignment.Center
    ) {
        Box(Modifier.clearAndSetSemantics {}) { content() }
    }
}

/** Scales the content down when it is wider than the space for it. */
private fun Modifier.shrinkToFit() = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
    val scale = min(1f, constraints.maxWidth / placeable.width.toFloat())
    layout((placeable.width * scale).roundToInt(), (placeable.height * scale).roundToInt()) {
        placeable.placeWithLayer(0, 0) {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

private val HEIGHT = 52.dp
