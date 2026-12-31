package za.co.tailorbook.app

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import za.co.tailorbook.app.ui.CustomerFormScreen
import za.co.tailorbook.app.ui.CustomerScreen
import za.co.tailorbook.app.ui.CustomersScreen
import za.co.tailorbook.app.ui.ProfileScreen
import za.co.tailorbook.app.ui.TopBar
import za.co.tailorbook.app.ui.theme.AppTheme
import za.co.tailorbook.app.ui.theme.Page
import za.co.tailorbook.app.ui.theme.TailorBookTheme

/** Opens every screen with example customers, and saves a picture of it in files/screens. */
@RunWith(AndroidJUnit4::class)
class ScreensTest {

    @get:Rule
    val screen = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun person(uuid: String, first: String, last: String, phone: String?, days: Long?) = Customer(
        uuid, first, last, phone, days?.let { LocalDate.now().plusDays(it).toString() }, "Blue dress\nZip at the back",
        Customers.MEASUREMENTS.keys.associateWith { if (it == "bicep") null else 30.5 },
    )

    @Before
    fun examples() = runBlocking {
        AppTheme.init(context.createDeviceProtectedStorageContext()) // not the app's own choice
        if (AppTheme.dark) AppTheme.toggle()
        Db.clear()
        Customers.save(person("1", "Zanele", "Zulu", null, 20))
        Customers.save(person("2", "Sipho", "", "7600 0002", -3))
        Customers.save(person("3", "Thandi", "Dlamini", "7600 0001", 2))
        Db.transaction { db ->
            for (change in Customers.takeWaiting(db)) {
                val online = JSONObject(change.data.toString()).put("sync_version", 1)
                val status = if (change.uuid == "3") "conflict" else "saved"
                if (status == "conflict") online.put("waist", 44)
                Customers.handleAnswer(db, change, JSONObject().put("status", status).put("customer", online))
            }
        }
        Customers.save(person("4", "Nomsa", "Offline", "7600 0004", 0))
    }

    private fun show(content: @Composable () -> Unit) = screen.setContent {
        TailorBookTheme { Surface(modifier = Modifier.fillMaxSize(), color = Page) { Column { content() } } }
    }

    private fun picture(name: String) {
        screen.waitForIdle()
        val folder = File(context.filesDir, "screens").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use {
            screen.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun waitFor(text: String) = screen.waitUntil(5000) {
        screen.onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun list() {
        show {
            TopBar({}, {})
            CustomersScreen("", rememberLazyListState(), {}, {}, {})
        }
        waitFor("Zanele Zulu")
        screen.onNodeWithText("1 customer needs your attention").assertIsDisplayed()
        screen.onNodeWithText("Waiting to sync").assertIsDisplayed()
        picture("list-light")
        screen.onNodeWithContentDescription("Dark mode").performClick()
        screen.onNodeWithContentDescription("Light mode").assertIsDisplayed()
        picture("list-dark")
    }

    @Test
    fun customer() {
        show { CustomerScreen("2", {}, {}, {}) }
        waitFor("Sipho")
        picture("customer-light")
        screen.runOnIdle { AppTheme.toggle() }
        picture("customer-dark")
    }

    @Test
    fun conflict() {
        show { CustomerScreen("3", {}, {}, {}) }
        waitFor("Online: 44")
        screen.onNodeWithText("This phone: 30.5").assertIsDisplayed()
        picture("conflict")
    }

    @Test
    fun deleteAsksFirst() {
        var isBack = false
        show { CustomerScreen("4", { isBack = true }, {}, {}) }
        waitFor("Nomsa Offline")
        screen.onNodeWithText("Delete this customer").performScrollTo().performClick()
        screen.onNodeWithText("Cancel").performClick()
        assertEquals("Nomsa", runBlocking { Customers.find("4") }?.firstName)

        screen.onNodeWithText("Delete this customer").performClick()
        screen.onNodeWithText("Delete").performClick()
        screen.waitUntil(5000) { isBack }
        assertEquals(null, runBlocking { Customers.find("4") })
    }

    @Test
    fun formSavesWhatIsTyped() {
        var saved: String? = null
        show { CustomerFormScreen(null, {}, { saved = it }) }
        screen.onNodeWithText("Save").performClick()
        screen.onNodeWithText("Please fill in a name").assertIsDisplayed()
        picture("form-light")

        screen.onNodeWithContentDescription("First name").performTextInput(" Lindiwe ")
        screen.onNodeWithContentDescription("Waist").performScrollTo().performTextInput("31,5")
        screen.onNodeWithContentDescription("Bust").performTextInput("5000")
        screen.onNodeWithText("Save").performClick()
        screen.onNodeWithText("A number up to 1000").assertIsDisplayed()
        screen.onNodeWithContentDescription("Bust").performTextReplacement("")
        screen.runOnIdle { AppTheme.toggle() }
        picture("form-dark")
        screen.onNodeWithText("Save").performClick()

        screen.waitUntil(5000) { saved != null }
        val customer = runBlocking { Customers.find(saved!!) }!!
        assertEquals("Lindiwe", customer.firstName)
        assertEquals(31.5, customer.measurements["waist"])
        assertEquals(null, customer.measurements["chest"])
        assertTrue(customer.isWaiting)
    }

    @Test
    fun editingKeepsEverythingElse() {
        val before = runBlocking { Customers.find("2") }!!
        var saved = false
        show { CustomerFormScreen("2", {}, { saved = true }) }
        waitFor("Edit Sipho")
        screen.onNodeWithContentDescription("Hips").performScrollTo().performTextReplacement("41")
        screen.onNodeWithText("Save").performClick()
        screen.waitUntil(5000) { saved }

        val after = runBlocking { Customers.find("2") }!!
        assertEquals(before.copy(measurements = before.measurements + ("hips" to 41.0), isWaiting = true), after)
    }

    @Test
    fun profile() {
        show { ProfileScreen {} }
        waitFor("Thandi Dlamini")
        picture("profile-light")
        screen.runOnIdle { AppTheme.toggle() }
        screen.onNodeWithText("Log out").performScrollTo()
        picture("profile-dark")
    }
}
