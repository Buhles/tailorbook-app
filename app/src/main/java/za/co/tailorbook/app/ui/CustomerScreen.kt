package za.co.tailorbook.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch
import za.co.tailorbook.app.Auth
import za.co.tailorbook.app.Conflict
import za.co.tailorbook.app.Customer
import za.co.tailorbook.app.Customers
import za.co.tailorbook.app.PhoneLink
import za.co.tailorbook.app.R
import za.co.tailorbook.app.SyncWorker
import za.co.tailorbook.app.dueDetail
import za.co.tailorbook.app.measurementText
import za.co.tailorbook.app.ui.theme.BarLine
import za.co.tailorbook.app.ui.theme.DeleteButton
import za.co.tailorbook.app.ui.theme.ErrorText
import za.co.tailorbook.app.ui.theme.GrayButton
import za.co.tailorbook.app.ui.theme.Muted
import za.co.tailorbook.app.ui.theme.PhoneGreen
import za.co.tailorbook.app.ui.theme.TextColor
import za.co.tailorbook.app.ui.theme.WarningText
import za.co.tailorbook.app.ui.theme.dueColors

/** One customer, like the website's customer page. */
@Composable
fun CustomerScreen(uuid: String, onBack: () -> Unit, onEdit: () -> Unit, onNew: () -> Unit) {
    var customer by remember { mutableStateOf<Customer?>(null) }
    var askDelete by remember { mutableStateOf(false) }
    val changed by Customers.changed.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(uuid, changed) {
        customer = Customers.find(uuid)
        if (customer == null) onBack() // deleted, here or somewhere else
    }

    fun solve(keepThisPhone: Boolean) {
        scope.launch {
            Customers.solveConflict(uuid, keepThisPhone)
            SyncWorker.schedule(context)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            BackButton("All customers", onBack)
            ActionButton("New customer", onNew, icon = R.drawable.ic_plus, small = true)
        }

        customer?.let { current ->
            current.conflict?.let { ConflictBox(current, it, onChoose = ::solve) }
            current.error?.let { error ->
                CardBox {
                    Text("Not saved online yet", color = ErrorText, fontWeight = FontWeight.SemiBold)
                    Text("$error Tap Edit to correct it.")
                }
            }

            CustomerDetails(current, onEdit)

            if (current.conflict == null) {
                ActionButton(
                    "Delete this customer",
                    { askDelete = true },
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 24.dp),
                    color = DeleteButton,
                    textColor = Color(0xFF1F2937),
                    small = true,
                )
            }
        }
    }

    if (askDelete) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text("Delete ${customer?.firstName}?") },
            text = { Text("You will not see them in your list anymore.") },
            confirmButton = {
                TextButton(onClick = {
                    askDelete = false
                    scope.launch {
                        Customers.delete(uuid)
                        SyncWorker.schedule(context)
                    }
                }) { Text("Delete", color = ErrorText) }
            },
            dismissButton = { TextButton(onClick = { askDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun CustomerDetails(customer: Customer, onEdit: () -> Unit) {
    val context = LocalContext.current
    val whatsApp = PhoneLink.whatsApp(customer.phone, Auth.countryCode)
    val call = PhoneLink.call(customer.phone, Auth.countryCode)

    CardBox {
        Text(customer.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        if (customer.phone.isNullOrEmpty()) {
            Text("No phone number saved", color = Muted)
        } else {
            SelectionContainer { Text(customer.phone, color = Muted, style = MaterialTheme.typography.titleMedium) }
        }
        if (customer.isWaiting) {
            Text("Saved on this phone, waiting to sync", color = WarningText, style = MaterialTheme.typography.bodySmall)
        }

        Row(modifier = Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            whatsApp?.let { BigButton("WhatsApp", R.drawable.ic_whatsapp, PhoneGreen, Color.White, Modifier.weight(1f)) { openLink(context, it) } }
            call?.let { BigButton("Call", R.drawable.ic_phone, PhoneGreen, Color.White, Modifier.weight(1f)) { openLink(context, it) } }
            if (customer.conflict == null) {
                BigButton("Edit", R.drawable.ic_pen, GrayButton, TextColor, Modifier.weight(1f), onEdit)
            }
        }

        if (!customer.phone.isNullOrEmpty() && whatsApp == null) {
            Text(
                "WhatsApp needs the country code. Save the number as +country code and number to enable it.",
                modifier = Modifier.padding(top = 12.dp),
                color = WarningText,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }

    customer.daysUntilDue()?.let { days ->
        val (background, text) = dueColors(days)
        CardBox(color = background) {
            Text("Due ${dateText(customer.dueDate!!)} (${dueDetail(days)})", color = text, fontWeight = FontWeight.SemiBold)
        }
    }

    SectionTitle("Measurements")
    CardBox {
        // Two next to each other, like the website.
        Customers.MEASUREMENTS.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                pair.forEach { (column, label) ->
                    Column(modifier = Modifier.weight(1f)) {
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(label, modifier = Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodyMedium)
                            Text(measurementText(customer.measurements[column]), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        HorizontalDivider(color = BarLine)
                    }
                }
            }
        }
    }

    if (!customer.notes.isNullOrBlank()) {
        SectionTitle("Notes")
        CardBox { Text(customer.notes) }
    }
}

/** The customer was changed here and somewhere else. Shows what is different and lets the user choose. */
@Composable
private fun ConflictBox(phone: Customer, conflict: Conflict, onChoose: (Boolean) -> Unit) {
    CardBox {
        val online = conflict.online

        if (online == null) {
            Text("Deleted somewhere else", color = ErrorText, fontWeight = FontWeight.SemiBold)
            Text("You changed ${phone.firstName} on this phone, but the customer was deleted on the website or another phone.")
        } else {
            Text("Changed in two places", color = ErrorText, fontWeight = FontWeight.SemiBold)
            Text("${phone.firstName} was also changed on the website or another phone. Which one is right?")

            differences(phone, online).forEach { (label, here, there) ->
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    Text(label, color = Muted, style = MaterialTheme.typography.bodySmall)
                    Text("This phone: $here", fontWeight = FontWeight.Medium)
                    Text("Online: $there", fontWeight = FontWeight.Medium)
                }
            }
        }

        Column(modifier = Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton("Keep this phone's", { onChoose(true) }, modifier = Modifier.fillMaxWidth(), small = true)
            ActionButton(
                if (online == null) "Delete it here too" else "Keep the online one",
                { onChoose(false) },
                modifier = Modifier.fillMaxWidth(),
                color = GrayButton,
                textColor = TextColor,
                small = true,
            )
        }
    }
}

private fun differences(phone: Customer, online: Customer): List<Triple<String, String, String>> {
    fun rows(customer: Customer) = listOf(
        "Name" to customer.name,
        "Phone" to customer.phone.orEmpty(),
        "Due date" to customer.dueDate?.let(::dateText).orEmpty(),
        "Notes" to customer.notes.orEmpty(),
    ) + Customers.MEASUREMENTS.map { (column, label) -> label to measurementText(customer.measurements[column]) }

    return rows(phone).zip(rows(online))
        .filter { (here, there) -> here.second != there.second }
        .map { (here, there) -> Triple(here.first, here.second.ifEmpty { "—" }, there.second.ifEmpty { "—" }) }
}

@Composable
private fun BigButton(text: String, icon: Int, color: Color, textColor: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(color)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AppIcon(icon, size = 24, tint = textColor)
        Text(text, color = textColor, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** "2027-01-02" as "Sat 2 Jan 2027". */
fun dateText(date: String): String =
    LocalDate.parse(date).format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH))
