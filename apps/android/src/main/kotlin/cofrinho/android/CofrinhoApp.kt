package cofrinho.android

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cofrinho.finance.Ledger
import cofrinho.finance.LedgerService
import cofrinho.finance.TransferState
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal typealias ActionRunner = (() -> Unit) -> Unit

private enum class AppScreen(val label: String) {
    OVERVIEW("Overview"),
    EXPENSES("Expenses"),
    FIXED("Fixed"),
    INCOME("Income"),
    TRANSFER("Transfer"),
}

/** Everything a month-scoped screen needs; the single LedgerService is created once per store. */
internal class MonthContext(
    val ledger: Ledger,
    val month: String,
    val service: LedgerService,
    val runAction: ActionRunner,
) {
    val scale: Int get() = ledger.currencyScale
}

@Composable
internal fun CofrinhoApp(store: AndroidLedgerStore) {
    var ledger by remember { mutableStateOf(runCatching { store.read() }.getOrNull()) }
    var notice by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val backups = remember(context) { AndroidBackupManager(context) }
    val service = remember(store) { LedgerService(store, AndroidClock, AndroidIds) }
    val runAction = rememberActionRunner(backups, { ledger = store.read() }) { notice = it }
    val current = ledger
    if (current == null) {
        SetupScreen { currency -> runAction { createLedger(store, currency) } }
    } else {
        LedgerShell(current, store, service, backups, runAction) { ledger = store.read() }
    }
    notice?.let { ErrorDialog(it) { notice = null } }
}

private fun createLedger(store: AndroidLedgerStore, currency: String) {
    val created = Ledger(UUID.randomUUID().toString(), currency, 2)
    store.replace(created)
    store.writeTransferState(TransferState(revision = created.revision))
}

@Composable
private fun rememberActionRunner(backups: AndroidBackupManager, refresh: () -> Unit, report: (String?) -> Unit): ActionRunner {
    val scope = rememberCoroutineScope()
    return { action ->
        scope.launch(Dispatchers.IO) {
            val result = runCatching {
                action()
                backups.afterFinancialEdit()
            }
            withContext(Dispatchers.Main) {
                report(result.exceptionOrNull()?.message)
                refresh()
            }
        }
    }
}

@Composable
private fun LedgerShell(
    ledger: Ledger,
    store: AndroidLedgerStore,
    service: LedgerService,
    backups: AndroidBackupManager,
    runAction: ActionRunner,
    refresh: () -> Unit,
) {
    var screen by rememberSaveable { mutableStateOf(AppScreen.OVERVIEW) }
    var month by rememberSaveable { mutableStateOf(AndroidClock.today().take(7)) }
    Surface(Modifier.fillMaxSize()) {
        Scaffold(
            topBar = { Text("cofrinho.", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(20.dp, 16.dp)) },
            bottomBar = { AppNavigation(screen) { screen = it } },
        ) { padding ->
            Column(Modifier.padding(padding).padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (screen == AppScreen.TRANSFER) {
                    TransferScreen(store, backups, refresh)
                    return@Column
                }
                MonthNavigator(month) { month = it }
                MonthScreen(screen, MonthContext(ledger, month, service, runAction))
            }
        }
    }
}

@Composable
private fun MonthScreen(screen: AppScreen, context: MonthContext) {
    when (screen) {
        AppScreen.OVERVIEW -> OverviewScreen(context)
        AppScreen.EXPENSES -> ExpensesScreen(context)
        AppScreen.FIXED -> FixedCostsScreen(context)
        AppScreen.INCOME -> IncomeScreen(context)
        AppScreen.TRANSFER -> Unit
    }
}

@Composable
private fun AppNavigation(current: AppScreen, select: (AppScreen) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        AppScreen.entries.forEach { screen ->
            TextButton(onClick = { select(screen) }) { Text(if (screen == current) "• ${screen.label}" else screen.label) }
        }
    }
}

@Composable
private fun SetupScreen(onCreate: (String) -> Unit) {
    var currency by rememberSaveable { mutableStateOf("BRL") }
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Set up your ledger", style = MaterialTheme.typography.headlineMedium)
        Text("Choose one currency. This ledger keeps it permanently.")
        TextInput(currency, { currency = it.uppercase().take(3) }, "Currency code")
        Button(onClick = { onCreate(currency) }, enabled = currency.matches(Regex("[A-Z]{3}"))) { Text("Create ledger") }
    }
}
