package za.co.tailorbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import za.co.tailorbook.app.Customers
import za.co.tailorbook.app.Lock
import za.co.tailorbook.app.R
import za.co.tailorbook.app.Sync
import za.co.tailorbook.app.ui.theme.ErrorText
import za.co.tailorbook.app.ui.theme.Muted

/** Shows the app, or the lock screen instead. What was being typed is still there after unlocking. */
@Composable
fun LockGate(content: @Composable () -> Unit) {
    val reason by Lock.reason.collectAsState()
    val kept = rememberSaveableStateHolder()

    when (val current = reason) {
        null -> kept.SaveableStateProvider("app", content)
        else -> LockScreen(current)
    }
}

@Composable
private fun LockScreen(reason: Lock.Reason) {
    var notOnline by remember { mutableStateOf(0) }
    var askLogout by remember { mutableStateOf(false) }
    val sync by Sync.status.collectAsState()
    val changed by Customers.changed.collectAsState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(changed) { notOnline = Customers.countNotOnline() }

    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        CardBox {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val (title, text) = when (reason) {
                    Lock.Reason.SWITCHED_OFF -> "Your account is switched off" to
                        "Your customers and their measurements are safe. Please contact us to switch your account on again."
                    Lock.Reason.TOO_LONG_OFFLINE -> "Please connect to the internet" to
                        "TailorBook needs internet at least once every 7 days. Your customers and their measurements are safe. " +
                        "Turn on Wi-Fi or data, and the app opens again."
                }

                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                Text(text, color = Muted, textAlign = TextAlign.Center)
                if (notOnline > 0) {
                    Text(
                        "Changes to ${if (notOnline == 1) "1 customer" else "$notOnline customers"} are saved on this phone, " +
                            "not online yet. They are kept.",
                        color = Muted,
                        textAlign = TextAlign.Center,
                    )
                }
                if (sync.error.isNotEmpty()) {
                    Text(sync.error, color = ErrorText, textAlign = TextAlign.Center)
                }

                ActionButton("Try again", { scope.launch { Sync.refresh() } }, modifier = Modifier.fillMaxWidth(), icon = R.drawable.ic_arrows_rotate, busy = sync.busy)
                TextButton(onClick = { askLogout = true }) { Text("Log out") }
            }
        }
    }

    if (askLogout) LogoutDialog(onDismiss = { askLogout = false })
}
