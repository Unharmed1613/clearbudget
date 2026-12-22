package eu.clearbudget.app.core

import java.math.BigDecimal

/** Whether an Entry or a Category is about money spent or money received. */
enum class Kind { EXPENSE, INCOME }

/** A key of the number pad. */
sealed interface PadKey {
    data class Digit(val value: Int) : PadKey
    data object Decimal : PadKey
    data object Backspace : PadKey
}

/**
 * An amount while it is typed. [text] holds only digits and '.', independent of the locale;
 * "12" means 12 whole units, cents come after the decimal point.
 */
data class AmountInput(val text: String = "") {
    /** The input as a currency with [fractionDigits] can hold it; the currency can change while an amount is typed. */
    fun fitting(fractionDigits: Int): AmountInput = when {
        '.' !in text -> this
        fractionDigits == 0 -> AmountInput(text.substringBefore('.'))
        else -> AmountInput(text.substringBefore('.') + "." + text.substringAfter('.').take(fractionDigits))
    }

    /** The input after [key]; keys that make no sense right now change nothing. */
    fun press(key: PadKey, fractionDigits: Int): AmountInput = fitting(fractionDigits).pressed(key, fractionDigits)

    private fun pressed(key: PadKey, fractionDigits: Int): AmountInput = when (key) {
        is PadKey.Digit -> digit(key.value, fractionDigits)
        PadKey.Decimal -> when {
            fractionDigits == 0 || '.' in text -> this
            text.isEmpty() -> AmountInput("0.")
            else -> AmountInput("$text.")
        }
        PadKey.Backspace -> AmountInput(text.dropLast(1))
    }

    private fun digit(value: Int, fractionDigits: Int): AmountInput = when {
        '.' in text -> if (text.substringAfter('.').length < fractionDigits) AmountInput(text + value) else this
        text == "0" -> AmountInput(value.toString())
        text.length < MAX_WHOLE_DIGITS -> AmountInput(text + value)
        else -> this
    }

    /** The amount in the smallest unit of the currency; an empty input is 0. */
    fun toMinor(fractionDigits: Int): Long {
        val whole = text.substringBefore('.').ifEmpty { "0" }
        val fraction = text.substringAfter('.', "").padEnd(fractionDigits, '0').take(fractionDigits)
        return (whole + fraction).toLong()
    }

    companion object {
        const val MAX_WHOLE_DIGITS = 9

        /** The input that stands for [amount], without decimals if they are all zero. */
        fun fromMinor(amount: Long, fractionDigits: Int): AmountInput {
            if (amount == 0L) return AmountInput()
            val text = BigDecimal.valueOf(amount, fractionDigits).toPlainString()
            return AmountInput(if (text.substringAfter('.', "").all { it == '0' }) text.substringBefore('.') else text)
        }
    }
}
