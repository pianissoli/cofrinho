package cofrinho.cli.tui

import cofrinho.cli.DesktopBackupPort
import cofrinho.cli.DesktopClock
import cofrinho.cli.DesktopIdentifiers
import cofrinho.cli.DesktopLedgerSession
import cofrinho.finance.Ledger
import cofrinho.finance.LedgerClock
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

class CofrinhoTui(
    private val databasePath: Path,
    private val terminalFactory: () -> TerminalPort = LanternaTerminalFactory::open,
    private val clock: LedgerClock = DesktopClock,
    private val backupPort: DesktopBackupPort? = null,
) {
    private var terminal: TerminalPort? = null
    private var session: DesktopLedgerSession? = null
    private var router: TuiRouter? = null
    private var setup: SetupDraft? = null
    private lateinit var frame: TuiFrame
    private var fatalError: String? = null
    private var running = true

    fun run(): Unit {
        terminal = terminalFactory()
        val activeTerminal = terminal ?: return
        try {
            activeTerminal.start()
            openLedgerOrSetup()
            while (running) {
                render()
                handle(activeTerminal.readKey())
            }
        } finally {
            session?.close()
            activeTerminal.close()
        }
    }

    private fun openLedgerOrSetup() {
        try {
            if (Files.notExists(databasePath) || Files.size(databasePath) == 0L) {
                setup = SetupDraft()
                return
            }
            val opened = DesktopLedgerSession.open(databasePath, clock, DesktopIdentifiers, backupPort ?: defaultBackups())
            opened.store.read()
            startPages(opened)
        } catch (error: Exception) {
            fatalError = error.message ?: "Unable to open ledger"
        }
    }

    private fun startPages(opened: DesktopLedgerSession) {
        session = opened
        router = TuiRouter(TuiShell(opened, clock), ::stop)
    }

    private fun defaultBackups(): DesktopBackupPort = cofrinho.cli.BackupManager(databasePath)

    private fun render() {
        val activeTerminal = terminal ?: return
        val size = activeTerminal.size()
        frame = TuiFrame(activeTerminal, size)
        // Clear the back buffer on every frame; refresh erases stale rows without flashing the terminal.
        activeTerminal.clear()
        if (size.columns < 80 || size.rows < 24) {
            frame.line(0, "Terminal too small: target 80x24; resize to continue. Your input is kept.")
            activeTerminal.flush()
            return
        }
        renderCurrent()
        activeTerminal.flush()
    }

    private fun renderCurrent() {
        val activeRouter = router
        when {
            fatalError != null -> renderFatal()
            activeRouter == null -> renderSetup()
            else -> runCatching { activeRouter.current.render(frame) }.onFailure { fatalError = it.message ?: "Unable to read ledger" }
        }
    }

    private fun renderFatal() {
        frame.line(2, "Could not open Cofrinho ledger")
        frame.line(4, fatalError ?: "Unknown error")
        frame.line(6, "Press q or Escape to exit.")
    }

    private fun renderSetup() {
        val draft = setup ?: return
        frame.line(2, "Cofrinho first-run setup")
        frame.line(4, "No ledger exists at ${databasePath.toAbsolutePath()}")
        frame.field(6, "Currency", draft.currency, draft.focus == 0)
        frame.field(7, "Scale", draft.scale, draft.focus == 1)
        frame.line(9, "Create this ledger with ${draft.currency} and scale ${draft.scale}? Data is stored locally.")
        frame.button(11, "Create ledger", draft.focus == 2)
        frame.button(12, "Cancel", draft.focus == 3)
        frame.footer("Tab focus · Enter confirm · Escape cancel")
        if (draft.error != null) frame.line(15, "Error: ${draft.error}")
    }

    private fun handle(key: TerminalKey?) {
        if (key == null || key.kind == TerminalKeyKind.EOF) return stop()
        val activeRouter = router
        when {
            fatalError != null -> handleFatal(key)
            activeRouter == null -> handleSetup(key)
            else -> activeRouter.current.handle(key)
        }
    }

    private fun handleFatal(key: TerminalKey) {
        if (key.kind == TerminalKeyKind.ESCAPE || key.isCharacter('q')) stop()
    }

    private fun handleSetup(key: TerminalKey) {
        val draft = setup ?: return
        when {
            key.kind == TerminalKeyKind.TAB -> draft.focus = (draft.focus + 1) % 4
            key.kind == TerminalKeyKind.BACKTAB -> draft.focus = (draft.focus + 3) % 4
            key.kind == TerminalKeyKind.UP -> draft.focus = (draft.focus + 3) % 4
            key.kind == TerminalKeyKind.DOWN -> draft.focus = (draft.focus + 1) % 4
            key.kind == TerminalKeyKind.ESCAPE -> stop()
            key.kind == TerminalKeyKind.BACKSPACE -> draft.backspace()
            key.kind == TerminalKeyKind.CHARACTER && draft.focus < 2 -> draft.append(key.character ?: return)
            key.kind == TerminalKeyKind.ENTER && draft.focus == 2 -> createLedger(draft)
            key.kind == TerminalKeyKind.ENTER && draft.focus == 3 -> stop()
        }
    }

    private fun createLedger(draft: SetupDraft) {
        try {
            val currency = draft.currency.uppercase()
            require(currency.matches(Regex("[A-Z]{3}"))) { "Invalid currency '$currency'; expected an uppercase three-letter code." }
            val scale = draft.scale.toIntOrNull() ?: error("Invalid scale '${draft.scale}'; expected an integer from 0 to 6.")
            require(scale in 0..6) { "Invalid scale '$scale'; expected an integer from 0 to 6." }
            val opened = DesktopLedgerSession.open(databasePath, clock, DesktopIdentifiers, backupPort ?: defaultBackups())
            runCatching { opened.initialize(Ledger(UUID.randomUUID().toString(), currency, scale)) }
                .getOrElse { error -> opened.close(); throw error }
            startPages(opened)
            setup = null
        } catch (error: Exception) {
            draft.error = error.message ?: "Unable to create ledger"
        }
    }

    private fun stop() {
        running = false
    }
}
