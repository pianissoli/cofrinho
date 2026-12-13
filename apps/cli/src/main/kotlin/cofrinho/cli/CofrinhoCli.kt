package cofrinho.cli

import cofrinho.finance.Ledger
import cofrinho.finance.LedgerClock
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

private const val COMMAND_USAGE: String = "expected setup, budget, expense, fixed, income, investing, transfer, or backup"

/** Noninteractive entry point. Example: CofrinhoCli(path).run(listOf("budget", "show", "--json")). */
class CofrinhoCli(
    private val databasePath: Path,
    private val clock: LedgerClock = DesktopClock,
    private val out: (String) -> Unit = ::println,
) {
    fun run(arguments: List<String>) {
        val args = CliArguments.of(arguments, clock)
        val db = args.option("--db")?.let(Path::of) ?: databasePath
        val command = args.next() ?: return printHelp()
        if (command !in COMMANDS) throw CliException("Unknown command '$command'; $COMMAND_USAGE")
        Files.createDirectories(db.toAbsolutePath().parent)
        if (command == "setup") return setup(db, args)
        DesktopLedgerSession.open(db, clock).use { session -> dispatch(command, CliContext(session, args, out)) }
    }

    private fun dispatch(command: String, ctx: CliContext) {
        when (command) {
            "budget" -> runBudget(ctx)
            "expense" -> runExpense(ctx)
            "fixed", "recurring" -> runFixedCosts(ctx)
            "income" -> runIncome(ctx)
            "investing" -> runInvesting(ctx)
            "transfer" -> runTransfer(ctx)
            "backup" -> runBackup(ctx)
        }
    }

    private fun setup(db: Path, args: CliArguments) {
        val currency = args.require("--currency").uppercase()
        val scale = args.option("--scale")?.toIntOrNull() ?: 2
        if (!currency.matches(Regex("[A-Z]{3}"))) throw CliException("Invalid currency '$currency'; expected an uppercase three-letter code")
        if (scale !in 0..6) throw CliException("Invalid currency scale '$scale'; expected 0-6")
        DesktopLedgerSession.open(db, clock).use { session ->
            if (runCatching { session.store.read() }.isSuccess) throw CliException("Ledger '$db' already exists; expected a new or uninitialized database")
            session.initialize(Ledger(UUID.randomUUID().toString(), currency, scale))
        }
        out("Created Cofrinho ledger at ${db.toAbsolutePath()} ($currency, scale $scale)")
    }

    private companion object {
        val COMMANDS: Set<String> = setOf("setup", "budget", "expense", "fixed", "recurring", "income", "investing", "transfer", "backup")
    }
}
