package cofrinho.android

import cofrinho.finance.IdentifierSource
import cofrinho.finance.Ledger
import cofrinho.finance.LedgerClock
import cofrinho.finance.LedgerService
import cofrinho.finance.LedgerStore

class FakeLedgerStore(private var ledger: Ledger = Ledger("ledger", "BRL", 2)) : LedgerStore {
    override fun read(): Ledger = ledger
    override fun replace(ledger: Ledger) {
        this.ledger = ledger
    }
}

class FixedClock(private val day: String = "2026-12-12") : LedgerClock {
    override fun today(): String = day
    override fun nowUtc(): String = "${day}T00:00:00Z"
}

class SequentialIds : IdentifierSource {
    private var counter = 0
    override fun next(): String = "id-${++counter}"
}

fun fakeService(store: FakeLedgerStore): LedgerService = LedgerService(store, FixedClock(), SequentialIds())
