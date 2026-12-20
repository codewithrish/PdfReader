package com.codewithrish.pdfreader.core.pdf

import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertThrows
import org.junit.Test

class PdfInputValidationTest {
    @Test
    fun pageRangesKeepRequestedOrderAndDeduplicateByDefault() {
        assertThat(parsePages("4-2, 1, 3", 5)).containsExactly(3, 2, 1, 0).inOrder()
    }

    @Test
    fun reorderCanRepeatPagesAndBlankSelectionUsesAllPages() {
        assertThat(parsePages("1, 3, 1", 3, allowDuplicates = true)).containsExactly(0, 2, 0).inOrder()
        assertThat(parsePages(" ", 3)).containsExactly(0, 1, 2).inOrder()
    }

    @Test
    fun invalidOrOversizedPageSelectionsAreRejected() {
        for (input in listOf("0", "6", "1-2-3", "1,", "1-a")) {
            assertThrows(input, IllegalArgumentException::class.java) { parsePages(input, 5) }
        }
        assertThrows(IllegalArgumentException::class.java) { parsePages("1-20001", 20001) }
    }

    @Test
    fun percentageRegionsRejectInvalidCoordinates() {
        assertThat(parsePercentRegion("0, 12.5, 70, 100")).containsExactly(0f, 12.5f, 70f, 100f).inOrder()
        for (input in listOf("10,20,5,70", "0,0,100,101", "0,NaN,10,20", "-1,2,20,30", "0,20,30")) {
            assertThrows(input, IllegalArgumentException::class.java) { parsePercentRegion(input) }
        }
    }

    @Test
    fun csvPreservesQuotedDelimitersQuotesAndRowBreaks() {
        val csv = "\"Café, north\",\"A \"\"quote\"\"\"\r\n\"Two\nlines\",7"
        assertThat(csvToText(csv)).isEqualTo("Café, north  |  A \"quote\"\nTwo lines  |  7")
        assertThat(csvToText("one\t\"two\tthree\"", '\t')).isEqualTo("one  |  two\tthree")
        assertThrows(IllegalArgumentException::class.java) { csvToText("\"unfinished") }
    }

    @Test
    fun boundedTextReadStripsBomAndRejectsDataBeyondLimit() {
        assertThat("\uFEFFCafé".byteInputStream().readLimitedText()).isEqualTo("Café")
        val output = ByteArrayOutputStream()
        "file".byteInputStream().copyBounded(output, 4)
        assertThat(output.toString()).isEqualTo("file")
        assertThrows(IllegalArgumentException::class.java) { "extra".byteInputStream().copyBounded(output, 4) }
    }
}
