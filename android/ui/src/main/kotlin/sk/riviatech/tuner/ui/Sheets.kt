package sk.riviatech.tuner.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import sk.riviatech.tuner.core.Tuning

internal enum class Sheet { TUNING, SETTINGS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SheetHost(sheet: Sheet, model: TunerModel, onClosed: () -> Unit) {
    val state = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    val close: () -> Unit = {
        scope.launch { state.hide() }.invokeOnCompletion { if (!state.isVisible) onClosed() }
    }
    ModalBottomSheet(
        onDismissRequest = onClosed,
        sheetState = state,
        containerColor = palette.panel,
        contentColor = palette.ink,
        dragHandle = null,
        properties = ModalBottomSheetProperties(
            isAppearanceLightStatusBars = !palette.isDark,
            isAppearanceLightNavigationBars = !palette.isDark
        )
    ) {
        when (sheet) {
            Sheet.TUNING -> TuningSheet(model, close)
            Sheet.SETTINGS -> SettingsSheet(model, close)
        }
    }
}

/** What the tuning editor works on. A new tuning starts from `tuning` but never replaces it. */
internal data class TuningEdit(val tuning: Tuning, val isNew: Boolean)

@Composable
private fun TuningSheet(model: TunerModel, onClose: () -> Unit) {
    var selection by remember { mutableStateOf(model.tuningId) }
    var instrument by remember { mutableStateOf(model.tuning.instrument) }
    var editing by remember { mutableStateOf<TuningEdit?>(null) }
    AnimatedContent(editing, label = "tuning page") { edit ->
        if (edit == null) {
            TuningPicker(
                model,
                selection,
                instrument,
                onSelect = { selection = it },
                onInstrument = { instrument = it },
                onEdit = { editing = it },
                onClose
            )
        } else {
            TuningEditor(edit, model.accidentals, onBack = { editing = null }) { saved ->
                model.saveCustomTuning(saved)
                selection = saved.id
                editing = null
            }
        }
    }
}

@Composable
private fun SettingsSheet(model: TunerModel, onClose: () -> Unit) {
    var intonation by remember { mutableStateOf(false) }
    AnimatedContent(intonation, label = "settings page") { showIntonation ->
        if (showIntonation) {
            IntonationScreen(model, onBack = { intonation = false })
        } else {
            SettingsScreen(model, onIntonation = { intonation = true }, onClose)
        }
    }
}
