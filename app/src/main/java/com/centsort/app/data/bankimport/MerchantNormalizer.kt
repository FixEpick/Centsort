package com.centsort.app.data.bankimport

import com.centsort.app.data.receipt.ReceiptCategoryClassifier

/**
 * Нормализация имён контрагентов из OCR банковских скриншотов (100% локально).
 *
 * - Сворачивает латинские омоглифы ML Kit обратно в кириллицу
 *   («KpacHoe&benoe» → «Красное&Белое»).
 * - Сопоставляет бренд/сеть по словарю через fold + расстояние Левенштейна.
 * - Очищает юридические формы («IP GALAYKO ANDREY...» → «ИП Galayko»).
 * - Обрезает банковские шаблоны («Выплата по операции...», «Перевод СБП...»).
 *
 * Чистый Kotlin — покрыт юнит-тестами без Android-зависимостей.
 */
object MerchantNormalizer {

    /** Стабильный ключ для памяти алиасов: fold + только буквы/цифры. */
    fun signature(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return fold(raw).lowercase()
            .map { c -> if (c.isLetterOrDigit()) c else ' ' }
            .joinToString("")
            .split(' ')
            .filter { it.isNotEmpty() }
            .joinToString("")
    }

    /**
     * Возвращает аккуратное отображаемое имя контрагента или null,
     * если из строки нельзя извлечь ничего осмысленного.
     */
    fun normalize(raw: String?): String? {
        val t = raw?.trim().orEmpty()
        if (t.isEmpty()) return null
        // Отрезаем хвосты-обрезки OCR: «ANDREY...», «операции…»
        val cut = t.substringBefore("...").substringBefore("…").trim()
        if (cut.isEmpty()) return null

        // 1. Юридические формы: «IP GALAYKO ANDREY» / «ИП ИВАНОВ И.И.» / «ООО Ромашка»
        legalForm(cut)?.let { return it }

        // 2. Fold омоглифов → кириллический текст для словаря брендов
        val folded = fold(cut)
        val compact = folded.lowercase()
            .map { c -> if (c.isLetterOrDigit() || c == '&' || c == '-' || c == '.') c else ' ' }
            .joinToString("")
            .split(' ')
            .filter { it.isNotEmpty() }
            .joinToString(" ")
        if (compact.isEmpty()) return null

        // 3. Бренд из словаря (folded-совпадение по подстроке или fuzzy-слову)
        brandMatch(compact)?.let { return it }

        // 4. Банковские шаблоны переводов: оставляем суть/получателя
        templateRemainder(compact)?.let { return it }

        // 5. Fallback: капитализация свёрнутого текста
        return capitalize(compact)
    }

    // ── Юридические формы ────────────────────────────────────────────

    // (?iu): UNICODE_CASE — иначе ASCII-only case folding не ловит кириллическое «ИП»
    private val LEGAL_REGEX = Regex(
        "^(?iu)(ip|ии|ип|ооо|оao|оао|ао|пао|зао)\\s+(.+)$"
    )
    private val INITIALS_REGEX = Regex("^[А-ЯA-Z]\\.?([А-ЯA-Z]\\.?)?$")

    private fun legalForm(text: String): String? {
        val m = LEGAL_REGEX.find(text) ?: return null
        val rawForm = m.groupValues[1].uppercase()
        val form = when {
            rawForm == "IP" || rawForm == "ИИ" || rawForm == "ИП" -> "ИП"
            rawForm.startsWith("О") -> "ООО"
            else -> rawForm
        }
        // Первое значимое слово имени — без отчеств/инициалов/хвостов
        val nameToken = m.groupValues[2].trim()
            .split(Regex("\\s+"))
            .firstOrNull { tok ->
                tok.any { it.isLetter() } &&
                    !INITIALS_REGEX.matches(tok)
            }
            ?: return null
        val pretty = nameToken.lowercase()
            .replaceFirstChar { it.uppercase() }
        return "$form $pretty"
    }

    // ── Бренды ───────────────────────────────────────────────────────

    private data class Brand(val display: String, val aliases: List<String>)

