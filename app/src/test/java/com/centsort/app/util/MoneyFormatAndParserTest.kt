package com.centsort.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class MoneyFormatAndParserTest {

    // ── parseToKopecksOrNull ─────────────────────────────────────────

    @Test
    fun `whole amount converts to kopecks`() {
        assertEquals(10_000L, parseToKopecksOrNull("100"))
        assertEquals(1_500L, parseToKopecksOrNull("15"))
    }

    @Test
    fun `kopecks without rubles`() {
        assertEquals(99L, parseToKopecksOrNull("0,99"))
        assertEquals(5L, parseToKopecksOrNull("0.05"))
        assertEquals(1L, parseToKopecksOrNull("0,01"))
    }

    @Test
    fun `decimal comma and dot`() {
        assertEquals(123_456L, parseToKopecksOrNull("1234,56"))
        assertEquals(123_456L, parseToKopecksOrNull("1234.56"))
        assertEquals(1_234_560L, parseToKopecksOrNull("12345,6"))
    }

    @Test
    fun `spaces and currency symbols are stripped`() {
        assertEquals(1_000_050L, parseToKopecksOrNull("10 000,50"))
        assertEquals(1_000_050L, parseToKopecksOrNull("10 000.50"))
    }

    @Test
    fun `zero rejected`() {
        assertNull(parseToKopecksOrNull("0"))
        assertNull(parseToKopecksOrNull("0,00"))
    }

    @Test
    fun `more than two decimals rejected`() {
        assertNull(parseToKopecksOrNull("1,234"))
        assertNull(parseToKopecksOrNull("1.001"))
    }

    @Test
    fun `empty and garbage rejected`() {
        assertNull(parseToKopecksOrNull(""))
        assertNull(parseToKopecksOrNull("   "))
        assertNull(parseToKopecksOrNull("abc"))
        assertNull(parseToKopecksOrNull("12,"))
    }

    @Test
    fun `large amounts`() {
        // MAX_KOPECKS = 1_000_000_000 (10 000 000.00)
        assertEquals(1_000_000_000L, parseToKopecksOrNull("10000000"))
        assertNull(parseToKopecksOrNull("10000000,01"))
        assertNull(parseToKopecksOrNull("99999999"))
    }

    // ── formatKopecks ────────────────────────────────────────────────

    @Test
    fun `format us locale uses ruble currency without generic sign`() {
        val formatted = formatKopecks(123_456L, Locale.US)
        assert(!formatted.contains("¤")) { "generic currency sign in $formatted" }
        assert(formatted.contains("1,234.56")) { "expected US grouping in $formatted" }
        assert(formatted.contains("RUB") || formatted.contains("₽")) {
            "expected ruble currency in $formatted"
        }
    }

    @Test
    fun `format bare en locale has no generic currency sign`() {
        val formatted = formatKopecks(5_000L, Locale("en"))
        assert(!formatted.contains("¤")) { "generic currency sign in $formatted" }
        assert(formatted.contains("50.00")) { "expected amount in $formatted" }
    }

    @Test
    fun `format ru locale contains ruble sign and grouping`() {
        val formatted = formatKopecks(123_456L, Locale.forLanguageTag("ru-RU"))
        assert(formatted.contains("234")) { "expected grouping in $formatted" }
        assert(formatted.contains("56")) { "expected kopecks in $formatted" }
        assert(formatted.contains("₽")) { "expected ruble sign in $formatted" }
    }

    @Test
    fun `format zero`() {
        val formatted = formatKopecks(0L, Locale.US)
        assert(!formatted.contains("¤")) { "generic currency sign in $formatted" }
        assert(formatted.contains("0.00")) { "expected zero amount in $formatted" }
    }
}
