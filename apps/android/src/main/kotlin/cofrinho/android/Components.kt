package cofrinho.android

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import cofrinho.finance.PaymentMethod

/** Form text that survives rotation. Example: var name by rememberSaveableText(item.name). */
@Composable
internal fun rememberSaveableText(initial: String): MutableState<String> = rememberSaveable { mutableStateOf(initial) }

@Composable
internal fun MonthNavigator(month: String, change: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { change(shiftMonth(month, -1)) }) { Text("‹") }
        Text(month, style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { change(shiftMonth(month, 1)) }) { Text("›") }
    }
}

@Composable
internal fun LabeledAmountRow(row: LabeledAmount, emphasized: Boolean = false) {
    val style = if (emphasized) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(row.label, style = style)
        Text(row.amount, style = style)
    }
}

@Composable
internal fun NumericField(value: String, change: (String) -> Unit, label: String, scale: Int = 6) {
    val pattern = if (scale == 0) "\\d+" else "\\d+(\\.\\d{0,$scale})?"
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.isEmpty() || it.matches(Regex(pattern))) change(it) },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
    )
}

/** Digits-only field for whole numbers such as the charge day. */
@Composable
internal fun DigitsField(value: String, change: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.all(Char::isDigit) && it.length <= 2) change(it) },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
    )
}

@Composable
internal fun TextInput(value: String, change: (String) -> Unit, label: String, keyboardType: KeyboardType = KeyboardType.Text) {
    OutlinedTextField(
        value = value,
        onValueChange = change,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        singleLine = true,
    )
}

@Composable
internal fun PaymentPicker(method: PaymentMethod, select: (PaymentMethod) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(method == PaymentMethod.CREDIT, { select(PaymentMethod.CREDIT) }, label = { Text("Credit") })
        FilterChip(method == PaymentMethod.DEBIT, { select(PaymentMethod.DEBIT) }, label = { Text("Debit") })
    }
}

@Composable
internal fun ErrorDialog(message: String, dismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Cofrinho") },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = dismiss) { Text("OK") } },
    )
}

@Composable
internal fun ConfirmDialog(title: String, message: String, confirmLabel: String, dismiss: () -> Unit, confirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = confirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } },
    )
}

/**
 * Dialog shell for forms. onSave may throw; the message (already worded by the shared rules) is shown in place
 * so the typed values survive. Example: FormDialog("Add", dismiss, { parse(); save() }) { fields }.
 */
@Composable
internal fun FormDialog(
    title: String,
    dismiss: () -> Unit,
    onSave: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                content()
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = { runCatching(onSave).onFailure { error = it.message } }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } },
    )
}
