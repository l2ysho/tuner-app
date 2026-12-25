package sk.riviatech.tuner.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import java.util.UUID
import sk.riviatech.tuner.core.Accidentals
import sk.riviatech.tuner.core.NoteName
import sk.riviatech.tuner.core.Tuning

/** Name plus one semitone stepper per string. */
@Composable
internal fun TuningEditor(edit: TuningEdit, accidentals: Accidentals, onBack: () -> Unit, onSave: (Tuning) -> Unit) {
    val original = edit.tuning
    val nameField = rememberTextFieldState(if (edit.isNew) "" else original.name)
    val name = nameField.text.trim().toString()
    val notes = remember { mutableStateListOf(*original.notes.toTypedArray()) }

    fun edited(): Tuning = if (edit.isNew) {
        val id = UUID.randomUUID().toString()
        Tuning.custom(id, name, original.instrument, notes.toList(), original.accidentals)
    } else {
        original.copy(name = name, notes = notes.toList())
    }

    SheetPage(
        if (edit.isNew) "New tuning" else "Edit tuning",
        start = { BackButton(onBack) },
        end = { DoneButton(onClick = { onSave(edited()) }, enabled = name.isNotEmpty()) }
    ) {
        SectionLabel("NAME")
        NameField(nameField)
        Hairline()
        SectionLabel("STRINGS · LOWEST FIRST")
        notes.forEachIndexed { index, midi ->
            val note = NoteName.of(midi, original.spelling(accidentals))
            val range = original.editableRange(index)
            val number = notes.size - index
            AdaptiveRow("String $number") {
                Stepper(
                    value = "${note.letter}${note.octave}",
                    spokenValue = "${note.letter} ${note.octave}",
                    noun = "string $number",
                    canLower = midi > range.first,
                    canRaise = midi < range.last,
                    onStep = { notes[index] = (notes[index] + it).coerceIn(range) }
                )
            }
            Hairline()
        }
    }
}

@Composable
private fun NameField(state: TextFieldState) {
    BasicTextField(
        state,
        Modifier.fillMaxWidth().semantics { contentDescription = "Name" },
        inputTransformation = InputTransformation.maxLengthTrim(MAX_NAME_LENGTH),
        textStyle = Typeface.ui(17).copy(color = palette.ink),
        cursorBrush = SolidColor(palette.sharpMark),
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        decorator = { field ->
            Box(Modifier.heightIn(min = 52.dp), Alignment.CenterStart) {
                if (state.text.isEmpty()) Text("My tuning", color = palette.mutedText, style = Typeface.ui(17))
                field()
            }
        }
    )
}

private const val MAX_NAME_LENGTH = 40
