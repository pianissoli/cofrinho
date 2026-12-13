package cofrinho.android

import cofrinho.finance.IdentifierSource
import cofrinho.finance.LedgerClock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

internal object AndroidClock : LedgerClock {
    override fun today(): String = LocalDate.now().toString()
    override fun nowUtc(): String = Instant.now().toString()
}

internal object AndroidIds : IdentifierSource {
    override fun next(): String = UUID.randomUUID().toString()
}
