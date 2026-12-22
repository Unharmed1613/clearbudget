package eu.clearbudget.app.ui

import eu.clearbudget.app.core.budgetMonthOf
import eu.clearbudget.app.d
import eu.clearbudget.app.type
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
    private val euro = MoneyFormat("EUR", Locale.GERMANY)

    @Test fun euroGerman() = assertEquals("1.234,50\u00a0€", euro.format(123450))
    @Test fun yenWithoutDecimals() = assertEquals(0, MoneyFormat("JPY", Locale.JAPAN).fractionDigits)
    @Test fun appCurrencyNotRegionCurrency() = assertEquals("€12.50", MoneyFormat("EUR", Locale.US).format(1250))

    @Test fun typedAmountShowsOnlyWhatWasTyped() {
        assertEquals("1.234\u00a0€", euro.typed(type("1234", 2)))
        assertEquals("12,\u00a0€", euro.typed(type("12.", 2)))
        assertEquals("12,5\u00a0€", euro.typed(type("12.5", 2)))
        assertEquals("12,50\u00a0€", euro.typed(type("12.50", 2)))
    }

    /** The currency can change while an amount is typed; what is shown must be what is saved. */
    @Test fun typedAmountNeverShowsMoreDecimalsThanAreSaved() {
        val input = type("12.50", 2)
        val yen = MoneyFormat("JPY", Locale.GERMANY)
        assertEquals(yen.format(input.toMinor(0)), yen.typed(input))
    }

    @Test fun nothingTypedShowsZero() = assertEquals("0\u00a0€", euro.typed(type("", 2)))

    @Test fun monthIsNamedAfterItsFirstDay() {
        val month = budgetMonthOf(d("2026-12-24"), 1)
        assertEquals("Dezember 2026", monthName(month, Locale.GERMANY))
        assertEquals("December 2026", monthName(month, Locale.US))
    }
}
