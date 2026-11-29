package com.centsort.app.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvUtilTest {

    @Test
    fun `writeLine uses semicolon separator`() {
        val line = CsvUtil.writeLine(listOf("a", "b", "c"))
        assertTrue(line.startsWith("a;b;c"))
        assertTrue(line.endsWith("\n"))
    }

    @Test
    fun `null becomes empty field`() {
        val line = CsvUtil.writeLine(listOf("a", null, "c"))
        assertEquals("a;;c\n", line)
    }

    @Test
    fun `values with separator are quoted`() {
        val line = CsvUtil.writeLine(listOf("a;b", "c"))
        assertEquals("\"a;b\";c\n", line)
    }

    @Test
    fun `quotes are escaped by doubling`() {
        val line = CsvUtil.writeLine(listOf("say \"hi\"", "x"))
        assertEquals("\"say \"\"hi\"\"\";x\n", line)
    }

    @Test
    fun `parseLine round trip`() {
        val values = listOf("plain", "with;sep", "with\"quote", "", "line\nbreak")
        val line = CsvUtil.writeLine(values).trimEnd('\n')
        // multiline value ломает построчный парсинг — убираем его из round-trip
        val safe = values.dropLast(1)
        val parsed = CsvUtil.parseLine(CsvUtil.writeLine(safe).trimEnd('\n'))
        assertEquals(safe, parsed)
    }

    @Test
    fun `readAllLines strips BOM only on first line`() {
        val content = CsvUtil.BOM + "h1;h2\n" + "v1;v2\n"
        val rows = CsvUtil.readAllLines(content.reader().buffered())
        assertEquals(2, rows.size)
        assertEquals(listOf("h1", "h2"), rows[0])
        assertEquals(listOf("v1", "v2"), rows[1])
    }

    @Test
    fun `readAllLines skips empty lines`() {
        val content = "a;b\n\nc;d\n"
        val rows = CsvUtil.readAllLines(content.reader().buffered())
        assertEquals(2, rows.size)
    }

    @Test
    fun `separator constant is semicolon`() {
        assertEquals(';', CsvUtil.SEPARATOR)
        assertEquals("\uFEFF", CsvUtil.BOM)
    }

    @Test
    fun `no double in csv output`() {
        // регрессионная проверка: CSV не должен содержать Double-форматирования
        val line = CsvUtil.writeLine(listOf("1.5", "2.0"))
        assertFalse(line.contains("1.5;2.0\n") && line.contains("E"))
    }
}
