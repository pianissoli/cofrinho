package cofrinho.cli.tui

import cofrinho.finance.LedgerService
import cofrinho.finance.ResolvedRecurringExpense

/** Fixed costs for the selected month, sorted by charge day. */
internal class FixedCostsPage(shell: TuiShell, router: TuiRouter) : ManagedListPage<ResolvedRecurringExpense>(shell, router) {
    override val subject: CostSubject = CostSubject.FIXED_COST
    override val title: String = "Fixed costs"
    override val intro: String = "Register once; each active month reduces Spendable. Day is when it is charged."
    override val emptyText: String = "No fixed costs."
    override val actionsLine: String = "a add · c change · e edit name/day · o override month · x clear override"
    override val moreActionsLine: String = "s stop from this month · u undo stop (restores original month) · D delete"

    override fun items(): List<ResolvedRecurringExpense> = shell.service.resolvedRecurringExpenses(shell.month.toString())

    override fun drawRow(frame: TuiFrame, row: Int, item: ResolvedRecurringExpense, selected: Boolean) {
        frame.fixedCostRow(row, item, shell.money(item.amountMinor), selected)
    }

    override fun info(item: ResolvedRecurringExpense): ItemInfo = ItemInfo(item.id, item.name, item.isStopped, item.stoppedFromMonth)

    override fun draftFor(mode: RecurringFormMode, item: ResolvedRecurringExpense?): RecurringDraft {
        val month = shell.month.toString()
        if (item == null) return RecurringDraft(mode, null, month)
        return when (mode) {
            RecurringFormMode.CHANGE -> RecurringDraft(mode, item.id, month, item.amountMinor.takeIf { it > 0 }?.let(shell::money).orEmpty(), item.paymentMethod)
            RecurringFormMode.EDIT -> RecurringDraft(mode, item.id, month, initialValues = mapOf(DraftField.NAME to item.name, DraftField.DAY to item.chargeDay?.toString().orEmpty()))
            else -> RecurringDraft(mode, item.id, month, shell.money(item.amountMinor))
        }
    }

    override fun stopItem(service: LedgerService, id: String, fromMonth: String): Unit = service.stopRecurringExpense(id, fromMonth)
    override fun undoStop(service: LedgerService, id: String): Unit = service.undoRecurringExpenseStop(id)
    override fun clearOverride(service: LedgerService, id: String, month: String): Unit = service.clearRecurringExpenseOverride(id, month)
    override fun deleteItem(service: LedgerService, id: String): Unit = service.deleteRecurringExpense(id)
}
