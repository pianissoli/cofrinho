package cofrinho.cli.tui

import cofrinho.finance.LedgerService
import cofrinho.finance.ResolvedIncome

/** Income sources with their amount for the selected month. */
internal class IncomePage(shell: TuiShell, router: TuiRouter) : ManagedListPage<ResolvedIncome>(shell, router) {
    override val subject: CostSubject = CostSubject.INCOME
    override val title: String = "Income"
    override val intro: String = "Register once; each active month adds to Income."
    override val emptyText: String = "No income sources."
    override val actionsLine: String = "a add · c change · e rename · o override month · x clear override"
    override val moreActionsLine: String = "s stop from this month · u undo stop (restores original month) · D delete"

    override fun items(): List<ResolvedIncome> = shell.service.resolvedIncome(shell.month.toString())

    override fun drawRow(frame: TuiFrame, row: Int, item: ResolvedIncome, selected: Boolean) {
        frame.incomeRow(row, item, shell.money(item.amountMinor), selected)
    }

    override fun info(item: ResolvedIncome): ItemInfo = ItemInfo(item.id, item.name, item.isStopped, item.stoppedFromMonth)

    override fun draftFor(mode: RecurringFormMode, item: ResolvedIncome?): RecurringDraft {
        val month = shell.month.toString()
        if (item == null) return RecurringDraft(mode, null, month, subject = subject)
        return when (mode) {
            RecurringFormMode.CHANGE -> RecurringDraft(mode, item.id, month, item.amountMinor.takeIf { it > 0 }?.let(shell::money).orEmpty(), subject = subject)
            RecurringFormMode.EDIT -> RecurringDraft(mode, item.id, month, subject = subject, initialValues = mapOf(DraftField.NAME to item.name))
            else -> RecurringDraft(mode, item.id, month, shell.money(item.amountMinor), subject = subject)
        }
    }

    override fun stopItem(service: LedgerService, id: String, fromMonth: String): Unit = service.stopIncome(id, fromMonth)
    override fun undoStop(service: LedgerService, id: String): Unit = service.undoIncomeStop(id)
    override fun clearOverride(service: LedgerService, id: String, month: String): Unit = service.clearIncomeOverride(id, month)
    override fun deleteItem(service: LedgerService, id: String): Unit = service.deleteIncomeSource(id)
}
