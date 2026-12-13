package cofrinho.finance

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private class SheetStore(private var ledger: Ledger) : LedgerStore {
    override fun read(): Ledger = ledger
    override fun replace(ledger: Ledger) { this.ledger = ledger }
}

private class SheetClock : LedgerClock {
    override fun today(): String = "2026-12-12"
    override fun nowUtc(): String = "2026-12-12T12:00:00Z"
}

private class SequentialIds : IdentifierSource {
    private var next = 0
    override fun next(): String = "id-${++next}"
}

/** Mirrors the user's cash-flow.ods: income - income x rate - fixed costs = spendable on variable expenses. */
class CashFlowSheetTest {
    private fun sheetService(): Pair<LedgerService, SheetStore> {
        val store = SheetStore(Ledger("ledger", "BRL", 2))
        val service = LedgerService(store, SheetClock(), SequentialIds())
        service.addIncomeSource("Salary", 551_906, "2026-12")
        service.setInvestmentRate(RateRules.parseBasisPoints("21"), "2026-12")
        listOf(
            Triple("fluke", 3_700L, 21), Triple("rent", 200_000L, 1), Triple("cash in hand", 30_000L, 1),
            Triple("psychologist", 40_000L, 1), Triple("google", 450L, 16), Triple("claude", 12_000L, 28),
            Triple("public transport", 30_000L, 1), Triple("BMA", 15_482L, 5), Triple("PC", 18_825L, 5),
        ).forEach { (name, amount, day) -> service.addRecurringExpense(name, amount, "2026-12", PaymentMethod.CREDIT, day) }
        service.addRecurringExpense("laundry", 2_776, "2026-12", PaymentMethod.CREDIT)
        return service to store
    }

    @Test
    fun sheetTotalsMatchSpreadsheet() {
        val (service, _) = sheetService()
        val summary = service.summary("2026-12")
        assertEquals(551_906, summary.incomeMinor)
        assertEquals(115_900, summary.investedMinor)
        assertEquals(353_233, summary.recurringMinor)
        assertEquals(82_773, summary.spendableMinor)
        assertEquals(82_773, summary.availableMinor)
    }

    @Test
    fun variableExpenseReducesAvailableButNotSpendable() {
        val (service, _) = sheetService()
        service.addExpense(8_000, "2026-12-13", PaymentMethod.DEBIT, "bar")
        val summary = service.summary("2026-12")
        assertEquals(82_773, summary.spendableMinor)
        assertEquals(74_773, summary.availableMinor)
    }

    @Test
    fun fixedCostsSortByChargeDayWithUndatedLast() {
        val (service, _) = sheetService()
        val names = service.resolvedRecurringExpenses("2026-12").map { it.name }
        assertEquals("cash in hand", names.first())
        assertEquals("laundry", names.last())
        assertEquals(listOf(1, 1, 1, 1, 5, 5, 16, 21, 28, null), service.resolvedRecurringExpenses("2026-12").map { it.chargeDay })
    }

    @Test
    fun investmentRateChangeKeepsEarlierMonths() {
        val (service, _) = sheetService()
        service.setInvestmentRate(1_000, "2027-02")
        assertEquals(2_100, service.summary("2027-01").investmentRateBasisPoints)
        assertEquals(55_191, service.summary("2027-02").investedMinor)
        service.setInvestmentRate(0, "2027-03")
        assertEquals(0, service.summary("2027-03").investedMinor)
    }

    @Test
    fun renameDayAndDeleteFixedCost() {
        val (service, store) = sheetService()
        val rent = store.read().recurringExpenses.first { it.name == "rent" }
        service.renameRecurringExpense(rent.id, "Apartment")
        service.setRecurringChargeDay(rent.id, 10)
        assertEquals(RecurringExpense(rent.id, "Apartment", chargeDay = 10), store.read().recurringExpenses.first { it.id == rent.id })
        service.setRecurringChargeDay(rent.id, null)
        service.overrideRecurringExpense(rent.id, "2026-12", 100)
        service.deleteRecurringExpense(rent.id)
        assertTrue(store.read().recurringExpenses.none { it.id == rent.id })
        assertTrue(store.read().recurringExpenseSchedules.none { it.recurringExpenseId == rent.id })
        assertTrue(store.read().recurringExpenseOverrides.none { it.recurringExpenseId == rent.id })
        assertEquals(153_233, service.summary("2026-12").recurringMinor)
    }

    @Test
    fun renameStopUndoAndDeleteIncome() {
        val (service, store) = sheetService()
        val salary = store.read().sources.single()
        service.renameIncomeSource(salary.id, "Job")
        service.stopIncome(salary.id, "2027-01")
        assertEquals(0, service.resolvedIncome("2027-01").single().amountMinor)
        service.undoIncomeStop(salary.id)
        assertEquals(ResolvedIncome(salary.id, "Job", "2027-01", 551_906), service.resolvedIncome("2027-01").single())
        service.deleteIncomeSource(salary.id)
        assertTrue(store.read().sources.isEmpty() && store.read().schedules.isEmpty())
    }

    @Test
    fun invalidInputsNameTheOffendingValue() {
        val (service, store) = sheetService()
        val id = store.read().recurringExpenses.first().id
        assertTrue(assertFailsWith<FinanceException> { service.setRecurringChargeDay(id, 32) }.message.orEmpty().contains("'32'"))
        assertFailsWith<FinanceException> { service.renameRecurringExpense(id, " ") }
        assertFailsWith<FinanceException> { service.setInvestmentRate(10_001, "2026-12") }
        assertFailsWith<FinanceException> { service.undoIncomeStop(store.read().sources.single().id) }
        assertFailsWith<FinanceException> { service.deleteRecurringExpense("missing") }
    }
}

class RateRulesTest {
    @Test
    fun parsesAndFormatsPercentages() {
        assertEquals(2_100, RateRules.parseBasisPoints("21"))
        assertEquals(2_150, RateRules.parseBasisPoints("21.5"))
        assertEquals(2_125, RateRules.parseBasisPoints(" 21.25% "))
        assertEquals(10_000, RateRules.parseBasisPoints("100"))
        assertEquals("21.00", RateRules.formatBasisPoints(2_100))
        assertEquals("0.05", RateRules.formatBasisPoints(5))
    }

    @Test
    fun rejectsMalformedRates() {
        listOf("", "abc", "-1", "21.555", "100.01", "1000").forEach { input ->
            assertFailsWith<FinanceException>("input '$input'") { RateRules.parseBasisPoints(input) }
        }
    }

    @Test
    fun shareRoundsHalfUpToMinorUnits() {
        assertEquals(115_900, RateRules.shareOf(551_906, 2_100))
        assertEquals(1, RateRules.shareOf(5, 1_000))
        assertEquals(0, RateRules.shareOf(4, 1_000))
        assertEquals(0, RateRules.shareOf(0, 2_100))
        assertEquals(Long.MAX_VALUE, RateRules.shareOf(Long.MAX_VALUE, 10_000))
    }
}
