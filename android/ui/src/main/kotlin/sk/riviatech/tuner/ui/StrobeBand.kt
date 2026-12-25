package sk.riviatech.tuner.ui

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import sk.riviatech.tuner.core.TuneState

/**
 * Stripes that drift right when sharp, left when flat and stand still in tune, like a strobe tuner.
 * Speed grows with the offset, so the last cent is easy to see.
 */
@Composable
internal fun StrobeBand(cents: Int, state: TuneState, modifier: Modifier = Modifier) {
    /** 0…1 of a stripe period. */
    var phase by remember { mutableFloatStateOf(0f) }
    val speed = if (state == TuneState.IN_TUNE || state == TuneState.IDLE) 0f else cents * PERIODS_PER_CENT
    LaunchedEffect(speed) {
        if (speed == 0f) return@LaunchedEffect
        var last = withInfiniteAnimationFrameNanos { it }
        while (true) {
            withInfiniteAnimationFrameNanos { now ->
                phase = (phase + speed * (now - last) / 1e9f).mod(1f)
                last = now
            }
        }
    }

    val color = if (state == TuneState.IDLE) palette.ink.copy(alpha = 0.13f) else palette.mark(state)
    Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val period = size.width / STRIPES
        for (i in -1..STRIPES) {
            drawRoundRect(
                color,
                topLeft = Offset((i + phase) * period, 0f),
                size = Size(period / 2, size.height),
                cornerRadius = CornerRadius(2.dp.toPx())
            )
        }
        drawRect(edgeFade, blendMode = BlendMode.DstIn)
    }
}

private val edgeFade = Brush.horizontalGradient(
    0f to Color.Transparent,
    0.15f to Color.Black,
    0.85f to Color.Black,
    1f to Color.Transparent
)

/** Stripe periods per second for each cent of offset. */
private const val PERIODS_PER_CENT = 0.25f
private const val STRIPES = 12
