package za.co.tailorbook.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The SQLite database inside the phone (tailorbook.db). The screens only read from here, never straight
// from the server, so everything works without internet.
object Db {

    // One step per change, like Laravel migrations. A phone only runs the steps it hasn't run yet.
    // To change the tables: ADD a step at the end. Never edit a step that already ran on a phone.
    private val MIGRATIONS = listOf(
        // 1: the user's customers, with the same columns as GET /api/v1/customers/changes sends
        listOf(
            """
            CREATE TABLE customers (
                uuid TEXT PRIMARY KEY,          -- the same uuid as on the server
                sync_version INTEGER NOT NULL,  -- the server's version this copy came from
                first_name TEXT NOT NULL,
                last_name TEXT NOT NULL,
                phone TEXT,
                due_date TEXT,                  -- '2027-01-31'
                notes TEXT,
                chest REAL,
                waist REAL,
                hips REAL,
                shoulder REAL,
                top_length REAL,
                bottom_length REAL,
                skirt_length REAL,
                arm_hole REAL,
                bicep REAL,
                sleeve_length REAL
            )
            """,
            // 'last_version': the server's number up to which this phone has everything
            "CREATE TABLE sync_state (key TEXT PRIMARY KEY, value INTEGER NOT NULL)",
        ),

        // 2: changes made on this phone that still have to go to the server (see Sync.kt)
        listOf(
            // 0: nothing waiting. Goes up with every change, so a change made while sending is noticed.
            "ALTER TABLE customers ADD COLUMN pending INTEGER NOT NULL DEFAULT 0",
            // 1: deleted on this phone, the server doesn't know yet
            "ALTER TABLE customers ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0",
            // The server's version (JSON) when both changed: the user must choose
            "ALTER TABLE customers ADD COLUMN conflict TEXT",
            // Why the server didn't accept the change
            "ALTER TABLE customers ADD COLUMN error TEXT",
            // Versions that were sent without getting an answer (a JSON list)
            "ALTER TABLE customers ADD COLUMN sent TEXT",
        ),
    )

    private lateinit var helper: Helper

    // Called when the app or a background sync starts, before anything else uses Db.
    fun init(context: Context) {
        if (!::helper.isInitialized) {
            helper = Helper(context.applicationContext)
        }
    }

    // Runs `block` in the background, so the screen never freezes.
    suspend fun <T> query(block: (SQLiteDatabase) -> T): T = withContext(Dispatchers.IO) {
        block(helper.writableDatabase)
    }

    // The same, but either everything in `block` is saved or nothing is.
    suspend fun <T> transaction(block: (SQLiteDatabase) -> T): T = query { db ->
        db.beginTransaction()
        try {
            val result = block(db)
            db.setTransactionSuccessful()
            result
        } finally {
            db.endTransaction()
        }
    }

    suspend fun getState(key: String): Long? = query { db ->
        db.rawQuery("SELECT value FROM sync_state WHERE key = ?", arrayOf(key)).use {
            if (it.moveToFirst()) it.getLong(0) else null
        }
    }

    fun setState(db: SQLiteDatabase, key: String, value: Long) {
        db.execSQL("REPLACE INTO sync_state (key, value) VALUES (?, ?)", arrayOf<Any>(key, value))
    }

    // Empties the phone: on logout, or when somebody else logs in.
    suspend fun clear() = transaction { db ->
        db.delete("customers", null, null)
        db.delete("sync_state", null, null)
        Unit
    }

    private class Helper(context: Context) : SQLiteOpenHelper(context, "tailorbook.db", null, MIGRATIONS.size) {
        override fun onCreate(db: SQLiteDatabase) = migrate(db, 0)

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = migrate(db, oldVersion)

        private fun migrate(db: SQLiteDatabase, from: Int) {
            MIGRATIONS.drop(from).flatten().forEach { db.execSQL(it) }
        }
    }
}
