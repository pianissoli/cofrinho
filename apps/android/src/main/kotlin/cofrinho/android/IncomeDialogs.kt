package cofrinho.android

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import cofrinho.finance.MoneyRules
import cofrinho.finance.RateRules
import cofrinho.finance.ResolvedIncome

@Composable
internal fun AddIncomeDialog(context: MonthContext, close: () -> Unit) {
    IncomeFormDialog("Add income source", "Starting month", context, "", "", close) { input ->
        context.runAction { context.service.addIncomeSource(input.name, input.amountMinor, input.month) }
        close()
    }
}

@Composable
internal fun EditIncomeDialog(context: MonthContext, item: ResolvedIncome, close: () -> Unit) {
    val current = incomeCurrent(context.ledger, item)
    val amount = current.amountMinor?.let { MoneyRules.formatMinor(it, context.scale) }.orEmpty()
    IncomeFormDialog("Edit ${item.name}", "Effective from month", context, item.name, amount, close) { input ->
        val plan = planIncomeEdit(current, input)
        if (!plan.isEmpty) context.runAction { plan.applyTo(context.service, item.id) }
        close()
    }
}

@Composable
private fun IncomeFormDialog(
    title: String,
    monthLabel: String,
    context: MonthContext,
    initialName: String,
    initialAmount: String,
    dismiss: () -> Unit,
    save: (IncomeInput) -> Unit,
) {
    var name by rememberSaveableText(initialName)
    var amount by rememberSaveableText(initialAmount)
    var month by rememberSaveableText(context.month)
    FormDialog(title, dismiss, onSave = { save(FormRules.income(name, amount, month, context.scale)) }) {
        TextInput(name, { name = it }, "Source")
        NumericField(amount, { amount = it }, "Monthly amount", context.scale)
        TextInput(month, { month = it }, monthLabel)
    }
}

/** Sets the investing percentage from a month on; 0 stops investing. */
@Composable
internal fun InvestmentRateDialog(context: MonthContext, close: () -> Unit) {
    val currentBasisPoints = context.service.investmentRate(context.month)
    val initialRate = if (currentBasisPoints == 0) "" else RateRules.formatBasisPoints(currentBasisPoints)
    var rate by rememberSaveableText(initialRate)
    var month by rememberSaveableText(context.month)
    FormDialog("Investing rate", close, onSave = {
        val basisPoints = RateRules.parseBasisPoints(rate)
        val startsMonth = FormRules.month(month)
        context.runAction { context.service.setInvestmentRate(basisPoints, startsMonth) }
        close()
    }) {
        TextInput(rate, { rate = it }, "Percent of income (0 stops investing)", KeyboardType.Decimal)
        TextInput(month, { month = it }, "Starting month")
    }
}
