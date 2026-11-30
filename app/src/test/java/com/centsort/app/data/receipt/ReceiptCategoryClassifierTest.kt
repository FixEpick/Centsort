package com.centsort.app.data.receipt

import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.domain.model.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReceiptCategoryClassifierTest {

    private fun cat(id: String, name: String, type: CategoryType = CategoryType.EXPENSE) = Category(
        id = id,
        name = name,
        type = type,
        icon = "cart",
        color = 0xFF000000,
        sortOrder = 0,
        isArchived = false,
        isSystem = false
    )

    private val categories = listOf(
        cat("food", "Продукты"),
        cat("taxi", "Такси"),
        cat("fuel", "АЗС"),
        cat("health", "Аптека"),
        cat("market", "Маркетплейс"),
        cat("cafe", "Кафе"),
        cat("home", "ЖКХ"),
        cat("income", "Зарплата", CategoryType.INCOME)
    )

    @Test
    fun `supermarket seller maps to food category`() {
        val result = ReceiptCategoryClassifier.classifyByKeywords(
            "ПЯТЕРОЧКА ООО Ромашка Хлеб 45,90 Молоко 89,50",
            categories
        )
        assertEquals("food", result)
    }

    @Test
    fun `taxi receipt maps to taxi category`() {
        val result = ReceiptCategoryClassifier.classifyByKeywords(
            "Яндекс Такси поездка 250,00",
            categories
        )
        assertEquals("taxi", result)
    }

    @Test
    fun `gas station maps to fuel category`() {
        val result = ReceiptCategoryClassifier.classifyByKeywords(
            "Лукойл АЗС бензин АИ-95 42,50",
            categories
        )
        assertEquals("fuel", result)
    }

    @Test
    fun `pharmacy maps to health category`() {
        val result = ReceiptCategoryClassifier.classifyByKeywords(
            "Аптека Вита Парацетамол 199,00 Витамин С 350,00",
            categories
        )
        assertEquals("health", result)
    }

    @Test
    fun `marketplace maps to marketplace category`() {
        val result = ReceiptCategoryClassifier.classifyByKeywords(
            "Wildberries заказ WB-12345 Кроссовки 4990,00",
            categories
        )
        assertEquals("market", result)
    }

    @Test
    fun `cafe receipt maps to cafe category`() {
        val result = ReceiptCategoryClassifier.classifyByKeywords(
            "Кофейня Бодрый день Капучино 250,00 Круассан 180,00",
            categories
        )
        assertEquals("cafe", result)
    }

    @Test
    fun `line items drive classification when seller unknown`() {
        val result = ReceiptCategoryClassifier.classifyByKeywords(
            "ИП Иванов Хлеб 45,90 Молоко 89,50 Сыр 250,00",
            categories
        )
        assertEquals("food", result)
    }

    @Test
    fun `direct category name match wins`() {
        val result = ReceiptCategoryClassifier.classifyByKeywords(
            "Магазин у дома Продукты 100,00",
            categories
        )
        assertEquals("food", result)
    }

    @Test
    fun `direct category name match ignores type filter`() {
        // classifyByKeywords — чистая функция без фильтра по типу;
        // фильтрация EXPENSE происходит в suggestCategory (уровень БД)
        val result = ReceiptCategoryClassifier.classifyByKeywords(
            "Зарплата ООО Рога 50000,00",
            categories
        )
        assertEquals("income", result)
    }

    @Test
    fun `unknown text returns null`() {
        val result = ReceiptCategoryClassifier.classifyByKeywords(
            "Что-то непонятное 123,45",
            categories
        )
        assertNull(result)
    }

    @Test
    fun `empty text returns null`() {
        assertNull(ReceiptCategoryClassifier.classifyByKeywords("", categories))
        assertNull(ReceiptCategoryClassifier.classifyByKeywords("   ", categories))
    }

    @Test
    fun `latin transliteration of seller works`() {
        val result = ReceiptCategoryClassifier.classifyByKeywords(
            "MAGNIT khleb moloko syr",
            categories
        )
        assertEquals("food", result)
    }

    @Test
    fun `vodka maps to cafe not grocery`() {
        // Алкоголь/табак отнесены к кафе/бару, а не к продуктам
        val result = ReceiptCategoryClassifier.classifyByKeywords(
            "Магазин Водка 500,00",
            categories
        )
        assertEquals("cafe", result)
    }

    // ── matchNoteCategory: заметки СБП/переводов ─────────────────────

    @Test
    fun `note kvartplata matches existing zhkh category`() {
        val match = ReceiptCategoryClassifier.matchNoteCategory("Квартплата ноябрь", categories)
        assertEquals("home", match?.categoryId)
        assertNull(match?.newCategoryName)
    }

    @Test
    fun `note repeator without matching category suggests new name`() {
        val match = ReceiptCategoryClassifier.matchNoteCategory("Репетитор по математике", categories)
        assertNull(match?.categoryId)
        assertEquals("Репетитор", match?.newCategoryName)
    }

    @Test
    fun `note alimenty suggests new category`() {
        val match = ReceiptCategoryClassifier.matchNoteCategory("Алименты за ноябрь", categories)
        assertNull(match?.categoryId)
        assertEquals("Алименты", match?.newCategoryName)
    }

    @Test
    fun `note kommunalka matches zhkh category`() {
        val match = ReceiptCategoryClassifier.matchNoteCategory("Коммуналка", categories)
        assertEquals("home", match?.categoryId)
    }

    @Test
    fun `note internet matches svyaz category when present`() {
        val cats = categories + cat("net", "Интернет")
        val match = ReceiptCategoryClassifier.matchNoteCategory("Интернет ноябрь", cats)
        assertEquals("net", match?.categoryId)
    }

    @Test
    fun `ocr latin homoglyphs fold back to cyrillic keywords`() {
        // ML Kit читает «Красное&Белое» как «KpacHoe&benoe»
        val folded = ReceiptCategoryClassifier.foldOcrLookalikes("KpacHoe&benoe")
        val result = ReceiptCategoryClassifier.classifyByKeywords(folded, categories)
        assertEquals("food", result)
    }

    @Test
    fun `unrelated note returns null`() {
        val match = ReceiptCategoryClassifier.matchNoteCategory("Подарок маме", categories)
        assertNull(match)
    }
}
