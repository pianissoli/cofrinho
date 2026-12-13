package cofrinho.cli

import cofrinho.cli.tui.CofrinhoTui
import cofrinho.cli.tui.TerminalKey
import cofrinho.finance.Expense
import cofrinho.finance.Ledger
import cofrinho.finance.LedgerService
import cofrinho.finance.PaymentMethod
import cofrinho.finance.RecurringExpense
import cofrinho.finance.RecurringExpenseSchedule
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CofrinhoTuiFlowsTest {
    @Test
    fun overviewShowsSpreadsheetLines() = withTemporaryDirectory("cofrinho-tui-sheet-") { directory ->
        val database = spreadsheetLedger(directory)
        val terminal = runTui(database, listOf(character('q')))
        val rows = terminal.frames.first().rows.values
        listOf("Income          5519.06", "Investing       1159.00 (21.00%)", "Fixed costs     3532.33", "Spendable       827.73", "Variable        0.00", "Available       827.73", "Status          OK")
            .forEach { expected -> assertTrue(rows.any { it.startsWith(expected) }, "$expected missing in $rows") }
    }

    @Test
    fun enterEditsSelectedExpenseWithPrefilledForm() = withTemporaryDirectory("cofrinho-tui-edit-") { directory ->
        val database = directory.resolve("ledger.sqlite")
        writeLedger(database, Ledger("ledger", "BRL", 2, expenses = listOf(Expense("e1", 1000L, "2026-11-03", PaymentMethod.CREDIT, "lunch"))))
        val keys = listOf(enter(), character('i')) + typed("25") + List(4) { tab() } + listOf(enter(), character('q'))
        val terminal = runTui(database, keys)
        val saved = JdbcLedgerStore(database).read().expenses.single()
        assertEquals(2500L, saved.amountMinor)
        assertEquals("lunch", saved.description)
        assertTrue(terminal.frames.any { it.contains("Edit expense") && it.contains("10.00") })
        assertTrue(terminal.frames.last().contains("Expense updated for 2026-11-03."))
    }

    @Test
    fun deleteExpenseAsksBeforeRemoving() = withTemporaryDirectory("cofrinho-tui-delete-") { directory ->
        val database = directory.resolve("ledger.sqlite")
        writeLedger(database, Ledger("ledger", "BRL", 2, expenses = listOf(Expense("e1", 1000L, "2026-11-03", PaymentMethod.CREDIT, "lunch"))))
        val terminal = runTui(database, listOf(character('d'), character('n'), character('d'), character('y'), character('q')))
        assertTrue(terminal.frames.any { it.contains("Delete expense 'lunch' 10.00") })
        assertTrue(terminal.frames.last().contains("Expense deleted"))
        assertTrue(JdbcLedgerStore(database).read().expenses.isEmpty())
    }

    @Test
    fun cancellingDeleteKeepsExpense() = withTemporaryDirectory("cofrinho-tui-delete-cancel-") { directory ->
        val database = directory.resolve("ledger.sqlite")
        writeLedger(database, Ledger("ledger", "BRL", 2, expenses = listOf(Expense("e1", 1000L, "2026-11-03", PaymentMethod.CREDIT))))
        runTui(database, listOf(character('d'), character('n'), character('q')))
        assertEquals(1, JdbcLedgerStore(database).read().expenses.size)
    }

    @Test
    fun addFixedCostWithChargeDay() = withTemporaryDirectory("cofrinho-tui-fixed-day-") { directory ->
        val database = directory.resolve("ledger.sqlite")
        writeLedger(database, Ledger("ledger", "BRL", 2))
        val keys = listOf(character('f'), character('a'), character('i')) + typed("gym") + listOf(tab(), character('i')) + typed("50") +
            listOf(tab(), character('i')) + typed("7") + List(3) { tab() } + listOf(enter(), character('q'))
        val terminal = runTui(database, keys)
        val ledger = JdbcLedgerStore(database).read()
        assertEquals("gym", ledger.recurringExpenses.single().name)
        assertEquals(7, ledger.recurringExpenses.single().chargeDay)
        assertEquals(5000L, ledger.recurringExpenseSchedules.single().amountMinor)
        assertTrue(terminal.frames.last().rows.getValue(6).startsWith(">  7 gym"))
    }

    @Test
    fun editFixedCostRenamesAndMovesChargeDay() = withTemporaryDirectory("cofrinho-tui-fixed-edit-") { directory ->
        val database = directory.resolve("ledger.sqlite")
        writeLedger(database, recurringLedger())
        val keys = listOf(character('r'), character('e'), character('i')) + List(4) { backspace() } + typed("Flat") +
            listOf(tab(), character('i')) + typed("5") + listOf(tab(), enter(), character('q'))
        runTui(database, keys)
        val rent = JdbcLedgerStore(database).read().recurringExpenses.single { it.id == "rent" }
        assertEquals("Flat", rent.name)
        assertEquals(5, rent.chargeDay)
    }

    @Test
    fun deleteFixedCostRequiresConfirmation() = withTemporaryDirectory("cofrinho-tui-fixed-delete-") { directory ->
        val database = directory.resolve("ledger.sqlite")
        writeLedger(database, recurringLedger())
        val terminal = runTui(database, listOf(character('r'), character('D'), character('n'), character('D'), character('y'), character('q')))
        assertTrue(terminal.frames.any { it.contains("Delete 'Rent' and its history?") })
        val ledger = JdbcLedgerStore(database).read()
        assertEquals(listOf("utilities"), ledger.recurringExpenses.map { it.id })
        assertTrue(ledger.recurringExpenseSchedules.none { it.recurringExpenseId == "rent" })
    }

    @Test
    fun incomeScreenAddsRenamesAndDeletes() = withTemporaryDirectory("cofrinho-tui-income-") { directory ->
        val database = directory.resolve("ledger.sqlite")
        writeLedger(database, Ledger("ledger", "BRL", 2))
        val add = listOf(character('i'), character('a'), character('i')) + typed("pay") + listOf(tab(), character('i')) + typed("3000") + List(2) { tab() } + listOf(enter())
        val rename = listOf(character('e'), character('i')) + List(3) { backspace() } + typed("job") + listOf(tab(), enter())
        val terminal = runTui(database, add + rename + listOf(character('q')))
        val ledger = JdbcLedgerStore(database).read()
        assertEquals("job", ledger.sources.single().name)
        assertEquals(300000L, ledger.schedules.single().amountMinor)
        assertTrue(terminal.frames.last().rows.getValue(6).contains("job") && terminal.frames.last().rows.getValue(6).contains("3000.00"))
        val deleted = runTui(database, listOf(character('i'), character('D'), character('y'), character('q')))
        assertTrue(deleted.frames.any { it.contains("Delete 'job' and its history?") })
        assertTrue(JdbcLedgerStore(database).read().sources.isEmpty())
    }

    @Test
    fun investingFormIsPrefilledAndSavesRate() = withTemporaryDirectory("cofrinho-tui-investing-") { directory ->
        val database = spreadsheetLedger(directory, rate = "10")
        val keys = listOf(character('v'), character('i')) + typed("21") + listOf(tab(), tab(), enter(), character('q'))
        val terminal = runTui(database, keys)
        assertTrue(terminal.frames.any { it.contains("Investing rate") && it.contains("10.00") })
        assertTrue(terminal.frames.last().rows.values.any { it.startsWith("Investing       1159.00 (21.00%)") })
        assertEquals(2100, JdbcLedgerStore(database).read().investmentSchedules.single { it.startsMonth == "2026-11" }.rateBasisPoints)
    }

    @Test
    fun monthKeysWorkOnIncomeAndEscapeReturnsToOverview() = withTemporaryDirectory("cofrinho-tui-income-nav-") { directory ->
        val database = directory.resolve("ledger.sqlite")
        writeLedger(database, Ledger("ledger", "BRL", 2))
        val terminal = runTui(database, listOf(character('i'), arrowRight(), pageDown(), escape(), character('q')))
        assertTrue(terminal.frames.any { it.contains("Income · 2026-12") })
        assertTrue(terminal.frames.any { it.contains("Income · 2027-01") })
        assertTrue(terminal.frames.last().contains("Cofrinho · 2027-01"))
    }

    @Test
    fun stoppedIncomeCannotBeChangedUntilUndone() = withTemporaryDirectory("cofrinho-tui-income-stop-") { directory ->
        val database = spreadsheetLedger(directory)
        val terminal = runTui(database, listOf(character('i'), character('s'), arrowRight(), character('c'), character('u'), character('q')))
        assertTrue(terminal.frames.any { it.contains("Stopped from 2026-11") || it.contains("Income stopped from 2026-11") })
        assertNull(JdbcLedgerStore(database).read().sources.single().stoppedFromMonth)
    }
}

