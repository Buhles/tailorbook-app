package za.co.tailorbook.app

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

// Every call to the Laravel API goes through here. It adds the server address, asks for JSON,
// and sends the saved token if there is one.
//
//   val data = Api.get("/api/v1/customers/changes?after=0")
//
// If something goes wrong it throws an ApiException with a message a screen can show.
object Api {

    suspend fun get(path: String): JSONObject = request("GET", path, null, ::readJson)

    suspend fun post(path: String, body: JSONObject = JSONObject()): JSONObject = request("POST", path, body, ::readJson)

    suspend fun put(path: String, body: JSONObject): JSONObject = request("PUT", path, body, ::readJson)

    /** Downloads a file, for example the Excel file. */
    suspend fun download(path: String, type: String, to: File) = request("GET", path, null) { connection ->
        if (connection.contentType?.startsWith(type) != true) {
            throw ApiException(STRANGE_ANSWER, connection.responseCode)
        }
        to.outputStream().use { connection.inputStream.copyTo(it) }
        Unit
    }

    // Not our server, for example the login page of a hotel's Wi-Fi.
    private const val STRANGE_ANSWER = "The server gave a strange answer. Check your internet and try again."

    private fun readJson(connection: HttpURLConnection): JSONObject = try {
        JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
    } catch (e: JSONException) {
        throw ApiException(STRANGE_ANSWER, connection.responseCode)
    }

    // Dispatchers.IO: internet calls run in the background, so the screen never freezes.
    private suspend fun <T> request(
        method: String,
        path: String,
        body: JSONObject?,
        read: (HttpURLConnection) -> T,
    ): T = withContext(Dispatchers.IO) {
        val connection = URL(BuildConfig.API_URL + path).openConnection() as HttpURLConnection

        try {
            connection.requestMethod = method
            connection.connectTimeout = 15_000 // milliseconds
            connection.readTimeout = 30_000
            connection.setRequestProperty("Accept", "application/json")

            val token = Auth.token
            if (token != null) {
                connection.setRequestProperty("Authorization", "Bearer $token")
            }

            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray()) }
            }

            val status = connection.responseCode

            // The server doesn't know this phone's token any more, for example after a new password.
            if (status == 401 && token != null) {
                Auth.forgetToken(token)
            }

            if (status >= 400) {
                val text = connection.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                val data = try { JSONObject(text) } catch (e: JSONException) { null }

                val code = data?.optString("code") ?: ""

                if (code == "account_switched_off" && token != null) {
                    Lock.switchedOff(token)
                }

                throw ApiException(errorMessage(data), status, code)
            }

            val answer = read(connection)
            // Logging out also works while switched off, so that answer must not unlock the app.
            if (token != null && path != "/api/v1/logout") {
                Lock.serverAnswered(token)
            }
            answer
        } catch (e: IOException) {
            throw ApiException("No connection to TailorBook. Check your internet.", 0)
        } finally {
            connection.disconnect()
        }
    }

    // Laravel sends { message, errors: { email: ["..."] } }: show the first field error if there is one.
    private fun errorMessage(data: JSONObject?): String {
        val errors = data?.optJSONObject("errors")

        if (errors != null && errors.length() > 0) {
            return errors.getJSONArray(errors.keys().next()).getString(0)
        }

        return data?.optString("message")?.ifEmpty { null } ?: "Something went wrong. Please try again."
    }
}

// status: 0 = no connection, 401 = logged out by the server, 422 = not accepted, ...
// code: "account_switched_off" or "two_factor_required", otherwise empty.
class ApiException(message: String, val status: Int, val code: String = "") : Exception(message)
