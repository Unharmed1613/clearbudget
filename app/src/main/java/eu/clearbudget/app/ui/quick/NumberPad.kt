package eu.clearbudget.app.ui.quick

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.clearbudget.app.R
import eu.clearbudget.app.core.PadKey
import eu.clearbudget.app.ui.MoneyFormat
import eu.clearbudget.app.ui.theme.clearColors

/**
 * Number pad with 1 2 3 on top, always from left to right. Without a decimal key if the currency
 * has no decimals. Holding backspace clears the amount.
 */
@Composable
fun NumberPad(money: MoneyFormat, onKey: (PadKey) -> Unit, onClear: () -> Unit, modifier: Modifier = Modifier) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        // The page colour shows through the gaps as thin lines.
        Column(modifier.background(clearColors.page), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            for (first in listOf(1, 4, 7)) {
                PadRow(Modifier.weight(1f)) {
                    for (value in first..first + 2) DigitKey(value, money, onKey)
                }
            }
            PadRow(Modifier.weight(1f)) {
                if (money.fractionDigits > 0) {
                    PadButton(onClick = { onKey(PadKey.Decimal) }, spoken = stringResource(R.string.key_decimal)) {
                        KeyLabel(money.decimalSeparator.toString(), it)
                    }
                } else {
                    Box(Modifier.weight(1f).fillMaxHeight().background(clearColors.raised))
                }
                DigitKey(0, money, onKey)
                PadButton(
                    onClick = { onKey(PadKey.Backspace) },
                    spoken = stringResource(R.string.key_backspace),
                    longClickLabel = stringResource(R.string.key_clear),
                    onLongClick = onClear,
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Backspace, contentDescription = null, tint = clearColors.heading, modifier = Modifier.size(26.dp))
                }
            }
        }
    }
}

@Composable
private fun PadRow(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(1.dp), content = content)
}

@Composable
private fun RowScope.DigitKey(value: Int, money: MoneyFormat, onKey: (PadKey) -> Unit) {
    PadButton(onClick = { onKey(PadKey.Digit(value)) }) { KeyLabel(money.digit(value), it) }
}

@Composable
private fun RowScope.PadButton(
    onClick: () -> Unit,
    spoken: String? = null,
    longClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable (keyHeight: Dp) -> Unit,
) {
    val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val background = clearColors.raised
    BoxWithConstraints(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .background(if (pressed) lerp(background, Color.Black, 0.25f) else background)
            .combinedClickable(
                interactionSource = interaction, indication = null, role = Role.Button,
                onLongClickLabel = longClickLabel, onLongClick = onLongClick,
            ) {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
            .then(if (spoken != null) Modifier.semantics { contentDescription = spoken } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val keyHeight = maxHeight
        Box(if (spoken != null) Modifier.clearAndSetSemantics { } else Modifier) { content(keyHeight) }
    }
}

/** Large system fonts grow the label only as far as the key has room. */
@Composable
private fun KeyLabel(label: String, keyHeight: Dp) {
    val fitting = with(LocalDensity.current) { (keyHeight * 0.55f).toSp().value }
    BasicText(
        label,
        style = TextStyle(color = clearColors.heading),
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(8.sp, fitting.coerceIn(9f, 30f).sp, 0.5.sp),
    )
}
