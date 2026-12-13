package cofrinho.cli

import cofrinho.finance.CalendarRules
import cofrinho.finance.LedgerClock
import cofrinho.finance.MoneyRules
import cofrinho.finance.PaymentMethod

internal class CliException(message: String) : IllegalArgumentException(message)

/**
 * Mutable view over the words after the command name; every accessor consumes what it reads.
 * Example: CliArguments(mutableListOf("--month", "2026-11"), "2026-12-01").month() == "2026-11".
 */
internal class CliArguments(private val items: MutableList<String>, private val today: String) {
    fun next(): String? = items.removeFirstOrNull()

    fun flag(name: String): Boolean = items.remove(name)

    fun option(name: String): String? {
        val index = items.indexOf(name)
        if (index < 0) return null
        if (index + 1 >= items.size) throw CliException("Missing value after '$name'; expected an argument")
        items.removeAt(index)
        return items.removeAt(index)
    }

    fun require(name: String): String = option(name) ?: throw CliException("Missing '$name'; expected a value")

    fun requireWord(expected: String) {
        if (next() != expected) throw CliException("Expected command '$expected'")
    }

    /** Reads a YYYY-MM option, defaulting to the current month so everyday use needs no flags. */
    fun month(name: String = "--month"): String {
        val value = option(name) ?: today.substring(0, 7)
        CalendarRules.requireMonth(value)
        return value
    }

    fun amount(scale: Int, allowZero: Boolean = false): Long {
        val value = MoneyRules.parseMinor(require("--amount"), scale)
        if (!allowZero) MoneyRules.requirePositive(value, "amount")
        return value
    }

    fun payment(): PaymentMethod? = option("--payment")?.let(::parsePayment)

    /** Parses a day of month; "none" (or an empty string) clears it. Example: parseDay("none") == null. */
    fun day(name: String = "--day"): Int? = option(name)?.let(::parseDay)

    fun requireDay(name: String = "--day"): Int? = parseDay(require(name))

    private fun parsePayment(raw: String): PaymentMethod =
        runCatching { PaymentMethod.valueOf(raw.uppercase()) }.getOrElse { throw CliException("Invalid payment method '$raw'; expected credit or debit") }

    private fun parseDay(raw: String): Int? {
        if (raw.isBlank() || raw.equals("none", true)) return null
        val day = raw.toIntOrNull() ?: throw CliException("Invalid day '$raw'; expected 1-31 or none")
        CalendarRules.requireChargeDay(day)
        return day
    }

    companion object {
        fun of(words: List<String>, clock: LedgerClock): CliArguments = CliArguments(words.toMutableList(), clock.today())
    }
}

/** Resolves user-typed ID prefixes so people never need to paste a full UUID. */
internal object IdPrefix {
    /** Example: resolve("1a2b", listOf("1a2b3c", "9f"), "fixed cost") == "1a2b3c". */
    fun resolve(typed: String, ids: List<String>, label: String): String {
        if (typed in ids) return typed
        val matches = if (typed.isBlank()) emptyList() else ids.filter { it.startsWith(typed) }
        if (matches.size == 1) return matches.single()
        if (matches.isEmpty()) throw CliException("Unknown $label ID '$typed'; expected a prefix of one of ${ids.size} IDs (run the list command)")
        throw CliException("Ambiguous $label ID '$typed'; matches ${matches.size} candidates, expected a longer prefix")
    }
}
