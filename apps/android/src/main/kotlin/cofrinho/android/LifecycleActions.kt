package cofrinho.android

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

/** Which per-row buttons apply to a recurring item; stop and undo-stop are mutually exclusive. */
internal data class LifecycleState(val hasStop: Boolean, val canOverride: Boolean, val month: String)

internal class LifecycleCallbacks(
    val edit: () -> Unit,
    val override: () -> Unit,
    val stop: () -> Unit,
    val undoStop: () -> Unit,
    val delete: () -> Unit,
)

/** Row buttons shared by fixed costs and income sources. Example: LifecycleActions(state, callbacks). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LifecycleActions(state: LifecycleState, callbacks: LifecycleCallbacks) {
    FlowRow {
        TextButton(onClick = callbacks.edit) { Text("Edit") }
        if (state.canOverride) TextButton(onClick = callbacks.override) { Text("This month") }
        if (state.hasStop) {
            TextButton(onClick = callbacks.undoStop) { Text("Undo stop") }
        } else {
            TextButton(onClick = callbacks.stop) { Text("Stop from ${state.month}") }
        }
        TextButton(onClick = callbacks.delete) { Text("Delete") }
    }
}
