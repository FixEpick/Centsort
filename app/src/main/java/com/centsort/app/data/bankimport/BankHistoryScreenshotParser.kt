package com.centsort.app.data.bankimport

import android.util.Log
import com.centsort.app.data.local.model.TransactionType
import java.math.BigDecimal
import java.time.LocalDate
import java.util.regex.Pattern

/** Одна строка OCR с геометрией (координаты из ML Kit boundingBox). */
data class OcrLine(
    val text: String,
    val top: Int,
    val bottom: Int,
    val left: Int,
    val right: Int
) {
    val height: Int get() = (bottom - top).coerceAtLeast(1)
}

/** Распознанная операция из скриншота истории банка. */
data class BankOperation(
    val merchant: String?,
    val bankCategory: String?,
    val amountKopecks: Long,
    val type: TransactionType,
    val dateEpochDay: Long
)

/**
 * Парсер скриншотов «История операций» банков (Альфа, Т-Банк, Сбер, ВТБ).
 * Работает с OcrLine (текст + boundingBox), а не с плоским текстом:
 * даты-заголовки применяются по вертикали, кэшбэк отфильтровывается
 * по меньшей высоте шрифта под строкой расхода.
 *
 * Чистый Kotlin — покрыт юнит-тестами без Android-зависимостей.
 */
object BankHistoryScreenshotParser {

    private val TIME_PATTERN = Pattern.compile("^\\d{1,2}:\\d{2}(:\\d{2})?$")
    private val BATTERY_PATTERN = Pattern.compile("^\\d{1,3}%?$")
    private val DATE_DMY_PATTERN = Pattern.compile("(\\d{1,2})[./](\\d{1,2})(?:[./](\\d{2,4}))?")
    /** ML Kit text.latin читает «₽» как P/p/Р/р/R — принимаем все варианты + «руб». */
    private const val CURRENCY = "(?:\\s*(?:₽|[PpРрR]|руб(?:\\.|лей|ля|ь)?|RUB\\.?))"
    private val AMOUNT_PATTERN = Pattern.compile(
        "([-+−–—])\\s*([0-9][0-9\\s\\u00A0]*(?:[.,][0-9]{1,2})?)" + CURRENCY
    )
    /** Строка целиком — беззнаковая сумма «452 P» / «1 234,56 ₽» (OCR теряет «−»). */
    private val UNSIGNED_AMOUNT_PATTERN = Pattern.compile(
        "^\\s*((?:\\d{1,3}(?:[ \\u00A0]\\d{3})+|\\d+)(?:[.,]\\d{1,2})?)" + CURRENCY + "\\s*$"
    )

    private val MONTHS = mapOf(
        "января" to 1, "февраля" to 2, "марта" to 3, "апреля" to 4,
        "мая" to 5, "июня" to 6, "июля" to 7, "августа" to 8,
        "сентября" to 9, "октября" to 10, "ноября" to 11, "декабря" to 12,
        "январь" to 1, "февраль" to 2, "март" to 3, "апрель" to 4,
        "май" to 5, "июнь" to 6, "июль" to 7, "август" to 8,
        "сентябрь" to 9, "октябрь" to 10, "ноябрь" to 11, "декабрь" to 12
    )

    /** Банковские подписи категорий — не являются названием магазина. */
    private val BANK_LABELS = listOf(
        "продукт", "фастфуд", "кафе", "ресторан", "столов", "транспорт",
        "аптек", "здоров", "одежд", "обув", "развлечен", "подписк",
        "связь", "интернет", "жкх", "коммунальн", "перевод", "зарплат",
        "кэшбэк", "кешбек", "наличн", "супермаркет", "магазин", "авто",
        "такси", "доставк", "бытов", "красот", "спорт", "образован",
        "учеб", "семь", "дети", "подарок", "цветы", "животн", "зоотовар",
        "маркетплейс", "покупк", "шопинг", "услуг", "прочее", "другое",
        "финанс", "банк", "страхов", "подписки", "цифров"
    )

