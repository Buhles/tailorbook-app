package za.co.tailorbook.app

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class Customer(
    val uuid: String,
    val firstName: String,
    val lastName: String,
    val phone: String?,
    val dueDate: String?, // "2027-01-31"
    val notes: String?,
    val measurements: Map<String, Double?>, // the keys of Customers.MEASUREMENTS
    val isWaiting: Boolean = false, // a change still has to go to the server
    val error: String? = null, // why the server didn't accept the change
    val conflict: Conflict? = null, // also changed somewhere else: the user must choose
) {
    val name: String
        get() = "$firstName $lastName".trim()

    /** Whole days until the due date, negative when overdue, or null without a due date. */
    fun daysUntilDue(today: LocalDate = LocalDate.now()): Int? =
        dueDate?.let { ChronoUnit.DAYS.between(today, LocalDate.parse(it)).toInt() }

    /** The same search as the website: every word must be in the name or the phone number. */
    fun matches(query: String): Boolean {
        val phoneDigits = phone.orEmpty().filter { it.isDigit() }

        return query.split(Regex("\\s+")).filter { it.isNotEmpty() }.all { word ->
            val wordDigits = word.filter { it.isDigit() }
            name.contains(word, ignoreCase = true) || (wordDigits.isNotEmpty() && phoneDigits.contains(wordDigits))
        }
    }
}

/** The version on the server, when the customer was changed there too. online = null: deleted there. */
data class Conflict(val online: Customer?)

// The customers saved on this phone.
object Customers {

    // The same names and order as Customer::MEASUREMENTS on the website.
    val MEASUREMENTS = mapOf(
        "chest" to "Bust",
        "waist" to "Waist",
        "hips" to "Hips",
        "shoulder" to "Shoulder",
        "top_length" to "Top length",
        "bottom_length" to "Bottom length",
        "skirt_length" to "Skirt length",
        "arm_hole" to "Arm hole",
        "bicep" to "Bicep",
        "sleeve_length" to "Sleeve length",
    )

    // Goes up when the customers on the phone changed, so the screens read them again.
    val changed = MutableStateFlow(0)

    private val TEXTS = listOf("first_name", "last_name", "phone", "due_date", "notes")

    /** Newest first, like the website. */
    suspend fun getAll(): List<Customer> = Db.query { db ->
        db.rawQuery("SELECT * FROM customers WHERE deleted = 0 ORDER BY rowid DESC", null).use { cursor ->
            buildList { while (cursor.moveToNext()) add(fromCursor(cursor)) }
        }
    }

    suspend fun find(uuid: String): Customer? = Db.query { db ->
        db.rawQuery("SELECT * FROM customers WHERE uuid = ? AND deleted = 0", arrayOf(uuid)).use { cursor ->
            if (cursor.moveToFirst()) fromCursor(cursor) else null
        }
    }

    /** How many changes still have to go to the server. */
    suspend fun countWaiting(): Int = Db.query { db ->
        db.rawQuery("SELECT COUNT(*) FROM customers WHERE $WAITING", null).use { it.moveToFirst(); it.getInt(0) }
    }

    /** Everything that logging out would lose: waiting, not accepted, or waiting for a choice. */
    suspend fun countNotOnline(): Int = Db.query { db ->
        db.rawQuery("SELECT COUNT(*) FROM customers WHERE pending > 0", null).use { it.moveToFirst(); it.getInt(0) }
    }

    // ---------------------------------------------------------------------------------------------
    // Changes made on this phone. They are saved here first; SyncWorker.schedule() sends them.
    // ---------------------------------------------------------------------------------------------

    /** Add or change a customer. */
    suspend fun save(customer: Customer) {
        Db.transaction { db ->
            val values = ContentValues().apply {
                put("first_name", customer.firstName)
                put("last_name", customer.lastName)
                put("phone", customer.phone)
                put("due_date", customer.dueDate)
                put("notes", customer.notes)
                customer.measurements.forEach { (column, value) -> put(column, value) }
            }

            if (db.update("customers", values, "uuid = ?", arrayOf(customer.uuid)) == 0) {
                values.put("uuid", customer.uuid)
                values.put("sync_version", 0) // the server doesn't have it yet
                db.insertOrThrow("customers", null, values)
            }
            markChanged(db, customer.uuid)
        }
        changed.value++
    }

    suspend fun delete(uuid: String) {
        Db.transaction { db ->
            // Never sent to the server: nobody else has to know.
            if (db.delete("customers", "uuid = ? AND sync_version = 0 AND sent IS NULL", arrayOf(uuid)) == 0) {
                db.execSQL("UPDATE customers SET deleted = 1 WHERE uuid = ?", arrayOf(uuid))
                markChanged(db, uuid)
            }
        }
        changed.value++
    }

