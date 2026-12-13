package cofrinho.finance

/** Percentage rules shared by every client; rates are stored as basis points (1% = 100). */
object RateRules {
    const val MAX_BASIS_POINTS: Int = 10_000

    /** Parses a percentage typed by a person. Example: RateRules.parseBasisPoints("21.5") == 2150. */
    fun parseBasisPoints(input: String): Int {
        val value = input.trim().removeSuffix("%").trim()
        if (!value.matches(Regex("\\d{1,3}(\\.\\d{1,2})?"))) {
            throw FinanceException("Invalid rate '$input'; expected a percentage like 21 or 21.5 with at most two decimals")
        }
        val whole = value.substringBefore('.').toInt()
        val fraction = value.substringAfter('.', "").padEnd(2, '0').toInt()
        val basisPoints = whole * 100 + fraction
        requireRate(basisPoints)
        return basisPoints
    }

    /** Formats basis points as a percentage without the sign. Example: RateRules.formatBasisPoints(2100) == "21.00". */
    fun formatBasisPoints(basisPoints: Int): String {
        requireRate(basisPoints)
        return "${basisPoints / 100}.${(basisPoints % 100).toString().padStart(2, '0')}"
    }

    fun requireRate(basisPoints: Int) {
        if (basisPoints !in 0..MAX_BASIS_POINTS) {
            throw FinanceException("Invalid rate '$basisPoints' basis points; expected 0-$MAX_BASIS_POINTS (0%-100%)")
        }
    }

    /**
     * Rounds half up to the nearest minor unit, matching spreadsheet rounding.
     * Example: RateRules.shareOf(551906, 2100) == 115900 (R$ 5,519.06 x 21%).
     */
    fun shareOf(amountMinor: Long, basisPoints: Int): Long {
        requireRate(basisPoints)
        if (amountMinor <= 0L || basisPoints == 0) return 0L
        val whole = amountMinor / MAX_BASIS_POINTS * basisPoints
        val remainder = (amountMinor % MAX_BASIS_POINTS * basisPoints + MAX_BASIS_POINTS / 2) / MAX_BASIS_POINTS
        return whole + remainder
    }
}
