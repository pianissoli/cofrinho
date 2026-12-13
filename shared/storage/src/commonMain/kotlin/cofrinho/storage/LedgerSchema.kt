package cofrinho.storage

/**
 * Documents the SQLDelight database identity used by all clients.
 * Platform modules provide a driver, create `CofrinhoDatabase.Schema`, and use
 * `SqlDelightLedgerStore` provides the shared transactional path; platform
 * wrappers may add driver-specific migration and backup handling.
 */
object LedgerSchema {
    const val databaseName: String = "CofrinhoDatabase"
    const val schemaVersion: Int = 4

    /** Generation written by this release. */
    const val generation: Int = 4

    /** Generations a platform may open: older ones are upgraded in place by LedgerSchemaMigration. */
    val openableGenerations: Set<Int> = setOf(3, 4)
}
