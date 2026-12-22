package eu.clearbudget.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

/** The color roles of all clear apps (clear-design.css), mapped as in the spec table "Aussehen". */
data class ClearColors(
    /** Page background. */
    val page: Color,
    /** Cards, lists, form. */
    val raised: Color,
    /** Totals block. */
    val soft: Color,
    /** "Cancel soon" section. */
    val tint: Color,
    /** (+) and main buttons. */
    val action: Color,
    /** Text on [action]. */
    val onAction: Color,
    /** Names, amounts, headings. */
    val heading: Color,
    /** Dates and additional details. */
    val body: Color,
    /** Days until a deadline, links. */
    val mark: Color,
    /** Deadline in less than 7 days, errors. */
    val error: Color,
)

private val Light = ClearColors(
    page = Color(0xFFEAF2F8), raised = Color(0xFFFFFFFF), soft = Color(0xFFD5E6F5), tint = Color(0xFFC3D8E9),
    action = Color(0xFF0F304A), onAction = Color(0xFFFFFFFF), heading = Color(0xFF0F304A), body = Color(0xFF38566E),
    mark = Color(0xFF2D628C), error = Color(0xFFA4161A),
)

private val Dark = ClearColors(
    page = Color(0xFF00070D), raised = Color(0xFF142C3E), soft = Color(0xFF0B1F2E), tint = Color(0xFF23445D),
    action = Color(0xFFB6CFE3), onAction = Color(0xFF00070D), heading = Color(0xFFFFFFFF), body = Color(0xFFFFFFFF),
    mark = Color(0xFF8FB9DC), error = Color(0xFFFFB4AB),
)

val LocalClearColors = staticCompositionLocalOf { Light }

/** Shortcut to the current [ClearColors]. */
val clearColors: ClearColors
    @Composable @ReadOnlyComposable get() = LocalClearColors.current

/** Equal-width digits, so amounts line up in columns. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

/** Light or dark after the phone; system font like clearsum. */
@Composable
fun ClearBudgetTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (darkTheme) Dark else Light
    val base = if (darkTheme) darkColorScheme() else lightColorScheme()
    // Material components (fields, menus, dialogs, switches) take their colors from these roles.
    val scheme = base.copy(
        primary = c.action, onPrimary = c.onAction, primaryContainer = c.tint, onPrimaryContainer = c.heading,
        secondary = c.mark, onSecondary = c.onAction, secondaryContainer = c.tint, onSecondaryContainer = c.heading,
        tertiary = c.mark, onTertiary = c.onAction,
        background = c.page, onBackground = c.heading,
        surface = c.raised, onSurface = c.heading, surfaceVariant = c.soft, onSurfaceVariant = c.body,
        surfaceContainerLowest = c.raised, surfaceContainerLow = c.raised, surfaceContainer = c.raised,
        surfaceContainerHigh = c.raised, surfaceContainerHighest = c.soft, surfaceBright = c.raised, surfaceDim = c.soft,
        // Snackbars: dark on the light page; in dark mode a raised blue, never a white block.
        inverseSurface = if (darkTheme) c.tint else c.heading,
        inverseOnSurface = if (darkTheme) c.heading else c.page,
        inversePrimary = if (darkTheme) c.mark else c.tint,
        outline = c.body, outlineVariant = c.tint, error = c.error, onError = c.page, scrim = Dark.page,
    )
    CompositionLocalProvider(LocalClearColors provides c) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
