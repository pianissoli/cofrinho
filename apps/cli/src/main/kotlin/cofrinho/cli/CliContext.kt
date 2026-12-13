package cofrinho.cli

import cofrinho.finance.LedgerService
import cofrinho.finance.MoneyRules

/** Everything one noninteractive command needs: the open ledger, its arguments, and where to print. */
internal class CliContext(val session: DesktopLedgerSession, val args: CliArguments, val out: (String) -> Unit) {
    val service: LedgerService get() = session.service
    val scale: Int get() = session.store.read().currencyScale

    fun money(minor: Long): String = MoneyRules.formatMinor(minor, scale)

    fun amount(allowZero: Boolean = false): Long = args.amount(scale, allowZero)

    fun requireEditable(): Unit = session.requireEditable()

    /** Resolves the required --id option against the IDs of one kind of record. */
    fun id(label: String, ids: List<String>): String = IdPrefix.resolve(args.require("--id"), ids, label)

    fun saved(message: String) {
        runCatching { session.backups.afterFinancialEdit() }.onFailure { reportBackupFailure(it.message) }
        out(message)
    }

    fun reportBackupFailure(warning: String?) {
        out("Warning: financial edit saved, but backup failed: ${warning ?: "unknown backup error"}")
    }
}

/** Text for the status column of list output. Example: stopStatus(false, "2026-12") == "stops 2026-12". */
internal fun stopStatus(isStopped: Boolean, stoppedFromMonth: String?): String {
    if (stoppedFromMonth == null) return ""
    return if (isStopped) "stopped $stoppedFromMonth" else "stops $stoppedFromMonth"
}
