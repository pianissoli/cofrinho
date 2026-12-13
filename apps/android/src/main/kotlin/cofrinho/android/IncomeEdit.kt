package cofrinho.android

import cofrinho.finance.Ledger
import cofrinho.finance.LedgerResolver
import cofrinho.finance.LedgerService
import cofrinho.finance.ResolvedIncome

/** What an income source looks like in the selected month; amountMinor is null before its first schedule. */
data class IncomeCurrent(val name: String, val amountMinor: Long?)

data class IncomeAmountChange(val amountMinor: Long, val fromMonth: String)

/** The shared-service calls an income edit needs; only values that actually changed are included. */
data class IncomeEditPlan(val renameTo: String?, val amount: IncomeAmountChange?) {
    val isEmpty: Boolean get() = renameTo == null && amount == null

    fun applyTo(service: LedgerService, sourceId: String) {
        renameTo?.let { service.renameIncomeSource(sourceId, it) }
        amount?.let { service.changeRecurringIncome(sourceId, it.amountMinor, it.fromMonth) }
    }
}

/** Reads the schedule that applies in the item's month from the shared resolver, never re-deriving it here. */
fun incomeCurrent(ledger: Ledger, item: ResolvedIncome): IncomeCurrent =
    IncomeCurrent(item.name, LedgerResolver.incomeSchedule(ledger, item.id, item.budgetMonth)?.amountMinor)

/** Example: planIncomeEdit(IncomeCurrent("Job", 100), IncomeInput("Job", 100, "2026-12")).isEmpty == true. */
fun planIncomeEdit(current: IncomeCurrent, input: IncomeInput): IncomeEditPlan = IncomeEditPlan(
    renameTo = input.name.trim().takeIf { it != current.name },
    amount = IncomeAmountChange(input.amountMinor, input.month).takeIf { input.amountMinor != current.amountMinor },
)
