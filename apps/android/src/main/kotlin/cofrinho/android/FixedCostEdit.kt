package cofrinho.android

import cofrinho.finance.Ledger
import cofrinho.finance.LedgerResolver
import cofrinho.finance.LedgerService
import cofrinho.finance.PaymentMethod
import cofrinho.finance.ResolvedRecurringExpense

/** What a fixed cost looks like in the selected month; amountMinor and method are null before its first schedule. */
data class FixedCostCurrent(
    val name: String,
    val chargeDay: Int?,
    val amountMinor: Long?,
    val method: PaymentMethod?,
)

/** Wrapper so "clear the day" (day = null) differs from "leave the day alone" (no change object). */
data class ChargeDayChange(val day: Int?)

data class ScheduleChange(val amountMinor: Long, val fromMonth: String, val method: PaymentMethod?)

/** The shared-service calls an edit needs; only values that actually changed are included. */
data class FixedCostEditPlan(
    val renameTo: String?,
    val chargeDay: ChargeDayChange?,
    val schedule: ScheduleChange?,
) {
    val isEmpty: Boolean get() = renameTo == null && chargeDay == null && schedule == null

    fun applyTo(service: LedgerService, id: String) {
        renameTo?.let { service.renameRecurringExpense(id, it) }
        chargeDay?.let { service.setRecurringChargeDay(id, it.day) }
        schedule?.let { service.changeRecurringExpense(id, it.amountMinor, it.fromMonth, it.method) }
    }
}

/** Reads the schedule that applies in the item's month from the shared resolver, never re-deriving it here. */
fun fixedCostCurrent(ledger: Ledger, item: ResolvedRecurringExpense): FixedCostCurrent {
    val schedule = LedgerResolver.recurringSchedule(ledger, item.id, item.budgetMonth)
    return FixedCostCurrent(item.name, item.chargeDay, schedule?.amountMinor, schedule?.paymentMethod)
}

/**
 * Compares the form with the current values so untouched fields never create ledger revisions or schedules.
 * Example: planFixedCostEdit(current, input.copy(chargeDay = 7)).schedule == null.
 */
fun planFixedCostEdit(current: FixedCostCurrent, input: FixedCostInput): FixedCostEditPlan {
    val amountChanged = input.amountMinor != current.amountMinor
    val methodChanged = input.method != current.method
    return FixedCostEditPlan(
        renameTo = input.name.trim().takeIf { it != current.name },
        chargeDay = ChargeDayChange(input.chargeDay).takeIf { input.chargeDay != current.chargeDay },
        schedule = if (amountChanged || methodChanged) {
            ScheduleChange(input.amountMinor, input.month, input.method.takeIf { methodChanged })
        } else {
            null
        },
    )
}
