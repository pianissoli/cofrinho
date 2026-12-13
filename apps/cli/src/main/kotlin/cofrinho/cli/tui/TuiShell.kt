package cofrinho.cli.tui

import cofrinho.cli.DesktopLedgerSession
import cofrinho.finance.LedgerClock
import cofrinho.finance.LedgerService
import cofrinho.finance.MoneyRules
import java.time.YearMonth

/** One screen of the interface; the router decides which page receives keys. */
internal interface TuiPage {
    fun render(frame: TuiFrame)
    fun handle(key: TerminalKey)
}

/** A destructive action waiting for the person to press y or n. */
internal class DeleteConfirmation(val prompt: String, val onConfirm: () -> Unit)

/** State shared by every page: the open ledger, the selected month, feedback and a pending confirmation. */
internal class TuiShell(val session: DesktopLedgerSession, val clock: LedgerClock) {
    var month: YearMonth = YearMonth.parse(clock.today().substring(0, 7))
    var notice: String? = null
    var pending: DeleteConfirmation? = null
    val service: LedgerService get() = session.service
    val scale: Int by lazy { session.store.read().currencyScale }

    fun money(minor: Long): String = MoneyRules.formatMinor(minor, scale)

    /** Moves the month on ←→/hl/PgUp/PgDn; returns whether the key was a month key. */
    fun shiftMonth(key: TerminalKey): Boolean {
        val back = key.isCharacter('h') || key.kind == TerminalKeyKind.LEFT || key.kind == TerminalKeyKind.PAGE_UP
        val forward = key.isCharacter('l') || key.kind == TerminalKeyKind.RIGHT || key.kind == TerminalKeyKind.PAGE_DOWN
        if (back) month = month.minusMonths(1)
        if (forward) month = month.plusMonths(1)
        return back || forward
    }

    /** Runs a ledger edit, then reports success (plus any backup warning) or the refusal as a notice. */
    fun mutate(message: String, change: (LedgerService) -> Unit) {
        try {
            session.requireEditable()
            change(service)
            notice = backupNotice(message)
        } catch (error: Exception) {
            notice = error.message ?: "Unable to update ledger"
        }
    }

    fun backupNotice(message: String): String {
        val warning = runCatching { session.backups.afterFinancialEdit() }.exceptionOrNull()?.message
        return if (warning == null) message else "$message; backup warning: $warning"
    }

    /** True when edits are allowed; otherwise the refusal becomes the notice. */
    fun editable(): Boolean {
        return try {
            session.requireEditable()
            true
        } catch (error: Exception) {
            notice = error.message ?: "Ledger is read-only"
            false
        }
    }

    /** Swallows keys while a confirmation is pending; y runs it, n or Escape cancels. Returns true when consumed. */
    fun consumeConfirmationKey(key: TerminalKey): Boolean {
        val confirmation = pending ?: return false
        if (key.isCharacter('y')) { pending = null; confirmation.onConfirm() }
        if (key.isCharacter('n') || key.kind == TerminalKeyKind.ESCAPE) pending = null
        return true
    }
}

/** Selection and scroll position of one list. */
internal class ListCursor {
    var selected: Int = 0
    private var viewportStart: Int = 0

    /** Handles j/k/↑/↓ and keeps the selection inside the list; returns whether the key moved it. */
    fun move(key: TerminalKey, size: Int): Boolean {
        val up = key.isCharacter('k') || key.kind == TerminalKeyKind.UP
        val down = key.isCharacter('j') || key.kind == TerminalKeyKind.DOWN
        if (up) selected -= 1
        if (down) selected += 1
        clamp(size)
        return up || down
    }

    fun clamp(size: Int) {
        selected = selected.coerceIn(0, (size - 1).coerceAtLeast(0))
    }

    /** First visible row so the selection stays on screen. */
    fun viewport(size: Int, capacity: Int): Int {
        clamp(size)
        viewportStart = when {
            size <= capacity -> 0
            selected < viewportStart -> selected
            selected >= viewportStart + capacity -> selected - capacity + 1
            else -> viewportStart.coerceIn(0, size - capacity)
        }
        return viewportStart
    }
}

/** Owns the page graph. Example: router.show(router.fixedCosts). */
internal class TuiRouter(val shell: TuiShell, private val onQuit: () -> Unit) {
    val overview: OverviewPage = OverviewPage(shell, this)
    val fixedCosts: FixedCostsPage = FixedCostsPage(shell, this)
    val income: IncomePage = IncomePage(shell, this)
    var current: TuiPage = overview
        private set

    fun show(page: TuiPage) {
        current = page
    }

    /** Opens a page from a list or the overview, clearing the previous feedback. */
    fun open(page: TuiPage) {
        shell.notice = null
        show(page)
    }

    fun quit(): Unit = onQuit()
}
