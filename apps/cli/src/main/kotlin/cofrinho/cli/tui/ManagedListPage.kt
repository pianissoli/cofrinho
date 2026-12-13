package cofrinho.cli.tui

import cofrinho.finance.LedgerService

/** The parts of a listed record that the shared list actions need. */
internal data class ItemInfo(val id: String, val name: String, val isStopped: Boolean, val stoppedFromMonth: String?)

/**
 * Shared behaviour of the fixed costs and income screens: one row per record for the selected month,
 * with add, change, edit, override, clear override, stop, undo stop and confirmed delete.
 */
internal abstract class ManagedListPage<T>(protected val shell: TuiShell, protected val router: TuiRouter) : TuiPage {
    private val cursor = ListCursor()
    protected abstract val subject: CostSubject
    protected abstract val title: String
    protected abstract val intro: String
    protected abstract val emptyText: String
    protected abstract val actionsLine: String
    protected abstract val moreActionsLine: String
    protected abstract fun items(): List<T>
    protected abstract fun drawRow(frame: TuiFrame, row: Int, item: T, selected: Boolean)
    protected abstract fun info(item: T): ItemInfo
    protected abstract fun draftFor(mode: RecurringFormMode, item: T?): RecurringDraft
    protected abstract fun stopItem(service: LedgerService, id: String, fromMonth: String)
    protected abstract fun undoStop(service: LedgerService, id: String)
    protected abstract fun clearOverride(service: LedgerService, id: String, month: String)
    protected abstract fun deleteItem(service: LedgerService, id: String)

    override fun render(frame: TuiFrame) {
        val items = items()
        val capacity = frame.listCapacity(6)
        val start = cursor.viewport(items.size, capacity)
        frame.line(2, "$title · ${shell.month}")
        frame.line(4, intro)
        if (items.isEmpty()) frame.line(6, emptyText)
        items.drop(start).take(capacity).forEachIndexed { index, item -> drawRow(frame, 6 + index, item, start + index == cursor.selected) }
        frame.actions(actionsLine)
        frame.line(frame.size.rows - 3, moreActionsLine)
        frame.feedback(shell.notice, shell.pending?.prompt)
        frame.footer("↑↓/jk select · ←→/hl month · Escape overview · q quit")
    }

    override fun handle(key: TerminalKey) {
        if (shell.consumeConfirmationKey(key)) return
        val items = items()
        when {
            key.isCharacter('q') -> router.quit()
            key.kind == TerminalKeyKind.ESCAPE -> router.show(router.overview)
            shell.shiftMonth(key) -> Unit
            cursor.move(key, items.size) -> Unit
            else -> handleAction(key, items.getOrNull(cursor.selected))
        }
    }

    private fun handleAction(key: TerminalKey, item: T?) {
        if (key.isCharacter('a')) return openDraft(draftFor(RecurringFormMode.ADD, null))
        val selected = item ?: return
        when {
            key.isCharacter('c') -> openActive(RecurringFormMode.CHANGE, selected)
            key.isCharacter('e') -> openDraft(draftFor(RecurringFormMode.EDIT, selected))
            key.isCharacter('o') -> openActive(RecurringFormMode.OVERRIDE, selected)
            key.isCharacter('x') -> clearSelectedOverride(info(selected))
            key.isCharacter('s') -> stopSelected(info(selected))
            key.isCharacter('u') -> undoSelectedStop(info(selected))
            key.isCharacter('d') -> confirmDelete(info(selected))
        }
    }

    private fun openDraft(draft: RecurringDraft) {
        if (!shell.editable()) return
        router.open(CostFormPage(shell, router, draft, this))
    }

    private fun openActive(mode: RecurringFormMode, item: T) {
        if (!shell.editable()) return
        val info = info(item)
        if (!info.isStopped) return openDraft(draftFor(mode, item))
        shell.notice = "Stopped from ${info.stoppedFromMonth}; press u to undo stop first; expected active expense."
    }

    private fun clearSelectedOverride(info: ItemInfo) {
        val month = shell.month.toString()
        val result = if (info.isStopped) "still stopped from ${info.stoppedFromMonth}; u undoes stop" else "scheduled amount restored"
        shell.mutate("Override cleared for $month; $result") { clearOverride(it, info.id, month) }
    }

    private fun stopSelected(info: ItemInfo) {
        if (info.isStopped) {
            shell.notice = "Already stopped from ${info.stoppedFromMonth}; press u to undo stop."
            return
        }
        val from = shell.month.toString()
        shell.mutate("${subject.label} stopped from $from") { stopItem(it, info.id, from) }
    }

    private fun undoSelectedStop(info: ItemInfo) {
        shell.mutate("Stop undone; recurrence restored from ${info.stoppedFromMonth}") { undoStop(it, info.id) }
    }

    private fun confirmDelete(info: ItemInfo) {
        if (!shell.editable()) return
        shell.pending = DeleteConfirmation("Delete '${info.name}' and its history? y confirm · n cancel") {
            shell.mutate("${subject.label} deleted") { deleteItem(it, info.id) }
        }
    }
}
