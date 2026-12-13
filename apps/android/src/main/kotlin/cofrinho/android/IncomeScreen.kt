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
import cofrinho.finance.BudgetSummary
import cofrinho.finance.MoneyRules
import cofrinho.finance.ResolvedIncome

private sealed interface IncomeDialogState {
    data object Add : IncomeDialogState
    data object Rate : IncomeDialogState
    data class Edit(val item: ResolvedIncome) : IncomeDialogState
    data class Override(val item: ResolvedIncome) : IncomeDialogState
    data class Delete(val item: ResolvedIncome) : IncomeDialogState
}

@Composable
internal fun IncomeScreen(context: MonthContext) {
    var dialog by remember { mutableStateOf<IncomeDialogState?>(null) }
    val summary = remember(context.ledger, context.month) { context.service.summary(context.month) }
    val items = remember(context.ledger, context.month) { context.service.resolvedIncome(context.month) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        InvestingCard(summary, context.scale) { dialog = IncomeDialogState.Rate }
        Text("Income", style = MaterialTheme.typography.headlineMedium)
        Text("Total ${MoneyRules.formatMinor(summary.incomeMinor, context.scale)}", style = MaterialTheme.typography.titleMedium)
        Button(onClick = { dialog = IncomeDialogState.Add }) { Text("Add income source") }
        if (items.isEmpty()) Text("No income sources yet")
        items.forEach { item -> IncomeRow(context, item) { dialog = it } }
    }
    IncomeDialogs(context, dialog) { dialog = null }
}

@Composable
private fun InvestingCard(summary: BudgetSummary, scale: Int, setRate: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Investing", style = MaterialTheme.typography.titleLarge)
        Text(investingLine(summary, scale))
        Button(onClick = setRate) { Text("Set rate") }
    }
}

@Composable
private fun IncomeRow(context: MonthContext, item: ResolvedIncome, open: (IncomeDialogState) -> Unit) {
    val callbacks = LifecycleCallbacks(
        edit = { open(IncomeDialogState.Edit(item)) },
        override = { open(IncomeDialogState.Override(item)) },
        stop = { context.runAction { context.service.stopIncome(item.id, context.month) } },
        undoStop = { context.runAction { context.service.undoIncomeStop(item.id) } },
        delete = { open(IncomeDialogState.Delete(item)) },
    )
    Column {
        Text(incomeLine(item, context.scale))
        incomeStatus(item)?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary) }
        LifecycleActions(LifecycleState(item.stoppedFromMonth != null, !item.isStopped, context.month), callbacks)
    }
}

@Composable
private fun IncomeDialogs(context: MonthContext, dialog: IncomeDialogState?, close: () -> Unit) {
    when (dialog) {
        null -> Unit
        IncomeDialogState.Add -> AddIncomeDialog(context, close)
        IncomeDialogState.Rate -> InvestmentRateDialog(context, close)
        is IncomeDialogState.Edit -> EditIncomeDialog(context, dialog.item, close)
        is IncomeDialogState.Override -> OverrideIncomeDialog(context, dialog.item, close)
        is IncomeDialogState.Delete -> DeleteIncomeDialog(context, dialog.item, close)
    }
}

@Composable
private fun OverrideIncomeDialog(context: MonthContext, item: ResolvedIncome, close: () -> Unit) {
    val service = context.service
    OverrideDialog(
        title = "${item.name} this month",
        context = context,
        initialAmountMinor = item.amountMinor,
        dismiss = close,
        onClear = {
            context.runAction { service.clearIncomeOverride(item.id, context.month) }
            close()
        },
    ) { amount ->
        context.runAction { service.overrideIncome(item.id, context.month, amount) }
        close()
    }
}

@Composable
private fun DeleteIncomeDialog(context: MonthContext, item: ResolvedIncome, close: () -> Unit) {
    ConfirmDialog(
        title = "Delete ${item.name}",
        message = "Deleting removes ${item.name} from every month, including past history. " +
            "To keep past months and only end it going forward, use Stop instead.",
        confirmLabel = "Delete",
        dismiss = close,
    ) {
        context.runAction { context.service.deleteIncomeSource(item.id) }
        close()
    }
}