    /** The customer was changed here and on the server: keep this phone's version, or the one online. */
    suspend fun solveConflict(uuid: String, keepThisPhone: Boolean) {
        Db.transaction { db ->
            val online = db.rawQuery("SELECT conflict FROM customers WHERE uuid = ?", arrayOf(uuid)).use {
                if (it.moveToFirst() && !it.isNull(0)) JSONObject(it.getString(0)) else null
            } ?: return@transaction

            if (keepThisPhone) {
                db.execSQL(
                    "UPDATE customers SET sync_version = ?, conflict = NULL WHERE uuid = ?",
                    arrayOf<Any>(online.getLong("sync_version"), uuid),
                )
                markChanged(db, uuid)
            } else {
                replaceWithServer(db, online)
            }
        }
        changed.value++
    }

    private fun markChanged(db: SQLiteDatabase, uuid: String) {
        db.execSQL("UPDATE customers SET pending = pending + 1, error = NULL WHERE uuid = ?", arrayOf(uuid))
    }

    // ---------------------------------------------------------------------------------------------
    // Used by Sync.kt
    // ---------------------------------------------------------------------------------------------

    private const val WAITING = "pending > 0 AND conflict IS NULL AND error IS NULL"

    /** One change on its way to the server. */
    class Change(val uuid: String, val pending: Int, val data: JSONObject, val sentBefore: List<JSONObject>)

    /** The next changes to send. Remembers what is sent, in case the answer never comes. */
    fun takeWaiting(db: SQLiteDatabase): List<Change> {
        val changes = db.rawQuery("SELECT * FROM customers WHERE $WAITING ORDER BY rowid LIMIT 50", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val uuid = cursor.getString(cursor.getColumnIndexOrThrow("uuid"))
                    val data = JSONObject()
                        .put("uuid", uuid)
                        .put("base_version", cursor.getLong(cursor.getColumnIndexOrThrow("sync_version")))
                        .put("deleted", cursor.getInt(cursor.getColumnIndexOrThrow("deleted")) == 1)
                    for (column in TEXTS + MEASUREMENTS.keys) {
                        val index = cursor.getColumnIndexOrThrow(column)
                        data.put(
                            column,
                            when {
                                cursor.isNull(index) -> JSONObject.NULL
                                column in TEXTS -> cursor.getString(index)
                                else -> cursor.getDouble(index)
                            },
                        )
                    }
                    val sent = JSONArray(cursor.getString(cursor.getColumnIndexOrThrow("sent")) ?: "[]")
                    add(
                        Change(
                            uuid,
                            cursor.getInt(cursor.getColumnIndexOrThrow("pending")),
                            data,
                            (0 until sent.length()).map { sent.getJSONObject(it) },
                        ),
                    )
                }
            }
        }

        changes.filter { change -> change.sentBefore.none { isSame(it, change.data) } }.forEach { change ->
            val sent = JSONArray(change.sentBefore + change.data)
            db.execSQL("UPDATE customers SET sent = ? WHERE uuid = ?", arrayOf(sent.toString(), change.uuid))
        }

        return changes
    }

    /** The server's answer to one change (see CustomerSyncController@saveChanges). */
    fun handleAnswer(db: SQLiteDatabase, change: Change, answer: JSONObject) {
        val row = db.rawQuery("SELECT pending, deleted FROM customers WHERE uuid = ?", arrayOf(change.uuid)).use {
            if (it.moveToFirst()) it.getInt(0) to (it.getInt(1) == 1) else return
        }
        val isChangedAgain = row.first != change.pending
        val isDeletedHere = row.second
        val online = answer.optJSONObject("customer")

        // There is an answer, so nothing is unsure any more.
        db.execSQL("UPDATE customers SET sent = NULL WHERE uuid = ?", arrayOf(change.uuid))

        when (answer.getString("status")) {
            "saved" -> when {
                // Changed again while this was being sent: that change still has to go.
                isChangedAgain -> setVersion(db, change.uuid, online?.getLong("sync_version") ?: 0)
                online == null -> db.delete("customers", "uuid = ?", arrayOf(change.uuid))
                else -> replaceWithServer(db, online)
            }

            "conflict" -> when {
                online == null -> return
                // The server's version is what this phone sent before, but the answer got lost. No real conflict.
                change.sentBefore.any { isSame(it, online) } -> setVersion(db, change.uuid, online.getLong("sync_version"))
                // Deleted here, but changed by somebody else: show the customer again with the new information.
                isDeletedHere -> replaceWithServer(db, online)
                else -> db.execSQL("UPDATE customers SET conflict = ? WHERE uuid = ?", arrayOf(online.toString(), change.uuid))
            }

            "invalid" -> when {
                isChangedAgain -> return
                isDeletedHere -> db.delete("customers", "uuid = ?", arrayOf(change.uuid))
                else -> {
                    val errors = answer.getJSONObject("errors")
                    val message = errors.getJSONArray(errors.keys().next()).getString(0)
                    db.execSQL("UPDATE customers SET error = ? WHERE uuid = ?", arrayOf(message, change.uuid))
                }
            }
        }
    }

    /** A customer that changed on the server. A change waiting on this phone is never overwritten. */
    fun saveFromServer(db: SQLiteDatabase, data: JSONObject) {
        val isWaiting = db.rawQuery("SELECT 1 FROM customers WHERE uuid = ? AND pending > 0", arrayOf(data.getString("uuid")))
            .use { it.moveToFirst() }

        if (!isWaiting) replaceWithServer(db, data)
    }

    private fun setVersion(db: SQLiteDatabase, uuid: String, version: Long) {
        db.execSQL("UPDATE customers SET sync_version = ? WHERE uuid = ?", arrayOf<Any>(version, uuid))
    }

    private fun replaceWithServer(db: SQLiteDatabase, data: JSONObject) {
        val uuid = data.getString("uuid")

        if (data.getBoolean("deleted")) {
            db.delete("customers", "uuid = ?", arrayOf(uuid))
            return
        }

        val values = ContentValues().apply {
            put("sync_version", data.getLong("sync_version"))
            for (column in TEXTS) {
                put(column, if (data.isNull(column)) null else data.getString(column))
            }
            for (column in MEASUREMENTS.keys) {
                put(column, if (data.isNull(column)) null else data.getDouble(column))
            }
            put("pending", 0)
            put("deleted", 0)
            putNull("conflict")
            putNull("error")
            putNull("sent")
        }

        // Update first: a changed customer keeps its place in the list.
        if (db.update("customers", values, "uuid = ?", arrayOf(uuid)) == 0) {
            values.put("uuid", uuid)
            db.insertOrThrow("customers", null, values)
        }
    }

    /** The same information, whatever the version. */
    private fun isSame(a: JSONObject, b: JSONObject): Boolean {
        if (a.getBoolean("deleted") != b.getBoolean("deleted")) return false
        if (a.getBoolean("deleted")) return true

        fun text(data: JSONObject, column: String) = if (data.isNull(column)) "" else data.getString(column)
        fun number(data: JSONObject, column: String) = if (data.isNull(column)) null else data.getDouble(column)

        return TEXTS.all { text(a, it) == text(b, it) } && MEASUREMENTS.keys.all { number(a, it) == number(b, it) }
    }

    private fun fromCursor(cursor: Cursor): Customer {
        fun text(column: String): String? = cursor.getString(cursor.getColumnIndexOrThrow(column))

        val error = text("error")
        val conflict = text("conflict")?.let { json ->
            val online = JSONObject(json)
            Conflict(if (online.getBoolean("deleted")) null else fromJson(online))
        }

        return Customer(
            uuid = text("uuid")!!,
            firstName = text("first_name")!!,
            lastName = text("last_name")!!,
            phone = text("phone"),
            dueDate = text("due_date"),
            notes = text("notes"),
            measurements = MEASUREMENTS.keys.associateWith {
                val index = cursor.getColumnIndexOrThrow(it)
                if (cursor.isNull(index)) null else cursor.getDouble(index)
            },
            isWaiting = cursor.getInt(cursor.getColumnIndexOrThrow("pending")) > 0 && error == null && conflict == null,
            error = error,
            conflict = conflict,
        )
    }

    private fun fromJson(data: JSONObject): Customer {
        fun text(column: String) = if (data.isNull(column)) null else data.getString(column)

        return Customer(
            uuid = data.getString("uuid"),
            firstName = data.getString("first_name"),
            lastName = data.getString("last_name"),
            phone = text("phone"),
            dueDate = text("due_date"),
            notes = text("notes"),
            measurements = MEASUREMENTS.keys.associateWith { if (data.isNull(it)) null else data.getDouble(it) },
        )
    }
}

