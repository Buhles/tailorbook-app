package za.co.tailorbook.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import za.co.tailorbook.app.ApiException
import za.co.tailorbook.app.Auth
import za.co.tailorbook.app.BuildConfig
import za.co.tailorbook.app.R
import za.co.tailorbook.app.ui.theme.ErrorText
import za.co.tailorbook.app.ui.theme.Green

/** Needs internet, once on each phone. After that the app remembers the user. */
@Composable
fun LoginScreen() {
    var email by rememberSaveable { mutableStateOf(Auth.userEmail) }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var needsCode by remember { mutableStateOf(false) } // only for users with two-factor login
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun login() {
        error = ""
        busy = true

        scope.launch {
            try {
                Auth.login(email.trim(), password, code.trim())
            } catch (e: ApiException) {
                needsCode = needsCode || e.code == "two_factor_required"
                error = e.message.orEmpty()
            }
            busy = false
        }
    }

    Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_scissors),
                contentDescription = null,
                modifier = Modifier.size(80.dp).clip(RoundedCornerShape(20.dp)).background(Green),
            )
            Text("TailorBook", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)

            CardBox {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (error.isNotEmpty()) {
                        Text(error, color = ErrorText)
                    } else if (Auth.wasLoggedOutByServer()) {
                        Text("Please log in again as ${Auth.userEmail}. Everything on this phone is still here.")
                    }

                    FormField("Email", email, { email = it }, keyboard = KeyboardType.Email, enabled = !busy)
                    FormField("Password", password, { password = it }, keyboard = KeyboardType.Password, enabled = !busy, password = true)
                    if (needsCode) {
                        FormField("Two-factor code", code, { code = it }, enabled = !busy)
                    }

                    ActionButton(
                        "Log in",
                        ::login,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = email.isNotBlank() && password.isNotEmpty(),
                        busy = busy,
                    )
                    TextButton(
                        onClick = { openLink(context, BuildConfig.API_URL + "/forgot-password") },
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) { Text("Forgot your password?") }
                }
            }
        }

        Box(modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) { ThemeButton() }
    }
}
