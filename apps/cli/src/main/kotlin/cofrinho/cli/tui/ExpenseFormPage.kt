package cofrinho.cli.tui

import cofrinho.finance.CalendarRules
import cofrinho.finance.MoneyRules
import cofrinho.finance.PaymentMethod
import java.time.YearMonth

/** New or edited variable expense; returns to the overview. */
internal class ExpenseFormPage(private val shell: TuiShell, private val router: TuiRouter, private val draft: ExpenseDraft) : TuiPage {
    override fun render(frame: TuiFrame): Unit = frame.expenseForm(draft)

    override fun handle(key: TerminalKey) {
        if (draft.confirmation) return handleDiscardConfirmation(key)
        val step = key.focusStep(draft.editing && draft.focus == 1)
        if (step != 0) {
            draft.focus = (draft.focus + step + FOCUS_COUNT) % FOCUS_COUNT
            draft.editing = false
            return
        }
        when {
            draft.editing && (key.kind == TerminalKeyKind.ESCAPE || key.kind == TerminalKeyKind.ENTER) -> draft.editing = false
            !draft.editing && draft.focus < 3 && (key.isCharacter('i') || key.kind == TerminalKeyKind.ENTER) -> draft.editing = true
            draft.focus == 3 && choosePayment(key) -> Unit
            key.kind == TerminalKeyKind.ESCAPE -> requestDiscard()
            key.kind == TerminalKeyKind.ENTER && draft.focus == 4 -> save()
            key.kind == TerminalKeyKind.ENTER && draft.focus == 5 -> requestDiscard()
            key.kind == TerminalKeyKind.BACKSPACE && draft.editing -> draft.backspace()
            key.kind == TerminalKeyKind.CHARACTER && (draft.editing || draft.focus == 3) -> draft.append(key.character ?: return, shell.scale)
        }
    }

    private fun choosePayment(key: TerminalKey): Boolean {
        val debit = key.kind == TerminalKeyKind.LEFT || key.isCharacter('h')
        val credit = key.kind == TerminalKeyKind.RIGHT || key.isCharacter('l')
        if (debit) draft.changePayment(PaymentMethod.DEBIT)
        if (credit) draft.changePayment(PaymentMethod.CREDIT)
        return debit || credit
    }

    private fun requestDiscard() {
        if (!draft.dirty) router.show(router.overview) else draft.confirmation = true
    }

    private fun handleDiscardConfirmation(key: TerminalKey) {
        if (key.isCharacter('y')) router.show(router.overview)
        if (key.isCharacter('n') || key.kind == TerminalKeyKind.ESCAPE) draft.confirmation = false
    }

    private fun save() {
        try {
            val amount = runCatching { MoneyRules.parseMinor(draft.amount, shell.scale) }.getOrElse { draft.focus = 0; throw it }
            MoneyRules.requirePositive(amount, "expense amount")
            val date = if (draft.dateTouched) draft.date else shell.clock.today()
            runCatching { CalendarRules.requireDate(date) }.onFailure { draft.focus = 2 }.getOrThrow()
            shell.notice = persist(amount, date)
            shell.month = YearMonth.parse(date.substring(0, 7))
            router.show(router.overview)
        } catch (error: Exception) {
            draft.error = error.message ?: "Invalid expense"
            if (draft.amount.isBlank()) draft.focus = 0
        }
    }

    /** Adds or updates the expense and returns the notice to show. */
    private fun persist(amount: Long, date: String): String {
        val id = draft.expenseId
        if (id != null) return updateExisting(id, amount, date)
        val saved = shell.session.addExpense(amount, date, draft.payment, draft.description)
        return saved.backupWarning?.let { "Expense saved; backup warning: $it" } ?: "Expense saved for $date."
    }

    private fun updateExisting(id: String, amount: Long, date: String): String {
        shell.session.requireEditable()
        shell.service.editExpense(id, amount, date, draft.payment, draft.description)
        return shell.backupNotice("Expense updated for $date.")
    }

    private companion object {
        const val FOCUS_COUNT: Int = 6
    }
}
