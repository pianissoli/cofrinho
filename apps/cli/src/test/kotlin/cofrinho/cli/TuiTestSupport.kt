package cofrinho.cli

import cofrinho.cli.tui.TerminalKey
import cofrinho.cli.tui.TerminalKeyKind
import cofrinho.cli.tui.TerminalPort
import cofrinho.finance.Ledger
import cofrinho.finance.LedgerClock
import cofrinho.finance.TransferState
import com.googlecode.lanterna.TerminalSize
import java.nio.file.Files
import java.nio.file.Path

internal class MutableClock(internal val date: String) : LedgerClock {
    override fun today(): String = date
    override fun nowUtc(): String = "${date}T12:00:00Z"
}

internal class FakeBackupPort : DesktopBackupPort {
    override fun beforeOperation(kind: String): Unit = Unit
    override fun afterFinancialEdit(): Unit = Unit
    override fun preserveConflict(contents: String, label: String): Unit = Unit
    override fun preserveLocalConflict(): Unit = Unit
    override fun ordinaryBackups(): List<Path> = emptyList()
}

internal class RecordingTerminal(
    internal val keys: List<TerminalKey>,
    internal var currentSize: TerminalSize = TerminalSize(80, 24),
) : TerminalPort {
    internal var index = 0
    internal val output = StringBuilder()
    internal val rows: MutableMap<Int, String> = mutableMapOf()
    internal val boldRows: MutableSet<Int> = mutableSetOf()
    val frames: MutableList<RecordedFrame> = mutableListOf()
    override fun start(): Unit = Unit
    override fun stop(): Unit = Unit
    override fun clear() { rows.clear(); boldRows.clear() }
    override fun size(): TerminalSize = currentSize
    override fun write(column: Int, row: Int, value: String, bold: Boolean) {
        output.append(value).append('\n')
        rows[row] = value
        if (bold) boldRows.add(row) else boldRows.remove(row)
    }
    override fun flush() { frames.add(RecordedFrame(rows.toMap(), boldRows.toSet())) }
    override fun readKey(): TerminalKey = keys.getOrElse(index++) { TerminalKey(TerminalKeyKind.EOF) }
    override fun close(): Unit = Unit
    fun transcript(): String = output.toString()
}

internal data class RecordedFrame(val rows: Map<Int, String>, val boldRows: Set<Int>) {
    fun contains(value: String): Boolean = rows.values.any { it.contains(value) }
}

internal fun writeLedger(path: Path, ledger: Ledger, state: TransferState = TransferState()) {
    val store = JdbcLedgerStore(path)
    store.replace(ledger)
    store.writeTransferState(state.copy(revision = ledger.revision))
}

internal fun character(value: Char): TerminalKey = TerminalKey(TerminalKeyKind.CHARACTER, value)
internal fun tab(): TerminalKey = TerminalKey(TerminalKeyKind.TAB)
internal fun enter(): TerminalKey = TerminalKey(TerminalKeyKind.ENTER)
internal fun arrowRight(): TerminalKey = TerminalKey(TerminalKeyKind.RIGHT)
internal fun arrowLeft(): TerminalKey = TerminalKey(TerminalKeyKind.LEFT)
internal fun escape(): TerminalKey = TerminalKey(TerminalKeyKind.ESCAPE)

internal fun <T> withTemporaryDirectory(prefix: String, block: (Path) -> T): T {
    val directory = Files.createTempDirectory(prefix)
    return try { block(directory) } finally { Files.walk(directory).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) } } }
}

/** Types each character as a key press. Example: typed("10") presses 1 then 0. */
internal fun typed(text: String): List<TerminalKey> = text.map(::character)

internal fun backspace(): TerminalKey = TerminalKey(TerminalKeyKind.BACKSPACE)
internal fun pageDown(): TerminalKey = TerminalKey(TerminalKeyKind.PAGE_DOWN)
