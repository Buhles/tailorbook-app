package za.co.tailorbook.app

import android.content.Context
import android.content.SharedPreferences
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow

// Locks the app when the admin switched the account off, or after 7 days without reaching the server
// (a phone without internet can't know that it was switched off).
//
// Locking only hides the screens. Nothing is deleted, and waiting changes are sent after unlocking.
// Every good answer from the server unlocks the app again (see Api.kt).
object Lock {

    enum class Reason { SWITCHED_OFF, TOO_LONG_OFFLINE }

    // Which lock MainActivity shows; null = not locked.
    val reason = MutableStateFlow<Reason?>(null)

    private lateinit var prefs: SharedPreferences

    // Called after Auth.init, when the app or a background sync starts.
    fun init(context: Context) {
        if (!::prefs.isInitialized) {
            // The same file as Auth, so logging out clears it too.
            prefs = context.applicationContext.getSharedPreferences("auth", Context.MODE_PRIVATE)

            // Logged in before this lock existed: the 7 days start now.
            if (Auth.token != null && !prefs.contains("last_online")) {
                prefs.edit().putLong("last_online", System.currentTimeMillis()).apply()
            }
            check()
        }
    }

    /** The server gave a good answer to this token. */
    fun serverAnswered(token: String) {
        if (Auth.token != token) return // logged out while waiting for the answer
        prefs.edit().putLong("last_online", System.currentTimeMillis()).remove("switched_off").apply()
        check()
    }

    /** The server said "account_switched_off" (see EnsureAccountIsOn in Laravel). */
    fun switchedOff(token: String) {
        if (Auth.token != token) return
        prefs.edit().putBoolean("switched_off", true).apply()
        check()
    }

    /** Also called every time the app comes to the front, because time goes on while it is closed. */
    fun check() {
        reason.value = if (Auth.token == null) {
            null
        } else {
            reasonAt(System.currentTimeMillis(), prefs.getLong("last_online", 0), prefs.getBoolean("switched_off", false))
        }
    }

    fun reasonAt(now: Long, lastOnline: Long, isSwitchedOff: Boolean): Reason? = when {
        isSwitchedOff -> Reason.SWITCHED_OFF
        now - lastOnline > TimeUnit.DAYS.toMillis(7) -> Reason.TOO_LONG_OFFLINE
        // The phone's date was set back. A day of difference is allowed for small corrections.
        lastOnline - now > TimeUnit.DAYS.toMillis(1) -> Reason.TOO_LONG_OFFLINE
        else -> null
    }
}
