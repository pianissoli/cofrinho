package cofrinho.storage

import app.cash.sqldelight.db.SqlDriver
import cofrinho.finance.Expense
import cofrinho.finance.IncomeOverride
import cofrinho.finance.IncomeSchedule
import cofrinho.finance.IncomeSource
import cofrinho.finance.InvestmentSchedule
import cofrinho.finance.Ledger
import cofrinho.finance.LedgerStore
import cofrinho.finance.PaymentMethod
import cofrinho.finance.RecurringExpense
import cofrinho.finance.RecurringExpenseOverride
import cofrinho.finance.RecurringExpenseSchedule
import cofrinho.finance.TransferState
import cofrinho.storage.db.CofrinhoDatabase

/** SQLDelight-backed ledger store. Example: SqlDelightLedgerStore(driver).read(). */
class SqlDelightLedgerStore(driver: SqlDriver) : LedgerStore {
    private val database = CofrinhoDatabase(driver)
    private val queries = database.cofrinhoDatabaseQueries

    init {
        driver.execute(null, "PRAGMA foreign_keys = ON", 0)
        LedgerSchemaMigration.migrate(driver)
        queries.insertSchemaMarker()
        val generation = queries.selectSchemaMarker().executeAsOneOrNull()
        check(generation == LedgerSchema.generation.toLong()) { "Incompatible ledger schema generation '$generation'; expected ${LedgerSchema.generation}" }
    }

    override fun read(): Ledger {
        val metadata = queries.selectLedger().executeAsOneOrNull() ?: error("Ledger is not initialized; complete setup first")
        return Ledger(
            id = metadata.ledger_id,
            currencyCode = metadata.currency_code,
            currencyScale = metadata.currency_scale.toInt(),
            sources = readSources(),
            schedules = readSchedules(),
            overrides = readOverrides(),
            recurringExpenses = readRecurringExpenses(),
            recurringExpenseSchedules = readRecurringExpenseSchedules(),
            recurringExpenseOverrides = readRecurringExpenseOverrides(),
            expenses = readExpenses(),
            revision = metadata.revision,
            investmentSchedules = readInvestmentSchedules(),
        )
    }

    override fun replace(ledger: Ledger) {
        database.transaction { replaceRows(ledger) }
    }

    override fun replaceWithTransferState(ledger: Ledger, state: TransferState) {
        database.transaction {
            replaceRows(ledger)
            writeTransferStateRows(state)
        }
    }

    override fun replaceWithTransferStateAndReceipt(ledger: Ledger, state: TransferState, checkpointId: String, payloadDigest: String) {
        database.transaction {
            replaceRows(ledger)
            writeTransferStateRows(state)
            queries.insertTransferReceipt(checkpointId, payloadDigest)
        }
    }

    override fun readTransferState(): TransferState {
        val state = queries.selectTransferState().executeAsOneOrNull() ?: return TransferState()
        return TransferState(state.checkpoint_id, state.parent_checkpoint_id, state.payload_digest, state.revision, state.handed_off == 1L, state.staged_payload)
    }

    override fun writeTransferState(state: TransferState) {
        database.transaction { writeTransferStateRows(state) }
    }

    override fun readTransferReceipts(): Map<String, String> = queries.selectTransferReceipts().executeAsList().associate { it.checkpoint_id to it.payload_digest }

    override fun writeTransferReceipt(checkpointId: String, payloadDigest: String) {
        queries.insertTransferReceipt(checkpointId, payloadDigest)
    }

    private fun replaceRows(ledger: Ledger) {
        queries.deleteExpenses()
        queries.deleteInvestmentSchedules()
        queries.deleteRecurringExpenseOverrides()
        queries.deleteRecurringExpenseSchedules()
        queries.deleteRecurringExpenses()
        queries.deleteOverrides()
        queries.deleteSchedules()
        queries.deleteSources()
        queries.deleteLedgerMetadata()
        queries.insertLedger(ledger.id, ledger.currencyCode, ledger.currencyScale.toLong(), ledger.revision)
        ledger.sources.forEach { queries.insertSource(it.id, it.name, it.stoppedFromMonth) }
        ledger.schedules.forEach { queries.insertSchedule(it.id, it.sourceId, it.startsMonth, it.amountMinor) }
        ledger.overrides.forEach { queries.insertOverride(it.id, it.sourceId, it.budgetMonth, it.amountMinor) }
        ledger.recurringExpenses.forEach { queries.insertRecurringExpense(it.id, it.name, it.stoppedFromMonth, it.chargeDay?.toLong()) }
        ledger.recurringExpenseSchedules.forEach { schedule -> queries.insertRecurringExpenseSchedule(schedule.id, schedule.recurringExpenseId, schedule.startsMonth, schedule.amountMinor, schedule.paymentMethod.name) }
        ledger.recurringExpenseOverrides.forEach { override -> queries.insertRecurringExpenseOverride(override.id, override.recurringExpenseId, override.budgetMonth, override.amountMinor) }
        ledger.investmentSchedules.forEach { queries.insertInvestmentSchedule(it.id, it.startsMonth, it.rateBasisPoints.toLong()) }
        ledger.expenses.forEach { expense -> queries.insertExpense(expense.id, expense.amountMinor, expense.occurredOn, expense.paymentMethod.name, expense.description) }
    }

    private fun writeTransferStateRows(state: TransferState) {
        queries.deleteTransferState()
        queries.insertTransferState(state.checkpointId, state.parentCheckpointId, state.payloadDigest, state.revision, if (state.handedOff) 1L else 0L, state.stagedPayload)
    }

    private fun readSources(): List<IncomeSource> = queries.selectSources().executeAsList().map { IncomeSource(it.source_id, it.name, it.stopped_from_month) }

    private fun readSchedules(): List<IncomeSchedule> = queries.selectSchedules().executeAsList().map { IncomeSchedule(it.schedule_id, it.source_id, it.starts_month, it.amount_minor) }

    private fun readOverrides(): List<IncomeOverride> = queries.selectOverrides().executeAsList().map { IncomeOverride(it.override_id, it.source_id, it.budget_month, it.amount_minor) }

    private fun readRecurringExpenses(): List<RecurringExpense> = queries.selectRecurringExpenses().executeAsList().map { RecurringExpense(it.recurring_expense_id, it.name, it.stopped_from_month, it.charge_day?.toInt()) }

    private fun readInvestmentSchedules(): List<InvestmentSchedule> = queries.selectInvestmentSchedules().executeAsList().map { InvestmentSchedule(it.schedule_id, it.starts_month, it.rate_basis_points.toInt()) }

    private fun readRecurringExpenseSchedules(): List<RecurringExpenseSchedule> = queries.selectRecurringExpenseSchedules().executeAsList().map { RecurringExpenseSchedule(it.schedule_id, it.recurring_expense_id, it.starts_month, it.amount_minor, PaymentMethod.valueOf(it.payment_method)) }

    private fun readRecurringExpenseOverrides(): List<RecurringExpenseOverride> = queries.selectRecurringExpenseOverrides().executeAsList().map { RecurringExpenseOverride(it.override_id, it.recurring_expense_id, it.budget_month, it.amount_minor) }

    private fun readExpenses(): List<Expense> = queries.selectExpenses().executeAsList().map { Expense(it.expense_id, it.amount_minor, it.occurred_on, PaymentMethod.valueOf(it.payment_method), it.description) }
}
