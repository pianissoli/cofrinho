package cofrinho.cli.tui

import cofrinho.finance.ResolvedRecurringExpense
import com.googlecode.lanterna.TerminalSize

/** Keeps lists and feedback in separate rows. Example: frame.field(4, "Amount", "10", true). */
internal class TuiFrame(private val terminal: TerminalPort, val size: TerminalSize) {
    fun line(row: Int, value: String, bold: Boolean = false) {
        if (row !in 0 until size.rows) return
        val width = size.columns.coerceAtLeast(1)
        terminal.write(0, row, value.take(width).padEnd(width, ' '), bold)
    }

    fun field(row: Int, label: String, value: String, focused: Boolean) {
        line(row, "${if (focused) ">" else " "} ${label.padEnd(13)} $value", focused)
    }

    fun button(row: Int, label: String, focused: Boolean) {
        line(row, "${if (focused) ">" else " "} [ $label ]", focused)
    }

    fun notice(message: String?) {
        if (message == null) return
        line(size.rows - 4, "Notice: $message")
    }

    fun listCapacity(firstRow: Int): Int = (size.rows - 5 - firstRow).coerceAtLeast(1)

    fun actions(value: String): Unit = line(size.rows - 5, value)

    fun footer(value: String): Unit = line(size.rows - 2, value)

    fun recurringRow(row: Int, expense: ResolvedRecurringExpense, amount: String, selected: Boolean) {
        val marker = if (selected) ">" else " "
        val stop = expense.stoppedFromMonth?.let { if (expense.isStopped) "stopped $it" else "stops $it" }.orEmpty()
        line(row, "$marker ${expense.name.padEnd(20)} ${amount.padStart(12)} ${expense.paymentMethod.name.lowercase()} $stop", selected)
    }

    fun recurringForm(draft: RecurringDraft) {
        line(2, when (draft.mode) { RecurringFormMode.ADD -> "New recurring expense"; RecurringFormMode.CHANGE -> "Change recurring expense"; RecurringFormMode.OVERRIDE -> "Override one month" })
        if (draft.mode == RecurringFormMode.ADD) field(4, "Name", draft.name, draft.focus == 0)
        field(5, "Amount", draft.amount, draft.focus == if (draft.mode == RecurringFormMode.ADD) 1 else 0)
        field(6, if (draft.mode == RecurringFormMode.OVERRIDE) "Budget month" else "Starting month", draft.fromMonth, draft.focus == if (draft.mode == RecurringFormMode.ADD) 2 else 1)
        if (draft.mode != RecurringFormMode.OVERRIDE) field(7, "Payment", draft.payment.name.lowercase(), draft.focus == if (draft.mode == RecurringFormMode.ADD) 3 else 2)
        button(9, "Save", draft.focus == draft.focusCount - 2)
        button(10, "Cancel", draft.focus == draft.focusCount - 1)
        line(12, if (draft.mode == RecurringFormMode.ADD) "Enter the monthly amount." else "Type to replace amount · Backspace to edit · Override 0 skips this month.")
        formHelp(draft.editing)
        if (draft.error != null) line(15, "Error: ${draft.error}")
    }

    fun expenseForm(draft: ExpenseDraft) {
        line(2, "New expense")
        field(4, "Amount", draft.amount, draft.focus == 0)
        field(5, "Description", draft.description, draft.focus == 1)
        field(6, "Date", draft.date, draft.focus == 2)
        field(7, "Payment", draft.payment.name.lowercase(), draft.focus == 3)
        button(9, "Save", draft.focus == 4)
        button(10, "Cancel", draft.focus == 5)
        line(12, "Default date is today at save; default payment is credit.")
        if (draft.confirmation) line(14, "Discard edited expense? Press y to discard or n to continue.")
        formHelp(draft.editing)
        if (draft.error != null) line(15, "Error: ${draft.error}")
    }

    private fun formHelp(editing: Boolean) {
        val help = if (editing) "EDIT · type text · Enter/Esc finish · Tab/↑↓ focus" else "NAV · jk/↑↓ focus · i/Enter edit · Tab next · Enter save · Esc cancel"
        footer(help)
    }
}
