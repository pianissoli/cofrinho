package cofrinho.cli

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CofrinhoCliCommandsTest {
    /** Reproduces the user's spreadsheet: 5519.06 income, 21% invested, 3532.33 fixed, 827.73 left. */
    @Test
    fun budgetShowMatchesSpreadsheetScenario(): Unit = CliFixture().use { fixture ->
        fixture.loadSpreadsheet()
        val text = fixture.run("budget", "show", "--month", "2026-11").joinToString("\n")
        assertTrue(text.contains("income          5519.06"), text)
        assertTrue(text.contains("investing       1159.00 (21.00%)"), text)
        assertTrue(text.contains("fixed costs     3532.33"), text)
        assertTrue(text.contains("spendable       827.73"), text)
        assertTrue(text.contains("available       827.73"), text)
        assertTrue(text.contains("status          OK"), text)
    }

    @Test
    fun variableExpensesReduceAvailableAndJsonKeepsLegacyKeys(): Unit = CliFixture().use { fixture ->
        fixture.loadSpreadsheet()
        fixture.run("expense", "add", "--amount", "100.00", "--date", "2026-11-05", "--payment", "debit", "--description", "bar")
        val json = fixture.run("budget", "show", "--json").single()
        listOf(
            "\"report_version\":3", "\"budget\":\"5519.06\"", "\"income\":\"5519.06\"", "\"invested\":\"1159.00\"",
            "\"investment_rate\":\"21.00\"", "\"spent\":\"100.00\"", "\"recurring\":\"3532.33\"", "\"spendable\":\"827.73\"",
            "\"used\":\"3632.33\"", "\"available\":\"727.73\"", "\"debit\":\"100.00\"", "\"status\":\"OK\"",
        ).forEach { assertTrue(json.contains(it), "$it missing in $json") }
    }

    @Test
    fun statusReportsNoBudgetAndOvercommitted(): Unit = CliFixture().use { fixture ->
        assertTrue(fixture.run("budget", "show", "--json").single().contains("\"status\":\"NO_BUDGET\""))
        fixture.run("income", "add", "--name", "Salary", "--amount", "100")
        fixture.run("fixed", "add", "--name", "Rent", "--amount", "150")
        assertTrue(fixture.run("budget", "show", "--json").single().contains("\"status\":\"OVERCOMMITTED\""))
    }

    @Test
    fun monthAndFromDefaultToClockMonth(): Unit = CliFixture().use { fixture ->
        fixture.run("income", "add", "--name", "Salary", "--amount", "1000")
        fixture.run("fixed", "add", "--name", "Rent", "--amount", "400", "--day", "1")
        assertEquals("2026-11", fixture.store.read().schedules.single().startsMonth)
        assertTrue(fixture.run("budget", "show").first().contains("2026-11"))
        assertTrue(fixture.run("fixed", "list").single().contains("Rent"))
        assertTrue(fixture.run("income", "list").single().contains("Salary"))
        assertTrue(fixture.run("fixed", "list", "--month", "2026-10").single().contains("0.00"))
    }

    @Test
    fun idPrefixResolvesUniqueMatchesAndExplainsFailures() {
        val ids = listOf("abc1", "abc2", "xyz9")
        assertEquals("xyz9", IdPrefix.resolve("xy", ids, "fixed cost"))
        assertEquals("abc1", IdPrefix.resolve("abc1", ids, "fixed cost"))
        val ambiguous = assertFailsWith<CliException> { IdPrefix.resolve("abc", ids, "fixed cost") }
        assertTrue(ambiguous.message.orEmpty().contains("'abc'") && ambiguous.message.orEmpty().contains("2 candidates"))
        val unknown = assertFailsWith<CliException> { IdPrefix.resolve("q", ids, "fixed cost") }
        assertTrue(unknown.message.orEmpty().contains("'q'"))
        assertFailsWith<CliException> { IdPrefix.resolve("", ids, "fixed cost") }
    }

    @Test
    fun fixedCostLifecycleUsesIdPrefixes(): Unit = CliFixture().use { fixture ->
        fixture.run("recurring", "add", "--name", "Rent", "--amount", "2000", "--from", "2026-11", "--payment", "debit", "--day", "1")
        val id = fixture.store.read().recurringExpenses.single().id
        val prefix = id.take(6)
        assertTrue(fixture.run("fixed", "list", "--month", "2026-11").single().let { it.startsWith(" 1  Rent") && it.contains("debit") && it.endsWith(id) })
        fixture.run("fixed", "change", "--id", prefix, "--amount", "2100", "--from", "2026-12")
        fixture.run("fixed", "rename", "--id", prefix, "--name", "Flat")
        fixture.run("fixed", "day", "--id", prefix, "--day", "5")
        assertEquals(5, fixture.store.read().recurringExpenses.single().chargeDay)
        fixture.run("fixed", "day", "--id", prefix, "--day", "none")
        assertNull(fixture.store.read().recurringExpenses.single().chargeDay)
        fixture.run("fixed", "override", "--id", prefix, "--month", "2026-12", "--amount", "0")
        assertEquals(1, fixture.store.read().recurringExpenseOverrides.size)
        fixture.run("fixed", "clear-override", "--id", prefix, "--month", "2026-12")
        fixture.run("fixed", "stop", "--id", prefix, "--from", "2027-01")
        assertTrue(fixture.run("fixed", "list", "--month", "2027-01").single().contains("stopped 2027-01"))
        fixture.run("fixed", "undo-stop", "--id", prefix)
        fixture.run("fixed", "archive", "--id", prefix, "--from", "2027-02")
        fixture.run("fixed", "undo-stop", "--id", prefix)
        fixture.run("fixed", "delete", "--id", prefix)
        assertTrue(fixture.store.read().recurringExpenses.isEmpty())
        assertTrue(fixture.store.read().recurringExpenseSchedules.isEmpty())
    }

    @Test
    fun incomeLifecycleUsesIdPrefixes(): Unit = CliFixture().use { fixture ->
        fixture.run("income", "add", "--name", "Salary", "--amount", "5000", "--from", "2026-11")
        val id = fixture.store.read().sources.single().id
        val prefix = id.take(5)
        fixture.run("income", "change", "--id", prefix, "--amount", "5519.06", "--from", "2026-11")
        fixture.run("income", "rename", "--id", prefix, "--name", "Pay")
        val listed = fixture.run("income", "list", "--month", "2026-11").single()
        assertTrue(listed.startsWith("Pay") && listed.contains("5519.06") && listed.endsWith(id), listed)
        fixture.run("income", "override", "--id", prefix, "--month", "2026-12", "--amount", "100")
        fixture.run("income", "clear-override", "--id", prefix, "--month", "2026-12")
        fixture.run("income", "stop", "--id", prefix, "--from", "2027-01")
        assertTrue(fixture.run("income", "list", "--month", "2027-01").single().contains("stopped 2027-01"))
        fixture.run("income", "undo-stop", "--id", prefix)
        fixture.run("income", "delete", "--id", prefix)
        assertTrue(fixture.store.read().sources.isEmpty())
    }

    @Test
    fun investingSetKeepsEarlierMonthsAndShowReportsAmount(): Unit = CliFixture().use { fixture ->
        fixture.run("income", "add", "--name", "Salary", "--amount", "5519.06", "--from", "2026-01")
        fixture.run("investing", "set", "--rate", "21", "--from", "2026-11")
        fixture.run("investing", "set", "--rate", "10.5", "--from", "2027-01")
        assertEquals("Investing for 2026-11: 21.00% = 1159.00", fixture.run("investing", "show").single())
        assertEquals("Investing for 2026-10: 0.00% = 0.00", fixture.run("investing", "show", "--month", "2026-10").single())
        assertTrue(fixture.run("investing", "show", "--month", "2027-02").single().contains("10.50% = 579.50"))
        assertFailsWith<IllegalArgumentException> { fixture.run("investing", "set", "--rate", "abc") }
    }

    @Test
    fun expenseListEditAndDeleteAcceptPrefixes(): Unit = CliFixture().use { fixture ->
        fixture.run("expense", "add", "--amount", "42.90", "--description", "lunch")
        val id = fixture.store.read().expenses.single().id
        assertTrue(fixture.run("expense", "list").single().contains("42.90 2026-11-17"))
        fixture.run("expense", "edit", "--id", id.take(4), "--amount", "50")
        assertEquals(5000L, fixture.store.read().expenses.single().amountMinor)
        fixture.run("expense", "delete", "--id", id.take(4))
        assertTrue(fixture.store.read().expenses.isEmpty())
    }

    @Test
    fun invalidChargeDayNamesTheValue(): Unit = CliFixture().use { fixture ->
        val failure = assertFailsWith<RuntimeException> { fixture.run("fixed", "add", "--name", "Rent", "--amount", "10", "--day", "40") }
        assertTrue(failure.message.orEmpty().contains("40"))
        val text = assertFailsWith<CliException> { fixture.run("fixed", "add", "--name", "Rent", "--amount", "10", "--day", "abc") }
        assertTrue(text.message.orEmpty().contains("'abc'"))
    }
}

