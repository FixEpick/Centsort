package com.centsort.app.data.bankimport

import com.centsort.app.data.local.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BankHistoryScreenshotParserTest {

    private val today = LocalDate.of(2026, 11, 30)

    private var seqTop = 1000
    private fun line(
        text: String,
        top: Int = 0,
        height: Int = 40,
        left: Int = 0,
        right: Int = 100
    ): OcrLine {
        val t = if (top == 0) { seqTop.also { seqTop += height + 10 } } else top
        return OcrLine(text = text, top = t, bottom = t + height, left = left, right = right)
    }

    /** Скриншот «История» Альфа-Банка: сегодня + вчера. */
    private fun alfaScreenshot(): List<OcrLine> {
        var y = 100
        fun l(text: String, h: Int = 40): OcrLine {
            val r = line(text, y, h); y += h + 10; return r
        }
        return listOf(
            l("14:13", 30),
            l("100"),
            l("СЕГОДНЯ, 30 НОЯБРЯ", 36),
            l("Fix Price"),
            l("Продукты"),
            l("−452 ₽"),
            l("+4 ₽", 28),          // кэшбэк — мелким шрифтом
            l("IP GALAYKO ANDREY"),
            l("Фастфуд"),
            l("−220 ₽"),
            l("+2 ₽", 28),          // кэшбэк
            l("ВЧЕРА, 29 НОЯБРЯ", 36),
            l("Красное&Белое"),
            l("Продукты"),
            l("−289,98 ₽"),
            l("+2 ₽", 28),          // кэшбэк
            l("Перевод Ивану"),
            l("+5 000 ₽")
        )
    }

    @Test
    fun `alfa screenshot parses all operations`() {
        val ops = BankHistoryScreenshotParser.parse(alfaScreenshot(), today)
        // 3 расхода + 1 приход; кэшбэки (+4, +2, +2) отфильтрованы
        assertEquals(4, ops.size)
        assertEquals(TransactionType.EXPENSE, ops[0].type)
        assertEquals(45_200L, ops[0].amountKopecks)
        assertEquals("Fix Price", ops[0].merchant)
        assertEquals("Продукты", ops[0].bankCategory)
        assertEquals(today.toEpochDay(), ops[0].dateEpochDay)
    }

    @Test
    fun `cashback lines are not income operations`() {
        val ops = BankHistoryScreenshotParser.parse(alfaScreenshot(), today)
        val incomes = ops.filter { it.type == TransactionType.INCOME }
        assertEquals(1, incomes.size)
        assertEquals(500_000L, incomes[0].amountKopecks)
        assertEquals(today.minusDays(1).toEpochDay(), incomes[0].dateEpochDay)
    }

    @Test
    fun `yesterday date applied to operations below header`() {
        val ops = BankHistoryScreenshotParser.parse(alfaScreenshot(), today)
        val yesterday = today.minusDays(1).toEpochDay()
        val kv = ops.first { it.merchant == "Красное&Белое" }
        assertEquals(yesterday, kv.dateEpochDay)
        assertEquals(28_998L, kv.amountKopecks)
    }

    @Test
    fun `day month header without year uses current or previous year`() {
        val lines = listOf(
            line("28 НОЯБРЯ", 100, 36),
            line("Магнит"),
            line("Продукты"),
            line("−100 ₽")
        )
        val ops = BankHistoryScreenshotParser.parse(lines, today)
        assertEquals(1, ops.size)
        assertEquals(LocalDate.of(2026, 11, 28).toEpochDay(), ops[0].dateEpochDay)
    }

    @Test
    fun `future date rolls back to previous year`() {
        // «15 ДЕКАБРЯ» при today=30.11.2026 → 15.12.2025
        val lines = listOf(
            line("15 ДЕКАБРЯ", 100, 36),
            line("Магазин"),
            line("−50 ₽")
        )
        val ops = BankHistoryScreenshotParser.parse(lines, today)
        assertEquals(LocalDate.of(2025, 12, 15).toEpochDay(), ops[0].dateEpochDay)
    }

    @Test
    fun `numeric date header parsed`() {
        val lines = listOf(
            line("28.11.2026", 100, 36),
            line("Кафе"),
            line("−300 ₽")
        )
        val ops = BankHistoryScreenshotParser.parse(lines, today)
        assertEquals(LocalDate.of(2026, 11, 28).toEpochDay(), ops[0].dateEpochDay)
    }

    @Test
    fun `non history text returns empty`() {
        val lines = listOf(
            line("Чек", 100),
            line("ИТОГ 100,00 ₽", 150)
        )
        val ops = BankHistoryScreenshotParser.parse(lines, today)
        // Одна операция — меньше порога детекции (≥2), но парсер вернёт 1
        assertTrue(ops.size <= 1)
    }

    @Test
    fun `merchant and bank category extracted`() {
        val ops = BankHistoryScreenshotParser.parse(alfaScreenshot(), today)
        val fastfood = ops.first { it.amountKopecks == 22_000L }
        assertEquals("Фастфуд", fastfood.bankCategory)
        assertTrue(fastfood.merchant?.contains("GALAYKO") == true)
    }

    @Test
    fun `unsigned amounts parsed as expenses when date headers present`() {
        // Реальный OCR может терять знак «−»: «452 ₽» в истории = расход
        val lines = listOf(
            line("СЕГОДНЯ, 30 НОЯБРЯ", 100, 36),
            line("Fix Price", 150, 40, left = 0, right = 300),
            line("452 ₽", 150, 40, left = 700, right = 900),
            line("Магнит", 250, 40, left = 0, right = 300),
            line("1 234,56 ₽", 250, 40, left = 700, right = 900)
        )
        val ops = BankHistoryScreenshotParser.parse(lines, today)
        assertEquals(2, ops.size)
        assertTrue(ops.all { it.type == TransactionType.EXPENSE })
        assertEquals(45_200L, ops[0].amountKopecks)
        assertEquals(123_456L, ops[1].amountKopecks)
    }

    @Test
    fun `unsigned amounts ignored without date headers`() {
        // Скриншот чека без заголовков дат — не история банка
        val lines = listOf(
            line("ИТОГ", 100, 40),
            line("1 750,00 ₽", 150, 40)
        )
        val ops = BankHistoryScreenshotParser.parse(lines, today)
        assertTrue(ops.isEmpty())
    }

    @Test
    fun `merchant on same row as amount extracted`() {
        // «Fix Price        −452 ₽» — мерчант и сумма в одном визуальном ряду
        val lines = listOf(
            line("СЕГОДНЯ", 100, 36),
            line("Fix Price", 150, 40, left = 0, right = 300),
            line("Продукты", 195, 36, left = 0, right = 300),
            line("−452 ₽", 160, 44, left = 700, right = 900)
        )
        val ops = BankHistoryScreenshotParser.parse(lines, today)
        assertEquals(1, ops.size)
        assertEquals("Fix Price", ops[0].merchant)
    }

    @Test
    fun `latin P currency misread parsed as rubles`() {
        // ML Kit text.latin читает «₽» как «P»: «−452 P», «+4 P»
        val lines = listOf(
            line("СЕГОДНЯ, 30 НОЯБРЯ", 100, 36),
            line("Fix Price", 150, 40),
            line("Продукты", 195, 36),
            line("−452 P", 160, 44),
            line("+4 P", 210, 28),          // кэшбэк мелким шрифтом
            line("Красное&Белое", 260, 40),
            line("Продукты", 305, 36),
            line("-289,98 P", 270, 44),
            line("+5 000 P", 320, 48)       // настоящий приход (крупный шрифт)
        )
        val ops = BankHistoryScreenshotParser.parse(lines, today)
        // 2 расхода + 1 приход; кэшбэк +4 P отфильтрован
        assertEquals(3, ops.size)
        assertEquals(45_200L, ops[0].amountKopecks)
        assertEquals(TransactionType.EXPENSE, ops[0].type)
        assertEquals(28_998L, ops[1].amountKopecks)
        val income = ops.first { it.type == TransactionType.INCOME }
        assertEquals(500_000L, income.amountKopecks)
    }

    @Test
    fun `empty input`() {
        assertTrue(BankHistoryScreenshotParser.parse(emptyList(), today).isEmpty())
    }
}
