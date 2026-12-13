package cofrinho.android

import cofrinho.finance.CalendarRules
import cofrinho.finance.FinanceException
import cofrinho.finance.MoneyRules
import cofrinho.finance.PaymentMethod

/** Typed fixed-cost form values; month is the starting month when adding and the effective month when editing. */
data class FixedCostInput(
    val name: String,
    val amountMinor: Long,
    val chargeDay: Int?,
    val month: String,
    val method: PaymentMethod,
)

/** Typed income form values; month is the starting month when adding and the effective month when editing. */
data class IncomeInput(
    val name: String,
    val amountMinor: Long,
    val month: String,
)

/**
 * Turns raw form text into typed requests by delegating every rule to the shared finance rules.
 * Example: FormRules.fixedCost("PC", "188.25", "5", "2026-12", PaymentMethod.CREDIT, 2).chargeDay == 5.
 */
object FormRules {
    fun month(text: String): String {
        val value = text.trim()
        CalendarRules.requireMonth(value)
        return value
    }

    /** Blank means the cost has no billing day. */
    fun chargeDay(text: String): Int? {
        val value = text.trim()
        if (value.isEmpty()) return null
        val day = value.toIntOrNull()
            ?: throw FinanceException("Invalid charge day '$text'; expected a day of month from 1 to 31, or blank for none")
        CalendarRules.requireChargeDay(day)
        return day
    }

    fun fixedCost(name: String, amount: String, chargeDay: String, month: String, method: PaymentMethod, scale: Int): FixedCostInput =
        FixedCostInput(name, MoneyRules.parseMinor(amount, scale), chargeDay(chargeDay), month(month), method)

    fun income(name: String, amount: String, month: String, scale: Int): IncomeInput =
        IncomeInput(name, MoneyRules.parseMinor(amount, scale), month(month))
}