private class CliFixture : AutoCloseable {
    private val directory: Path = Files.createTempDirectory("cofrinho-cli-commands-")
    private val database: Path = directory.resolve("ledger.sqlite")
    private val lines: MutableList<String> = mutableListOf()
    private val cli: CofrinhoCli = CofrinhoCli(database, MutableClock("2026-11-17"), lines::add)
    val store: JdbcLedgerStore by lazy { JdbcLedgerStore(database) }

    init {
        cli.run(listOf("setup", "--currency", "BRL"))
        lines.clear()
    }

    /** Runs one command and returns only the lines it printed. */
    fun run(vararg words: String): List<String> {
        lines.clear()
        cli.run(words.toList())
        return lines.toList()
    }

    fun loadSpreadsheet() {
        run("income", "add", "--name", "Salary", "--amount", "5519.06", "--from", "2026-11")
        run("investing", "set", "--rate", "21", "--from", "2026-11")
        run("fixed", "add", "--name", "Rent", "--amount", "2000", "--day", "1", "--payment", "debit", "--from", "2026-11")
        run("fixed", "add", "--name", "PC", "--amount", "188.25", "--day", "5", "--payment", "credit", "--from", "2026-11")
        run("fixed", "add", "--name", "Condo", "--amount", "1000", "--day", "10", "--payment", "debit", "--from", "2026-11")
        run("fixed", "add", "--name", "Internet", "--amount", "316.32", "--day", "15", "--from", "2026-11")
        run("fixed", "add", "--name", "Laundry", "--amount", "27.76", "--from", "2026-11")
    }

    override fun close() {
        Files.walk(directory).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) } }
    }
}
