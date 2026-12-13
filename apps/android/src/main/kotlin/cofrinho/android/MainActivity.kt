package cofrinho.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                runCatching { AndroidLedgerStore(this@MainActivity) }
                    .fold({ CofrinhoApp(it) }, { IncompatibleDatabaseScreen(it.message.orEmpty()) })
            }
        }
    }
}

@Composable
private fun IncompatibleDatabaseScreen(message: String) {
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Incompatible ledger", style = MaterialTheme.typography.headlineMedium)
        Text(message)
        Text("This release requires a new ledger. Reset app storage or create a fresh ledger before importing new-format data.")
    }
}
