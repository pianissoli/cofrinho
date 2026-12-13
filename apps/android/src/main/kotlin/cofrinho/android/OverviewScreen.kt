package cofrinho.android

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cofrinho.finance.BudgetSummary
import cofrinho.finance.MoneyRules

@Composable
internal fun OverviewScreen(context: MonthContext) {
    var showAdd by remember { mutableStateOf(false) }
    val summary = remember(context.ledger, context.month) { context.service.summary(context.month) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Available", style = MaterialTheme.typography.labelMedium)
        Text(MoneyRules.formatMinor(summary.availableMinor, context.scale), style = MaterialTheme.typography.displaySmall)
        BudgetWarnings(summary)
        breakdownRows(summary, context.scale).forEachIndexed { index, row -> LabeledAmountRow(row, emphasized = index >= 5) }
        LinearProgressIndicator(progress = { spendProgress(summary) }, modifier = Modifier.fillMaxWidth())
        PaymentSplit(summary, context.scale)
        summary.dailySpending.forEach { day -> Text("${day.date}: ${MoneyRules.formatMinor(day.amountMinor, context.scale)}") }
        Button(onClick = { showAdd = true }) { Text("Add expense") }
    }
    if (showAdd) AddExpenseDialog(context) { showAdd = false }
}

@Composable
private fun BudgetWarnings(summary: BudgetSummary) {
    if (summary.incomeMinor == 0L) Text("No income defined")
    if (summary.availableMinor < 0L) Text("Overcommitted", color = MaterialTheme.colorScheme.error)
}

@Composable
private fun PaymentSplit(summary: BudgetSummary, scale: Int) {
    val credit = MoneyRules.formatMinor(summary.creditSpentMinor, scale)
    val debit = MoneyRules.formatMinor(summary.debitSpentMinor, scale)
    Text("Variable on credit $credit · on debit $debit")
}
