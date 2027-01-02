package eu.clearbudget.app.ui

import android.app.LocaleManager
import android.content.res.Resources
import android.os.Build
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import eu.clearbudget.app.R
import eu.clearbudget.app.core.AmountInput
import eu.clearbudget.app.core.BudgetMonth
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.core.Today
import eu.clearbudget.app.data.defaultCurrencyCode
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.time.format.FormatStyle
import java.util.Currency
import java.util.Locale
import kotlinx.coroutines.delay

/** Formats amounts in the app's one currency [currencyCode] the way [locale] writes them. */
class MoneyFormat(val currencyCode: String, private val locale: Locale) {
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

    /** Money that came in has a plus. */
    fun format(minor: Long, kind: Kind): String {
        val amount = format(minor)
        if (kind != Kind.INCOME) return amount
        // Arabic amounts begin with a right-to-left mark, which would put the plus behind the digits: they need their own direction.
        return if (amount.startsWith(RIGHT_TO_LEFT) && amount.getOrNull(1) in '0'..'9') "$RIGHT_TO_LEFT$LEFT_TO_RIGHT+${amount.drop(1)}" else "+$amount"
    }

    /** An amount while it is typed: "12," stays "12, €" instead of jumping to "12,00 €". */
    fun typed(typed: AmountInput): String {
        val input = typed.fitting(fractionDigits)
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

private const val LEFT_TO_RIGHT = '\u200E'
private const val RIGHT_TO_LEFT = '\u200F'

/** Dates in the numerals the amounts use; java.time writes Latin digits everywhere, also in Egypt. */
fun DateTimeFormatter.inDigitsOf(locale: Locale): DateTimeFormatter =
    withDecimalStyle(DecimalStyle.STANDARD.withZeroDigit(DecimalFormatSymbols.getInstance(locale).zeroDigit))

/** Date formats of the current locale. */
class DateFormats(locale: Locale) {
    /** Day and month, for example "23.12." or "12/23". */
    private val dayMonth = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "ddMM"), locale).inDigitsOf(locale)

    /** Day, month and short year, for dates outside the current year. */
    private val dayMonthYear = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "ddMMyy"), locale).inDigitsOf(locale)

    /** Full date for forms, for example "21.12.2026". */
    private val medium = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).inDigitsOf(locale)

    /** Short date in lists: without year in [today]'s year. */
    fun short(date: LocalDate, today: LocalDate): String =
        if (date.year == today.year) dayMonth.format(date) else dayMonthYear.format(date)

    fun full(date: LocalDate): String = medium.format(date)
}

/** "December 2026", named after the day [month] begins on. */
fun monthName(month: BudgetMonth, locale: Locale): String {
    val pattern = if (locale.language == "zh") "y年M月" else "LLLL y"
    // Stands alone as a title, also in languages that write months in small letters.
    return DateTimeFormatter.ofPattern(pattern, locale).inDigitsOf(locale).format(month.start).replaceFirstChar { it.titlecase(locale) }
}

@Composable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

@Composable
fun rememberDateFormats(): DateFormats {
    val locale = currentLocale()
    return remember(locale) { DateFormats(locale) }
}

/**
 * The phone's own locale, also when the app is set to another language: the currency follows the
 * region of the phone, not the language of the app.
 */
@Composable
fun phoneLocale(): Locale {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(configuration) {
        val locales = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(LocaleManager::class.java).systemLocales
        } else {
            Resources.getSystem().configuration.locales
        }
        if (locales.isEmpty) configuration.locales[0] else locales[0]
    }
}

/** The stored currency, or the one of the phone's region while none is stored. */
@Composable
fun currencyFor(chosen: String?): String = chosen ?: defaultCurrencyCode(phoneLocale())

/** Formats amounts in the current currency; its code is what gets fixed with the first Entry. */
@Composable
fun rememberMoneyFormat(chosenCurrency: String?): MoneyFormat {
    val locale = currentLocale()
    val code = currencyFor(chosenCurrency)
    return remember(code, locale) { MoneyFormat(code, locale) }
}

/** Today, kept right while the app stays open past midnight or comes back the next day. */
@Composable
fun rememberToday(): LocalDate {
    var today by remember { mutableStateOf(Today.date()) }
    LifecycleResumeEffect(Unit) {
        today = Today.date()
        onPauseOrDispose { }
    }
    LaunchedEffect(today) {
        while (Today.date() == today) delay(20_000)
        today = Today.date()
    }
    return today
}

/** "Today", "Yesterday" or the date. */
@Composable
fun dayName(date: LocalDate, today: LocalDate): String = when (date) {
    today -> stringResource(R.string.today)
    today.minusDays(1) -> stringResource(R.string.yesterday)
    else -> rememberDateFormats().short(date, today)
}
