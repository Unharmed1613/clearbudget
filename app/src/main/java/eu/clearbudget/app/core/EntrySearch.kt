package eu.clearbudget.app.core

import java.math.BigDecimal
import java.text.Normalizer
import java.time.LocalDate
import java.util.Locale

/** Which days a filter lets through. */
sealed interface Period {
    data object All : Period
    data object ThisMonth : Period
    data object LastMonth : Period

    /** Both days are included. */
    data class Range(val first: LocalDate, val last: LocalDate) : Period
}

fun Period.contains(date: LocalDate, today: LocalDate, monthStart: Int): Boolean = when (this) {
    Period.All -> true
    Period.ThisMonth -> date in budgetMonthOf(today, monthStart)
    Period.LastMonth -> date in budgetMonthOf(today, monthStart).previous(monthStart)
    is Period.Range -> date in first..last
}

private operator fun BudgetMonth.contains(date: LocalDate) = date >= start && date < endExclusive

/** Categories and days to show; no [categoryIds] means all categories. */
data class EntryFilter(val categoryIds: Set<Long> = emptySet(), val period: Period = Period.All) {
    val isActive: Boolean get() = this != EntryFilter()

    /** Drops categories that are gone, so that a deleted one does not leave an empty list behind. */
    fun withExisting(ids: Set<Long>): EntryFilter = copy(categoryIds = categoryIds intersect ids)
}

/**
 * The typed amount as "1234.5", or null if [query] is no amount. The last separator is the decimal one
 * if no more digits follow than the currency has; so both "12,50" and "12.50" work in every language.
 */
fun amountQuery(query: String, symbol: String, fractionDigits: Int): String? {
    val text = query.replace(symbol, "", ignoreCase = true).filterNot { it.isWhitespace() }
    if (text.none { it in '0'..'9' } || text.any { it !in '0'..'9' && it != '.' && it != ',' }) return null
    val separator = text.indexOfLast { it == '.' || it == ',' }
    val isDecimal = separator >= 0 && fractionDigits > 0 && text.length - separator - 1 <= fractionDigits
    if (!isDecimal) return text.filter { it.isDigit() }
    return text.take(separator).filter { it.isDigit() }.ifEmpty { "0" } + "." + text.drop(separator + 1)
}

/** Finds Entries by category, note and the beginning of the amount. */
class EntrySearch(query: String, symbol: String, private val fractionDigits: Int) {
    private val text = simplified(query.trim())
    private val amount = amountQuery(query, symbol, fractionDigits)

    /** True for every Entry if the query is blank. */
    fun matches(categoryName: String, note: String?, amount: Long): Boolean =
        text.isEmpty() ||
            text in simplified(categoryName) ||
            (note != null && text in simplified(note)) ||
            (this.amount != null && BigDecimal.valueOf(amount, fractionDigits).toPlainString().startsWith(this.amount))
}

private val accents = Regex("\\p{Mn}+")

/** Without accents and in lower case, so that "cafe" finds "Café". */
private fun simplified(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(accents, "").lowercase(Locale.ROOT)

/** Sums of the Entries found, Expenses and Income apart. */
data class MatchSums(val expenses: Long, val income: Long)
