package sk.riviatech.tuner.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import sk.riviatech.tuner.core.Accidentals
import sk.riviatech.tuner.core.Instrument
import sk.riviatech.tuner.core.Tuning

/** The choice applies on Done, so the tuner keeps its green dots while you look around. */
@Composable
internal fun TuningPicker(
    model: TunerModel,
    selection: String,
    instrument: Instrument,
    onSelect: (String) -> Unit,
    onInstrument: (Instrument) -> Unit,
    onEdit: (TuningEdit) -> Unit,
    onClose: () -> Unit
) {
    SheetPage(
        "Tuning",
        start = { RoundButton(R.drawable.ic_close, "Close", onClose) },
        end = {
            DoneButton(
                onClick = {
                    model.tuningId = selection
                    onClose()
                },
                enabled = selection != model.tuningId
            )
        }
    ) {
        Segmented(Instrument.entries.map { it to it.title }, instrument, onInstrument, Modifier.padding(top = 8.dp))
        SectionLabel("PRESETS")
        for (tuning in Tuning.presets(instrument)) {
            TuningRow(tuning, model.accidentals, selected = tuning.id == selection, onSelect = { onSelect(tuning.id) })
        }
        if (instrument != Instrument.CHROMATIC) {
            SectionLabel("CUSTOM")
            for (tuning in model.customTunings.filter { it.instrument == instrument }) {
                CustomTuningRow(
                    tuning,
                    model.accidentals,
                    selected = tuning.id == selection,
                    onSelect = { onSelect(tuning.id) },
                    onEdit = { onEdit(TuningEdit(tuning, isNew = false)) },
                    onDelete = {
                        model.deleteCustomTuning(tuning)
                        if (selection == tuning.id) onSelect(model.tuningId)
                    }
                )
            }
            NewTuningRow {
                val selected = Tuning.withId(selection) ?: model.customTunings.firstOrNull { it.id == selection }
                val base = selected?.takeIf { it.instrument == instrument } ?: Tuning.presets(instrument).first()
                onEdit(TuningEdit(base, isNew = true))
            }
        }
    }
}

@Composable
private fun TuningRow(tuning: Tuning, accidentals: Accidentals, selected: Boolean, onSelect: () -> Unit) {
    TuningRowContent(
        tuning,
        accidentals,
        selected,
        Modifier.selectable(selected, role = Role.RadioButton, onClick = onSelect)
    )
}

@Composable
private fun CustomTuningRow(
    tuning: Tuning,
    accidentals: Accidentals,
    selected: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        TuningRowContent(
            tuning,
            accidentals,
            selected,
            Modifier
                .combinedClickable(
                    role = Role.RadioButton,
                    onLongClickLabel = "edit or delete",
                    onLongClick = { menu = true },
                    onClick = onSelect
                )
                .semantics { this.selected = selected }
        )
        DropdownMenu(menu, onDismissRequest = { menu = false }) {
            MenuItem("Edit") {
                menu = false
                onEdit()
            }
            MenuItem("Delete") {
                menu = false
                onDelete()
            }
        }
    }
}

@Composable
private fun MenuItem(text: String, onClick: () -> Unit) {
    DropdownMenuItem(text = { RowTitle(text) }, onClick = onClick)
}

@Composable
private fun TuningRowContent(tuning: Tuning, accidentals: Accidentals, selected: Boolean, modifier: Modifier) {
    Column {
        Row(
            modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 2.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                RowTitle(tuning.name, weight = if (selected) FontWeight.Bold else FontWeight.Medium)
                if (!tuning.isChromatic) {
                    Text(
                        tuning.spacedLetters(accidentals),
                        color = palette.mutedText,
                        style = Typeface.mono(12).copy(letterSpacing = 0.08.em)
                    )
                }
            }
            if (selected) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(24.dp), palette.sharpText)
        }
        Hairline()
    }
}

@Composable
private fun NewTuningRow(onClick: () -> Unit) {
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 60.dp)
                .padding(horizontal = 2.dp),
            Arrangement.spacedBy(10.dp),
            Alignment.CenterVertically
        ) {
            Icon(painterResource(R.drawable.ic_plus), null, Modifier.size(20.dp), palette.ink)
            RowTitle("New tuning")
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Starts from the selected tuning. Hold a custom tuning to edit or delete it.",
            color = palette.mutedText,
            style = Typeface.ui(13)
        )
    }
}
