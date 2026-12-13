package cofrinho.android

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import cofrinho.finance.Expense
import cofrinho.finance.MoneyRules
import cofrinho.finance.PaymentMethod

private sealed interface ExpenseDialogState {
    data object Add : ExpenseDialogState
    data class Edit(val expense: Expense) : ExpenseDialogState
    data class Delete(val expense: Expense) : ExpenseDialogState
}

@Composable
internal fun ExpensesScreen(context: MonthContext) {
    var dialog by remember { mutableStateOf<ExpenseDialogState?>(null) }
    val expenses = remember(context.ledger, context.month) { context.service.monthExpenses(context.month) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Variable expenses", style = MaterialTheme.typography.headlineMedium)
        Button(onClick = { dialog = ExpenseDialogState.Add }) { Text("Add expense") }
        if (expenses.isEmpty()) Text("No expenses in ${context.month}")
        expenses.forEach { expense ->
            ExpenseRow(expense, context.scale, { dialog = ExpenseDialogState.Edit(expense) }, { dialog = ExpenseDialogState.Delete(expense) })
        }
    }
    ExpenseDialogs(context, dialog) { dialog = null }
}

@Composable
private fun ExpenseRow(expense: Expense, scale: Int, edit: () -> Unit, delete: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(expenseLine(expense, scale))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = edit) { Text("Edit") }
            TextButton(onClick = delete) { Text("Delete") }
        }
    }
}

@Composable
private fun ExpenseDialogs(context: MonthContext, dialog: ExpenseDialogState?, close: () -> Unit) {
    when (dialog) {
        null -> Unit
        ExpenseDialogState.Add -> AddExpenseDialog(context, close)
        is ExpenseDialogState.Edit -> EditExpenseDialog(context, dialog.expense, close)
        is ExpenseDialogState.Delete -> ConfirmDialog(
            title = "Delete expense",
            message = "Delete ${expenseLine(dialog.expense, context.scale)}? This cannot be undone.",
            confirmLabel = "Delete",
            dismiss = close,
        ) {
            context.runAction { context.service.deleteExpense(dialog.expense.id) }
            close()
        }
    }
}

private fun expenseLine(expense: Expense, scale: Int): String {
    val method: String = expense.paymentMethod.name.lowercase()
    return "${expense.occurredOn} · ${MoneyRules.formatMinor(expense.amountMinor, scale)} · $method · ${expense.description.orEmpty()}"
}

@Composable
internal fun AddExpenseDialog(context: MonthContext, close: () -> Unit) {
    val date = defaultExpenseDate(AndroidClock.today(), context.month)
    ExpenseDialog(context.scale, "Add expense", date, "", PaymentMethod.CREDIT, "", close) { amount, day, method, description ->
        context.runAction { context.service.addExpense(amount, day, method, description) }
        close()
    }
}

@Composable
private fun EditExpenseDialog(context: MonthContext, expense: Expense, close: () -> Unit) {
    val amount = MoneyRules.formatMinor(expense.amountMinor, context.scale)
    ExpenseDialog(context.scale, "Edit expense", expense.occurredOn, amount, expense.paymentMethod, expense.description.orEmpty(), close) { value, day, method, description ->
        context.runAction { context.service.editExpense(expense.id, value, day, method, description) }
        close()
    }
}

@Composable
private fun ExpenseDialog(
    scale: Int,
    title: String,
    initialDate: String,
    initialAmount: String,
    initialMethod: PaymentMethod,
    initialDescription: String,
    dismiss: () -> Unit,
    save: (Long, String, PaymentMethod, String?) -> Unit,
) {
    var amount by rememberSaveableText(initialAmount)
    var date by rememberSaveableText(initialDate)
    var description by rememberSaveableText(initialDescription)
    var method by rememberSaveable { mutableStateOf(initialMethod) }
    FormDialog(title, dismiss, onSave = {
        save(MoneyRules.parseMinor(amount, scale), date, method, description.takeIf(String::isNotBlank))
    }) {
        NumericField(amount, { amount = it }, "Amount", scale)
        TextInput(date, { date = it }, "Purchase date")
        TextInput(description, { description = it }, "Description")
        PaymentPicker(method) { method = it }
    }
}
