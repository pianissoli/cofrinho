package cofrinho.storage

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import cofrinho.storage.db.CofrinhoDatabase

/**
 * Upgrades an existing generation-3 ledger (releases up to 0.1.6) to generation 4 in place, so phone and
 * desktop users keep their data. Generation 4 adds fixed-cost charge days and investment rate schedules.
 * Example: LedgerSchemaMigration.migrate(driver) before reading the schema marker.
 */
object LedgerSchemaMigration {
    private val generation3To4: List<String> = listOf(
        "ALTER TABLE recurring_expense ADD COLUMN charge_day INTEGER CHECK(charge_day IS NULL OR charge_day BETWEEN 1 AND 31)",
        "CREATE TABLE investment_schedule (schedule_id TEXT NOT NULL PRIMARY KEY, starts_month TEXT NOT NULL UNIQUE, rate_basis_points INTEGER NOT NULL CHECK(rate_basis_points BETWEEN 0 AND 10000))",
        // The marker CHECK pins one generation, so the table is recreated instead of updated.
        "DROP TABLE schema_marker",
        "CREATE TABLE schema_marker (marker_id INTEGER NOT NULL PRIMARY KEY CHECK(marker_id = 1), generation INTEGER NOT NULL CHECK(generation = 4))",
        "INSERT INTO schema_marker(marker_id, generation) VALUES (1, 4)",
    )

    fun migrate(driver: SqlDriver) {
        if (currentGeneration(driver) != 3L) return
        try {
            CofrinhoDatabase(driver).transaction { generation3To4.forEach { statement -> driver.execute(null, statement, 0) } }
        } catch (error: Exception) {
            throw IllegalStateException("Ledger migration from generation 3 to 4 failed: ${error.message}; expected an intact generation-3 database", error)
        }
    }

    /** Returns the stored generation, or null for a database without a marker table or row. */
    fun currentGeneration(driver: SqlDriver): Long? {
        if (!hasMarkerTable(driver)) return null
        return driver.executeQuery(null, "SELECT generation FROM schema_marker WHERE marker_id = 1", { cursor ->
            QueryResult.Value(if (cursor.next().value) cursor.getLong(0) else null)
        }, 0).value
    }

    private fun hasMarkerTable(driver: SqlDriver): Boolean =
        driver.executeQuery(null, "SELECT count(*) FROM sqlite_master WHERE type = 'table' AND name = 'schema_marker'", { cursor ->
            QueryResult.Value(cursor.next().value && (cursor.getLong(0) ?: 0L) > 0L)
        }, 0).value
}
