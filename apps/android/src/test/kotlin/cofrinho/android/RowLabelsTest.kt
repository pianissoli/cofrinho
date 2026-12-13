package cofrinho.android

import cofrinho.finance.BudgetSummary
import cofrinho.finance.PaymentMethod
import cofrinho.finance.ResolvedIncome
import cofrinho.finance.ResolvedRecurringExpense
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RowLabelsTest {
    private val sheet = BudgetSummary(
        month = "2026-12",
        incomeMinor = 551_906,
        spentMinor = 10_000,
        recurringMinor = 353_233,
        investedMinor = 115_900,
        investmentRateBasisPoints = 2100,
    )

    private fun fixed(day: Int?, stoppedFrom: String? = null) =
        ResolvedRecurringExpense("id", "PC", "2026-12", 18_825, PaymentMethod.CREDIT, stoppedFrom, day)

    @Test
    fun fixedCostLineShowsDayNameAmountMethod() {
        assertEquals("day 5 · PC · 188.25 · credit", fixedCostLine(fixed(5), 2))
        assertEquals("no day · PC · 188.25 · credit", fixedCostLine(fixed(null), 2))
    }

    @Test
    fun stopStatusDistinguishesPastAndFutureStops() {
        assertNull(fixedCostStatus(fixed(5)))
        assertEquals("stopped since 2026-11", fixedCostStatus(fixed(5, "2026-11")))
        assertEquals("stops from 2027-01", fixedCostStatus(fixed(5, "2027-01")))
    }

    @Test
    fun incomeLineAndStatus() {
        val item = ResolvedIncome("id", "Job", "2026-12", 551_906, "2027-02")
        assertEquals("Job · 5519.06 / month", incomeLine(item, 2))
        assertEquals("stops from 2027-02", incomeStatus(item))
    }

    @Test
    fun breakdownMatchesTheSpreadsheet() {
        val rows = breakdownRows(sheet, 2).associate { it.label to it.amount }
        assertEquals("1159.00", rows["Investing (21.00%)"])
        assertEquals("827.73", rows["Spendable this month"])
        assertEquals("727.73", rows["Available"])
    }

    @Test
    fun investingLineHandlesZeroRate() {
        assertEquals("21.00% · 1159.00 invested", investingLine(sheet, 2))
        assertEquals("Not investing", investingLine(sheet.copy(investmentRateBasisPoints = 0, investedMinor = 0), 2))
    }

    @Test
    fun progressIsSpentOverSpendableAndClamped() {
        assertEquals(10_000f / 82_773f, spendProgress(sheet), 0.0001f)
        assertEquals(1f, spendProgress(sheet.copy(spentMinor = 900_000)))
        assertEquals(0f, spendProgress(sheet.copy(spentMinor = 0)))
        assertEquals(1f, spendProgress(sheet.copy(incomeMinor = 0)))
    }

    @Test
    fun shiftMonthCrossesYearBoundaries() {
        assertEquals("2027-01", shiftMonth("2026-12", 1))
        assertEquals("2025-12", shiftMonth("2026-01", -1))
    }

    @Test
    fun expenseDateDefaultsToViewedMonth() {
        assertEquals("2026-12-12", defaultExpenseDate("2026-12-12", "2026-12"))
        assertEquals("2026-11-01", defaultExpenseDate("2026-12-12", "2026-11"))
    }
}
