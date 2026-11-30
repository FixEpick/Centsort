package com.centsort.app.ui.scanner.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptOcrParserTest {

    private val sampleReceipt = """
        МАГНИТ
        ул. Ленина, 1
        29.11.2026 12:30
        Хлеб бородинский      45,90
        Молоко 3.2%           89,50
        Кофе зерновой        250,00
        ИТОГ                 385,40
        НАЛИЧНЫМИ            400,00
        СДАЧА                 14,60
    """.trimIndent()

    @Test
    fun `total from ИТОГ keyword`() {
        val parsed = ReceiptOcrParser.parse(sampleReceipt)
        assertEquals(38_540L, parsed.totalKopecks)
    }

    @Test
    fun `total from ВСЕГО keyword`() {
        val text = "Пятёрочка\nХлеб 10,00\nВСЕГО К ОПЛАТЕ 1 234,56"
        val parsed = ReceiptOcrParser.parse(text)
        assertEquals(123_456L, parsed.totalKopecks)
    }

    @Test
    fun `total fallback to max amount`() {
        val text = "Магазин\nТовар А 100,00\nТовар Б 250,50"
        val parsed = ReceiptOcrParser.parse(text)
        assertEquals(25_050L, parsed.totalKopecks)
    }

    @Test
    fun `no total returns null`() {
        val parsed = ReceiptOcrParser.parse("Просто текст без сумм")
        assertNull(parsed.totalKopecks)
    }

    @Test
    fun `date parsed from dd dot mm dot yyyy`() {
        val parsed = ReceiptOcrParser.parse(sampleReceipt)
        assertNotNull(parsed.purchaseAtMillis)
        assertTrue(parsed.purchaseAtMillis!! > 0)
    }

    @Test
    fun `date parsed from yyyy-mm-dd`() {
        val parsed = ReceiptOcrParser.parse("Чек от 2026-11-29\nИТОГ 10,00")
        assertNotNull(parsed.purchaseAtMillis)
    }

    @Test
    fun `seller from legal keyword`() {
        val parsed = ReceiptOcrParser.parse(sampleReceipt)
        assertEquals("МАГНИТ", parsed.sellerName)
    }

    @Test
    fun `seller from ООО line`() {
        val text = "ООО Ромашка ИНН 7701234567\nХлеб 10,00\nИТОГ 10,00"
        val parsed = ReceiptOcrParser.parse(text)
        assertEquals("ООО Ромашка ИНН 7701234567", parsed.sellerName)
    }

    @Test
    fun `line items parsed with names and totals`() {
        val parsed = ReceiptOcrParser.parse(sampleReceipt)
        assertEquals(3, parsed.lineItems.size)
        assertEquals("Хлеб бородинский", parsed.lineItems[0].name)
        assertEquals(4_590L, parsed.lineItems[0].totalKopecks)
        assertEquals(1000L, parsed.lineItems[0].quantityX1000)
    }

    @Test
    fun `total line is not parsed as line item`() {
        val parsed = ReceiptOcrParser.parse(sampleReceipt)
        assertTrue(parsed.lineItems.none { it.name.contains("ИТОГ") })
        assertTrue(parsed.lineItems.none { it.name.contains("НАЛИЧНЫМИ") })
    }

    @Test
    fun `money with thousands separator`() {
        val parsed = ReceiptOcrParser.parse("Товар 1 234,56\nИТОГ 1 234,56")
        assertEquals(123_456L, parsed.totalKopecks)
    }

    @Test
    fun `empty text`() {
        val parsed = ReceiptOcrParser.parse("")
        assertNull(parsed.totalKopecks)
        assertNull(parsed.purchaseAtMillis)
        assertTrue(parsed.lineItems.isEmpty())
    }

    @Test
    fun `payment and change lines are not picked as total`() {
        // Без ключевых слов итога fallback не должен брать сдачу/наличные
        val text = """
            Продукты
            Хлеб 45,90
            Молоко 89,50
            НАЛИЧНЫМИ 200,00
            СДАЧА 64,60
        """.trimIndent()
        val parsed = ReceiptOcrParser.parse(text)
        // Максимум среди не-оплатных строк — 89,50 (молоко), а не 200,00
        assertEquals(8_950L, parsed.totalKopecks)
    }

    @Test
    fun `k oplate line is recognized as total`() {
        val text = "СБП чек\nПокупка 1 234,56\nК ОПЛАТЕ 1 234,56 ₽"
        val parsed = ReceiptOcrParser.parse(text)
        assertEquals(123_456L, parsed.totalKopecks)
    }

    @Test
    fun `vtb sbp receipt with whole-ruble amount`() {
        val text = """
            ВТБ Онлайн
            Дата операции 25.11.2026, 11:35
            Сумма операции 1 750 ₽
            Получатель Иванов И.И.
            Сообщение Перевод по СБП
            ID операции A6329083516551170G1000001
        """.trimIndent()
        val parsed = ReceiptOcrParser.parse(text)
        assertEquals(175_000L, parsed.totalKopecks)
        assertNotNull(parsed.purchaseAtMillis)
    }

    @Test
    fun `date is not mistaken for money`() {
        // Без ключевых слов и знаков валюты дата не должна давать сумму
        val text = "Дата операции 25.11.2026, 11:35\nОперация выполнена"
        val parsed = ReceiptOcrParser.parse(text)
        assertNull(parsed.totalKopecks)
    }

    @Test
    fun `note extracted from soobshenie field`() {
        val text = """
            ВТБ Онлайн
            Дата операции 25.11.2026, 11:35
            Сумма операции 1 750 ₽
            Сообщение Репетитор
        """.trimIndent()
        val parsed = ReceiptOcrParser.parse(text)
        assertEquals("Репетитор", parsed.note)
    }

    @Test
    fun `note extracted from naznachenie platezha`() {
        val text = "Сбербанк\nНАЗНАЧЕНИЕ ПЛАТЕЖА: Алименты за ноябрь\nСумма 5 000 ₽"
        val parsed = ReceiptOcrParser.parse(text)
        assertEquals("Алименты за ноябрь", parsed.note)
    }

    @Test
    fun `note extracted from kommentariy`() {
        val text = "Т-Банк\nКомментарий Квартплата ноябрь\nСумма операции 3 200 ₽"
        val parsed = ReceiptOcrParser.parse(text)
        assertEquals("Квартплата ноябрь", parsed.note)
    }

    @Test
    fun `note on next line when field is empty`() {
        val text = "Банк\nСообщение\nКоммуналка\nСумма 800 ₽"
        val parsed = ReceiptOcrParser.parse(text)
        assertEquals("Коммуналка", parsed.note)
    }

    @Test
    fun `no note when field absent`() {
        val parsed = ReceiptOcrParser.parse(sampleReceipt)
        assertNull(parsed.note)
    }

    @Test
    fun `raw text truncated`() {
        val long = "x".repeat(5000)
        val parsed = ReceiptOcrParser.parse(long)
        assertEquals(4000, parsed.rawText.length)
    }
}