    /**
     * @param today текущая дата (инжектируется для тестов).
     * @return список операций; пустой, если скриншот не похож на историю банка.
     */
    fun parse(lines: List<OcrLine>, today: LocalDate = LocalDate.now()): List<BankOperation> {
        val sorted = lines
            .filter { it.text.isNotBlank() }
            .filterNot { isNoise(it.text) }
            .sortedBy { it.top }
        if (sorted.isEmpty()) return emptyList()

        val ops = mutableListOf<BankOperation>()
        var currentDate = today.toEpochDay()
        var lastExpenseLine: OcrLine? = null
        // Беззнаковые суммы принимаем только в контексте истории (есть заголовки дат) —
        // иначе скриншот чека с итогом «1 750,00 ₽» примем за операцию банка.
        val hasDateHeaders = sorted.any { parseDateHeader(it, today) != null }

        for (line in sorted) {
            val date = parseDateHeader(line, today)
            if (date != null) {
                currentDate = date
                lastExpenseLine = null
                continue
            }
            val amount = parseAmount(line.text)
                ?: (if (hasDateHeaders) parseUnsignedExpense(line.text) else null)
                ?: continue
            // Кэшбэк: «+X ₽» мелким шрифтом сразу под расходом — не приход
            if (amount.type == TransactionType.INCOME &&
                isCashback(line, lastExpenseLine, amount.kopecks)
            ) {
                continue
            }
            if (amount.type == TransactionType.EXPENSE) {
                lastExpenseLine = line
            } else {
                lastExpenseLine = null
            }
            val (merchant, bankLabel) = extractContext(sorted, line, today)
            ops.add(
                BankOperation(
                    merchant = merchant,
                    bankCategory = bankLabel,
                    amountKopecks = amount.kopecks,
                    type = amount.type,
                    dateEpochDay = currentDate
                )
            )
        }
        runCatching {
            Log.d(
                "BankHistoryParser",
                "lines=${sorted.size} ops=${ops.size} " +
                    ops.take(8).joinToString { "${it.merchant}|${it.amountKopecks}|${it.type}" }
            )
        }
        return ops
    }

    /** Максимальная сумма кэшбэка: «+5 P» = 500 коп., реальные приходы крупнее. */
    private const val CASHBACK_MAX_KOPECKS = 100_000L

    /** Заголовки дат прижаты к левому краю (~50px); операции начинаются с ~250px. */
    private const val HEADER_MAX_LEFT = 220

    /**
     * Пары «похожих» символов: ML Kit text.cyrillic/latin читает кириллицу
     * латинскими омоглифами («СЕГОДНЯ」→«CErONHA», «НОЯБРЯ」→«HOA5PA»).
     */
    private val CONFUSABLES: Set<String> = buildSet {
        val pairs = listOf(
            'a' to 'а', 'c' to 'с', 'e' to 'е', 'o' to 'о', 'p' to 'р',
            'x' to 'х', 'y' to 'у', 'y' to 'ч', 'k' to 'к', 'm' to 'м',
            't' to 'т', 'h' to 'н', 'h' to 'д', 'b' to 'в', 'b' to 'б',
            'n' to 'н', 'n' to 'л', 'l' to 'п', 'r' to 'г', 'g' to 'д',
            'd' to 'д', 'f' to 'ф', 'i' to 'и', 'u' to 'у', 'v' to 'в',
            'w' to 'ш', 'z' to 'з', 'j' to 'й', 'q' to 'я', 's' to 'с',
            'a' to 'я', '5' to 'б', '0' to 'о', '3' to 'з', '4' to 'ч',
            '6' to 'б', '9' to 'я', '1' to 'и', '2' to 'з', '7' to 'т', '8' to 'в'
        )
        pairs.forEach { (x, y) ->
            add("$x$y"); add("$y$x")
        }
    }

    private fun confusable(a: Char, b: Char): Boolean {
        if (a == b) return true
        val x = a.lowercaseChar(); val y = b.lowercaseChar()
        return CONFUSABLES.contains("$x$y")
    }

    /** Левенштейн, где подстановка «похожего» символа стоит 0. */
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

    private fun fuzzyWordMatch(word: String, target: String): Boolean {
        val w = word.filter { it.isLetterOrDigit() }.lowercase()
        val t = target.lowercase()
        if (w.isEmpty() || t.isEmpty()) return false
        if (w == t) return true
        return ocrDistance(w, t) <= maxOf(1, t.length / 3)
    }

    // ── Даты-заголовки ───────────────────────────────────────────────

