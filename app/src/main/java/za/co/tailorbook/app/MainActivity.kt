package za.co.tailorbook.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import za.co.tailorbook.app.ui.CustomerFormScreen
import za.co.tailorbook.app.ui.CustomerScreen
import za.co.tailorbook.app.ui.CustomersScreen
import za.co.tailorbook.app.ui.LockGate
import za.co.tailorbook.app.ui.LoginScreen
import za.co.tailorbook.app.ui.ProfileScreen
import za.co.tailorbook.app.ui.TopBar
import za.co.tailorbook.app.ui.theme.AppTheme
import za.co.tailorbook.app.ui.theme.Page
import za.co.tailorbook.app.ui.theme.TailorBookTheme

/** The app starts here. It decides which screen is showing. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        Auth.init(applicationContext)
        Lock.init(applicationContext)
        Db.init(applicationContext)
        Export.init(applicationContext)
        AppTheme.init(applicationContext)

        setContent {
            // The clock and battery: dark on the light app, light on the dark app.
            val view = LocalView.current
            SideEffect {
                val bars = WindowCompat.getInsetsController(window, view)
                bars.isAppearanceLightStatusBars = !AppTheme.dark
                bars.isAppearanceLightNavigationBars = !AppTheme.dark
            }

            TailorBookTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Page) {
                    val loggedIn by Auth.loggedIn.collectAsState()

                    if (loggedIn) {
                        // Straight after logging in there is no onResume.
                        LaunchedEffect(Unit) { if (!Sync.status.value.busy) Sync.refresh() }
                        LockGate { LoggedIn() }
                    } else {
                        LoginScreen()
                    }
                }
            }
        }
    }

    // Every time the app comes to the front: get the newest, send what is waiting.
    override fun onResume() {
        super.onResume()
        Lock.check()
        if (Auth.token != null) {
            lifecycleScope.launch { Sync.refresh() }
            SyncWorker.schedule(applicationContext)
        }
    }

    @Composable
    private fun LoggedIn() {
        // "list", "customer", "form" or "profile". uuid: which customer; null in the form is a new one.
        var screen by rememberSaveable { mutableStateOf("list") }
        var uuid by rememberSaveable { mutableStateOf<String?>(null) }
        // Kept here, so the search and place in the list are still there when coming back.
        var query by rememberSaveable { mutableStateOf("") }
        val listState = rememberLazyListState()

        fun open(name: String, customer: String? = null) {
            screen = name
            uuid = customer
        }

        Column {
            // Not on the form: tapping it would lose what was typed.
            if (screen != "form") TopBar(onHome = { open("list") }, onProfile = { open("profile") })

            val sides = WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
            Box(modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(if (screen == "form") sides + WindowInsetsSides.Top else sides))) {
                when (screen) {
                    "customer" -> {
                        BackHandler { open("list") }
                        CustomerScreen(uuid!!, onBack = { open("list") }, onEdit = { open("form", uuid) }, onNew = { open("form") })
                    }

                    "form" -> CustomerFormScreen(
                        uuid,
                        onBack = { if (uuid == null) open("list") else open("customer", uuid) },
                        onSaved = { open("customer", it) },
                    )

                    "profile" -> {
                        BackHandler { open("list") }
                        ProfileScreen(onBack = { open("list") })
                    }

                    else -> CustomersScreen(query, listState, onQueryChange = { query = it }, onOpen = { open("customer", it) }, onNew = { open("form") })
                }
            }
        }
    }
}