    /**
     * Ключи алиасов хранятся в исходном написании; при инициализации
     * каждый прогоняется через fold — детерминированно совпадает с тем,
     * что выдаёт OCR для того же написания.
     */
    private val BRANDS: List<Brand> = listOf(
        // Ритейл и продукты
        Brand("Красное&Белое", listOf("Красное&Белое", "Красное & Белое", "KpacHoe&benoe", "KpacHoe&5enoe")),
        Brand("Пятёрочка", listOf("Пятёрочка", "Пятерочка", "Pyaterochka", "X5 Пятёрочка")),
        Brand("Магнит", listOf("Магнит", "Magnit", "Магнит Семейный", "Магнит Косметик")),
        Brand("Перекрёсток", listOf("Перекрёсток", "Перекресток", "Perekrestok")),
        Brand("Лента", listOf("Лента", "Lenta")),
        Brand("ВкусВилл", listOf("ВкусВилл", "ВкусВил", "VkusVill", "Vkusvil")),
        Brand("Fix Price", listOf("Fix Price", "FixPrice", "Фикс Прайс")),
        Brand("Ашан", listOf("Ашан", "Auchan")),
        Brand("Дикси", listOf("Дикси", "Dixy")),
        Brand("Бристоль", listOf("Бристоль", "Bristol")),
        Brand("Ozon", listOf("Ozon", "Озон", "Ozon Банк")),
        Brand("Wildberries", listOf("Wildberries", "Вайлдберриз", "WB", "Wb", "ВБ")),
        Brand("Яндекс Маркет", listOf("Яндекс Маркет", "Yandex Market", "Яндекс.Маркет")),
        // Кафе и фастфуд
        Brand("Вкусно — и точка", listOf("Вкусно и точка", "Вкусно — и точка", "McDonald's", "McDonalds", "Макдональдс")),
        Brand("Rostic's", listOf("Rostic's", "Rostics", "Ростикс")),
        Brand("KFC", listOf("KFC", "КФС", "Kentucky")),
        Brand("Burger King", listOf("Burger King", "Бургер Кинг", "БК")),
        Brand("Додо Пицца", listOf("Додо Пицца", "Dodo Pizza", "Додо")),
        Brand("Самокат", listOf("Самокат", "Samokat")),
        Brand("Яндекс Еда", listOf("Яндекс Еда", "Yandex Eda", "Яндекс.Еда")),
        // Транспорт, связь, ЖКХ
        Brand("Яндекс Go", listOf("Яндекс Go", "Яндекс Такси", "Yandex Go", "Yandex Taxi", "ЯндексGo")),
        Brand("МТС", listOf("МТС", "MTS", "МТС Банк")),
        Brand("МегаФон", listOf("МегаФон", "MegaFon", "Мегафон")),
        Brand("Билайн", listOf("Билайн", "Beeline", "Vimpelcom")),
        Brand("Tele2", listOf("Tele2", "Теле2", "Т2", "T2 Mobile")),
        Brand("Ростелеком", listOf("Ростелеком", "Rostelecom", "РТК")),
        Brand("ТНС энерго", listOf("ТНС энерго", "ТНС Энерго", "TNS Energo")),
        Brand("Водоканал", listOf("Водоканал", "Vodokanal")),
        Brand("Газпром", listOf("Газпром", "Gazprom", "Газпромбанк"))
    ).map { brand ->
        brand.copy(aliases = brand.aliases.map { fold(it).lowercase().trim() })
    }

    private fun brandMatch(compact: String): String? {
        for (brand in BRANDS) {
            for (alias in brand.aliases) {
                if (alias.length < 2) continue
                if (compact.contains(alias)) return brand.display
                // Fuzzy: каждое слово алиаса должно fuzzy-совпасть со словом текста
                val aliasWords = alias.split(' ').filter { it.isNotEmpty() }
                if (aliasWords.isNotEmpty() && aliasWords.all { aw ->
                    compact.split(' ').any { w -> fuzzyEq(w, aw) }
                }) {
                    return brand.display
                }
            }
        }
        return null
    }

    // ── Банковские шаблоны ───────────────────────────────────────────

    /** Шаблонные префиксы банковских операций — отрезаем, оставляем получателя. */
    private val BANK_TEMPLATES = listOf(
        "выплата по операции",
        "выплата по номеру",
        "перевод сбп",
        "перевод по сбп",
        "перевод по номеру телефона",
        "перевод по номеру карты",
        "перевод между счетами",
        "перевод собственных средств",
        "оплата товаров и услуг",
        "оплата по qr",
        "оплата по ссылке",
        "пополнение счета",
        "пополнение баланса",
        "снятие наличных",
        "снятие в банкомате",
        "комиссия банка",
        "проценты по вкладу",
        "выплата зарплаты",
        "перевод от",
        "перевод для"
    )

    private fun templateRemainder(compact: String): String? {
        for (tpl in BANK_TEMPLATES) {
            if (compact == tpl) return titleCase(tpl)
            if (compact.startsWith("$tpl ")) {
                val rest = compact.removePrefix("$tpl ").trim()
                // «Выплата по операции ИВАНОВУ» → «Иванову»; пустой остаток → сам шаблон
                return if (rest.length >= 2) capitalize(rest) else titleCase(tpl)
            }
        }
        return null
    }

    /** Каждое слово с заглавной — для шаблонных названий («Перевод Сбп»). */
    private fun titleCase(s: String): String =
        s.split(' ').joinToString(" ") { w ->
            w.replaceFirstChar { it.uppercase() }
        }

    // ── Утилиты ──────────────────────────────────────────────────────

    /** fold + нижний регистр — базовая форма для сравнения и signature. */
    private fun fold(raw: String): String =
        ReceiptCategoryClassifier.foldOcrLookalikes(raw)

    private fun capitalize(s: String): String =
        s.replaceFirstChar { it.uppercase() }

    /** Расстояние Левенштейна с нулевой стоимостью confusable-пар. */
    private fun ocrDistance(a: String, b: String): Int {
        val dp = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) dp[i][0] = i
        for (j in 0..b.length) dp[0][j] = j
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val cost = if (confusable(a[i - 1], b[j - 1])) 0 else 1
                dp[i][j] = minOf(
                    dp[i - 1][j] + 1,
                    dp[i][j - 1] + 1,
                    dp[i - 1][j - 1] + cost
                )
            }
        }
        return dp[a.length][b.length]
    }

    private fun confusable(a: Char, b: Char): Boolean {
        if (a == b) return true
        val x = a.lowercaseChar(); val y = b.lowercaseChar()
        return x == y || DIGIT_CONFUSABLES[x] == y || DIGIT_CONFUSABLES[y] == x
    }

    private val DIGIT_CONFUSABLES: Map<Char, Char> = mapOf(
        '0' to 'о', '3' to 'з', '4' to 'ч', '5' to 'б', '6' to 'б',
        '9' to 'я', '1' to 'и', '2' to 'з', '7' to 'т', '8' to 'в'
    )

    private fun fuzzyEq(a: String, b: String): Boolean {
        if (a == b) return true
        if (a.length < 3 || b.length < 3) return false
        return ocrDistance(a, b) <= maxOf(1, minOf(a.length, b.length) / 3)
    }
}
