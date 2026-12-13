package cofrinho.cli.tui

import cofrinho.finance.PaymentMethod

internal enum class RecurringFormMode(val verb: String) { ADD("New"), CHANGE("Change"), OVERRIDE("Override"), EDIT("Edit") }

/** What a [RecurringDraft] edits; decides which fields the form shows. */
internal enum class CostSubject(val label: String, val noun: String) {
    FIXED_COST("Fixed cost", "fixed cost"),
    INCOME("Income", "income source"),
    INVESTING("Investing rate", "investing rate"),
}

internal enum class DraftField { NAME, AMOUNT, RATE, DAY, MONTH, PAYMENT }

/**
 * Form state for fixed costs, income sources and the investing rate; fields depend on subject and mode.
 * Example: RecurringDraft(RecurringFormMode.CHANGE, "rent", "2026-11", "100.00").fields == [AMOUNT, MONTH, PAYMENT].
 */
internal class RecurringDraft(
    val mode: RecurringFormMode,
    val recurringExpenseId: String?,
    from: String,
    initialAmount: String = "",
    initialPayment: PaymentMethod = PaymentMethod.CREDIT,
    val subject: CostSubject = CostSubject.FIXED_COST,
    initialValues: Map<DraftField, String> = emptyMap(),
) {
    val fields: List<DraftField> = fieldsFor(subject, mode)
    private val values: MutableMap<DraftField, String> = (initialValues + (DraftField.AMOUNT to initialAmount) + (DraftField.MONTH to from)).toMutableMap()
    // Prefilled numbers are replaced by the first digit typed, so changing 100.00 to 25 needs no backspacing.
    private val replaceOnType: MutableSet<DraftField> = REPLACEABLE.filter { !values[it].isNullOrEmpty() }.toMutableSet()
    var payment: PaymentMethod = initialPayment
    var paymentTouched: Boolean = false
    var focus: Int = 0
    var editing: Boolean = false
    var error: String? = null

    var name: String get() = value(DraftField.NAME); set(text) { values[DraftField.NAME] = text }
    var amount: String get() = value(DraftField.AMOUNT); set(text) { values[DraftField.AMOUNT] = text }
    var fromMonth: String get() = value(DraftField.MONTH); set(text) { values[DraftField.MONTH] = text }
    val day: String get() = value(DraftField.DAY)
    val rate: String get() = value(DraftField.RATE)

    val title: String get() = when {
        subject == CostSubject.INVESTING -> "Investing rate"
        mode == RecurringFormMode.OVERRIDE -> "Override one month"
        else -> "${mode.verb} ${subject.noun}"
    }

    val monthLabel: String get() = if (mode == RecurringFormMode.OVERRIDE) "Budget month" else "Starting month"

    val hint: String get() = when {
        subject == CostSubject.INVESTING -> "Percent of income invested each month; 0 stops investing. Earlier months keep their rate."
        mode == RecurringFormMode.EDIT -> "Name applies to every month. Blank day clears the charge day."
        mode == RecurringFormMode.ADD -> "Enter the monthly amount. Day is optional (1-31)."
        else -> "Type to replace amount · Backspace to edit · Override 0 skips this month."
    }

    val focusCount: Int get() = fields.size + 2
    val currentField: DraftField? get() = fields.getOrNull(focus)
    val saveFocus: Int get() = fields.size
    val cancelFocus: Int get() = fields.size + 1

    fun value(field: DraftField): String = values[field].orEmpty()

    fun append(character: Char, scale: Int) {
        val field = currentField ?: return
        when (field) {
            DraftField.PAYMENT -> choosePayment(character)
            DraftField.NAME, DraftField.MONTH -> values[field] = value(field) + character
            DraftField.DAY -> replaceThen(field, character) { if (character.isDigit() && it.length < 2) it + character else it }
            DraftField.AMOUNT -> replaceThen(field, character) { appendDecimal(it, character, scale) }
            DraftField.RATE -> replaceThen(field, character) { appendDecimal(it, character, 2) }
        }
        error = null
    }

    fun backspace() {
        val field = currentField ?: return
        if (field == DraftField.PAYMENT) return
        replaceOnType.remove(field)
        values[field] = value(field).dropLast(1)
        error = null
    }

    fun choosePayment(character: Char) {
        if (character.equals('d', true)) selectPayment(PaymentMethod.DEBIT)
        if (character.equals('c', true)) selectPayment(PaymentMethod.CREDIT)
    }

    fun selectPayment(method: PaymentMethod) {
        payment = method
        paymentTouched = true
    }

    private fun replaceThen(field: DraftField, character: Char, add: (String) -> String) {
        if (field in replaceOnType && character.isDigit()) {
            values[field] = ""
            replaceOnType.remove(field)
        }
        values[field] = add(value(field))
    }

    private companion object {
        val REPLACEABLE: List<DraftField> = listOf(DraftField.AMOUNT, DraftField.RATE, DraftField.DAY)

        fun fieldsFor(subject: CostSubject, mode: RecurringFormMode): List<DraftField> = when (subject) {
            CostSubject.INVESTING -> listOf(DraftField.RATE, DraftField.MONTH)
            CostSubject.INCOME -> incomeFields(mode)
            CostSubject.FIXED_COST -> fixedCostFields(mode)
        }

        fun incomeFields(mode: RecurringFormMode): List<DraftField> = when (mode) {
            RecurringFormMode.ADD -> listOf(DraftField.NAME, DraftField.AMOUNT, DraftField.MONTH)
            RecurringFormMode.EDIT -> listOf(DraftField.NAME)
            else -> listOf(DraftField.AMOUNT, DraftField.MONTH)
        }

        fun fixedCostFields(mode: RecurringFormMode): List<DraftField> = when (mode) {
            RecurringFormMode.ADD -> listOf(DraftField.NAME, DraftField.AMOUNT, DraftField.DAY, DraftField.MONTH, DraftField.PAYMENT)
            RecurringFormMode.CHANGE -> listOf(DraftField.AMOUNT, DraftField.MONTH, DraftField.PAYMENT)
            RecurringFormMode.OVERRIDE -> listOf(DraftField.AMOUNT, DraftField.MONTH)
            RecurringFormMode.EDIT -> listOf(DraftField.NAME, DraftField.DAY)
        }
    }
}
