package eu.clearbudget.app

import eu.clearbudget.app.core.AmountInput
import eu.clearbudget.app.core.PadKey
import java.time.LocalDate

fun d(text: String): LocalDate = LocalDate.parse(text)

/** Types [text] on the number pad, one character at a time. */
fun type(text: String, fractionDigits: Int): AmountInput = text.fold(AmountInput()) { input, char ->
    input.press(if (char == '.') PadKey.Decimal else PadKey.Digit(char.digitToInt()), fractionDigits)
}
