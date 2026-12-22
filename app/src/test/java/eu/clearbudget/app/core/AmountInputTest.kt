package eu.clearbudget.app.core

import eu.clearbudget.app.type
import org.junit.Assert.assertEquals
import org.junit.Test

class AmountInputTest {
    @Test fun wholeNumberMeansWholeUnits() = assertEquals(1200L, type("12", 2).toMinor(2))
    @Test fun centsAfterDecimal() = assertEquals(1250L, type("12.50", 2).toMinor(2))
    @Test fun oneDecimalPlaceIsTens() = assertEquals(1250L, type("12.5", 2).toMinor(2))
    @Test fun trailingDecimalIsFine() = assertEquals(1200L, type("12.", 2).toMinor(2))
    @Test fun decimalFirstGetsZero() = assertEquals("0.", type(".", 2).text)
    @Test fun leadingZeroIsReplaced() = assertEquals("5", type("05", 2).text)
    @Test fun thirdCentDigitIsIgnored() = assertEquals("12.50", type("12.509", 2).text)
    @Test fun secondDecimalIsIgnored() = assertEquals("1.25", type("1.2.5", 2).text)
    @Test fun nineDigitsAtMost() = assertEquals("123456789", type("1234567891", 2).text)
    @Test fun yenHasNoDecimal() = assertEquals(1050L, type("10.50", 0).toMinor(0))
    @Test fun dinarHasThreePlaces() = assertEquals(1500L, type("1.5", 3).toMinor(3))
    @Test fun emptyIsZero() = assertEquals(0L, AmountInput().toMinor(2))
    @Test fun backspaceRemovesOneCharacter() = assertEquals("12.", type("12.5", 2).press(PadKey.Backspace, 2).text)
    @Test fun backspaceOnEmptyStaysEmpty() = assertEquals("", AmountInput().press(PadKey.Backspace, 2).text)

    @Test fun keyAfterACurrencyWithoutCentsDropsThem() {
        assertEquals("1", type("12.50", 2).press(PadKey.Backspace, 0).text)
        assertEquals("123", type("12.50", 2).press(PadKey.Digit(3), 0).text)
    }

    @Test fun fromMinorRoundTrips() {
        assertEquals("12.50", AmountInput.fromMinor(1250, 2).text)
        assertEquals("12", AmountInput.fromMinor(1200, 2).text)
        assertEquals("0.05", AmountInput.fromMinor(5, 2).text)
        assertEquals("1050", AmountInput.fromMinor(1050, 0).text)
    }
}