    private fun parseDateHeader(line: OcrLine, today: LocalDate): Long? {
        val t = line.text.trim()
        if (t.isEmpty() || t.contains('₽')) return null
        if (AMOUNT_PATTERN.matcher(t).find()) return null
        // Заголовки дат прижаты к левому краю; строки операций — правее
        if (line.left > HEADER_MAX_LEFT) return null
        val lower = t.lowercase()
        if (lower.contains("сегодня")) return today.toEpochDay()
        if (lower.contains("вчера")) return today.minusDays(1).toEpochDay()

        // Первое слово может быть «Сегодня»/«Вчера», искажённым OCR
        // («CErONHA」→«СЕГОДНЯ」, «BYEPA」→「ВЧЕРА」)
        val firstWord = Regex("[a-zа-я]+", RegexOption.IGNORE_CASE)
            .find(t)?.value.orEmpty()
        if (firstWord.isNotEmpty()) {
            if (fuzzyWordMatch(firstWord, "сегодня")) return today.toEpochDay()
            if (fuzzyWordMatch(firstWord, "вчера")) return today.minusDays(1).toEpochDay()
        }

        // «28 HOEPA」 / «30 ноября, 2025» — день + слово месяца (возможно латиницей)
        val dayMonth = Regex(
            "(\\d{1,2})[\\s,]+([a-zа-я0-9]{3,})",
            RegexOption.IGNORE_CASE
        ).find(t)
        if (dayMonth != null) {
            val day = dayMonth.groupValues[1].toIntOrNull() ?: return null
            val monthWord = dayMonth.groupValues[2]
            val month = MONTHS.entries
                .firstOrNull { fuzzyWordMatch(monthWord, it.key) }?.value
                ?: today.monthValue
            val explicitYear = Regex("(\\d{4})").find(t)
                ?.groupValues?.get(1)?.toIntOrNull()
            var year = explicitYear ?: today.year
            var date = runCatching { LocalDate.of(year, month, day) }.getOrNull()
                ?: return null
            if (explicitYear == null && date.isAfter(today)) {
                year -= 1
                date = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: return null
            }
            return date.toEpochDay()
        }

        // «28.11.2026» / «28.11»
        val dmy = DATE_DMY_PATTERN.matcher(lower)
        if (dmy.find()) {
            val day = dmy.group(1).toInt()
            val month = dmy.group(2).toInt()
            var year = dmy.group(3)?.toIntOrNull()
                ?: run {
                    var y = today.year
                    var d = runCatching { LocalDate.of(y, month, day) }.getOrNull()
                    if (d != null && d.isAfter(today)) {
                        y -= 1
                        d = runCatching { LocalDate.of(y, month, day) }.getOrNull()
                    }
                    return d?.toEpochDay()
                }
            if (year < 100) year += 2000
            return runCatching { LocalDate.of(year, month, day).toEpochDay() }.getOrNull()
        }
        return null
    }

    // ── Суммы ────────────────────────────────────────────────────────

    private data class ParsedAmount(val kopecks: Long, val type: TransactionType)

    private fun parseAmount(text: String): ParsedAmount? {
        val m = AMOUNT_PATTERN.matcher(text)
        if (!m.find()) return null
        val sign = m.group(1)
        val raw = m.group(2).replace(" ", "").replace("\u00A0", "")
        val kopecks = try {
            if (raw.contains(',') || raw.contains('.')) {
                BigDecimal(raw.replace(',', '.')).movePointRight(2).longValueExact()
            } else {
                BigDecimal(raw).movePointRight(2).longValueExact()
            }
        } catch (e: Exception) {
            return null
        }
        if (kopecks <= 0) return null
        val type = if (sign == "+") TransactionType.INCOME else TransactionType.EXPENSE
        return ParsedAmount(kopecks, type)
    }

    private fun isAmountLike(text: String): Boolean =
        parseAmount(text) != null ||
            UNSIGNED_AMOUNT_PATTERN.matcher(text.trim()).matches()

    /** «452 ₽» без знака в истории банка — расход (кредиты всегда со знаком «+»). */
    private fun parseUnsignedExpense(text: String): ParsedAmount? {
        val m = UNSIGNED_AMOUNT_PATTERN.matcher(text.trim())
        if (!m.matches()) return null
        val raw = m.group(1).replace(" ", "").replace("\u00A0", "")
        val kopecks = try {
            if (raw.contains(',') || raw.contains('.')) {
                BigDecimal(raw.replace(',', '.')).movePointRight(2).longValueExact()
            } else {
                BigDecimal(raw).movePointRight(2).longValueExact()
            }
        } catch (e: Exception) {
            return null
        }
        if (kopecks <= 0) return null
        return ParsedAmount(kopecks, TransactionType.EXPENSE)
    }

