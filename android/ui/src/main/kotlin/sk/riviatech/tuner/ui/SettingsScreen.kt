package sk.riviatech.tuner.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import sk.riviatech.tuner.core.Accidentals

@Composable
internal fun SettingsScreen(model: TunerModel, onIntonation: () -> Unit, onClose: () -> Unit) {
    SheetPage("Settings", end = { DoneButton(onClose) }) {
        SectionLabel("REFERENCE")
        AdaptiveRow("A4 pitch") {
            Stepper(
                value = "${model.a4} Hz",
                spokenValue = "${model.a4} hertz",
                noun = "A4",
                canLower = model.a4 > TunerModel.a4Range.first,
                canRaise = model.a4 < TunerModel.a4Range.last,
                onStep = { model.a4 += it }
            )
        }
        Hairline()

        SectionLabel("DETECTION")
        Choice(
            "In-tune range",
            TunerModel.toleranceOptions.map { it to "±$it¢" },
            model.toleranceCents
        ) { model.toleranceCents = it }
        Choice(
            "Note names",
            listOf(Accidentals.SHARPS to "Sharps  C♯", Accidentals.FLATS to "Flats  D♭"),
            model.accidentals
        ) { model.accidentals = it }

        SectionLabel("TOOLS")
        LinkRow("Intonation check", R.drawable.ic_chevron, onIntonation)

        SectionLabel("SCREEN")
        Choice(
            "Appearance",
            listOf(Appearance.SYSTEM to "System", Appearance.LIGHT to "Light", Appearance.DARK to "Dark"),
            model.appearance
        ) { model.appearance = it }
        Choice("Meter", listOf(false to "Dial", true to "Strobe"), model.strobe) { model.strobe = it }
        ToggleRow("Keep screen awake", model.keepAwake) { model.keepAwake = it }

        SectionLabel("ABOUT")
        val links = LocalUriHandler.current
        LinkRow("Privacy policy", R.drawable.ic_external) { links.openUri(PRIVACY_POLICY) }

        CapsLabel(
            "NO ADS · NO TRACKING · NO ACCOUNT",
            Modifier.align(Alignment.CenterHorizontally).padding(top = 40.dp),
            size = 11
        )
    }
}

@Composable
private fun <T> Choice(title: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Column(Modifier.padding(vertical = 14.dp), Arrangement.spacedBy(10.dp)) {
        RowTitle(title)
        Segmented(options, selected, onSelect)
    }
    Hairline()
}

@Composable
private fun LinkRow(title: String, @DrawableRes icon: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 60.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowTitle(title, Modifier.weight(1f))
        Icon(painterResource(icon), null, Modifier.size(20.dp), palette.mutedText)
    }
    Hairline()
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).heightIn(min = 60.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowTitle(title, Modifier.weight(1f))
        Switch(
            checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = palette.inTuneMark,
                checkedThumbColor = Color.White,
                uncheckedTrackColor = palette.switchOff,
                uncheckedThumbColor = palette.panel,
                uncheckedBorderColor = palette.grey
            )
        )
    }
    Hairline()
}

/** Google Play wants the policy reachable inside the app. */
private const val PRIVACY_POLICY = "https://github.com/l2ysho/tuner-app/blob/main/PRIVACY.md"
