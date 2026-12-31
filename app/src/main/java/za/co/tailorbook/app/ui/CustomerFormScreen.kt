package za.co.tailorbook.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import kotlinx.coroutines.launch
import za.co.tailorbook.app.Customer
import za.co.tailorbook.app.Customers
import za.co.tailorbook.app.R
import za.co.tailorbook.app.SyncWorker
import za.co.tailorbook.app.measurementText
import za.co.tailorbook.app.parseMeasurement
import za.co.tailorbook.app.ui.theme.Bar
import za.co.tailorbook.app.ui.theme.BarLine
import za.co.tailorbook.app.ui.theme.Input
import za.co.tailorbook.app.ui.theme.InputLine
import za.co.tailorbook.app.ui.theme.Muted

/**
 * Add (uuid = null) or change a customer, like the website's form. Saving works without internet.
 * What is typed stays when the phone is turned or Android closes the app in the background.
 */
@Composable
fun CustomerFormScreen(uuid: String?, onBack: () -> Unit, onSaved: (String) -> Unit) {
    val names = listOf("first_name", "last_name", "phone", "due_date", "notes")
    val empty = (names + Customers.MEASUREMENTS.keys).associateWith { "" }

    // The new customer's uuid is chosen once, so saving twice can never make two customers.
    val savedUuid = rememberSaveable { uuid ?: UUID.randomUUID().toString() }
    var fields by rememberSaveable { mutableStateOf(HashMap(empty)) }
    var original by rememberSaveable { mutableStateOf(if (uuid == null) HashMap(empty) else null) }
    var errors by remember { mutableStateOf(mapOf<String, String>()) }
    var askDiscard by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val focus = LocalFocusManager.current

    LaunchedEffect(uuid) {
        if (uuid != null && original == null) {
            val customer = Customers.find(uuid)
            if (customer == null) {
                onBack()
            } else {
                fields = toFields(customer)
                original = HashMap(fields)
            }
        }
    }

    fun set(name: String, value: String) {
        fields = HashMap(fields).apply { put(name, value) }
        errors = errors - name
    }

    fun back() {
        if (original != null && fields != original) askDiscard = true else onBack()
    }

    fun save() {
        val found = check(fields)
        errors = found
        if (found.isNotEmpty()) {
            showMessage(context, "Please correct the red boxes.")
            return
        }

        focus.clearFocus()
        if (fields == original) {
            onBack()
            return
        }

        busy = true
        scope.launch {
            Customers.save(toCustomer(savedUuid, fields))
            SyncWorker.schedule(context)
            showMessage(context, "Saved")
            onSaved(savedUuid)
        }
    }

    BackHandler { back() }

    val firstName = original?.get("first_name").orEmpty()

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BackButton(if (uuid == null) "All customers" else "Back to $firstName", ::back)
            Text(
                if (uuid == null) "New customer" else "Edit $firstName",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )

            CardBox {
                val nameKeyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next)

                TwoFields(
                    { modifier ->
                        FormField("First name", fields["first_name"]!!, { set("first_name", it) }, modifier, keyboardOptions = nameKeyboard, error = errors["first_name"])
                    },
                    { modifier ->
                        FormField("Last name (optional)", fields["last_name"]!!, { set("last_name", it) }, modifier, keyboardOptions = nameKeyboard, error = errors["last_name"])
                    },
                )
                TwoFields(
                    { modifier -> FormField("Phone", fields["phone"]!!, { set("phone", it) }, modifier, keyboard = KeyboardType.Phone, error = errors["phone"]) },
                    { modifier -> DateField("Due date", fields["due_date"]!!, { set("due_date", it) }, modifier) },
                )
            }

            SectionTitle("Measurements")
            CardBox {
                Customers.MEASUREMENTS.entries.chunked(2).forEach { (first, second) ->
                    TwoFields(
                        { modifier -> FormField(first.value, fields[first.key]!!, { set(first.key, it) }, modifier, keyboard = KeyboardType.Decimal, error = errors[first.key]) },
                        { modifier -> FormField(second.value, fields[second.key]!!, { set(second.key, it) }, modifier, keyboard = KeyboardType.Decimal, error = errors[second.key]) },
                    )
                }
            }

            SectionTitle("Notes")
            CardBox {
                FormField(
                    "Notes",
                    fields["notes"]!!,
                    { set("notes", it) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    singleLine = false,
                    minLines = 4,
                    placeholder = "Anything you would write beside the measurements…",
                    error = errors["notes"],
                )
            }
        }

        // Always visible, so nobody has to scroll to find it.
        Column(modifier = Modifier.background(Bar)) {
            HorizontalDivider(color = BarLine)
            ActionButton("Save", ::save, modifier = Modifier.fillMaxWidth().padding(12.dp), enabled = original != null, busy = busy)
        }
    }

    if (askDiscard) {
        AlertDialog(
            onDismissRequest = { askDiscard = false },
            title = { Text("Leave without saving?") },
            text = { Text("What you typed will be lost.") },
            confirmButton = { TextButton(onClick = { askDiscard = false }) { Text("Keep typing") } },
            dismissButton = { TextButton(onClick = onBack) { Text("Leave") } },
        )
    }
}

