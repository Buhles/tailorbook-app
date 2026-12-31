package za.co.tailorbook.app

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import za.co.tailorbook.app.ui.CustomerFormScreen
import za.co.tailorbook.app.ui.LockGate
import za.co.tailorbook.app.ui.theme.AppTheme
import za.co.tailorbook.app.ui.theme.Page
import za.co.tailorbook.app.ui.theme.TailorBookTheme

/** The locks hide the app, but never lose anything. */
@RunWith(AndroidJUnit4::class)
class LockScreenTest {

    @get:Rule
    val screen = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefs = TestApp.context.getSharedPreferences("auth", Context.MODE_PRIVATE)

    @Before
    fun loggedInWithAWaitingChange() = runBlocking {
        AppTheme.init(context.createDeviceProtectedStorageContext())
        if (AppTheme.dark) AppTheme.toggle()
        prefs.edit().putString("token", "t1").commit()
        Db.clear()
        Customers.save(Customer("a", "Thandi", "", null, null, null, Customers.MEASUREMENTS.keys.associateWith { null }))
        Lock.serverAnswered("t1")
    }

    @After
    fun loggedOut() {
        prefs.edit().remove("token").remove("last_online").remove("switched_off").commit()
        Lock.check()
    }

    private fun picture(name: String) {
        screen.waitForIdle()
        val folder = File(context.filesDir, "screens").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use {
            screen.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun waitFor(text: String) = screen.waitUntil(5000) {
        screen.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun lockingKeepsWhatWasTypedAndWhatIsWaiting() {
        screen.setContent {
            TailorBookTheme { Surface(modifier = Modifier.fillMaxSize(), color = Page) { LockGate { CustomerFormScreen(null, {}, {}) } } }
        }
        screen.onNodeWithContentDescription("First name").performTextInput("Lindiwe")

        screen.runOnIdle { Lock.switchedOff("t1") }
        waitFor("Your account is switched off")
        waitFor("Changes to 1 customer are saved")
        screen.onNodeWithContentDescription("First name").assertDoesNotExist()
        picture("lock-switched-off")

        screen.runOnIdle { Lock.serverAnswered("t1") }
        screen.onNodeWithContentDescription("First name").assertTextContains("Lindiwe")

        screen.runOnIdle {
            prefs.edit().putLong("last_online", System.currentTimeMillis() - TimeUnit.DAYS.toMillis(8)).commit()
            Lock.check()
            AppTheme.toggle()
        }
        waitFor("Please connect to the internet")
        screen.onNodeWithText("Try again").assertIsDisplayed()
        picture("lock-offline-dark")

        screen.runOnIdle { Lock.serverAnswered("t1") }
        screen.onNodeWithContentDescription("First name").assertTextContains("Lindiwe")
        assertEquals(1, runBlocking { Customers.countWaiting() })
    }

    @Test
    fun anAnswerForAnOldLoginChangesNothing() {
        Lock.switchedOff("old token")
        assertNull(Lock.reason.value)

        Lock.switchedOff("t1")
        Lock.serverAnswered("old token")
        assertEquals(Lock.Reason.SWITCHED_OFF, Lock.reason.value)
    }

    @Test
    fun theLoginScreenIsNeverLocked() {
        Lock.switchedOff("t1")
        prefs.edit().remove("token").commit()
        Lock.check()
        assertNull(Lock.reason.value)
    }
}
