package com.centsort.app.data.bankimport

import com.centsort.app.data.datastore.MerchantAlias
import com.centsort.app.data.datastore.MerchantAliasCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MerchantNormalizerTest {

    @Test
    fun `ocr latin homoglyphs fold back to brand name`() {
        // ML Kit text.latin читает «Красное&Белое» как «KpacHoe&benoe»
        assertEquals("Красное&Белое", MerchantNormalizer.normalize("KpacHoe&benoe"))
        assertEquals("Красное&Белое", MerchantNormalizer.normalize("KpacHoe&5enoe"))
    }

    @Test
    fun `latin brand names match dictionary`() {
        assertEquals("Пятёрочка", MerchantNormalizer.normalize("Pyaterochka"))
        assertEquals("Магнит", MerchantNormalizer.normalize("Magnit"))
        assertEquals("Wildberries", MerchantNormalizer.normalize("wildberries"))
        assertEquals("Fix Price", MerchantNormalizer.normalize("FIX PRICE"))
    }

    @Test
    fun `individual entrepreneur cleaned to form plus surname`() {
        assertEquals("ИП Galayko", MerchantNormalizer.normalize("IP GALAYKO ANDREY..."))
        assertEquals("ИП Иванов", MerchantNormalizer.normalize("ИП ИВАНОВ И.И."))
    }

    @Test
    fun `bank transfer templates keep recipient`() {
        val result = MerchantNormalizer.normalize("Выплата по операции ИВАНОВУ И И")
        assertEquals("Иванову и и", result)
        // Шаблон без получателя — возвращается сам шаблон с заглавными
        assertEquals("Перевод Сбп", MerchantNormalizer.normalize("Перевод СБП"))
    }

    @Test
    fun `unknown merchant falls back to capitalized folded text`() {
        val result = MerchantNormalizer.normalize("BbINHaTa 3a onepauM NO")
        assertTrue(result != null)
    }

    @Test
    fun `blank and null input`() {
        assertNull(MerchantNormalizer.normalize(null))
        assertNull(MerchantNormalizer.normalize("   "))
        assertNull(MerchantNormalizer.normalize("..."))
    }

    @Test
    fun `signature is stable across ocr variants`() {
        val a = MerchantNormalizer.signature("KpacHoe&benoe")
        val b = MerchantNormalizer.signature("Красное&Белое")
        assertEquals(a, b)
        assertTrue(a.isNotEmpty())
    }

    @Test
    fun `alias codec roundtrip preserves name and category`() {
        val map = mapOf(
            "kpachoe&benoe" to MerchantAlias("Красное&Белое", "cat-1"),
            "ipgalaykoandrey" to MerchantAlias("ИП Galayko", null)
        )
        val decoded = MerchantAliasCodec.decode(MerchantAliasCodec.encode(map))
        assertEquals(map, decoded)
    }

    @Test
    fun `alias codec handles empty and malformed lines`() {
        assertTrue(MerchantAliasCodec.decode(null).isEmpty())
        assertTrue(MerchantAliasCodec.decode("").isEmpty())
        val decoded = MerchantAliasCodec.decode("sig\tName\tcat\nbadline\nsig2\t\t")
        assertEquals(1, decoded.size)
        assertEquals("Name", decoded["sig"]?.name)
        assertEquals("cat", decoded["sig"]?.categoryId)
    }
}
