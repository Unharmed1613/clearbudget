package eu.clearbudget.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptImageTest {
    @Test fun longEdgeIsAtMost1600() {
        assertEquals(PixelSize(1600, 1200), receiptSize(PixelSize(4000, 3000)))
        assertEquals(PixelSize(1200, 1600), receiptSize(PixelSize(3000, 4000)))
        assertEquals(PixelSize(1000, 500), receiptSize(PixelSize(1000, 500)))
        assertEquals(PixelSize(1600, 1), receiptSize(PixelSize(10_000, 3)))
    }

    @Test fun readsNoMorePixelsThanNeeded() {
        assertEquals(1, sampleSize(PixelSize(1600, 900)))
        assertEquals(2, sampleSize(PixelSize(4000, 3000)))
        assertEquals(4, sampleSize(PixelSize(12_000, 9_000)))
    }

    @Test fun onlyOwnNamesAreReceipts() {
        val name = "0f8fad5b-d9cb-469f-a165-70867728950e"
        assertTrue(isReceiptName("$name.jpg"))
        for (bad in listOf("", "a.jpg", "../$name.jpg", "$name.png", "$name.jpg\n")) assertFalse(bad, isReceiptName(bad))
    }
}
