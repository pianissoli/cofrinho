package cofrinho.cli.tui

import cofrinho.finance.Expense
import cofrinho.finance.MoneyRules
import cofrinho.finance.PaymentMethod

internal class SetupDraft {
    var currency: String = "BRL"
    var scale: String = "2"
    var focus: Int = 0
    var error: String? = null

    fun append(character: Char) {
        if (focus == 0 && currency.length < 3) currency += character.uppercaseChar()
        if (focus == 1 && scale.length < 1 && character.isDigit()) scale += character
        error = null
    }

    fun backspace() {
        if (focus == 0 && currency.isNotEmpty()) currency = currency.dropLast(1)
        if (focus == 1 && scale.isNotEmpty()) scale = scale.dropLast(1)
        error = null
    }
}

/** Adds one digit or decimal point to an amount-like text, honoring the currency scale. Example: appendDecimal("1", '.', 2) == "1.". */
internal fun appendDecimal(current: String, character: Char, scale: Int): String {
    if (character.isDigit()) {
        val fraction = current.substringAfter('.', "")
        return if ('.' !in current || fraction.length < scale) current + character else current
    }
    return if (character == '.' && current.isNotEmpty() && scale > 0 && '.' !in current) current + character else current
}

/** New expense when [existing] is null, otherwise an edit prefilled from it (title "Edit expense"). */
internal class ExpenseDraft(today: String, existing: Expense? = null, scale: Int = 2) {
    val expenseId: String? = existing?.id
    val title: String = if (existing == null) "New expense" else "Edit expense"
    var amount: String = existing?.let { MoneyRules.formatMinor(it.amountMinor, scale) }.orEmpty()
    var description: String = existing?.description.orEmpty()
    var date: String = existing?.occurredOn ?: today
    var payment: PaymentMethod = existing?.paymentMethod ?: PaymentMethod.CREDIT
    var focus: Int = 0
    var editing: Boolean = false
    var dateTouched: Boolean = existing != null
    var dirty: Boolean = false
    var confirmation: Boolean = false
    var error: String? = null
    private var replaceInitialAmount: Boolean = amount.isNotEmpty()

    fun append(character: Char, scale: Int) {
        val before = "$amount|$description|$date|$payment"
        when (focus) {
            0 -> appendAmount(character, scale)
            1 -> description += character
            2 -> { date += character; dateTouched = true }
            3 -> choosePayment(character)
        }
        dirty = dirty || before != "$amount|$description|$date|$payment"
        error = null
    }

    fun changePayment(method: PaymentMethod) {
        payment = method
        dirty = true
        error = null
    }

    fun backspace() {
        when (focus) {
            0 -> { amount = amount.dropLast(1); replaceInitialAmount = false }
            1 -> description = description.dropLast(1)
            2 -> { date = date.dropLast(1); dateTouched = true }
        }
        dirty = true
        error = null
    }

    private fun appendAmount(character: Char, scale: Int) {
        if (replaceInitialAmount && character.isDigit()) {
            amount = ""
            replaceInitialAmount = false
        }
        amount = appendDecimal(amount, character, scale)
    }

    private fun choosePayment(character: Char) {
        if (character.equals('d', true)) payment = PaymentMethod.DEBIT
        if (character.equals('c', true)) payment = PaymentMethod.CREDIT
    }
}

internal fun TerminalKey.isCharacter(expected: Char): Boolean =
    kind == TerminalKeyKind.CHARACTER && character?.equals(expected, true) == true

internal fun TerminalKey.focusStep(editingText: Boolean): Int = when {
    kind == TerminalKeyKind.TAB || kind == TerminalKeyKind.DOWN -> 1
    kind == TerminalKeyKind.BACKTAB || kind == TerminalKeyKind.UP -> -1
    !editingText && isCharacter('j') -> 1
    !editingText && isCharacter('k') -> -1
    else -> 0
}
