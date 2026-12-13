package cofrinho.android

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import cofrinho.finance.MoneyRules

/**
 * One-month amount override for a fixed cost or income source, always for the month being viewed.
 * Zero skips the item for that month; onClear removes the override again.
 */
@Composable
internal fun OverrideDialog(
    title: String,
    context: MonthContext,
    initialAmountMinor: Long,
    dismiss: () -> Unit,
    onClear: () -> Unit,
    onSave: (Long) -> Unit,
) {
    var amount by rememberSaveableText(MoneyRules.formatMinor(initialAmountMinor, context.scale))
    FormDialog(title, dismiss, onSave = { onSave(MoneyRules.parseMinor(amount, context.scale)) }) {
        Text("Applies only to ${context.month}.")
        NumericField(amount, { amount = it }, "Amount, zero skips", context.scale)
        TextButton(onClick = onClear) { Text("Clear override") }
    }
}
