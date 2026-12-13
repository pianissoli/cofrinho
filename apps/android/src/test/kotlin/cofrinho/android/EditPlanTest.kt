package cofrinho.android

import cofrinho.finance.LedgerResolver
import cofrinho.finance.PaymentMethod
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EditPlanTest {
    private val current = FixedCostCurrent("PC", 5, 18_825, PaymentMethod.CREDIT)
    private val unchanged = FixedCostInput("PC", 18_825, 5, "2026-12", PaymentMethod.CREDIT)

    @Test
    fun untouchedFixedCostFormIsEmpty() {
        assertTrue(planFixedCostEdit(current, unchanged).isEmpty)
    }

    @Test
    fun chargeDayChangeLeavesScheduleAlone() {
        val plan = planFixedCostEdit(current, unchanged.copy(chargeDay = 7))
        assertEquals(ChargeDayChange(7), plan.chargeDay)
        assertNull(plan.schedule)
        assertNull(plan.renameTo)
    }

    @Test
    fun clearingChargeDayIsAChange() {
        assertEquals(ChargeDayChange(null), planFixedCostEdit(current, unchanged.copy(chargeDay = null)).chargeDay)
    }

    @Test
    fun methodOnlyChangeSendsMethodButAmountOnlyDoesNot() {
        val method = planFixedCostEdit(current, unchanged.copy(method = PaymentMethod.DEBIT)).schedule
        assertEquals(ScheduleChange(18_825, "2026-12", PaymentMethod.DEBIT), method)
        val amount = planFixedCostEdit(current, unchanged.copy(amountMinor = 20_000)).schedule
        assertEquals(ScheduleChange(20_000, "2026-12", null), amount)
    }

    @Test
    fun renameIsTrimmedAndComparedAfterTrim() {
        assertTrue(planFixedCostEdit(current, unchanged.copy(name = " PC ")).isEmpty)
        assertEquals("Laptop", planFixedCostEdit(current, unchanged.copy(name = " Laptop ")).renameTo)
    }

    @Test
    fun incomePlanOnlyIncludesChanges() {
        val base = IncomeCurrent("Job", 100)
        assertTrue(planIncomeEdit(base, IncomeInput("Job", 100, "2026-12")).isEmpty)
        val plan = planIncomeEdit(base, IncomeInput("Work", 200, "2027-01"))
        assertEquals("Work", plan.renameTo)
        assertEquals(IncomeAmountChange(200, "2027-01"), plan.amount)
    }

    @Test
    fun appliedFixedCostPlanUpdatesLedgerThroughSharedService() {
        val store = FakeLedgerStore()
        val service = fakeService(store)
        val id = service.addRecurringExpense("PC", 18_825, "2026-12", PaymentMethod.CREDIT).id
        val item = LedgerResolver.resolvedRecurringExpenses(store.read(), "2026-12").single()
        val plan = planFixedCostEdit(fixedCostCurrent(store.read(), item), unchanged.copy(chargeDay = 9, amountMinor = 20_000))
        plan.applyTo(service, id)
        val updated = LedgerResolver.resolvedRecurringExpenses(store.read(), "2026-12").single()
        assertEquals(9, updated.chargeDay)
        assertEquals(20_000, updated.amountMinor)
    }

    @Test
    fun appliedIncomePlanUpdatesLedgerThroughSharedService() {
        val store = FakeLedgerStore()
        val service = fakeService(store)
        val id = service.addIncomeSource("Job", 100_000, "2026-12").id
        val item = LedgerResolver.resolvedIncome(store.read(), "2026-12").single()
        planIncomeEdit(incomeCurrent(store.read(), item), IncomeInput("Work", 120_000, "2026-12")).applyTo(service, id)
        val updated = LedgerResolver.resolvedIncome(store.read(), "2026-12").single()
        assertEquals("Work", updated.name)
        assertEquals(120_000, updated.amountMinor)
    }
}
