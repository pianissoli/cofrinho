package cofrinho.cli.tui

import cofrinho.finance.PaymentMethod

/** Form for fixed costs, income sources and the investing rate; returns to [back] after saving or cancelling. */
internal class CostFormPage(
    private val shell: TuiShell,
    private val router: TuiRouter,
    private val draft: RecurringDraft,
    private val back: TuiPage,
) : TuiPage {
    override fun render(frame: TuiFrame): Unit = frame.costForm(draft)

    override fun handle(key: TerminalKey) {
        val field = draft.currentField
        val step = key.focusStep(draft.editing && field == DraftField.NAME)
        if (step != 0) return moveFocus(step)
        when {
            draft.editing && (key.kind == TerminalKeyKind.ESCAPE || key.kind == TerminalKeyKind.ENTER) -> draft.editing = false
            !draft.editing && field != null && field != DraftField.PAYMENT && (key.isCharacter('i') || key.kind == TerminalKeyKind.ENTER) -> draft.editing = true
            field == DraftField.PAYMENT && choosePayment(key) -> Unit
            key.kind == TerminalKeyKind.ESCAPE -> router.show(back)
            key.kind == TerminalKeyKind.ENTER && draft.focus == draft.saveFocus -> save()
            key.kind == TerminalKeyKind.ENTER && draft.focus == draft.cancelFocus -> router.show(back)
            key.kind == TerminalKeyKind.BACKSPACE && draft.editing -> draft.backspace()
            key.kind == TerminalKeyKind.CHARACTER && (draft.editing || field == DraftField.PAYMENT) -> draft.append(key.character ?: return, shell.scale)
        }
    }

    private fun moveFocus(step: Int) {
        draft.focus = (draft.focus + step + draft.focusCount) % draft.focusCount
        draft.editing = false
    }

    /** ←/h pick debit and →/l pick credit; returns whether the key was one of those. */
    private fun choosePayment(key: TerminalKey): Boolean {
        val debit = key.kind == TerminalKeyKind.LEFT || key.isCharacter('h')
        val credit = key.kind == TerminalKeyKind.RIGHT || key.isCharacter('l')
        if (debit) draft.selectPayment(PaymentMethod.DEBIT)
        if (credit) draft.selectPayment(PaymentMethod.CREDIT)
        return debit || credit
    }

    private fun save() {
        try {
            shell.notice = shell.backupNotice(saveCostDraft(shell, draft))
            router.show(back)
        } catch (error: Exception) {
            draft.error = error.message ?: "Invalid ${draft.subject.noun}"
        }
    }
}
