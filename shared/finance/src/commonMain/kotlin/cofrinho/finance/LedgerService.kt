package cofrinho.finance

/**
 * Every ledger mutation shared by the CLI, TUI, and Android app. Reads delegate to LedgerResolver.
 * Example: LedgerService(store, clock, ids).addRecurringExpense("Rent", 200_000, "2026-12", PaymentMethod.DEBIT, chargeDay = 1).
 */
class LedgerService(
    private val store: LedgerStore,
    private val clock: LedgerClock,
    private val ids: IdentifierSource,
) {
    fun summary(month: String): BudgetSummary = LedgerResolver.summary(store.read(), month)

    fun monthExpenses(month: String): List<Expense> {
        CalendarRules.requireMonth(month)
        return LedgerResolver.expensesForMonth(store.read(), month)
    }

    fun addExpense(amountMinor: Long, occurredOn: String? = null, method: PaymentMethod = PaymentMethod.CREDIT, description: String? = null): Expense {
        val date = occurredOn ?: clock.today()
        CalendarRules.requireDate(date)
        MoneyRules.requirePositive(amountMinor, "expense amount")
        val expense = Expense(ids.next(), amountMinor, date, method, description.clean())
        update { it.copy(expenses = it.expenses + expense) }
        return expense
    }

    fun editExpense(id: String, amountMinor: Long? = null, occurredOn: String? = null, method: PaymentMethod? = null, description: String? = null): Expense {
        val current = requireExpense(store.read(), id)
        val amount = amountMinor ?: current.amountMinor
        MoneyRules.requirePositive(amount, "expense amount")
        val date = occurredOn ?: current.occurredOn
        CalendarRules.requireDate(date)
        val updated = current.copy(amountMinor = amount, occurredOn = date, paymentMethod = method ?: current.paymentMethod, description = description.clean() ?: current.description)
        update { ledger -> ledger.copy(expenses = ledger.expenses.map { if (it.id == id) updated else it }) }
        return updated
    }

    fun deleteExpense(id: String) {
        requireExpense(store.read(), id)
        update { ledger -> ledger.copy(expenses = ledger.expenses.filterNot { it.id == id }) }
    }

    fun addRecurringExpense(name: String, amountMinor: Long, startsMonth: String, method: PaymentMethod = PaymentMethod.CREDIT, chargeDay: Int? = null): RecurringExpense {
        requireName(name, "fixed cost")
        CalendarRules.requireMonth(startsMonth)
        MoneyRules.requirePositive(amountMinor, "fixed cost amount")
        chargeDay?.let(CalendarRules::requireChargeDay)
        val recurring = RecurringExpense(ids.next(), name.trim(), chargeDay = chargeDay)
        val schedule = RecurringExpenseSchedule(ids.next(), recurring.id, startsMonth, amountMinor, method)
        update { it.copy(recurringExpenses = it.recurringExpenses + recurring, recurringExpenseSchedules = it.recurringExpenseSchedules + schedule) }
        return recurring
    }

    /** Sets a new amount (and optionally method) from startsMonth on; earlier months keep their amount. */
    fun changeRecurringExpense(id: String, amountMinor: Long, startsMonth: String, method: PaymentMethod? = null): RecurringExpenseSchedule {
        CalendarRules.requireMonth(startsMonth)
        MoneyRules.requirePositive(amountMinor, "fixed cost amount")
        val ledger = store.read()
        requireRecurringExpense(ledger, id)
        val selectedMethod = method ?: LedgerResolver.recurringSchedule(ledger, id, startsMonth)?.paymentMethod ?: PaymentMethod.CREDIT
        val schedule = RecurringExpenseSchedule(ids.next(), id, startsMonth, amountMinor, selectedMethod)
        update { current -> current.copy(recurringExpenseSchedules = current.recurringExpenseSchedules.filterNot { it.recurringExpenseId == id && it.startsMonth == startsMonth } + schedule) }
        return schedule
    }

    /** Renames a fixed cost in every month. Example: service.renameRecurringExpense(id, "Gym"). */
    fun renameRecurringExpense(id: String, name: String) {
        requireName(name, "fixed cost")
        updateRecurring(id) { it.copy(name = name.trim()) }
    }

    /** Sets or clears (null) the billing day. Example: service.setRecurringChargeDay(id, 5). */
    fun setRecurringChargeDay(id: String, chargeDay: Int?) {
        chargeDay?.let(CalendarRules::requireChargeDay)
        updateRecurring(id) { it.copy(chargeDay = chargeDay) }
    }

    /** Removes a fixed cost from every month, including its history; use stop to keep past months. */
    fun deleteRecurringExpense(id: String) {
        requireRecurringExpense(store.read(), id)
        update { ledger ->
            ledger.copy(
                recurringExpenses = ledger.recurringExpenses.filterNot { it.id == id },
                recurringExpenseSchedules = ledger.recurringExpenseSchedules.filterNot { it.recurringExpenseId == id },
                recurringExpenseOverrides = ledger.recurringExpenseOverrides.filterNot { it.recurringExpenseId == id },
            )
        }
    }

    fun overrideRecurringExpense(id: String, month: String, amountMinor: Long): RecurringExpenseOverride {
        CalendarRules.requireMonth(month)
        if (amountMinor < 0) throw FinanceException("Invalid fixed cost override '$amountMinor'; expected zero or positive minor units")
        val ledger = store.read()
        val recurring = requireRecurringExpense(ledger, id)
        if (recurring.stoppedFromMonth?.let { CalendarRules.compareMonths(month, it) >= 0 } == true) {
            throw FinanceException("Recurring expense '$id' is stopped from '${recurring.stoppedFromMonth}'; expected an active month for override '$month'. Undo the stop first.")
        }
        if (LedgerResolver.recurringSchedule(ledger, id, month) == null) {
            throw FinanceException("Invalid recurring expense override month '$month'; expected a month on or after the first schedule")
        }
        val override = RecurringExpenseOverride(ids.next(), id, month, amountMinor)
        update { current -> current.copy(recurringExpenseOverrides = current.recurringExpenseOverrides.filterNot { it.recurringExpenseId == id && it.budgetMonth == month } + override) }
        return override
    }

    fun clearRecurringExpenseOverride(id: String, month: String) {
        CalendarRules.requireMonth(month)
        requireRecurringExpense(store.read(), id)
        update { ledger -> ledger.copy(recurringExpenseOverrides = ledger.recurringExpenseOverrides.filterNot { it.recurringExpenseId == id && it.budgetMonth == month }) }
    }

    fun stopRecurringExpense(id: String, fromMonth: String) {
        CalendarRules.requireMonth(fromMonth)
        updateRecurring(id) { it.copy(stoppedFromMonth = fromMonth) }
    }

    /** Restores recurrence from its original stop month. Example: service.undoRecurringExpenseStop("rent"). */
    fun undoRecurringExpenseStop(id: String) {
        val recurring = requireRecurringExpense(store.read(), id)
        if (recurring.stoppedFromMonth == null) throw FinanceException("Recurring expense '$id' has no stop month; expected a stopped recurring expense")
        updateRecurring(id) { it.copy(stoppedFromMonth = null) }
    }

    fun resolvedRecurringExpenses(month: String): List<ResolvedRecurringExpense> {
        CalendarRules.requireMonth(month)
        return LedgerResolver.resolvedRecurringExpenses(store.read(), month)
    }

    fun addIncomeSource(name: String, amountMinor: Long, startsMonth: String): IncomeSource {
        requireName(name, "income source")
        CalendarRules.requireMonth(startsMonth)
        MoneyRules.requirePositive(amountMinor, "recurring income amount")
        val source = IncomeSource(ids.next(), name.trim())
        val schedule = IncomeSchedule(ids.next(), source.id, startsMonth, amountMinor)
        update { it.copy(sources = it.sources + source, schedules = it.schedules + schedule) }
        return source
    }

    fun changeRecurringIncome(sourceId: String, amountMinor: Long, startsMonth: String): IncomeSchedule {
        CalendarRules.requireMonth(startsMonth)
        MoneyRules.requirePositive(amountMinor, "recurring income amount")
        requireSource(store.read(), sourceId)
        val schedule = IncomeSchedule(ids.next(), sourceId, startsMonth, amountMinor)
        update { ledger -> ledger.copy(schedules = ledger.schedules.filterNot { it.sourceId == sourceId && it.startsMonth == startsMonth } + schedule) }
        return schedule
    }

    fun renameIncomeSource(sourceId: String, name: String) {
        requireName(name, "income source")
        updateSource(sourceId) { it.copy(name = name.trim()) }
    }

    /** Removes an income source from every month, including its history; use stop to keep past months. */
    fun deleteIncomeSource(sourceId: String) {
        requireSource(store.read(), sourceId)
        update { ledger ->
            ledger.copy(
                sources = ledger.sources.filterNot { it.id == sourceId },
                schedules = ledger.schedules.filterNot { it.sourceId == sourceId },
                overrides = ledger.overrides.filterNot { it.sourceId == sourceId },
            )
        }
    }

    fun overrideIncome(sourceId: String, month: String, amountMinor: Long): IncomeOverride {
        CalendarRules.requireMonth(month)
        if (amountMinor < 0) throw FinanceException("Invalid income override '$amountMinor'; expected zero or positive minor units")
        val ledger = store.read()
        requireSource(ledger, sourceId)
        if (LedgerResolver.incomeSchedule(ledger, sourceId, month) == null) {
            throw FinanceException("Invalid income override month '$month'; expected a month on or after the first schedule")
        }
        val override = IncomeOverride(ids.next(), sourceId, month, amountMinor)
        update { current -> current.copy(overrides = current.overrides.filterNot { it.sourceId == sourceId && it.budgetMonth == month } + override) }
        return override
    }

    fun clearIncomeOverride(sourceId: String, month: String) {
        CalendarRules.requireMonth(month)
        requireSource(store.read(), sourceId)
        update { ledger -> ledger.copy(overrides = ledger.overrides.filterNot { it.sourceId == sourceId && it.budgetMonth == month }) }
    }

    fun stopIncome(sourceId: String, fromMonth: String) {
        CalendarRules.requireMonth(fromMonth)
        updateSource(sourceId) { it.copy(stoppedFromMonth = fromMonth) }
    }

    fun undoIncomeStop(sourceId: String) {
        val ledger = store.read()
        requireSource(ledger, sourceId)
        if (ledger.sources.first { it.id == sourceId }.stoppedFromMonth == null) throw FinanceException("Income source '$sourceId' has no stop month; expected a stopped income source")
        updateSource(sourceId) { it.copy(stoppedFromMonth = null) }
    }

    fun resolvedIncome(month: String): List<ResolvedIncome> {
        CalendarRules.requireMonth(month)
        return LedgerResolver.resolvedIncome(store.read(), month)
    }

    /**
     * Sets the share of income invested from startsMonth on; 0 stops investing. Earlier months keep their rate.
     * Example: service.setInvestmentRate(RateRules.parseBasisPoints("21"), "2026-12").
     */
    fun setInvestmentRate(rateBasisPoints: Int, startsMonth: String): InvestmentSchedule {
        RateRules.requireRate(rateBasisPoints)
        CalendarRules.requireMonth(startsMonth)
        val schedule = InvestmentSchedule(ids.next(), startsMonth, rateBasisPoints)
        update { ledger -> ledger.copy(investmentSchedules = ledger.investmentSchedules.filterNot { it.startsMonth == startsMonth } + schedule) }
        return schedule
    }

    fun investmentRate(month: String): Int {
        CalendarRules.requireMonth(month)
        return LedgerResolver.investmentRate(store.read(), month)
    }

    private fun update(change: (Ledger) -> Ledger) {
        val current = store.read()
        if (current.revision == Long.MAX_VALUE) throw FinanceException("Revision '${current.revision}' cannot advance; expected a lower signed 64-bit revision")
        store.replace(change(current).copy(revision = current.revision + 1L))
    }

    private fun updateRecurring(id: String, change: (RecurringExpense) -> RecurringExpense) {
        requireRecurringExpense(store.read(), id)
        update { ledger -> ledger.copy(recurringExpenses = ledger.recurringExpenses.map { if (it.id == id) change(it) else it }) }
    }

    private fun updateSource(sourceId: String, change: (IncomeSource) -> IncomeSource) {
        requireSource(store.read(), sourceId)
        update { ledger -> ledger.copy(sources = ledger.sources.map { if (it.id == sourceId) change(it) else it }) }
    }

    private fun requireSource(ledger: Ledger, sourceId: String) {
        if (ledger.sources.none { it.id == sourceId }) throw FinanceException("Unknown income source '$sourceId'; expected a registered source ID")
    }

    private fun requireRecurringExpense(ledger: Ledger, id: String): RecurringExpense = ledger.recurringExpenses.find { it.id == id }
        ?: throw FinanceException("Unknown recurring expense '$id'; expected a registered recurring expense ID")

    private fun requireExpense(ledger: Ledger, id: String): Expense = ledger.expenses.find { it.id == id }
        ?: throw FinanceException("Unknown expense '$id'; expected an existing expense ID")

    private fun requireName(name: String, label: String) {
        if (name.trim().isEmpty()) throw FinanceException("Invalid $label '$name'; expected a nonempty name")
    }

    private fun String?.clean(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
}
