package cofrinho.cli

private const val INCOME_USAGE: String = "expected add, list, change, rename, delete, override, clear-override, stop, or undo-stop"

/** Handles `income`. Example: income add --name Salary --amount 5519.06 --from 2026-11. */
internal fun runIncome(ctx: CliContext) {
    val operation = ctx.args.next() ?: throw CliException("Missing income operation; $INCOME_USAGE")
    if (operation == "list") return listIncome(ctx)
    ctx.requireEditable()
    ctx.saved(applyIncomeOperation(ctx, operation))
}

private fun applyIncomeOperation(ctx: CliContext, operation: String): String = when (operation) {
    "add" -> addIncome(ctx)
    "change" -> changeIncome(ctx)
    "rename" -> renameIncome(ctx)
    "delete" -> deleteIncome(ctx)
    "override" -> overrideIncome(ctx)
    "clear-override" -> clearIncomeOverride(ctx)
    "stop", "archive" -> stopIncome(ctx)
    "undo-stop" -> undoIncomeStop(ctx)
    else -> throw CliException("Unknown income operation '$operation'; $INCOME_USAGE")
}

private fun addIncome(ctx: CliContext): String {
    val name = ctx.args.require("--name")
    val amount = ctx.amount()
    val saved = ctx.service.addIncomeSource(name, amount, ctx.args.month("--from"))
    return "Income added · ${saved.id}"
}

private fun changeIncome(ctx: CliContext): String {
    val id = incomeId(ctx)
    val amount = ctx.amount()
    ctx.service.changeRecurringIncome(id, amount, ctx.args.month("--from"))
    return "Income changed · $id"
}

private fun renameIncome(ctx: CliContext): String {
    val id = incomeId(ctx)
    ctx.service.renameIncomeSource(id, ctx.args.require("--name"))
    return "Income renamed · $id"
}

private fun deleteIncome(ctx: CliContext): String {
    val id = incomeId(ctx)
    ctx.service.deleteIncomeSource(id)
    return "Income deleted · $id"
}

private fun overrideIncome(ctx: CliContext): String {
    val id = incomeId(ctx)
    val month = ctx.args.month()
    ctx.service.overrideIncome(id, month, ctx.amount(allowZero = true))
    return "Income override saved for $month · $id"
}

private fun clearIncomeOverride(ctx: CliContext): String {
    val id = incomeId(ctx)
    val month = ctx.args.month()
    ctx.service.clearIncomeOverride(id, month)
    return "Income override cleared for $month · $id"
}

private fun stopIncome(ctx: CliContext): String {
    val id = incomeId(ctx)
    val from = ctx.args.month("--from")
    ctx.service.stopIncome(id, from)
    return "Income stopped from $from · $id"
}

private fun undoIncomeStop(ctx: CliContext): String {
    val id = incomeId(ctx)
    ctx.service.undoIncomeStop(id)
    return "Income stop undone · $id"
}

private fun listIncome(ctx: CliContext) {
    val month = ctx.args.month()
    ctx.service.resolvedIncome(month).forEach { source ->
        val status = stopStatus(source.isStopped, source.stoppedFromMonth)
        ctx.out("${source.name.padEnd(20)} ${ctx.money(source.amountMinor).padStart(12)}  ${status.padEnd(15)} ${source.id}")
    }
}

private fun incomeId(ctx: CliContext): String = ctx.id("income source", ctx.session.store.read().sources.map { it.id })
