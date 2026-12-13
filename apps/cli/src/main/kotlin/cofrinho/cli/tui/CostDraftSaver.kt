package cofrinho.cli.tui

import cofrinho.finance.CalendarRules
import cofrinho.finance.LedgerService
import cofrinho.finance.MoneyRules
import cofrinho.finance.RateRules

/** Writes a form to the ledger and returns the success message; throws with the reason when it is invalid. */
internal fun saveCostDraft(shell: TuiShell, draft: RecurringDraft): String {
    shell.session.requireEditable()
    CalendarRules.requireMonth(draft.fromMonth)
    when (draft.subject) {
        CostSubject.FIXED_COST -> saveFixedCost(shell.service, draft, shell.scale)
        CostSubject.INCOME -> saveIncome(shell.service, draft, shell.scale)
        CostSubject.INVESTING -> shell.service.setInvestmentRate(RateRules.parseBasisPoints(draft.rate), draft.fromMonth)
    }
    return when {
        draft.subject == CostSubject.INVESTING -> "Investing rate saved from ${draft.fromMonth}."
        draft.mode == RecurringFormMode.OVERRIDE -> "Override saved for ${draft.fromMonth}."
        else -> "${draft.subject.label} saved."
    }
}

private fun saveFixedCost(service: LedgerService, draft: RecurringDraft, scale: Int) {
    when (draft.mode) {
        RecurringFormMode.ADD -> service.addRecurringExpense(draft.name, minor(draft, scale), draft.fromMonth, draft.payment, chargeDay(draft))
        RecurringFormMode.CHANGE -> service.changeRecurringExpense(requiredId(draft), minor(draft, scale), draft.fromMonth, draft.payment.takeIf { draft.paymentTouched })
        RecurringFormMode.OVERRIDE -> service.overrideRecurringExpense(requiredId(draft), draft.fromMonth, minor(draft, scale))
        RecurringFormMode.EDIT -> editFixedCost(service, draft)
    }
}

private fun editFixedCost(service: LedgerService, draft: RecurringDraft) {
    val id = requiredId(draft)
    service.renameRecurringExpense(id, draft.name)
    service.setRecurringChargeDay(id, chargeDay(draft))
}

private fun saveIncome(service: LedgerService, draft: RecurringDraft, scale: Int) {
    when (draft.mode) {
        RecurringFormMode.ADD -> service.addIncomeSource(draft.name, minor(draft, scale), draft.fromMonth)
        RecurringFormMode.CHANGE -> service.changeRecurringIncome(requiredId(draft), minor(draft, scale), draft.fromMonth)
        RecurringFormMode.OVERRIDE -> service.overrideIncome(requiredId(draft), draft.fromMonth, minor(draft, scale))
        RecurringFormMode.EDIT -> service.renameIncomeSource(requiredId(draft), draft.name)
    }
}

private fun minor(draft: RecurringDraft, scale: Int): Long = MoneyRules.parseMinor(draft.amount, scale)

/** Blank means "no charge day"; the field only accepts digits, so toInt cannot overflow. */
private fun chargeDay(draft: RecurringDraft): Int? = draft.day.takeIf { it.isNotBlank() }?.toInt()

private fun requiredId(draft: RecurringDraft): String =
    draft.recurringExpenseId ?: error("Missing ${draft.subject.noun} ID; expected a selected record for mode ${draft.mode}")
