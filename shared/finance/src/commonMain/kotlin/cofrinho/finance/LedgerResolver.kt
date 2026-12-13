package cofrinho.finance

/**
 * Pure month resolution over a ledger snapshot: the single place that decides which schedule,
 * override, or stop applies in a month. Example: LedgerResolver.summary(ledger, "2026-12").
 */
object LedgerResolver {
    fun summary(ledger: Ledger, month: String): BudgetSummary {
        CalendarRules.requireMonth(month)
        val recorded = expensesForMonth(ledger, month)
        val income = sumAmounts(resolvedIncome(ledger, month).map { it.amountMinor })
        val rate = investmentRate(ledger, month)
        return BudgetSummary(
            month = month,
            incomeMinor = income,
            spentMinor = sumAmounts(recorded.map { it.amountMinor }),
            recurringMinor = sumAmounts(resolvedRecurringExpenses(ledger, month).map { it.amountMinor }),
            dailySpending = dailySpending(recorded),
            creditSpentMinor = sumByMethod(recorded, PaymentMethod.CREDIT),
            debitSpentMinor = sumByMethod(recorded, PaymentMethod.DEBIT),
            investedMinor = RateRules.shareOf(income, rate),
            investmentRateBasisPoints = rate,
        )
    }

    /** Income sources with the amount that applies in month; stopped sources resolve to zero. */
    fun resolvedIncome(ledger: Ledger, month: String): List<ResolvedIncome> = ledger.sources.map { source ->
        ResolvedIncome(source.id, source.name, month, resolveSourceAmount(ledger, source, month), source.stoppedFromMonth)
    }

    /** Fixed costs for month ordered by charge day (costs without a day last), then by name. */
    fun resolvedRecurringExpenses(ledger: Ledger, month: String): List<ResolvedRecurringExpense> = ledger.recurringExpenses
        .map { expense -> resolveRecurring(ledger, expense, month) }
        .sortedWith(compareBy<ResolvedRecurringExpense>({ it.chargeDay ?: Int.MAX_VALUE }, { it.name.lowercase() }, { it.id }))

    fun investmentRate(ledger: Ledger, month: String): Int = ledger.investmentSchedules
        .filter { CalendarRules.compareMonths(it.startsMonth, month) <= 0 }
        .maxByOrNull { it.startsMonth }?.rateBasisPoints ?: 0

    fun incomeSchedule(ledger: Ledger, sourceId: String, month: String): IncomeSchedule? = ledger.schedules
        .filter { it.sourceId == sourceId && CalendarRules.compareMonths(it.startsMonth, month) <= 0 }
        .maxByOrNull { it.startsMonth }

    fun recurringSchedule(ledger: Ledger, id: String, month: String): RecurringExpenseSchedule? = ledger.recurringExpenseSchedules
        .filter { it.recurringExpenseId == id && CalendarRules.compareMonths(it.startsMonth, month) <= 0 }
        .maxByOrNull { it.startsMonth }

    fun expensesForMonth(ledger: Ledger, month: String): List<Expense> = ledger.expenses
        .filter { CalendarRules.monthOf(it.occurredOn) == month }
        .sortedWith(compareBy<Expense>({ it.occurredOn }, { it.id }))

    fun sumAmounts(amounts: List<Long>): Long = amounts.fold(0L) { total, amount ->
        if (amount > 0 && total > Long.MAX_VALUE - amount) throw FinanceException("Amount overflow '$total + $amount'; expected signed 64-bit minor units")
        total + amount
    }

    private fun resolveSourceAmount(ledger: Ledger, source: IncomeSource, month: String): Long {
        if (isStoppedIn(source.stoppedFromMonth, month)) return 0
        val schedule = incomeSchedule(ledger, source.id, month) ?: return 0
        val override = ledger.overrides.find { it.sourceId == source.id && it.budgetMonth == month }
        return override?.amountMinor ?: schedule.amountMinor
    }

    private fun resolveRecurring(ledger: Ledger, expense: RecurringExpense, month: String): ResolvedRecurringExpense {
        val schedule = recurringSchedule(ledger, expense.id, month)
        val method = schedule?.paymentMethod ?: PaymentMethod.CREDIT
        val amount = resolveRecurringAmount(ledger, expense, schedule, month)
        return ResolvedRecurringExpense(expense.id, expense.name, month, amount, method, expense.stoppedFromMonth, expense.chargeDay)
    }

    private fun resolveRecurringAmount(ledger: Ledger, expense: RecurringExpense, schedule: RecurringExpenseSchedule?, month: String): Long {
        if (schedule == null || isStoppedIn(expense.stoppedFromMonth, month)) return 0
        val override = ledger.recurringExpenseOverrides.find { it.recurringExpenseId == expense.id && it.budgetMonth == month }
        return override?.amountMinor ?: schedule.amountMinor
    }

    private fun isStoppedIn(stoppedFromMonth: String?, month: String): Boolean =
        stoppedFromMonth != null && CalendarRules.compareMonths(month, stoppedFromMonth) >= 0

    private fun sumByMethod(expenses: List<Expense>, method: PaymentMethod): Long =
        sumAmounts(expenses.filter { it.paymentMethod == method }.map { it.amountMinor })

    private fun dailySpending(expenses: List<Expense>): List<DailySpending> = expenses
        .groupBy { it.occurredOn }.toSortedMap()
        .map { (date, entries) -> DailySpending(date, sumAmounts(entries.map { it.amountMinor })) }
}
