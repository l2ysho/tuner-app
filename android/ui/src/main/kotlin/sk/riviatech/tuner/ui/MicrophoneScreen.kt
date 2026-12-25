package sk.riviatech.tuner.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em

/** First launch ("Let’s hear your guitar") and denied ("Microphone is off") screens. */
@Composable
internal fun MicrophoneScreen(denied: Boolean, onPrimary: () -> Unit, onNotNow: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(palette.body).centredSafeArea()) {
        // A phone on its side has room for the icon or for the text, and the text matters more.
        MicrophoneContent(denied, isLow = maxHeight < 480.dp, onPrimary, onNotNow)
    }
}

@Composable
private fun MicrophoneContent(denied: Boolean, isLow: Boolean, onPrimary: () -> Unit, onNotNow: () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        // Scrolls only when large text does not fit; otherwise the content sits centred.
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
            Arrangement.Center,
            Alignment.CenterHorizontally
        ) {
            if (!isLow) MicrophoneIcon(denied)
            Text(
                if (denied) "Microphone is off" else "Let’s hear your guitar",
                Modifier.padding(horizontal = 28.dp).padding(top = if (isLow) 0.dp else 36.dp).semantics { heading() },
                color = palette.ink,
                textAlign = TextAlign.Center,
                style = Typeface.ui(30, FontWeight.Bold).copy(letterSpacing = (-0.02).em, lineHeight = 1.15.em)
            )
            Text(
                if (denied) {
                    "The tuner can’t hear anything. Turn on Microphone for this app in Settings, then come back."
                } else {
                    "The tuner listens through the microphone to find the note you play."
                },
                Modifier.padding(top = 12.dp).padding(horizontal = 28.dp).widthIn(max = 300.dp),
                color = palette.secondaryText,
                textAlign = TextAlign.Center,
                style = Typeface.ui(16).copy(lineHeight = 1.45.em)
            )
            CapsLabel(
                if (denied) "PERMISSIONS → MICROPHONE → ALLOW" else "NOTHING IS RECORDED OR SENT",
                Modifier.padding(horizontal = 28.dp).padding(top = 14.dp),
                size = 11
            )
        }
        Column(
            Modifier
                .widthIn(max = 480.dp)
                .padding(horizontal = 28.dp)
                .padding(bottom = if (denied || isLow) 8.dp else 44.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(CircleShape)
                    .background(palette.ink)
                    .clickable(role = Role.Button, onClick = onPrimary),
                Alignment.Center
            ) {
                Text(
                    if (denied) "Open Settings" else "Continue",
                    color = palette.panel,
                    style = Typeface.ui(17, FontWeight.SemiBold)
                )
            }
            if (denied) {
                Box(
                    Modifier
                        .padding(top = 8.dp)
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onNotNow)
                        .padding(horizontal = 16.dp),
                    Alignment.Center
                ) {
                    Text(
                        "Not now",
                        color = palette.ink,
                        textDecoration = TextDecoration.Underline,
                        style = Typeface.ui(15)
                    )
                }
            }
        }
    }
}

@Composable
private fun MicrophoneIcon(denied: Boolean) {
    val ink = palette.ink
    Box(Modifier.size(350.dp, 200.dp)) {
        Canvas(Modifier.size(350.dp, 236.dp)) { drawIdleArc(ink) }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .offset(y = (-4).dp)
                .size(96.dp)
                .background(if (denied) palette.mutedText else ink, CircleShape),
            Alignment.Center
        ) {
            val icon = if (denied) R.drawable.ic_mic_off else R.drawable.ic_mic
            Icon(painterResource(icon), null, Modifier.size(44.dp), palette.panel)
        }
    }
}
