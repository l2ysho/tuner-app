package sk.riviatech.tuner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import sk.riviatech.tuner.core.NoteName

/** One key per string. Active = ink fill; green dot = tuned this session. Tap to pin a string. */
@Composable
internal fun StringKeys(
    names: List<NoteName>,
    active: Int?,
    pinned: Int?,
    tuned: Set<Int>,
    height: Dp,
    onTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    LimitedFontScale {
        Row(modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
            names.forEachIndexed { index, name ->
                StringKey(
                    name,
                    isActive = active == index,
                    isPinned = pinned == index,
                    isTuned = index in tuned,
                    onTap = { onTap(index) },
                    Modifier.weight(1f).height(height)
                )
            }
        }
    }
}

@Composable
private fun StringKey(
    name: NoteName,
    isActive: Boolean,
    isPinned: Boolean,
    isTuned: Boolean,
    onTap: () -> Unit,
    modifier: Modifier
) {
    val shape = RoundedCornerShape(8.dp)
    val ink = if (isActive) palette.panel else palette.ink
    Box(
        modifier
            .clip(shape)
            .background(if (isActive) palette.ink else palette.panel)
            .border(1.dp, if (isActive) palette.ink else palette.border, shape)
            .clickable(
                onClickLabel = if (isPinned) "return to automatic" else "tune only this string",
                role = Role.Button,
                onClick = onTap
            )
            .semantics {
                contentDescription = "String ${name.letter} ${name.octave}"
                selected = isActive
                if (isTuned) stateDescription = "Tuned"
            }
    ) {
        Column(
            Modifier.align(Alignment.Center).clearAndSetSemantics {},
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(name.letter, color = ink, maxLines = 1, style = Typeface.ui(21, FontWeight.Bold))
            Text(
                name.octave.toString(),
                Modifier.padding(top = 2.dp),
                color = ink.copy(alpha = 0.75f),
                style = Typeface.mono(10)
            )
        }
        if (isTuned) TunedDot(palette.inTuneMark, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun TunedDot(color: Color, modifier: Modifier) {
    Box(modifier.padding(6.dp).size(6.dp).background(color, CircleShape))
}