/** Two boxes next to each other. */
@Composable
private fun TwoFields(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    Row(modifier = Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        first(Modifier.weight(1f))
        second(Modifier.weight(1f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier) {
    var isOpen by remember { mutableStateOf(false) }

    Column(modifier = modifier) {
        Text(label, color = Muted, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Row(
            modifier = Modifier
                .padding(top = 4.dp)
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Input)
                .border(1.dp, InputLine, RoundedCornerShape(8.dp))
                .clickable { isOpen = true }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (value.isEmpty()) "Choose" else dateText(value).substringAfter(' '),
                modifier = Modifier.weight(1f),
                color = if (value.isEmpty()) Muted else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            AppIcon(R.drawable.ic_calendar_days, size = 16, tint = Muted)
        }
    }

    if (isOpen) {
        // The calendar counts in UTC, so no time zone can move the date by a day.
        val state = rememberDatePickerState(
            initialSelectedDateMillis = value.ifEmpty { null }?.let { LocalDate.parse(it).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() },
        )

        DatePickerDialog(
            onDismissRequest = { isOpen = false },
            confirmButton = {
                TextButton(onClick = {
                    onChange(state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }.orEmpty())
                    isOpen = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = {
                    onChange("")
                    isOpen = false
                }) { Text("No date") }
            },
        ) {
            DatePicker(state)
        }
    }
}

private fun toFields(customer: Customer): HashMap<String, String> = hashMapOf(
    "first_name" to customer.firstName,
    "last_name" to customer.lastName,
    "phone" to customer.phone.orEmpty(),
    "due_date" to customer.dueDate.orEmpty(),
    "notes" to customer.notes.orEmpty(),
).apply {
    customer.measurements.forEach { (column, value) -> put(column, if (value == null) "" else measurementText(value)) }
}

/** The same limits as the website (CustomerController::rules). */
private fun check(fields: Map<String, String>): Map<String, String> = buildMap {
    if (fields["first_name"]!!.isBlank()) put("first_name", "Please fill in a name")
    for (name in listOf("first_name", "last_name", "phone")) {
        if (fields[name]!!.length > 255) put(name, "Too long")
    }
    if (fields["notes"]!!.length > 5000) put("notes", "Too long (5000 letters at most)")
    for (name in Customers.MEASUREMENTS.keys) {
        try {
            parseMeasurement(fields[name]!!)
        } catch (e: NumberFormatException) {
            put(name, "A number up to 1000")
        }
    }
}

// Without spaces around it and empty as null, exactly as the server saves it.
private fun toCustomer(uuid: String, fields: Map<String, String>): Customer {
    fun text(name: String) = fields[name]!!.trim().ifEmpty { null }

    return Customer(
        uuid = uuid,
        firstName = text("first_name")!!,
        lastName = text("last_name").orEmpty(),
        phone = text("phone"),
        dueDate = text("due_date"),
        notes = text("notes"),
        measurements = Customers.MEASUREMENTS.keys.associateWith { parseMeasurement(fields[it]!!) },
    )
}
