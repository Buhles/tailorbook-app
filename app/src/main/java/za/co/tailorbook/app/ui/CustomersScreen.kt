package za.co.tailorbook.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import za.co.tailorbook.app.ApiException
import za.co.tailorbook.app.Auth
import za.co.tailorbook.app.Customer
import za.co.tailorbook.app.Customers
import za.co.tailorbook.app.Export
import za.co.tailorbook.app.PhoneLink
import za.co.tailorbook.app.R
import za.co.tailorbook.app.Sync
import za.co.tailorbook.app.dueLabel
import za.co.tailorbook.app.ui.theme.Card
import za.co.tailorbook.app.ui.theme.CountBadge
import za.co.tailorbook.app.ui.theme.ErrorText
import za.co.tailorbook.app.ui.theme.GrayButton
import za.co.tailorbook.app.ui.theme.InputLine
import za.co.tailorbook.app.ui.theme.Muted
import za.co.tailorbook.app.ui.theme.PhoneGreen
import za.co.tailorbook.app.ui.theme.TextColor
import za.co.tailorbook.app.ui.theme.WarningText
import za.co.tailorbook.app.ui.theme.dueColors

/** The customers saved on this phone. Pull down to sync now. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomersScreen(
    query: String,
    listState: LazyListState,
    onQueryChange: (String) -> Unit,
    onOpen: (String) -> Unit,
    onNew: () -> Unit,
) {
    var customers by remember { mutableStateOf<List<Customer>?>(null) } // null: not read yet
    var isExporting by remember { mutableStateOf(false) }
    val changed by Customers.changed.collectAsState()
    val sync by Sync.status.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(changed) { customers = Customers.getAll() }

    val all = customers.orEmpty()
    val shown = remember(customers, query) { all.filter { it.matches(query) } }

    fun export() {
        isExporting = true
        scope.launch {
            try {
                Export.share(context)
            } catch (e: ApiException) {
                showMessage(context, if (e.status == 0) "You need internet to export to Excel." else e.message.orEmpty())
            }
            isExporting = false
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search name or phone", color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Card, unfocusedContainerColor = Card, unfocusedBorderColor = InputLine),
                trailingIcon = if (query.isNotEmpty()) {
                    { TextButton(onClick = { onQueryChange("") }) { Text("Clear") } }
                } else {
                    null
                },
                modifier = Modifier.weight(1f),
            )
            ActionButton("New", onNew, icon = R.drawable.ic_plus)
        }

        SyncLine(all, sync)

        PullToRefreshBox(isRefreshing = sync.busy, onRefresh = { scope.launch { Sync.refresh() } }, modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(shown, key = { it.uuid }) { CustomerRow(it, onClick = { onOpen(it.uuid) }) }

                if (customers != null && shown.isEmpty()) {
                    item { EmptyList(if (all.isEmpty()) "" else query, onNew) }
                }

                if (all.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (all.size == 1) "1 customer" else "${all.size} customers",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.background(CountBadge, RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 8.dp),
                            )
                            ActionButton(
                                "Export to Excel",
                                { export() },
                                icon = R.drawable.ic_file_export,
                                color = GrayButton,
                                textColor = TextColor,
                                busy = isExporting,
                                small = true,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Is everything saved online? */
@Composable
private fun SyncLine(customers: List<Customer>, sync: Sync.Status) {
    val waiting = customers.count { it.isWaiting }
    val problems = customers.count { it.error != null || it.conflict != null }
    val (text, color) = when {
        problems > 0 -> (if (problems == 1) "1 customer needs your attention" else "$problems customers need your attention") to ErrorText
        sync.error.isNotEmpty() -> sync.error to WarningText
        waiting > 0 -> (if (waiting == 1) "1 change waiting for internet" else "$waiting changes waiting for internet") to WarningText
        sync.busy -> "Syncing…" to Muted
        else -> "All saved online" to Muted
    }

    Text(text, color = color, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp))
}

@Composable
private fun EmptyList(query: String, onNew: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (query.isEmpty()) {
            Text("No customers yet.", color = Muted, style = MaterialTheme.typography.titleMedium)
            Text("Tap + New to add your first one.", color = Muted)
        } else {
            Text("No customer matches “$query”.", color = Muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onNew) { Text("+ Add a new customer") }
        }
    }
}

@Composable
private fun CustomerRow(customer: Customer, onClick: () -> Unit) {
    val context = LocalContext.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(1.dp, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .background(Card)
            .clickable(onClick = onClick)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                customer.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!customer.phone.isNullOrEmpty()) {
                Text(customer.phone, color = Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            customer.daysUntilDue()?.let { days ->
                val (background, text) = dueColors(days)
                Badge(dueLabel(days), background, text)
            }
            when {
                customer.conflict != null -> Badge("Changed in two places", Color(0xFFFEE2E2), Color(0xFFB91C1C))
                customer.error != null -> Badge("Not saved online", Color(0xFFFEE2E2), Color(0xFFB91C1C))
                customer.isWaiting -> Badge("Waiting to sync", Color(0xFFFEF3C7), Color(0xFF92400E))
            }
        }

        PhoneLink.whatsApp(customer.phone, Auth.countryCode)?.let {
            RoundButton(R.drawable.ic_whatsapp, "WhatsApp ${customer.firstName}", PhoneGreen) { openLink(context, it) }
        }
        PhoneLink.call(customer.phone, Auth.countryCode)?.let {
            RoundButton(R.drawable.ic_phone, "Call ${customer.firstName}", PhoneGreen) { openLink(context, it) }
        }
    }
}
