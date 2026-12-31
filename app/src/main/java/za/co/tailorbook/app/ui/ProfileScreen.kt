package za.co.tailorbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import za.co.tailorbook.app.ApiException
import za.co.tailorbook.app.Auth
import za.co.tailorbook.app.BuildConfig
import za.co.tailorbook.app.Customers
import za.co.tailorbook.app.Db
import za.co.tailorbook.app.R
import za.co.tailorbook.app.Sync
import za.co.tailorbook.app.ui.theme.AppTheme
import za.co.tailorbook.app.ui.theme.DeleteButton
import za.co.tailorbook.app.ui.theme.ErrorText
import za.co.tailorbook.app.ui.theme.GrayButton
import za.co.tailorbook.app.ui.theme.Muted
import za.co.tailorbook.app.ui.theme.TextColor

/** The website's profile page. Changing the profile or password needs internet. */
@Composable
fun ProfileScreen(onBack: () -> Unit) {
    var askLogout by remember { mutableStateOf(false) }
    val profileChanged by Auth.profileChanged.collectAsState()
    val context = LocalContext.current

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BackButton("All customers", onBack)

        CardBox {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val (name, email) = remember(profileChanged) { Auth.userName to Auth.userEmail }
                ProfilePhoto(name, size = 64)
                Column {
                    Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(email, color = Muted)
                }
            }
        }

        SyncBox()

        CardBox {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Dark mode", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Switch(checked = AppTheme.dark, onCheckedChange = { AppTheme.toggle() })
            }
        }

        ProfileForm()
        PasswordForm()

        CardBox {
            Text("More security", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("Two-factor login and logging out other browsers are on the website.", color = Muted, modifier = Modifier.padding(vertical = 8.dp))
            ActionButton("Open the website", { openLink(context, BuildConfig.API_URL + "/user/profile") }, color = GrayButton, textColor = TextColor, small = true)
        }

        ActionButton("Log out", { askLogout = true }, modifier = Modifier.fillMaxWidth(), color = DeleteButton, textColor = Color(0xFF1F2937))
        Text("TailorBook ${BuildConfig.VERSION_NAME}", color = Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.CenterHorizontally))
    }

    if (askLogout) LogoutDialog(onDismiss = { askLogout = false })
}

@Composable
private fun SyncBox() {
    val sync by Sync.status.collectAsState()
    val changed by Customers.changed.collectAsState()
    var text by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    LaunchedEffect(changed, sync) {
        val notOnline = Customers.countNotOnline()
        val last = Db.getState("synced_at")?.let { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it)) }
        text = (if (notOnline == 0) "All saved online." else "$notOnline not saved online yet.") + (last?.let { "\nLast sync: $it" } ?: "")
    }

    CardBox {
        Text("Syncing", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(text, color = Muted, modifier = Modifier.padding(vertical = 8.dp))
        if (sync.error.isNotEmpty()) {
            Text(sync.error, color = ErrorText, modifier = Modifier.padding(bottom = 8.dp))
        }
        ActionButton("Sync now", { scope.launch { Sync.refresh() } }, icon = R.drawable.ic_arrows_rotate, busy = sync.busy, small = true)
    }
}

@Composable
private fun ProfileForm() {
    var name by rememberSaveable { mutableStateOf(Auth.userName) }
    var email by rememberSaveable { mutableStateOf(Auth.userEmail) }

    SaveForm("Profile information", "Profile saved", isFilled = name.isNotBlank() && email.isNotBlank(), save = { Auth.updateProfile(name.trim(), email.trim()) }) {
        FormField("Name", name, { name = it })
        FormField("Email", email, { email = it }, keyboard = KeyboardType.Email)
    }
}

@Composable
private fun PasswordForm() {
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }

    SaveForm(
        "Change password",
        "Password changed. Your other phones are logged out.",
        isFilled = current.isNotEmpty() && new.isNotEmpty() && confirm.isNotEmpty(),
        save = {
            Auth.updatePassword(current, new, confirm)
            current = ""
            new = ""
            confirm = ""
        },
    ) {
        FormField("Current password", current, { current = it }, keyboard = KeyboardType.Password, password = true)
        FormField("New password", new, { new = it }, keyboard = KeyboardType.Password, password = true)
        FormField("New password again", confirm, { confirm = it }, keyboard = KeyboardType.Password, password = true)
    }
}

/** A card with boxes and a Save button that sends them to the server. */
@Composable
private fun SaveForm(title: String, doneMessage: String, isFilled: Boolean, save: suspend () -> Unit, fields: @Composable () -> Unit) {
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    CardBox {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            fields()
            if (error.isNotEmpty()) {
                Text(error, color = ErrorText)
            }
            ActionButton(
                "Save",
                {
                    error = ""
                    busy = true
                    scope.launch {
                        try {
                            save()
                            showMessage(context, doneMessage)
                        } catch (e: ApiException) {
                            error = if (e.status == 0) "You need internet to change this." else e.message.orEmpty()
                        }
                        busy = false
                    }
                },
                enabled = isFilled,
                busy = busy,
                small = true,
            )
        }
    }
}