private fun runTui(database: Path, keys: List<TerminalKey>): RecordingTerminal {
    val terminal = RecordingTerminal(keys)
    CofrinhoTui(database, { terminal }, MutableClock("2026-11-17"), FakeBackupPort()).run()
    return terminal
}

private fun recurringLedger(): Ledger = Ledger(
    "ledger", "BRL", 2,
    recurringExpenses = listOf(RecurringExpense("rent", "Rent"), RecurringExpense("utilities", "Utilities")),
    recurringExpenseSchedules = listOf(
        RecurringExpenseSchedule("rent-schedule", "rent", "2026-10", 10000),
        RecurringExpenseSchedule("utilities-schedule", "utilities", "2026-10", 2000),
    ),
)

/** Income 5519.06, investing [rate]% and 3532.33 of fixed costs, built through the real service. */
private fun spreadsheetLedger(directory: Path, rate: String = "21"): Path {
    val database = directory.resolve("ledger.sqlite")
    writeLedger(database, Ledger("ledger", "BRL", 2))
    val service = LedgerService(JdbcLedgerStore(database), MutableClock("2026-11-17"), DesktopIdentifiers)
    service.addIncomeSource("Salary", 551906, "2026-11")
    service.setInvestmentRate(cofrinho.finance.RateRules.parseBasisPoints(rate), "2026-11")
    listOf("Rent" to 200000L, "PC" to 18825L, "Condo" to 100000L, "Internet" to 31632L, "Laundry" to 2776L)
        .forEach { (name, amount) -> service.addRecurringExpense(name, amount, "2026-11") }
    return database
}
