package cofrinho.storage

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import cofrinho.finance.InvestmentSchedule
import cofrinho.finance.RecurringExpense
import kotlin.test.Test
import kotlin.test.assertEquals

class LedgerSchemaMigrationTest {
    /** A 0.1.6 database keeps its rows and gains charge days and investing. Example: generationThreeLedgerUpgradesInPlace(). */
    @Test
    fun generationThreeLedgerUpgradesInPlace() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            createGenerationThree(driver)
            val store = SqlDelightLedgerStore(driver)
            assertEquals(4L, LedgerSchemaMigration.currentGeneration(driver))
            val ledger = store.read()
            assertEquals(listOf(RecurringExpense("rent", "Rent")), ledger.recurringExpenses)
            assertEquals(7L, ledger.revision)
            val upgraded = ledger.copy(
                recurringExpenses = listOf(RecurringExpense("rent", "Rent", chargeDay = 1)),
                investmentSchedules = listOf(InvestmentSchedule("rate", "2026-12", 2_100)),
            )
            store.replace(upgraded)
            assertEquals(upgraded, store.read())
        } finally {
            driver.close()
        }
    }

    @Test
    fun currentGenerationIsUntouchedByMigration() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            cofrinho.storage.db.CofrinhoDatabase.Schema.create(driver)
            SqlDelightLedgerStore(driver)
            LedgerSchemaMigration.migrate(driver)
            assertEquals(4L, LedgerSchemaMigration.currentGeneration(driver))
        } finally {
            driver.close()
        }
    }

    private fun createGenerationThree(driver: JdbcSqliteDriver) {
        val ddl = javaClass.getResource("/generation3.sql")?.readText() ?: error("Missing test resource '/generation3.sql'; expected the frozen generation-3 schema")
        ddl.lines().filterNot { it.startsWith("--") }.joinToString("\n").split(";").map(String::trim).filter(String::isNotEmpty)
            .forEach { statement -> driver.execute(null, statement, 0) }
        listOf(
            "INSERT INTO schema_marker(marker_id, generation) VALUES (1, 3)",
            "INSERT INTO ledger_metadata(ledger_id, currency_code, currency_scale, revision) VALUES ('ledger', 'BRL', 2, 7)",
            "INSERT INTO recurring_expense(recurring_expense_id, name, stopped_from_month) VALUES ('rent', 'Rent', NULL)",
            "INSERT INTO recurring_expense_schedule VALUES ('s1', 'rent', '2026-11', 200000, 'DEBIT')",
        ).forEach { statement -> driver.execute(null, statement, 0) }
    }
}
