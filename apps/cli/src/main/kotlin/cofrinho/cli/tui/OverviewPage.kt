package cofrinho.cli.tui

import cofrinho.finance.BudgetSummary
import cofrinho.finance.Expense
import cofrinho.finance.RateRules

/** Monthly spreadsheet view (income to available) above the list of variable expenses. */
internal class OverviewPage(private val shell: TuiShell, private val router: TuiRouter) : TuiPage {
    private val cursor = ListCursor()

    override fun render(frame: TuiFrame) {
        val summary = shell.service.summary(shell.month.toString())
        val expenses = shell.session.monthExpenses(summary.month)
        val capacity = frame.listCapacity(LIST_FIRST_ROW)
        val start = cursor.viewport(expenses.size, capacity)
        frame.line(1, "Cofrinho · ${summary.month}")
        renderSummary(frame, summary)
        val shown = if (expenses.isEmpty()) "0" else "${start + 1}-${minOf(start + capacity, expenses.size)}"
        frame.line(11, "Variable expenses ($shown/${expenses.size})")
        if (expenses.isEmpty()) frame.line(LIST_FIRST_ROW, "No expenses in this month.")
        expenses.drop(start).take(capacity).forEachIndexed { index, expense -> renderExpenseRow(frame, LIST_FIRST_ROW + index, expense, start + index == cursor.selected) }
        frame.actions("n new · e/Enter edit · d delete · r fixed costs · i income · v investing rate")
        frame.feedback(shell.notice, shell.pending?.prompt)
        frame.footer("↑↓/jk select · ←→/hl month · PgUp/PgDown month · q quit")
    }

    private fun renderSummary(frame: TuiFrame, summary: BudgetSummary) {
        val rate = RateRules.formatBasisPoints(summary.investmentRateBasisPoints)
        frame.line(3, "Income          ${shell.money(summary.incomeMinor)}")
        frame.line(4, "Investing       ${shell.money(summary.investedMinor)} ($rate%)")
        frame.line(5, "Fixed costs     ${shell.money(summary.recurringMinor)}  ${bar(summary.recurringMinor, summary.incomeMinor)}")
        frame.line(6, "Spendable       ${shell.money(summary.spendableMinor)}")
        frame.line(7, "Variable        ${shell.money(summary.spentMinor)}  ${bar(summary.spentMinor, summary.incomeMinor)}")
        frame.line(8, "Available       ${shell.money(summary.availableMinor)}")
        frame.line(9, "Status          ${status(summary)}")
    }

    private fun renderExpenseRow(frame: TuiFrame, row: Int, expense: Expense, selected: Boolean) {
        val marker = if (selected) ">" else " "
        val method = expense.paymentMethod.name.lowercase().padEnd(6)
        frame.line(row, "$marker ${expense.occurredOn.padEnd(10)} ${shell.money(expense.amountMinor).padStart(12)} $method ${expense.description.orEmpty()}", selected)
    }

    override fun handle(key: TerminalKey) {
        if (shell.consumeConfirmationKey(key)) return
        val expenses = shell.session.monthExpenses(shell.month.toString())
        val selected = expenses.getOrNull(cursor.selected)
        when {
            key.isCharacter('q') -> router.quit()
            key.isCharacter('n') -> openExpenseForm(null)
            key.isCharacter('r') || key.isCharacter('f') -> router.open(router.fixedCosts)
            key.isCharacter('i') -> router.open(router.income)
            key.isCharacter('v') -> openInvestingForm()
            key.isCharacter('e') || key.kind == TerminalKeyKind.ENTER -> editOrExplain(selected)
            key.isCharacter('d') -> selected?.let(::confirmDelete)
            shell.shiftMonth(key) -> Unit
            else -> cursor.move(key, expenses.size)
        }
    }

    private fun editOrExplain(selected: Expense?) {
        if (selected == null) shell.notice = "No expense selected; press n to record a new expense."
        else openExpenseForm(selected)
    }

    private fun openExpenseForm(existing: Expense?) {
        if (!shell.editable()) return
        router.open(ExpenseFormPage(shell, router, ExpenseDraft(shell.clock.today(), existing, shell.scale)))
    }

    private fun openInvestingForm() {
        if (!shell.editable()) return
        val month = shell.month.toString()
        val current = RateRules.formatBasisPoints(shell.service.investmentRate(month))
        val draft = RecurringDraft(RecurringFormMode.ADD, null, month, subject = CostSubject.INVESTING, initialValues = mapOf(DraftField.RATE to current))
        router.open(CostFormPage(shell, router, draft, this))
    }

    private fun confirmDelete(expense: Expense) {
        if (!shell.editable()) return
        val label = expense.description?.let { "'$it' " }.orEmpty()
        shell.pending = DeleteConfirmation("Delete expense $label${shell.money(expense.amountMinor)} on ${expense.occurredOn}? y confirm · n cancel") {
            shell.mutate("Expense deleted") { it.deleteExpense(expense.id) }
        }
    }

    private fun status(summary: BudgetSummary): String = when {
        summary.incomeMinor == 0L -> "No budget defined"
        summary.availableMinor < 0L -> "Overcommitted"
        else -> "OK"
    }

    private fun bar(value: Long, total: Long): String {
        if (value <= 0 || total <= 0) return ""
        return "[" + "#".repeat((value.toDouble() / total * 20).toInt().coerceIn(1, 20)) + "]"
    }

    private companion object {
        const val LIST_FIRST_ROW: Int = 13
    }
}
