package eu.clearbudget.app.ui

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import eu.clearbudget.app.core.AmountInput
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Currency
import java.util.Locale

/** Formats amounts in the app's one currency [currencyCode] the way [locale] writes them. */
class MoneyFormat(currencyCode: String, private val locale: Locale) {
    private val appCurrency: Currency? = runCatching { Currency.getInstance(currencyCode) }.getOrNull()

    /** Fraction digits of the currency; 2 if it has none defined. */
    val fractionDigits: Int = appCurrency?.defaultFractionDigits?.takeIf { it >= 0 } ?: 2

    /** The currency symbol as shown in the locale, for example "€". */
    val symbol: String = appCurrency?.getSymbol(locale) ?: currencyCode

    private val symbols = DecimalFormatSymbols.getInstance(locale)

    /** What the decimal key of the number pad shows. */
    val decimalSeparator: Char = symbols.monetaryDecimalSeparator

    private val format = currencyFormat(fractionDigits)

    fun format(minor: Long): String = format.format(BigDecimal.valueOf(minor, fractionDigits))

    /** An amount while it is typed: "12," stays "12, €" instead of jumping to "12,00 €". */
    fun typed(input: AmountInput): String {
        val decimals = input.text.substringAfter('.', "").length
        val format = currencyFormat(decimals)
        (format as? DecimalFormat)?.isDecimalSeparatorAlwaysShown = '.' in input.text
        return format.format(input.text.trimEnd('.').ifEmpty { "0" }.toBigDecimal())
    }

    /** A digit of the number pad in the numerals the amounts use. */
    fun digit(value: Int): String = (symbols.zeroDigit + value).toString()

    private fun currencyFormat(decimals: Int): NumberFormat = NumberFormat.getCurrencyInstance(locale).apply {
        appCurrency?.let { currency = it }
        minimumFractionDigits = decimals
        maximumFractionDigits = decimals
    }
}

/** Date formats of the current locale. */
class DateFormats(locale: Locale) {
    /** Day and month, for example "23.12." or "12/23". */
    private val dayMonth = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "ddMM"), locale)

    /** Day, month and short year, for dates outside the current year. */
    private val dayMonthYear = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "ddMMyy"), locale)

    /** Full date for forms, for example "21.12.2026". */
    private val medium = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)

    /** Short date in lists: without year in [today]'s year. */
    fun short(date: LocalDate, today: LocalDate): String =
        if (date.year == today.year) dayMonth.format(date) else dayMonthYear.format(date)

    fun full(date: LocalDate): String = medium.format(date)
}

@Composable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

@Composable
fun rememberDateFormats(): DateFormats {
    val locale = currentLocale()
    return remember(locale) { DateFormats(locale) }
}