    /** «+4 P» мелким шрифтом сразу под строкой расхода — это кэшбэк, не приход. */
    private fun isCashback(
        incomeLine: OcrLine,
        lastExpense: OcrLine?,
        kopecks: Long
    ): Boolean {
        val exp = lastExpense ?: return false
        val gap = incomeLine.top - exp.bottom
        if (gap !in 0..(exp.height * 3)) return false
        // ML Kit может дать кэшбэку высоту не меньше расхода — тогда решает сумма
        return incomeLine.height < exp.height || kopecks <= CASHBACK_MAX_KOPECKS
    }

    // ── Контекст операции (магазин + банковская категория) ───────────

    private fun extractContext(
        sorted: List<OcrLine>,
        amountLine: OcrLine,
        today: LocalDate
    ): Pair<String?, String?> {
        // Префикс в той же строке левее суммы («Fix Price  −452 ₽»)
        val prefix = AMOUNT_PATTERN.matcher(amountLine.text).let { m ->
            if (m.find()) amountLine.text.substring(0, m.start()).trim() else ""
        }
        // Кандидаты: строки выше суммы и строки того же визуального ряда левее неё
        // (мерчант часто на одной строке с суммой: «Fix Price        −452 ₽»).
        val candidateLines = mutableListOf<OcrLine>()
        val band = amountLine.height
        for (i in sorted.indices.reversed()) {
            val l = sorted[i]
            if (l === amountLine) continue
            val leftColumn = l.left < amountLine.left
            // Левая колонка (мерчант/категория) может быть чуть ниже суммы —
            // карточка операции выше следующей; правая колонка (кэшбэк) — нет.
            val maxBelow = if (leftColumn) band * 2 else band
            if (l.top >= amountLine.top + maxBelow) continue
            val sameBand = l.top >= amountLine.top - band && l.top < amountLine.top + maxBelow
            // В том же ряду берём только левую часть (правее — колонка сумм/кэшбэка)
            if (sameBand && !leftColumn) continue
            if (l.top < amountLine.top - band * 4) break
            if (isAmountLike(l.text) || parseDateHeader(l, today) != null) break
            val t = l.text.trim()
            if (t.isNotEmpty()) candidateLines.add(l)
            if (candidateLines.size >= 4) break
        }
        // Приоритет — ближайшая строка ВЫШЕ/на уровне суммы (название магазина),
        // строки ниже суммы (банковская подпись) — в конец.
        val mid = amountLine.top + band / 2
        val ordered = candidateLines
            .filter { it.top <= mid }
            .sortedByDescending { it.top } +
            candidateLines
                .filter { it.top > mid }
                .sortedBy { it.top }
        val allTexts = buildList {
            if (prefix.isNotEmpty()) add(prefix)
            ordered.forEach { add(it.text.trim()) }
        }
        var bankLabel: String? = null
        var merchant: String? = null
        for (t in allTexts) {
            val norm = normalize(t)
            val isBank = BANK_LABELS.any { norm.contains(it) }
            if (isBank && bankLabel == null) {
                bankLabel = t
            } else if (merchant == null && t.length >= 2 && !isNoise(t)) {
                merchant = t
            }
            if (bankLabel != null && merchant != null) break
        }
        return merchant?.take(120) to bankLabel?.take(60)
    }

    private fun isNoise(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return true
        if (TIME_PATTERN.matcher(t).matches()) return true
        if (BATTERY_PATTERN.matcher(t).matches()) return true
        // Суммы и даты — не шум, даже без букв
        if (t.contains('₽')) return false
        if (DATE_DMY_PATTERN.matcher(t).find()) return false
        // Чисто цифровые/символьные строки без букв (статус-бар, проценты)
        if (t.none { it.isLetter() }) return true
        return false
    }

    private fun normalize(raw: String): String {
        return raw.lowercase()
            .replace('ё', 'е')
            .map { c -> if (c.isLetterOrDigit() || c == '&' || c == '%') c else ' ' }
            .joinToString("")
            .split(' ')
            .filter { it.isNotEmpty() }
            .joinToString(" ")
    }
}
