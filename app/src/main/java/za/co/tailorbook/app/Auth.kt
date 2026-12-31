package za.co.tailorbook.app

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject

// Logging in and out.
//
// The token and the user are kept in SharedPreferences, in the app's private storage that other apps
// can't read. They stay after the app is closed, so the user logs in once on each phone.
object Auth {

    private lateinit var prefs: SharedPreferences

    // Which screen MainActivity shows: the login or the customers.
    val loggedIn = MutableStateFlow(false)

    // Called when the app or a background sync starts, before anything else uses Auth.
    fun init(context: Context) {
        if (!::prefs.isInitialized) {
            prefs = context.applicationContext.getSharedPreferences("auth", Context.MODE_PRIVATE)
            loggedIn.value = token != null
        }
    }

    val token: String?
        get() = prefs.getString("token", null)

    val userName: String
        get() = prefs.getString("user_name", null) ?: ""

    val userEmail: String
        get() = prefs.getString("user_email", null) ?: ""

    /** Only for the WhatsApp button, the same as DEFAULT_COUNTRY_CODE on the website. */
    val countryCode: String
        get() = prefs.getString("country_code", null) ?: ""

    // Goes up when the name or email changed, so the screens show it.
    val profileChanged = MutableStateFlow(0)

    // POST /api/v1/login -> MobileAuthController@login
    // `code` is only for users with two-factor login; otherwise leave it empty.
    suspend fun login(email: String, password: String, code: String) {
        val data = Api.post(
            "/api/v1/login",
            JSONObject()
                .put("email", email)
                .put("password", password)
                .put("code", code)
                .put("device_name", "${Build.MANUFACTURER} ${Build.MODEL}"),
        )
        val user = data.getJSONObject("user")

        // Somebody else on this phone: the previous user's customers must never show in their account.
        if (user.getLong("id") != prefs.getLong("user_id", 0)) {
            Db.clear()
        }

        prefs.edit()
            .putString("token", data.getString("token"))
            .putLong("user_id", user.getLong("id"))
            .apply()
        Lock.serverAnswered(data.getString("token"))
        saveUser(user)
        loggedIn.value = true
    }

    // GET /api/v1/user -> MobileAuthController@user
    suspend fun refreshUser() {
        val sentToken = token
        val user = Api.get("/api/v1/user").getJSONObject("user")

        if (sentToken != null && token == sentToken) saveUser(user)
    }

    // PUT /api/v1/user -> MobileAuthController@updateProfile
    suspend fun updateProfile(name: String, email: String) {
        val data = Api.put("/api/v1/user", JSONObject().put("name", name).put("email", email))
        saveUser(data.getJSONObject("user"))
    }

    // PUT /api/v1/user/password -> MobileAuthController@updatePassword
    suspend fun updatePassword(current: String, new: String, confirm: String) {
        Api.put(
            "/api/v1/user/password",
            JSONObject().put("current_password", current).put("password", new).put("password_confirmation", confirm),
        )
    }

    private fun saveUser(user: JSONObject) {
        prefs.edit()
            .putString("user_name", user.getString("name"))
            .putString("user_email", user.getString("email"))
            .putString("country_code", if (user.isNull("country_code")) "" else user.getString("country_code"))
            .apply()
        profileChanged.value++
    }

    // POST /api/v1/logout -> MobileAuthController@logout
    // Without internet the phone is still logged out and emptied.
    // NonCancellable: always finishes, also when the screen with the button disappears halfway.
    suspend fun logout() = withContext(NonCancellable) {
        try {
            Api.post("/api/v1/logout")
        } catch (e: ApiException) {
            // No internet, or already logged out by the server.
        }

        // The token first: a sync that is still busy sees that and saves nothing (see Sync.kt).
        prefs.edit().clear().apply()
        Db.clear()
        Export.deleteFiles()
        loggedIn.value = false
        Lock.check()
    }

    // The server refused this token (see Api.kt). The customers stay on the phone, so nothing is
    // lost when the same user logs in again.
    fun forgetToken(refused: String) {
        if (token == refused) {
            prefs.edit().remove("token").apply()
            loggedIn.value = false
            Lock.check()
        }
    }

    // The server logged this phone out; the user didn't do it.
    fun wasLoggedOutByServer(): Boolean = token == null && userEmail.isNotEmpty()
}
