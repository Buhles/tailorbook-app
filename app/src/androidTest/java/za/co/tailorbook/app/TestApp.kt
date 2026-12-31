package za.co.tailorbook.app

import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import java.io.File
import kotlinx.coroutines.runBlocking

/** Gives the tests their own database and settings, so they never touch the customers in the app. */
object TestApp {

    private class TestContext(base: Context) : ContextWrapper(base) {
        override fun getApplicationContext(): Context = this
        override fun getDatabasePath(name: String): File = super.getDatabasePath("test_$name")
        override fun getSharedPreferences(name: String, mode: Int) = super.getSharedPreferences("test_$name", mode)
    }

    /** The customer that was on the phone before the update to database step 2. */
    var updatedCustomer: Customer? = null
        private set

    lateinit var context: Context
        private set

    fun init(app: Context) {
        context = TestContext(app)
        val file = context.getDatabasePath("tailorbook.db")
        file.parentFile!!.mkdirs()
        SQLiteDatabase.deleteDatabase(file)

        // A phone that still has the first version of the app
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL(
                "CREATE TABLE customers (uuid TEXT PRIMARY KEY, sync_version INTEGER NOT NULL, first_name TEXT NOT NULL, " +
                    "last_name TEXT NOT NULL, phone TEXT, due_date TEXT, notes TEXT, " +
                    Customers.MEASUREMENTS.keys.joinToString { "$it REAL" } + ")",
            )
            db.execSQL("CREATE TABLE sync_state (key TEXT PRIMARY KEY, value INTEGER NOT NULL)")
            db.execSQL("INSERT INTO customers (uuid, sync_version, first_name, last_name, waist) VALUES ('old', 4, 'Old', 'Customer', 30.5)")
            db.version = 1
        }

        context.getSharedPreferences("auth", Context.MODE_PRIVATE).edit().clear()
            .putString("user_name", "Thandi Dlamini").putString("user_email", "thandi@example.com").putString("country_code", "268").commit()
        Auth.init(context)
        Lock.init(context)
        Db.init(context)
        updatedCustomer = runBlocking { Customers.find("old") }

        // Never go on with the real database: the tests empty it.
        val open = runBlocking { Db.query { it.path } }
        check(open.endsWith("test_tailorbook.db")) { "The tests would use the real database: $open" }
    }
}
