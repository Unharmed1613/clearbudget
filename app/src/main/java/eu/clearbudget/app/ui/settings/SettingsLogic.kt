package eu.clearbudget.app.ui.settings

import eu.clearbudget.app.R
import eu.clearbudget.app.cloud.CloudService
import java.text.Collator
import java.util.Currency
import java.util.Locale

/** What the app says about the data; the cloud only where a service is offered. */
internal fun privacyText(services: List<CloudService>): Int = if (services.isEmpty()) R.string.info_privacy_local else R.string.info_privacy

/** A currency to choose: ISO 4217 [code] and its [name] in the user's language. */
data class CurrencyOption(val code: String, val name: String)

/**
 * The currencies to offer: every code for which [isInUse] is true (legal tender today, no metals,
 * funds or test codes), plus the [selected] one in any case, sorted by name in [locale].
 */
fun currencyOptions(
    codes: Collection<String>,
    selected: String,
    locale: Locale,
    isInUse: (String) -> Boolean,
    nameOf: (String) -> String,
): List<CurrencyOption> {
    val collator = Collator.getInstance(locale).apply { strength = Collator.PRIMARY }
    return codes.asSequence()
        .filter { it == selected || isInUse(it) }
        .plus(selected)
        .distinct()
        .map { CurrencyOption(it, nameOf(it)) }
        .sortedWith { a, b -> collator.compare(a.name, b.name).takeIf { it != 0 } ?: a.code.compareTo(b.code) }
        .toList()
}

/** Name of [code] in [locale], for example "Euro"; the code itself if unknown. */
fun currencyName(code: String, locale: Locale): String =
    runCatching { Currency.getInstance(code).getDisplayName(locale) }.getOrNull() ?: code

/** Codes that are no national currency: precious metals, special drawing rights, funds, test and "no currency". */
private val notMoney = setOf(
    "XAG", "XAU", "XPD", "XPT", "XBA", "XBB", "XBC", "XBD", "XDR", "XSU", "XUA", "XTS", "XXX",
    "BOV", "CHE", "CHW", "CLF", "COU", "MXV", "USN", "USS", "UYI", "UYW",
)

/** False for metals, funds and test codes and for currencies without fraction digits defined. */
fun isMoneyCode(code: String): Boolean =
    code !in notMoney && (runCatching { Currency.getInstance(code).defaultFractionDigits }.getOrNull() ?: -1) >= 0
