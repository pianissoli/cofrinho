package cofrinho.android

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import cofrinho.finance.MoneyRules
import cofrinho.finance.PaymentMethod
import cofrinho.finance.ResolvedRecurringExpense

/** Raw (unparsed) text shown in the fixed-cost form. */
private data class FixedCostFormText(
    val name: String,
    val amount: String,
    val chargeDay: String,
    val month: String,
    val method: PaymentMethod,
)

@Composable
internal fun AddFixedCostDialog(context: MonthContext, close: () -> Unit) {
    val blank = FixedCostFormText("", "", "", context.month, PaymentMethod.CREDIT)
    FixedCostFormDialog("Add fixed cost", "Starting month", context, blank, close) { input ->
        context.runAction {
            context.service.addRecurringExpense(input.name, input.amountMinor, input.month, input.method, input.chargeDay)
        }
        close()
    }
}

@Composable
internal fun EditFixedCostDialog(context: MonthContext, item: ResolvedRecurringExpense, close: () -> Unit) {
    val current = fixedCostCurrent(context.ledger, item)
    val amount = current.amountMinor?.let { MoneyRules.formatMinor(it, context.scale) }.orEmpty()
    val initial = FixedCostFormText(item.name, amount, item.chargeDay?.toString().orEmpty(), context.month, item.paymentMethod)
    FixedCostFormDialog("Edit ${item.name}", "Effective from month", context, initial, close) { input ->
        val plan = planFixedCostEdit(current, input)
        if (!plan.isEmpty) context.runAction { plan.applyTo(context.service, item.id) }
        close()
    }
}

@Composable
private fun FixedCostFormDialog(
    title: String,
    monthLabel: String,
    context: MonthContext,
    initial: FixedCostFormText,
    dismiss: () -> Unit,
    save: (FixedCostInput) -> Unit,
) {
    var name by rememberSaveableText(initial.name)
    var amount by rememberSaveableText(initial.amount)
    var chargeDay by rememberSaveableText(initial.chargeDay)
    var month by rememberSaveableText(initial.month)
    var method by rememberSaveable { mutableStateOf(initial.method) }
    FormDialog(title, dismiss, onSave = {
        save(FormRules.fixedCost(name, amount, chargeDay, month, method, context.scale))
    }) {
        TextInput(name, { name = it }, "Name")
        NumericField(amount, { amount = it }, "Monthly amount", context.scale)
        DigitsField(chargeDay, { chargeDay = it }, "Charge day (blank = none)")
        TextInput(month, { month = it }, monthLabel)
        PaymentPicker(method) { method = it }
    }
}
