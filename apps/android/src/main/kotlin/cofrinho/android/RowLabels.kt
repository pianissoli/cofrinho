package cofrinho.android

import cofrinho.finance.BudgetSummary
import cofrinho.finance.MoneyRules
import cofrinho.finance.RateRules
import cofrinho.finance.ResolvedIncome
import cofrinho.finance.ResolvedRecurringExpense
import java.time.YearMonth

data class LabeledAmount(val label: String, val amount: String)

/** Example: fixedCostLine(PC on day 5, credit, 188.25, scale 2) == "day 5 · PC · 188.25 · credit". */
fun fixedCostLine(item: ResolvedRecurringExpense, scale: Int): String {
    val day = item.chargeDay?.let { "day $it" } ?: "no day"
    val method = item.paymentMethod.name.lowercase()
    return "$day · ${item.name} · ${MoneyRules.formatMinor(item.amountMinor, scale)} · $method"
}

fun fixedCostStatus(item: ResolvedRecurringExpense): String? = stopStatus(item.stoppedFromMonth, item.isStopped)

fun incomeLine(item: ResolvedIncome, scale: Int): String = "${item.name} · ${MoneyRules.formatMinor(item.amountMinor, scale)} / month"

fun incomeStatus(item: ResolvedIncome): String? = stopStatus(item.stoppedFromMonth, item.isStopped)

private fun stopStatus(stoppedFromMonth: String?, isStopped: Boolean): String? = when {
    stoppedFromMonth == null -> null
    isStopped -> "stopped since $stoppedFromMonth"
    else -> "stops from $stoppedFromMonth"
}

fun investingLine(summary: BudgetSummary, scale: Int): String {
    if (summary.investmentRateBasisPoints == 0) return "Not investing"
    val rate = RateRules.formatBasisPoints(summary.investmentRateBasisPoints)
    return "$rate% · ${MoneyRules.formatMinor(summary.investedMinor, scale)} invested"
}

/** Rows of the spreadsheet-style cash flow shown on the overview. */
fun breakdownRows(summary: BudgetSummary, scale: Int): List<LabeledAmount> {
    fun money(value: Long): String = MoneyRules.formatMinor(value, scale)
    val rate = RateRules.formatBasisPoints(summary.investmentRateBasisPoints)
    return listOf(
        LabeledAmount("Income", money(summary.incomeMinor)),
        LabeledAmount("Investing ($rate%)", money(summary.investedMinor)),
        LabeledAmount("Fixed costs", money(summary.recurringMinor)),
        LabeledAmount("Spendable this month", money(summary.spendableMinor)),
        LabeledAmount("Variable spent", money(summary.spentMinor)),
        LabeledAmount("Available", money(summary.availableMinor)),
    )
}

/** Share of the spendable amount already spent on variable expenses, clamped to 0..1. */
fun spendProgress(summary: BudgetSummary): Float {
    if (summary.spentMinor <= 0L) return 0f
    if (summary.spendableMinor <= 0L) return 1f
    return (summary.spentMinor.toDouble() / summary.spendableMinor).toFloat().coerceIn(0f, 1f)
}

fun shiftMonth(month: String, offset: Long): String = YearMonth.parse(month).plusMonths(offset).toString()

/** New expenses default to today, or to the first of the viewed month when browsing another month. */
fun defaultExpenseDate(today: String, selectedMonth: String): String =
    if (today.take(7) == selectedMonth) today else "$selectedMonth-01"
