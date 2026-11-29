package com.centsort.app.ui.scanner.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FnsQrParserTest {

    private fun qr(
        t: String = "20240115T1230",
        s: String = "100.50",
        fn: String = "1234567890",
        fd: String = "123",
        fp: String = "456",
        n: String = "1"
    ) = "t=$t&s=$s&fn=$fn&fd=$fd&fp=$fp&n=$n".let {
        // fd передаётся как i= в реальном QR ФНС
        it.replace("fd=$fd", "i=$fd")
    }

    @Test
    fun `valid qr parses all fields`() {
        val parsed = FnsQrParser.parse(qr())
        assertNotNull(parsed)
        parsed!!
        assertEquals("1234567890", parsed.fn)
        assertEquals("123", parsed.fd)
        assertEquals("456", parsed.fp)
        assertEquals(10_050L, parsed.totalKopecks)
        assertEquals(1, parsed.operationType)
        assertTrue(parsed.purchaseAtMillis > 0)
        assertTrue(parsed.rawQr.startsWith("t="))
    }

    @Test
    fun `kopecks conversion is exact`() {
        val parsed = FnsQrParser.parse(qr(s = "0.01"))
        assertEquals(1L, parsed!!.totalKopecks)
        val parsed2 = FnsQrParser.parse(qr(s = "999999.99"))
        assertEquals(99_999_999L, parsed2!!.totalKopecks)
    }

    @Test
    fun `operation type two parsed`() {
        val parsed = FnsQrParser.parse(qr(n = "2"))
        assertEquals(2, parsed!!.operationType)
    }

    @Test
    fun `non fns string rejected`() {
        assertNull(FnsQrParser.parse("https://example.com"))
        assertNull(FnsQrParser.parse(""))
        assertNull(FnsQrParser.parse("   "))
    }

    @Test
    fun `missing required params rejected`() {
        // n опционален (по умолчанию 1) — без него QR валиден
        assertNotNull(FnsQrParser.parse("t=20240115T1230&s=100&fn=1234567890&i=1&fp=2"))
        assertNull(FnsQrParser.parse("s=100&fn=1234567890&i=1&fp=2&n=1")) // no t
        assertNull(FnsQrParser.parse("t=20240115T1230&fn=1234567890&i=1&fp=2&n=1")) // no s
        assertNull(FnsQrParser.parse("t=20240115T1230&s=100&i=1&fp=2&n=1")) // no fn
        assertNull(FnsQrParser.parse("t=20240115T1230&s=100&fn=1234567890&fp=2&n=1")) // no i
        assertNull(FnsQrParser.parse("t=20240115T1230&s=100&fn=1234567890&i=1&n=1")) // no fp
    }

    @Test
    fun `bad sum rejected`() {
        assertNull(FnsQrParser.parse(qr(s = "abc")))
        assertNull(FnsQrParser.parse(qr(s = "0")))
        assertNull(FnsQrParser.parse(qr(s = "-5")))
    }

    @Test
    fun `short fn rejected`() {
        assertNull(FnsQrParser.parse(qr(fn = "123")))
    }

    @Test
    fun `bad time rejected`() {
        assertNull(FnsQrParser.parse(qr(t = "not-a-date")))
    }
}
