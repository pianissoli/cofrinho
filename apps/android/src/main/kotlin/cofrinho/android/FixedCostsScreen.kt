package cofrinho.android

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import cofrinho.finance.MoneyRules
import cofrinho.finance.ResolvedRecurringExpense

private sealed interface FixedDialogState {
    data object Add : FixedDialogState
    data class Edit(val item: ResolvedRecurringExpense) : FixedDialogState
    data class Override(val item: ResolvedRecurringExpense) : FixedDialogState
    data class Delete(val item: ResolvedRecurringExpense) : FixedDialogState
}

@Composable
internal fun FixedCostsScreen(context: MonthContext) {
    var dialog by remember { mutableStateOf<FixedDialogState?>(null) }
    val items = remember(context.ledger, context.month) { context.service.resolvedRecurringExpenses(context.month) }
    val total = remember(context.ledger, context.month) { context.service.summary(context.month).recurringMinor }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Fixed costs", style = MaterialTheme.typography.headlineMedium)
        Text("Total ${MoneyRules.formatMinor(total, context.scale)}", style = MaterialTheme.typography.titleMedium)
        Button(onClick = { dialog = FixedDialogState.Add }) { Text("Add fixed cost") }
        if (items.isEmpty()) Text("No fixed costs yet")
        items.forEach { item -> FixedCostRow(context, item) { dialog = it } }
    }
    FixedCostDialogs(context, dialog) { dialog = null }
}

@Composable
private fun FixedCostRow(context: MonthContext, item: ResolvedRecurringExpense, open: (FixedDialogState) -> Unit) {
    val callbacks = LifecycleCallbacks(
        edit = { open(FixedDialogState.Edit(item)) },
        override = { open(FixedDialogState.Override(item)) },
        stop = { context.runAction { context.service.stopRecurringExpense(item.id, context.month) } },
        undoStop = { context.runAction { context.service.undoRecurringExpenseStop(item.id) } },
        delete = { open(FixedDialogState.Delete(item)) },
    )
    Column {
        Text(fixedCostLine(item, context.scale))
        fixedCostStatus(item)?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary) }
        LifecycleActions(LifecycleState(item.stoppedFromMonth != null, !item.isStopped, context.month), callbacks)
    }
}

@Composable
private fun FixedCostDialogs(context: MonthContext, dialog: FixedDialogState?, close: () -> Unit) {
    when (dialog) {
        null -> Unit
        FixedDialogState.Add -> AddFixedCostDialog(context, close)
        is FixedDialogState.Edit -> EditFixedCostDialog(context, dialog.item, close)
        is FixedDialogState.Override -> OverrideFixedCostDialog(context, dialog.item, close)
        is FixedDialogState.Delete -> DeleteFixedCostDialog(context, dialog.item, close)
    }
}

@Composable
private fun OverrideFixedCostDialog(context: MonthContext, item: ResolvedRecurringExpense, close: () -> Unit) {
    val service = context.service
    OverrideDialog(
        title = "${item.name} this month",
        context = context,
        initialAmountMinor = item.amountMinor,
        dismiss = close,
        onClear = {
            context.runAction { service.clearRecurringExpenseOverride(item.id, context.month) }
            close()
        },
    ) { amount ->
        context.runAction { service.overrideRecurringExpense(item.id, context.month, amount) }
        close()
    }
}

@Composable
private fun DeleteFixedCostDialog(context: MonthContext, item: ResolvedRecurringExpense, close: () -> Unit) {
    ConfirmDialog(
        title = "Delete ${item.name}",
        message = "Deleting removes ${item.name} from every month, including past history. " +
            "To keep past months and only end it going forward, use Stop instead.",
        confirmLabel = "Delete",
        dismiss = close,
    ) {
        context.runAction { context.service.deleteRecurringExpense(item.id) }
        close()
    }
}
