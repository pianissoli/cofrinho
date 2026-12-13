package cofrinho.cli

import cofrinho.finance.BudgetSummary
import cofrinho.finance.RateRules
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val BUDGET_REPORT_VERSION: Int = 3

internal fun runBudget(ctx: CliContext) {
    ctx.args.requireWord("show")
    val month = ctx.args.month()
    val summary = ctx.service.summary(month)
    if (ctx.args.flag("--json")) return ctx.out(budgetJson(ctx, summary))
    printBudget(ctx, summary)
}

private fun printBudget(ctx: CliContext, summary: BudgetSummary) {
    val rate = RateRules.formatBasisPoints(summary.investmentRateBasisPoints)
    ctx.out("Budget for ${summary.month}")
    ctx.out("  income          ${ctx.money(summary.incomeMinor)}")
    ctx.out("  investing       ${ctx.money(summary.investedMinor)} ($rate%)")
    ctx.out("  fixed costs     ${ctx.money(summary.recurringMinor)}")
    ctx.out("  spendable       ${ctx.money(summary.spendableMinor)}")
    ctx.out("  variable        ${ctx.money(summary.spentMinor)}")
    ctx.out("  available       ${ctx.money(summary.availableMinor)}")
    ctx.out("  status          ${statusLabel(summary)}")
    ctx.out("  credit          ${ctx.money(summary.creditSpentMinor)}")
    ctx.out("  debit           ${ctx.money(summary.debitSpentMinor)}")
    summary.dailySpending.forEach { day -> ctx.out("  ${day.date} ${bar(day.amountMinor, summary.spentMinor)} ${ctx.money(day.amountMinor)}") }
}

private fun statusLabel(summary: BudgetSummary): String = when {
    summary.incomeMinor == 0L -> "No budget defined"
    summary.availableMinor < 0L -> "Overcommitted"
    else -> "OK"
}

private fun statusCode(summary: BudgetSummary): String = when {
    summary.incomeMinor == 0L -> "NO_BUDGET"
    summary.availableMinor < 0L -> "OVERCOMMITTED"
    else -> "OK"
}

private fun bar(value: Long, total: Long): String {
    if (value <= 0 || total <= 0) return ""
    return "#".repeat((value / total.toDouble() * 20).toInt().coerceIn(1, 20))
}

/** Keeps the version-2 keys (budget, spent, recurring, used, available, credit, debit, status) for CI scripts. */
private fun budgetJson(ctx: CliContext, summary: BudgetSummary): String = buildJsonObject {
    put("report_version", BUDGET_REPORT_VERSION)
    put("month", summary.month)
    put("budget", ctx.money(summary.incomeMinor))
    put("income", ctx.money(summary.incomeMinor))
    put("invested", ctx.money(summary.investedMinor))
    put("investment_rate", RateRules.formatBasisPoints(summary.investmentRateBasisPoints))
    put("spent", ctx.money(summary.spentMinor))
    put("recurring", ctx.money(summary.recurringMinor))
    put("spendable", ctx.money(summary.spendableMinor))
    put("used", ctx.money(summary.usedMinor))
    put("available", ctx.money(summary.availableMinor))
    put("credit", ctx.money(summary.creditSpentMinor))
    put("debit", ctx.money(summary.debitSpentMinor))
    put("status", statusCode(summary))
}.toString()

internal fun runInvesting(ctx: CliContext) {
    when (val operation = ctx.args.next()) {
        "show" -> showInvesting(ctx)
        "set" -> setInvesting(ctx)
        else -> throw CliException("Unknown investing operation '${operation.orEmpty()}'; expected set or show")
    }
}

private fun showInvesting(ctx: CliContext) {
    val month = ctx.args.month()
    val summary = ctx.service.summary(month)
    val rate = RateRules.formatBasisPoints(summary.investmentRateBasisPoints)
    ctx.out("Investing for $month: $rate% = ${ctx.money(summary.investedMinor)}")
}

private fun setInvesting(ctx: CliContext) {
    ctx.requireEditable()
    val rate = RateRules.parseBasisPoints(ctx.args.require("--rate"))
    val from = ctx.args.month("--from")
    ctx.service.setInvestmentRate(rate, from)
    ctx.saved("Investing rate set to ${RateRules.formatBasisPoints(rate)}% from $from")
}
