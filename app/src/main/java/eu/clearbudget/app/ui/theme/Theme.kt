package eu.clearbudget.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

/** The color names of the screens; the values come from the scheme all clear apps share in ClearScheme.kt. */
data class ClearColors(
    /** Page background. */
    val page: Color,
    /** Cards, lists, search field, bottom bar. */
    val card: Color,
    /** Keys of the number pad. */
    val raised: Color,
    /** Thin lines between the keys. */
    val line: Color,
    /** Empty part of a bar. */
    val soft: Color,
    /** Side buttons. */
    val side: Color,
    /** The chosen category. */
    val chosen: Color,
    /** Selected tab, hints. */
    val tint: Color,
    /** Main buttons. */
    val action: Color,
    /** Text on [action]. */
    val onAction: Color,
    /** Names, amounts, headings. */
    val heading: Color,
    /** Dates and additional details. */
    val body: Color,
    /** Over budget, errors. */
    val error: Color,
)

private fun ColorScheme.toClearColors(raised: Color, line: Color) = ClearColors(
    page = background, card = surfaceContainer, raised = raised, line = line, soft = surfaceContainerHighest,
    side = secondaryContainer, chosen = primaryContainer, tint = tertiaryContainer,
    action = primary, onAction = onPrimary, heading = onSurface, body = onSurfaceVariant, error = error,
)

// White keys need a visible line on the almost white page.
private val Light = ClearLight.toClearColors(raised = ClearLight.surfaceContainerLowest, line = ClearLight.outlineVariant)
private val Dark = ClearDark.toClearColors(raised = ClearDark.surfaceContainerHigh, line = ClearDark.background)

val LocalClearColors = staticCompositionLocalOf { Light }

/** Shortcut to the current [ClearColors]. */
val clearColors: ClearColors
    @Composable @ReadOnlyComposable get() = LocalClearColors.current

/** Equal-width digits, so amounts line up in columns. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

/** Light or dark after the phone; system font like clearsum. */
@Composable
fun ClearBudgetTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalClearColors provides if (darkTheme) Dark else Light) {
        MaterialTheme(colorScheme = if (darkTheme) ClearDark else ClearLight, content = content)
    }
}
