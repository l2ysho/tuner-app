package sk.riviatech.tuner.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** One page of a sheet: a title bar with a button on each side, and scrolling content. */
@Composable
internal fun SheetPage(
    title: String,
    start: @Composable () -> Unit = {},
    end: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxSize().background(palette.panel)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(48.dp)) { start() }
            LimitedFontScale(1.3f) {
                Text(
                    title,
                    Modifier.weight(1f).semantics { heading() },
                    color = palette.ink,
                    textAlign = TextAlign.Center,
                    style = Typeface.ui(17, FontWeight.SemiBold)
                )
            }
            Box(Modifier.size(48.dp)) { end() }
        }
        Column(
            Modifier
                .fillMaxHeight()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            content = content
        )
    }
}

/** Back arrow that also handles the system back gesture. */
@Composable
internal fun BackButton(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    RoundButton(R.drawable.ic_back, "Back", onBack)
}

/** The tinted main action of a sheet. */
@Composable
internal fun DoneButton(onClick: () -> Unit, enabled: Boolean = true) {
    val background = if (enabled) palette.sharpMark else palette.switchOff
    // Dark on the orange in both appearances: the light ink would not have enough contrast.
    val tint = if (enabled) Palette.light.ink else palette.mutedText
    RoundButton(R.drawable.ic_check, "Done", onClick, enabled, background, tint)
}

@Composable
internal fun RoundButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    background: Color = palette.body,
    tint: Color = palette.ink
) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(background)
            .clickable(enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        Alignment.Center
    ) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint)
    }
}

@Composable
internal fun SectionLabel(text: String) {
    CapsLabel(text, Modifier.padding(top = 26.dp, bottom = 4.dp).semantics { heading() })
}

@Composable
internal fun Hairline() = HorizontalDivider(thickness = 1.dp, color = palette.hairline)

@Composable
internal fun RowTitle(text: String, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.Medium) {
    Text(text, modifier, color = palette.ink, style = Typeface.ui(17, weight))
}

/** Title on the left and a control on the right; with very large text the control goes below. */
@Composable
internal fun AdaptiveRow(title: String, control: @Composable () -> Unit) {
    if (LocalDensity.current.fontScale > 1.5f) {
        Column(Modifier.padding(vertical = 12.dp), Arrangement.spacedBy(4.dp)) {
            RowTitle(title)
            control()
        }
    } else {
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RowTitle(title, Modifier.weight(1f))
            control()
        }
    }
}

/** `value` with a button on each side. Holding a button repeats it. `noun` names the value for TalkBack. */
@Composable
internal fun Stepper(
    value: String,
    spokenValue: String,
    noun: String,
    canLower: Boolean,
    canRaise: Boolean,
    onStep: (Int) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepButton("−", "Lower $noun", spokenValue, canLower) { onStep(-1) }
        Text(
            value,
            Modifier.widthIn(min = 84.dp).padding(horizontal = 4.dp).clearAndSetSemantics {},
            color = palette.ink,
            textAlign = TextAlign.Center,
            maxLines = 1,
            style = Typeface.mono(16, FontWeight.SemiBold)
        )
        StepButton("+", "Raise $noun", spokenValue, canRaise) { onStep(1) }
    }
}

@Composable
private fun StepButton(symbol: String, label: String, value: String, enabled: Boolean, onStep: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    var repeated by remember { mutableStateOf(false) }
    val step by rememberUpdatedState(onStep)
    LaunchedEffect(pressed, enabled) {
        if (!pressed || !enabled) return@LaunchedEffect
        repeated = false
        delay(REPEAT_AFTER_MS)
        repeated = true
        while (true) {
            step()
            delay(REPEAT_EVERY_MS)
        }
    }
    Box(
        Modifier
            .size(48.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .clip(CircleShape)
            .background(palette.body)
            .clickable(interactions, ripple(), enabled, role = Role.Button) {
                // The release after a hold is not one more step.
                if (!repeated) step()
                repeated = false
            }
            .semantics {
                contentDescription = label
                stateDescription = value
            },
        Alignment.Center
    ) {
        LimitedFontScale { Text(symbol, Modifier.clearAndSetSemantics {}, palette.ink, style = Typeface.ui(22)) }
    }
}

@Composable
internal fun <T> Segmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    LimitedFontScale {
        Row(
            modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(CircleShape)
                .background(palette.body)
                .padding(4.dp)
                .selectableGroup()
        ) {
            options.forEach { (value, label) ->
                val isSelected = value == selected
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(if (isSelected) palette.ink else Color.Transparent)
                        .selectable(isSelected, role = Role.RadioButton) { onSelect(value) }
                        .padding(horizontal = 8.dp),
                    Alignment.Center
                ) {
                    Text(
                        label,
                        Modifier.shrinkToFit(),
                        color = if (isSelected) palette.panel else palette.ink,
                        maxLines = 1,
                        style = Typeface.ui(15, if (isSelected) FontWeight.SemiBold else FontWeight.Medium)
                    )
                }
            }
        }
    }
}

/** Scales the content down when it is wider than the space for it. */
internal fun Modifier.shrinkToFit() = layout { measurable, constraints ->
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

private const val REPEAT_AFTER_MS = 450L
private const val REPEAT_EVERY_MS = 90L
