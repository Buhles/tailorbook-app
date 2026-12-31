package za.co.tailorbook.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import za.co.tailorbook.app.R
import za.co.tailorbook.app.ui.theme.BackButtonColor
import za.co.tailorbook.app.ui.theme.BackButtonText
import za.co.tailorbook.app.ui.theme.Card
import za.co.tailorbook.app.ui.theme.ErrorText
import za.co.tailorbook.app.ui.theme.Green
import za.co.tailorbook.app.ui.theme.Input
import za.co.tailorbook.app.ui.theme.InputLine
import za.co.tailorbook.app.ui.theme.Muted


// The parts that several screens use, styled like the website.

@Composable
fun AppIcon(@DrawableRes icon: Int, size: Int = 18, tint: Color = LocalContentColor.current, description: String? = null) {
    Icon(painterResource(icon), contentDescription = description, tint = tint, modifier = Modifier.size(size.dp))
}

/** A coloured button with an icon in front of the text. */
@Composable
fun ActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    color: Color = Green,
    textColor: Color = Color.White,
    enabled: Boolean = true,
    busy: Boolean = false,
    small: Boolean = false,
) {
    val isActive = enabled && !busy

    Row(
        modifier = modifier
            .alpha(if (isActive) 1f else 0.5f)
            .clip(RoundedCornerShape(if (small) 6.dp else 12.dp))
            .background(color)
            .clickable(enabled = isActive, role = Role.Button, onClick = onClick)
            .heightIn(min = if (small) 40.dp else 56.dp)
            .padding(horizontal = if (small) 12.dp else 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = textColor, strokeWidth = 2.dp)
        } else if (icon != null) {
            AppIcon(icon, size = if (small) 14 else 18, tint = textColor)
        }
        Text(
            text,
            color = textColor,
            fontWeight = FontWeight.SemiBold,
            style = if (small) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
        )
    }
}

/** The website's green "back" button. */
@Composable
fun BackButton(text: String, onClick: () -> Unit) {
    ActionButton(text, onClick, icon = R.drawable.ic_arrow_left, color = BackButtonColor, textColor = BackButtonText, small = true)
}

/** The white box around a group of information. */
@Composable
fun CardBox(modifier: Modifier = Modifier, color: Color = Card, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(1.dp, RoundedCornerShape(12.dp))
            .background(color, RoundedCornerShape(12.dp))
            .padding(16.dp),
        content = content,
    )
}

@Composable
fun SectionTitle(text: String) {
    Text(text, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

/** A label with a text box under it. */
@Composable
fun FormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    keyboardOptions: KeyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Next),
    error: String? = null,
    enabled: Boolean = true,
    password: Boolean = false,
    singleLine: Boolean = true,
    minLines: Int = 1,
    placeholder: String = "",
) {
    var showPassword by remember { mutableStateOf(false) }

    Column(modifier = modifier) {
        Text(label, color = Muted, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = singleLine,
            minLines = minLines,
            isError = error != null,
            placeholder = { if (placeholder.isNotEmpty()) Text(placeholder, color = Muted) },
            keyboardOptions = keyboardOptions,
            visualTransformation = if (password && !showPassword) PasswordVisualTransformation() else VisualTransformation.None,
            trailingIcon = if (password) {
                { TextButton(onClick = { showPassword = !showPassword }) { Text(if (showPassword) "Hide" else "Show") } }
            } else {
                null
            },
            shape = RoundedCornerShape(8.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Input, unfocusedContainerColor = Input, disabledContainerColor = Input, errorContainerColor = Input,
                unfocusedBorderColor = InputLine,
            ),
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).semantics { contentDescription = label },
        )
        if (error != null) {
            Text(error, color = ErrorText, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** The round WhatsApp and phone buttons in the list. */
@Composable
fun RoundButton(@DrawableRes icon: Int, description: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(color)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AppIcon(icon, size = 22, tint = Color.White, description = description)
    }
}

/** The user's initials in a circle, the same as in Alertify. */
@Composable
fun ProfilePhoto(name: String, size: Int = 36) {
    val initials = name.trim().split(" ").filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1).uppercase() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size.dp)
            .background(Color(0xFFDCFCE7), CircleShape)
            .border(1.dp, Color(0xFF86EFAC), CircleShape),
    ) {
        Text(
            initials,
            color = Color(0xFF15803D),
            fontWeight = FontWeight.SemiBold,
            style = if (size > 40) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyMedium,
        )
    }
}

/** A small coloured label, for example "Due in 3 days". */
@Composable
fun Badge(text: String, color: Color, textColor: Color) {
    Text(
        text,
        color = textColor,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.background(color, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** Opens WhatsApp, the phone's dialer or the browser. */
fun openLink(context: Context, link: String) {
    val action = if (link.startsWith("tel:")) Intent.ACTION_DIAL else Intent.ACTION_VIEW

    try {
        context.startActivity(Intent(action, link.toUri()))
    } catch (e: ActivityNotFoundException) {
        showMessage(context, "This phone has no app to open this.")
    }
}

fun showMessage(context: Context, message: String) {
    // Android only allows this on the main thread.
    ContextCompat.getMainExecutor(context).execute { Toast.makeText(context, message, Toast.LENGTH_SHORT).show() }
}