/** "Overdue", "Due today" or "Due in 3 days", as in the website's list. */
fun dueLabel(days: Int): String = when {
    days < 0 -> "Overdue"
    days == 0 -> "Due today"
    else -> "Due in ${countDays(days)}"
}

/** "overdue by 2 days", "today" or "in 3 days", as on the website's customer page. */
fun dueDetail(days: Int): String = when {
    days < 0 -> "overdue by ${countDays(abs(days))}"
    days == 0 -> "today"
    else -> "in ${countDays(days)}"
}

private fun countDays(days: Int) = if (days == 1) "1 day" else "$days days"

/** 30.0 shows as "30", 30.5 as "30.5" and nothing as a dash. */
fun measurementText(value: Double?): String = when {
    value == null -> "—"
    value % 1.0 == 0.0 -> value.toLong().toString()
    else -> value.toString()
}

/**
 * What was typed in a measurement box: null when empty. A comma works too ("30,5").
 * Throws a NumberFormatException when it is not a number from 0 to 1000, the same limits as the website.
 */
fun parseMeasurement(text: String): Double? {
    val cleaned = text.trim().replace(',', '.')
    if (cleaned.isEmpty()) return null

    return cleaned.toDouble().also { if (it.isNaN() || it !in 0.0..1000.0) throw NumberFormatException() }
}
