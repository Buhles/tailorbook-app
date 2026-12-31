package za.co.tailorbook.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

// Keeps the phone and the server the same: first send this phone's changes, then get the new ones.
//
// Who starts it: MainActivity when the app opens, SyncWorker when the internet is back (also when the
// app is closed), and the user by pulling the list down.
object Sync {

    data class Status(val busy: Boolean = false, val error: String = "")

    // For the screens
    val status = MutableStateFlow(Status())

    private val oneAtATime = Mutex()

    // Not a screen's own scope: a sync must finish, also when that screen closes halfway.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** For the screens: never throws, a problem is shown through `status`. */
    fun refresh() {
        if (status.value.busy) return
        status.value = Status(busy = true)
        scope.launch { status.value = Status(error = syncForScreen()) }
    }

    /** The problem to show, or empty. */
    private suspend fun syncForScreen(): String =
        try {
            syncNow()
            ""
        } catch (e: ApiException) {
            when {
                e.code == "account_switched_off" -> "" // the lock screen says it
                e.status == 0 && Lock.reason.value != null -> e.message.orEmpty()
                e.status == 0 -> "No internet. You can keep working, everything is saved on this phone."
                else -> e.message.orEmpty()
            }
        } catch (e: JSONException) {
            "The server gave a strange answer. Please try again."
        }

    /** Throws an ApiException without internet. Nothing is lost: the changes wait for the next time. */
    suspend fun syncNow() = oneAtATime.withLock {
        val token = Auth.token ?: return@withLock

        push(token)
        pull(token)
        Auth.refreshUser()

        if (status.value.error.isNotEmpty()) status.value = status.value.copy(error = "")
    }

    // Logged out, or somebody else logged in, while waiting for the server: then save nothing.
    private fun isStillLoggedIn(token: String) = Auth.token == token

    // POST /api/v1/customers/changes -> CustomerSyncController@saveChanges
    private suspend fun push(token: String) {
        while (true) {
            val changes = Db.transaction { db ->
                if (isStillLoggedIn(token)) Customers.takeWaiting(db) else emptyList()
            }
            if (changes.isEmpty()) return

            val data = Api.post("/api/v1/customers/changes", JSONObject().put("changes", JSONArray(changes.map { it.data })))
            val answers = data.getJSONArray("results")

            Db.transaction { db ->
                if (isStillLoggedIn(token)) {
                    // The answers come in the same order as the changes.
                    changes.forEachIndexed { i, change -> Customers.handleAnswer(db, change, answers.getJSONObject(i)) }
                }
            }
            Customers.changed.value++
        }
    }

    // GET /api/v1/customers/changes -> CustomerSyncController@changes
    private suspend fun pull(token: String) {
        do {
            val after = Db.getState("last_version") ?: 0
            val data = Api.get("/api/v1/customers/changes?after=$after")

            // The customers and the number are saved together, so a customer can never be skipped.
            val isSaved = Db.transaction { db ->
                if (!isStillLoggedIn(token)) return@transaction false

                val customers = data.getJSONArray("customers")
                for (i in 0 until customers.length()) {
                    Customers.saveFromServer(db, customers.getJSONObject(i))
                }
                Db.setState(db, "last_version", data.getLong("last_version"))
                Db.setState(db, "synced_at", System.currentTimeMillis())
                true
            }

            Customers.changed.value++
        } while (isSaved && data.getBoolean("has_more"))
    }
}
