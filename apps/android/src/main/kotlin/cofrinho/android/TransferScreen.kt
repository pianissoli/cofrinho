package cofrinho.android

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun TransferScreen(store: AndroidLedgerStore, backups: AndroidBackupManager, refresh: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val controller = remember { AndroidTransferController(context, store, backups) }
    var notice by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.cofrinho+json")) { uri ->
        if (uri != null) scope.reportResult({ notice = it }, "Ledger exported; editing is handed off.") { controller.export(uri) }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.reportResult({ notice = it }, "Import ready; use the CLI for explicit conflict choice.") { controller.preview(uri) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Transfer", style = MaterialTheme.typography.headlineMedium)
        Text("Use format 3 .cofrinho files between phone and CLI. Format 2 files can still be imported.")
        Button(onClick = { exportLauncher.launch("cofrinho-ledger.cofrinho") }) { Text("Export ledger") }
        Button(onClick = { importLauncher.launch(arrayOf("application/*", "text/*", "*/*")) }) { Text("Preview import") }
        if (store.readTransferState().handedOff) Button(onClick = { controller.resumeEditing(); refresh() }) { Text("Resume editing") }
    }
    notice?.let { ErrorDialog(it) { notice = null } }
}

/** Runs work off the main thread and reports its error message, or successMessage when it finishes cleanly. */
private fun CoroutineScope.reportResult(report: (String) -> Unit, successMessage: String, work: () -> Unit) {
    launch(Dispatchers.IO) {
        val result = runCatching(work)
        withContext(Dispatchers.Main) { report(result.exceptionOrNull()?.message ?: successMessage) }
    }
}
