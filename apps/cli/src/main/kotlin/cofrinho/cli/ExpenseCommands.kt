package cofrinho.cli

import cofrinho.finance.MoneyRules
import cofrinho.finance.PaymentMethod

private const val EXPENSE_USAGE: String = "expected add, edit, delete, or list"

internal fun runExpense(ctx: CliContext) {
    val operation = ctx.args.next() ?: throw CliException("Missing expense operation; $EXPENSE_USAGE")
    if (operation == "list") return listExpenses(ctx)
    ctx.requireEditable()
    when (operation) {
        "add" -> addExpense(ctx)
        "edit" -> editExpense(ctx)
        "delete" -> deleteExpense(ctx)
        else -> throw CliException("Unknown expense operation '$operation'; $EXPENSE_USAGE")
    }
}

private fun addExpense(ctx: CliContext) {
    val args = ctx.args
    val saved = ctx.session.addExpense(ctx.amount(), args.option("--date"), args.payment() ?: PaymentMethod.CREDIT, args.option("--description"))
    saved.backupWarning?.let(ctx::reportBackupFailure)
    ctx.out("expense ${saved.value.id} · ${ctx.money(saved.value.amountMinor)}")
}

private fun editExpense(ctx: CliContext) {
    val args = ctx.args
    val id = expenseId(ctx)
    val amount = args.option("--amount")?.let { MoneyRules.parseMinor(it, ctx.scale) }
    val updated = ctx.service.editExpense(id, amount, args.option("--date"), args.payment(), args.option("--description"))
    ctx.saved("expense ${updated.id} · ${ctx.money(updated.amountMinor)}")
}

private fun deleteExpense(ctx: CliContext) {
    ctx.service.deleteExpense(expenseId(ctx))
    ctx.saved("Expense deleted")
}

private fun listExpenses(ctx: CliContext) {
    val month = ctx.args.month()
    ctx.session.monthExpenses(month).forEach { expense ->
        ctx.out("${expense.id} ${ctx.money(expense.amountMinor)} ${expense.occurredOn} ${expense.paymentMethod.name.lowercase()} ${expense.description.orEmpty()}")
    }
}

private fun expenseId(ctx: CliContext): String = ctx.id("expense", ctx.session.store.read().expenses.map { it.id })
