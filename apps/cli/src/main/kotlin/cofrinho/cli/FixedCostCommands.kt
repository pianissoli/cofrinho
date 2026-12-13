package cofrinho.cli

import cofrinho.finance.PaymentMethod

private const val FIXED_USAGE: String = "expected add, list, change, rename, day, delete, override, clear-override, stop, or undo-stop"

/** Handles `fixed` (alias `recurring`). Example: fixed add --name Rent --amount 2000 --day 1 --payment debit. */
internal fun runFixedCosts(ctx: CliContext) {
    val operation = ctx.args.next() ?: throw CliException("Missing fixed cost operation; $FIXED_USAGE")
    if (operation == "list") return listFixedCosts(ctx)
    ctx.requireEditable()
    ctx.saved(applyFixedOperation(ctx, operation))
}

private fun applyFixedOperation(ctx: CliContext, operation: String): String = when (operation) {
    "add" -> addFixedCost(ctx)
    "change" -> changeFixedCost(ctx)
    "rename" -> renameFixedCost(ctx)
    "day" -> setFixedCostDay(ctx)
    "delete" -> deleteFixedCost(ctx)
    "override" -> overrideFixedCost(ctx)
    "clear-override" -> clearFixedCostOverride(ctx)
    "stop", "archive" -> stopFixedCost(ctx)
    "undo-stop" -> undoFixedCostStop(ctx)
    else -> throw CliException("Unknown fixed cost operation '$operation'; $FIXED_USAGE")
}

private fun addFixedCost(ctx: CliContext): String {
    val args = ctx.args
    val name = args.require("--name")
    val amount = ctx.amount()
    val saved = ctx.service.addRecurringExpense(name, amount, args.month("--from"), args.payment() ?: PaymentMethod.CREDIT, args.day())
    return "Fixed cost added · ${saved.id}"
}

private fun changeFixedCost(ctx: CliContext): String {
    val id = fixedCostId(ctx)
    val amount = ctx.amount()
    ctx.service.changeRecurringExpense(id, amount, ctx.args.month("--from"), ctx.args.payment())
    return "Fixed cost changed · $id"
}

private fun renameFixedCost(ctx: CliContext): String {
    val id = fixedCostId(ctx)
    ctx.service.renameRecurringExpense(id, ctx.args.require("--name"))
    return "Fixed cost renamed · $id"
}

private fun setFixedCostDay(ctx: CliContext): String {
    val id = fixedCostId(ctx)
    ctx.service.setRecurringChargeDay(id, ctx.args.requireDay())
    return "Fixed cost day saved · $id"
}

private fun deleteFixedCost(ctx: CliContext): String {
    val id = fixedCostId(ctx)
    ctx.service.deleteRecurringExpense(id)
    return "Fixed cost deleted · $id"
}

private fun overrideFixedCost(ctx: CliContext): String {
    val id = fixedCostId(ctx)
    val month = ctx.args.month()
    ctx.service.overrideRecurringExpense(id, month, ctx.amount(allowZero = true))
    return "Fixed cost override saved for $month · $id"
}

private fun clearFixedCostOverride(ctx: CliContext): String {
    val id = fixedCostId(ctx)
    val month = ctx.args.month()
    ctx.service.clearRecurringExpenseOverride(id, month)
    return "Fixed cost override cleared for $month · $id"
}

private fun stopFixedCost(ctx: CliContext): String {
    val id = fixedCostId(ctx)
    val from = ctx.args.month("--from")
    ctx.service.stopRecurringExpense(id, from)
    return "Fixed cost stopped from $from · $id"
}

private fun undoFixedCostStop(ctx: CliContext): String {
    val id = fixedCostId(ctx)
    ctx.service.undoRecurringExpenseStop(id)
    return "Fixed cost stop undone · $id"
}

private fun listFixedCosts(ctx: CliContext) {
    val month = ctx.args.month()
    ctx.service.resolvedRecurringExpenses(month).forEach { cost ->
        val day = cost.chargeDay?.toString() ?: "-"
        val status = stopStatus(cost.isStopped, cost.stoppedFromMonth)
        ctx.out("${day.padStart(2)}  ${cost.name.padEnd(20)} ${ctx.money(cost.amountMinor).padStart(12)}  ${cost.paymentMethod.name.lowercase().padEnd(6)} ${status.padEnd(15)} ${cost.id}")
    }
}

private fun fixedCostId(ctx: CliContext): String = ctx.id("fixed cost", ctx.session.store.read().recurringExpenses.map { it.id })
