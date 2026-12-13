package cofrinho.android

import cofrinho.finance.FinanceException
import cofrinho.finance.PaymentMethod
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FormRulesTest {
    @Test
    fun blankChargeDayMeansNone() {
        assertNull(FormRules.chargeDay("  "))
    }

    @Test
    fun chargeDayParsesAndValidates() {
        assertEquals(5, FormRules.chargeDay("5"))
        val error = assertFailsWith<FinanceException> { FormRules.chargeDay("32") }
        assertTrue("32" in error.message.orEmpty())
    }

    @Test
    fun nonNumericChargeDayNamesTheValue() {
        val error = assertFailsWith<FinanceException> { FormRules.chargeDay("x1") }
        assertTrue("'x1'" in error.message.orEmpty())
    }

    @Test
    fun fixedCostParsesAllFields() {
        val input = FormRules.fixedCost(" PC ", "188.25", "5", " 2026-12 ", PaymentMethod.CREDIT, 2)
        assertEquals(FixedCostInput(" PC ", 18_825, 5, "2026-12", PaymentMethod.CREDIT), input)
    }

    @Test
    fun invalidAmountSurfacesSharedMessage() {
        val error = assertFailsWith<FinanceException> { FormRules.income("Job", "1.234", "2026-12", 2) }
        assertTrue("'1.234'" in error.message.orEmpty())
    }

    @Test
    fun invalidMonthSurfacesSharedMessage() {
        assertFailsWith<FinanceException> { FormRules.month("2026-13") }
    }
}
