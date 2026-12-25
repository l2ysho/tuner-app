package sk.riviatech.tuner.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import sk.riviatech.tuner.core.ScreenLayout
import sk.riviatech.tuner.core.TuneState
import sk.riviatech.tuner.core.TunerDisplay

/** Geometry of the design canvas, 350 × 236 dp; everything scales with the width. */
private object Canvas350 {
    val pivot = Offset(175f, 188f)
    const val RADIUS = 184f
    const val TICK_WIDTH = 3f
    const val LETTER = 176f
    const val OCTAVE = 40f
    const val OCTAVE_RISE = 93f
    const val ACCIDENTAL_RISE = 51f
    const val ACCIDENTAL_GAP = 3f
    const val BASELINE = 228f
}

/**
 * The boxless dial: 21 ticks on a ±80° arc, or the strobe band, with the note letter inside.
 *
 * `spoken` is what TalkBack reads for it.
 */
@Composable
internal fun Dial(display: TunerDisplay, width: Dp, strobe: Boolean, spoken: String, modifier: Modifier = Modifier) {
    val scale = width / ScreenLayout.DIAL_WIDTH.dp
    Box(
        modifier
            .size(width, ScreenLayout.DIAL_HEIGHT.dp * scale)
            .clearAndSetSemantics { contentDescription = spoken }
    ) {
        if (strobe) {
            StrobeBand(
                display.cents,
                display.state,
                Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = 23.dp * scale)
                    .size(width * 0.9f, 34.dp * scale)
            )
        } else {
            Ticks(display)
        }
        NoteLabel(display)
    }
}

@Composable
private fun Ticks(display: TunerDisplay) {
    val mark = animateColorAsState(palette.mark(display.state), tween(TICK_ANIMATION_MS), label = "mark")
    val lit = display.ticks.map { tick ->
        key(tick.index) { animateFloatAsState(if (tick.lit) 1f else 0f, tween(TICK_ANIMATION_MS), label = "tick") }
    }
    val ink = palette.ink
    val highContrast = prefersHighContrast()
    Canvas(Modifier.fillMaxSize()) {
        display.ticks.forEachIndexed { i, tick -> drawTick(tick, lit[i], mark, ink, highContrast) }
    }
}

private fun DrawScope.drawTick(
    tick: TunerDisplay.Tick,
    lit: State<Float>,
    mark: State<Color>,
    ink: Color,
    highContrast: Boolean
) {
    val unlit = when {
        tick.isCentre -> if (highContrast) 0.5f else 0.32f
        else -> if (highContrast) 0.3f else 0.13f
    }
    val short = if (tick.isCentre) 16f else 10f
    val long = if (tick.isCentre) 20f else 16f
    drawTick(tick.degrees, short + (long - short) * lit.value, lerp(ink.copy(alpha = unlit), mark.value, lit.value))
}

private fun DrawScope.drawTick(degrees: Float, length: Float, color: Color) {
    val scale = size.width / ScreenLayout.DIAL_WIDTH
    val pivot = Canvas350.pivot * scale
    val width = Canvas350.TICK_WIDTH * scale
    rotate(degrees, pivot) {
        drawRoundRect(
            color,
            topLeft = Offset(pivot.x - width / 2, pivot.y - Canvas350.RADIUS * scale),
            size = Size(width, length * scale),
            cornerRadius = CornerRadius(width / 2)
        )
    }
}

/** The unlit arc alone, behind the microphone icon. */
internal fun DrawScope.drawIdleArc(ink: Color) {
    for (i in -10..10) {
        drawTick(i * TunerDisplay.DEGREES_PER_TICK, 10f, ink.copy(alpha = if (i == 0) 0.32f else 0.13f))
    }
}

@Composable
private fun NoteLabel(display: TunerDisplay) {
    val measurer = rememberTextMeasurer()
    val letterStyle = Typeface.ui(1, FontWeight.Bold)
    val octaveStyle = Typeface.ui(1, FontWeight.SemiBold)
    val palette = palette
    Canvas(Modifier.fillMaxSize()) {
        val scale = size.width / ScreenLayout.DIAL_WIDTH

        // Sized in canvas units: the letter does not follow the system font size.
        fun measure(text: String, style: TextStyle, units: Float) =
            measurer.measure(text, style.copy(fontSize = (units * scale).toSp()), maxLines = 1, softWrap = false)

        val letter = measure(display.letter.take(1), letterStyle, Canvas350.LETTER)
        // Inter Tight has no ♯ and ♭, and the fallback font differs between phones.
        val accidental = display.letter.drop(1).takeIf { it.isNotEmpty() }?.let {
            if (it ==
                "♯"
            ) {
                sharpSign
            } else {
                flatSign
            }
        }
        val octave = display.octave.takeIf { it.isNotEmpty() }
            ?.let { measure(it, octaveStyle, Canvas350.OCTAVE) }

        val octaveGap = if (accidental == null) -0.05f * Canvas350.LETTER else Canvas350.ACCIDENTAL_GAP
        val accidentalWidth = if (accidental == null) 0f else ACCIDENTAL_WIDTH * scale
        val octaveWidth = octave?.let { octaveGap * scale + it.size.width } ?: 0f
        val ink = if (display.state == TuneState.IDLE) palette.idleLetter else palette.ink

        var x = (size.width - letter.size.width - accidentalWidth - octaveWidth) / 2
        fun top(rise: Float) = (Canvas350.BASELINE - rise) * scale
        drawText(letter, ink, Offset(x, top(0f) - letter.firstBaseline))
        x += letter.size.width
        if (accidental != null) {
            translate(x, top(Canvas350.ACCIDENTAL_RISE)) { scale(scale, Offset.Zero) { drawPath(accidental, ink) } }
        }
        x += accidentalWidth + octaveGap * scale
        if (octave != null) drawText(octave, palette.grey, Offset(x, top(Canvas350.OCTAVE_RISE) - octave.firstBaseline))
    }
}

/** Canvas units, bottom left corner at the origin. */
private val sharpSign = Path().apply {
    addRect(Rect(3.5f, -34.5f, 10f, 0f))
    addRect(Rect(16.5f, -37.5f, 23f, -3f))
    for (y in listOf(-6f, -19.5f)) {
        addPath(
            Path().apply {
                moveTo(0f, y)
                lineTo(26.5f, y - 5.5f)
                lineTo(26.5f, y - 12f)
                lineTo(0f, y - 6.5f)
                close()
            }
        )
    }
}

private val flatSign = Path().apply {
    fillType = PathFillType.EvenOdd
    moveTo(1f, -44f)
    lineTo(7.5f, -44f)
    lineTo(7.5f, -23.5f)
    cubicTo(10f, -26.5f, 13f, -27.5f, 16f, -27.5f)
    cubicTo(21.5f, -27.5f, 25f, -24f, 25f, -18.5f)
    cubicTo(25f, -9f, 13f, -4f, 1f, 1f)
    close()
    moveTo(7.5f, -17.5f)
    cubicTo(9.5f, -20.5f, 12f, -21.5f, 14f, -21.5f)
    cubicTo(16.8f, -21.5f, 18f, -19.7f, 18f, -17f)
    cubicTo(18f, -12f, 13.5f, -9f, 7.5f, -6.5f)
    close()
}

private const val ACCIDENTAL_WIDTH = 26.5f
private const val TICK_ANIMATION_MS = 120
