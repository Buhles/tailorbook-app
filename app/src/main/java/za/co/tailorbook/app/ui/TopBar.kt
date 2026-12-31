package za.co.tailorbook.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import za.co.tailorbook.app.Auth
import za.co.tailorbook.app.Customers
import za.co.tailorbook.app.R
import za.co.tailorbook.app.ui.theme.AppTheme
import za.co.tailorbook.app.ui.theme.Bar
import za.co.tailorbook.app.ui.theme.BarLine
import za.co.tailorbook.app.ui.theme.Muted

/** The website's top bar: the logo, the moon / sun button and the account menu. */
@Composable
fun TopBar(onHome: () -> Unit, onProfile: () -> Unit) {
    var isMenuOpen by remember { mutableStateOf(false) }
    var askLogout by remember { mutableStateOf(false) }
    val profileChanged by Auth.profileChanged.collectAsState()

    Column(modifier = Modifier.background(Bar).statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(60.dp).padding(start = 4.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.clip(CircleShape).clickable(onClick = onHome).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(R.drawable.ic_nav_scissors, size = 20)
                Text("TailorBook", modifier = Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }

            Box(modifier = Modifier.weight(1f))
            ThemeButton()

            key(profileChanged) {
                Box {
                    Box(
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .clip(CircleShape)
                            .clickable { isMenuOpen = true }
                            .semantics { contentDescription = "Account menu" },
                    ) {
                        ProfilePhoto(Auth.userName)
                    }

                    DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Text(Auth.userName, fontWeight = FontWeight.SemiBold)
                            Text(Auth.userEmail, color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        HorizontalDivider()
                        DropdownMenuItem(text = { Text("Profile") }, onClick = { isMenuOpen = false; onProfile() })
                        DropdownMenuItem(text = { Text("Log out") }, onClick = { isMenuOpen = false; askLogout = true })
                    }
                }
            }
        }
        HorizontalDivider(color = BarLine)
    }

    if (askLogout) LogoutDialog(onDismiss = { askLogout = false })
}

@Composable
fun ThemeButton() {
    IconButton(onClick = { AppTheme.toggle() }) {
        AppIcon(
            if (AppTheme.dark) R.drawable.ic_sun else R.drawable.ic_moon,
            size = 20,
            tint = Muted,
            description = if (AppTheme.dark) "Light mode" else "Dark mode",
        )
    }
}

@Composable
fun LogoutDialog(onDismiss: () -> Unit) {
    var notOnline by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { notOnline = Customers.countNotOnline() }
    val count = notOnline ?: return

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (count > 0) "Not everything is online yet" else "Log out?") },
        text = {
            Text(
                if (count > 0) {
                    "Changes to ${if (count == 1) "1 customer" else "$count customers"} are only on this phone. " +
                        "If you log out now, they are lost. Connect to the internet first, so they can be saved online."
                } else {
                    "Your customers are removed from this phone. They stay saved online. You need internet to log in again."
                },
            )
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    scope.launch { Auth.logout() }
                },
            ) { Text(if (count > 0) "Log out and lose them" else "Log out") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}
