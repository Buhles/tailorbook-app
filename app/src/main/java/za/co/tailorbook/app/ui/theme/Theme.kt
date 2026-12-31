package za.co.tailorbook.app.ui.theme

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import za.co.tailorbook.app.R

// Light or dark, like the website: the first time it follows the phone, after that the moon / sun
// button decides, and the choice is remembered.
object AppTheme {

    private lateinit var prefs: SharedPreferences

    // Every colour below reads this, so changing it redraws the whole app.
    var dark by mutableStateOf(false)
        private set

    // Its own file, so logging out doesn't reset it.
    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
        dark = when (prefs.getString("color-theme", null)) {
            "dark" -> true
            "light" -> false
            else -> context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        }
    }

    fun toggle() {
        dark = !dark
        prefs.edit().putString("color-theme", if (dark) "dark" else "light").apply()
    }
}

// The website's Tailwind colours, light / dark. Use these names in the screens.
val Page: Color get() = pick(0xFFF3F4F6, 0xFF1F2937) // bg-gray-100 / gray-800
val Bar: Color get() = pick(0xFFFFFFFF, 0xFF1F2937) // the top and save bar: white / gray-800
val BarLine: Color get() = pick(0xFFE5E7EB, 0xFF4B5563) // gray-200 / gray-600
val Card: Color get() = pick(0xFFFFFFFF, 0xFF374151) // white / gray-700
val Input: Color get() = pick(0xFFFFFFFF, 0xFF111827) // white / gray-900
val InputLine: Color get() = pick(0xFFD1D5DB, 0xFF4B5563) // gray-300 / gray-600
val TextColor: Color get() = pick(0xFF111827, 0xFFF3F4F6) // gray-900 / gray-100
val Muted: Color get() = pick(0xFF4B5563, 0xFFD1D5DB) // gray-600 / gray-300
val GrayButton: Color get() = pick(0xFFE5E7EB, 0xFF4B5563) // gray-200 / gray-600
val BackButtonColor: Color get() = pick(0xFF4ADE80, 0xFF22C55E) // green-400 / green-500
val BackButtonText: Color get() = pick(0xFF1F2937, 0xFFF9FAFB) // gray-800 / gray-50
val CountBadge: Color get() = pick(0xFF86EFAC, 0xFF16A34A) // green-300 / green-600
val DeleteButton: Color get() = pick(0xFFFCA5A5, 0xFFF87171) // red-300 / red-400
val ErrorText: Color get() = pick(0xFFB91C1C, 0xFFFCA5A5) // red-700 / red-300
val WarningText: Color get() = pick(0xFFB45309, 0xFFFCD34D) // amber-700 / amber-300

val Green = Color(0xFF16A34A) // bg-green-600: Save, New
val PhoneGreen = Color(0xFF22C55E) // bg-green-500: WhatsApp and Call

private fun pick(light: Long, dark: Long) = Color(if (AppTheme.dark) dark else light)

/** Background and text colour of a due date: red overdue, amber within 3 days, else grey. */
fun dueColors(days: Int): Pair<Color, Color> = when {
    days < 0 -> Color(0xFFFEE2E2) to Color(0xFFB91C1C)
    days <= 3 -> Color(0xFFFEF3C7) to Color(0xFF92400E)
    else -> Color(0xFFF3F4F6) to Color(0xFF4B5563)
}

// The website's font. One file holds all weights.
@OptIn(ExperimentalTextApi::class)
private val Figtree = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map {
        Font(R.font.figtree, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    },
)

private val AppTypography = Typography().run {
    fun TextStyle.figtree() = copy(fontFamily = Figtree)
    copy(
        headlineLarge = headlineLarge.figtree(),
        headlineMedium = headlineMedium.figtree(),
        headlineSmall = headlineSmall.figtree(),
        titleLarge = titleLarge.figtree(),
        titleMedium = titleMedium.figtree(),
        titleSmall = titleSmall.figtree(),
        bodyLarge = bodyLarge.figtree(),
        bodyMedium = bodyMedium.figtree(),
        bodySmall = bodySmall.figtree(),
        labelLarge = labelLarge.figtree(),
        labelMedium = labelMedium.figtree(),
        labelSmall = labelSmall.figtree(),
    )
}

@Composable
fun TailorBookTheme(content: @Composable () -> Unit) {
    // For Android's own parts, such as pop-ups, menus and the calendar.
    val colors = if (AppTheme.dark) {
        darkColorScheme(
            primary = PhoneGreen, onPrimary = Color.White, background = Page, onBackground = TextColor,
            surface = Card, onSurface = TextColor, onSurfaceVariant = Muted, outline = InputLine, outlineVariant = BarLine,
            surfaceContainer = Card, surfaceContainerHigh = Card, surfaceContainerHighest = GrayButton, error = ErrorText,
        )
    } else {
        lightColorScheme(
            primary = Green, onPrimary = Color.White, background = Page, onBackground = TextColor,
            surface = Card, onSurface = TextColor, onSurfaceVariant = Muted, outline = InputLine, outlineVariant = BarLine,
            surfaceContainer = Card, surfaceContainerHigh = Card, surfaceContainerHighest = GrayButton, error = ErrorText,
        )
    }

    MaterialTheme(colorScheme = colors, typography = AppTypography) {
        CompositionLocalProvider(LocalContentColor provides TextColor, content = content)
    }
}
