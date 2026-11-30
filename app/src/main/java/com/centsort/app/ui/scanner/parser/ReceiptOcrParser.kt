package com.centsort.app.ui.scanner.parser

import com.centsort.app.domain.model.LineItemDraft
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import java.util.regex.Pattern

/** Результат OCR-распознавания чека из произвольного текста. */
data class ParsedOcrReceipt(
    val totalKopecks: Long?,
    val purchaseAtMillis: Long?,
    val sellerName: String?,
    val note: String?,
    val lineItems: List<LineItemDraft>,
    val rawText: String
)

/**
 * Парсер текста чека, полученного через ML Kit OCR.
 * Чистый Kotlin — покрыт юнит-тестами без Android-зависимостей.
 *
 * Устойчив к тому, что латинская модель ML Kit читает кириллицу
 * похожими латинскими символами (ИТОГ -> UTOr / MT0r / UT0r0 и т.п.).
 */
object ReceiptOcrParser {

    private val MONEY_PATTERN = Pattern.compile(
        "(\\d{1,3}(?:[ \\u00A0]\\d{3})+|\\d+)[.,]\\d{2}"
    )
    /** Сумма в целых рублях с явным знаком валюты: «1 750 ₽», «1750 руб.», «12 500 RUB». */
    private val MONEY_WHOLE_PATTERN = Pattern.compile(
        "(?<![\\d.,])(\\d{1,3}(?:[ \\u00A0]\\d{3})+|\\d{1,9})\\s*(?:₽|руб(?:лей|ля|ь)?\\.?|RUB)",
        Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE
    )
    /** Фразы банковских квитанций/СБП — высший приоритет при поиске итога. */
    private val TOTAL_PHRASE_KEYWORDS = listOf(
        "СУММА ОПЕРАЦИИ", "СУММА ПЕРЕВОДА", "СУММА ПЛАТЕЖА",
        "СУММА ЗАЧИСЛЕНИЯ", "СУММА СПИСАНИЯ", "СУММА К ОПЛАТЕ"
    )
    /** Паттерны, которые маскируются перед поиском денежных сумм. */
    private val NON_MONEY_PATTERNS = listOf(
        Pattern.compile("\\d{1,2}[./]\\d{1,2}[./]\\d{2,4}"),          // даты ДД.ММ.ГГГГ / ДД.ММ.ГГ
        Pattern.compile("\\d{4}-\\d{2}-\\d{2}"),                     // ISO-даты
        Pattern.compile("\\d{1,2}:\\d{2}(?::\\d{2})?"),              // время ЧЧ:ММ[:СС]
        Pattern.compile("\\+?\\d[\\d\\s\\-()]{8,}\\d"),               // телефоны
        Pattern.compile("\\*\\d{3,4}\\b"),                           // маски карт *3304
        Pattern.compile("\\b\\d{4}[ -]?\\d{4}[ -]?\\d{4}[ -]?\\d{4}\\b"), // номера карт
        Pattern.compile("\\b[A-Z0-9]{12,}\\b")                       // ID операций СБП и т.п.
    )
    private val DATE_DMY_PATTERN = Pattern.compile("(\\d{2})[./](\\d{2})[./](\\d{4})")
    private val DATE_YMD_PATTERN = Pattern.compile("(\\d{4})-(\\d{2})-(\\d{2})")
    private val TOTAL_KEYWORDS = listOf("ИТОГ", "ВСЕГО", "СУММА", "ИТОГО", "ОПЛАТЕ")
    private val PAYMENT_KEYWORDS = listOf("НАЛИЧН", "КАРТ", "БЕЗНАЛ", "СДАЧ", "ПОЛУЧ", "ОПЛАТ")
    /** Маркеры строк оплаты/сдачи — их суммы не являются итогом чека. */
    private val TOTAL_EXCLUDE_KEYWORDS = listOf("НАЛИЧН", "СДАЧ", "ПОЛУЧ", "БЕЗНАЛ", "КАРТ")
    private val SELLER_KEYWORDS = listOf("ООО", "ИП", "АО", "ПАО", "ЗАО", "ОАО", "ИП ")
    /** Ключевые слова поля «Сообщение/Комментарий/Назначение» банковских квитанций. */
    private val NOTE_KEYWORDS = listOf(
        "СООБЩЕНИЕ", "КОММЕНТАРИЙ", "НАЗНАЧЕНИЕ ПЛАТЕЖА", "НАЗНАЧЕНИЕ ПЛАТЁЖА",
        "НАЗНАЧЕНИЕ", "ОПИСАНИЕ ОПЕРАЦИИ", "ОПИСАНИЕ ПЛАТЕЖА"
    )
    private val TOKEN_SPLIT = Regex("[^A-ZА-Я0-9]+")

    /** Латинские символы, которые OCR выдаёт вместо кириллических. */
    private val LOOKALIKE = mapOf(
        'A' to 'А', 'B' to 'В', 'C' to 'С', 'E' to 'Е', 'H' to 'Н',
        'I' to 'И', 'K' to 'К', 'M' to 'М', 'O' to 'О', 'P' to 'Р',
        'S' to 'С', 'T' to 'Т', 'U' to 'И', 'X' to 'Х', 'Y' to 'У',
        '0' to 'О', '3' to 'З', '6' to 'Б', '8' to 'В'
    )

    fun parse(text: String): ParsedOcrReceipt {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        return ParsedOcrReceipt(
            totalKopecks = parseTotal(lines),
            purchaseAtMillis = parseDate(lines),
            sellerName = parseSeller(lines),
            note = parseNote(lines),
            lineItems = parseLineItems(lines),
            rawText = text.take(4000)
        )
    }

    /** Извлекает заметку из произвольного OCR-текста (используется и для rawJson черновика). */
    fun extractNote(text: String): String? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        return parseNote(lines)
    }

    // ── Заметка (Сообщение / Комментарий / Назначение платежа) ────────

    private fun parseNote(lines: List<String>): String? {
        for ((index, line) in lines.withIndex()) {
            val upper = line.uppercase()
            val normalized = normalizeOcr(upper)
            val keyword = NOTE_KEYWORDS.firstOrNull {
                upper.contains(it) || normalized.contains(it)
            } ?: continue
            // Текст после ключевого слова в той же строке
            val kwIndex = run {
                val direct = upper.indexOf(keyword)
                if (direct >= 0) direct else normalized.indexOf(keyword)
            }
            val rest = if (kwIndex >= 0) {
                line.substring(kwIndex + keyword.length).trim(' ', ':', '-', '—', '–', '.')
            } else ""
            if (rest.length >= 2) return rest.take(200)
            // Иначе — следующая непустая строка
            val next = lines.getOrNull(index + 1)?.trim().orEmpty()
            if (next.length >= 2 && !next.uppercase().let { u ->
                    NOTE_KEYWORDS.any { u.startsWith(it) } || TOTAL_KEYWORDS.any { u.contains(it) }
                }
            ) {
                return next.take(200)
            }
        }
        return null
    }

    // ── Сумма ────────────────────────────────────────────────────────

    private fun parseTotal(lines: List<String>): Long? {
        // 0. Строки с фразами банковских операций («Сумма операции» и т.п.) —
        //    высший приоритет; сумма может быть на той же или следующей строке.
        for (i in lines.indices.reversed()) {
            val normalized = normalizeOcr(lines[i].uppercase())
            if (TOTAL_PHRASE_KEYWORDS.any { normalized.contains(it) }) {
                val amount = lastMoneyOnLine(lines[i])
                    ?: lines.getOrNull(i + 1)?.let { lastMoneyOnLine(it) }
                if (amount != null && amount > 0) return amount
            }
        }
        // 1. Строки с ключевыми словами (точные или fuzzy) — с конца чека
        for (line in lines.asReversed()) {
            if (isTotalLine(line)) {
                val amount = lastMoneyOnLine(line)
                if (amount != null && amount > 0) return amount
            }
        }
        // 2. Строки со знаком '=' или '₽'/'RUB' — типичный маркер итога
        //    (строки оплаты/сдачи исключаем: их суммы часто больше итога)
        for (line in lines.asReversed()) {
            val upper = line.uppercase()
            if (TOTAL_EXCLUDE_KEYWORDS.any { upper.contains(it) }) continue
            if (upper.contains('=') || upper.contains('₽') || upper.contains("RUB")) {
                val amount = lastMoneyOnLine(line)
                if (amount != null && amount > 0) return amount
            }
        }
        // 3. Самая крупная сумма в нижней половине чека (без строк оплаты)
        val bottomStart = lines.size / 2
        var maxBottom: Long? = null
        for (i in bottomStart until lines.size) {
            val line = lines[i]
            val upper = line.uppercase()
            if (TOTAL_EXCLUDE_KEYWORDS.any { upper.contains(it) }) continue
            val lineMax = maxMoneyOnLine(line) ?: continue
            if (maxBottom == null || lineMax > maxBottom) maxBottom = lineMax
        }
        if (maxBottom != null && maxBottom > 0) return maxBottom
        // 4. Fallback — максимальная валидная денежная сумма в тексте
        var max: Long? = null
        for (line in lines) {
            val upper = line.uppercase()
            if (TOTAL_EXCLUDE_KEYWORDS.any { upper.contains(it) }) continue
            val lineMax = maxMoneyOnLine(line) ?: continue
            if (max == null || lineMax > max) max = lineMax
        }
        return max
    }

    /** Все денежные суммы в строке: с копейками и целые рубли со знаком валюты.
     *  Даты, время, телефоны, карты и ID операций предварительно маскируются. */
    private fun moneyOnLine(line: String): List<Long> {
        val masked = maskNonMoney(line)
        val found = mutableListOf<Pair<Int, Long>>()
        val decimal = MONEY_PATTERN.matcher(masked)
        while (decimal.find()) {
            moneyToKopecks(decimal.group())
                ?.takeIf { it > 0 }
                ?.let { found.add(decimal.start() to it) }
        }
        val whole = MONEY_WHOLE_PATTERN.matcher(masked)
        while (whole.find()) {
            wholeToKopecks(whole.group(1))
                ?.takeIf { it > 0 }
                ?.let { found.add(whole.start() to it) }
        }
        return found.sortedBy { it.first }.map { it.second }
    }

    /** Маскирует даты/время/телефоны/карты/ID пробелами, сохраняя длину строки. */
    private fun maskNonMoney(line: String): String {
        var s = line
        for (pattern in NON_MONEY_PATTERNS) {
            s = pattern.matcher(s).replaceAll { " ".repeat(it.group().length) }
        }
        return s
    }

    private fun wholeToKopecks(raw: String): Long? {
        return try {
            val normalized = raw
                .replace('\u00A0', ' ')
                .replace(" ", "")
            BigDecimal(normalized).movePointRight(2).longValueExact()
        } catch (e: Exception) {
            null
        }
    }

    private fun maxMoneyOnLine(line: String): Long? {
        return moneyOnLine(line).maxOrNull()
    }

    private fun lastMoneyOnLine(line: String): Long? {
        return moneyOnLine(line).lastOrNull()
    }

    internal fun moneyToKopecks(raw: String): Long? {
        return try {
            val normalized = raw
                .replace('\u00A0', ' ')
                .replace(" ", "")
                .replace(',', '.')
            BigDecimal(normalized).movePointRight(2).longValueExact()
        } catch (e: Exception) {
            null
        }
    }

    // ── Fuzzy-детекция строки итога ──────────────────────────────────

    /** Строка содержит маркер итога: точное совпадение, нормализованное или с edit-distance <= 1. */
    internal fun isTotalLine(line: String): Boolean {
        val upper = line.uppercase()
        if (TOTAL_KEYWORDS.any { upper.contains(it) }) return true
        val normalized = normalizeOcr(upper)
        if (TOTAL_KEYWORDS.any { normalized.contains(it) }) return true
        val tokens = normalized.split(TOKEN_SPLIT).filter { it.length >= 3 }
        return TOTAL_KEYWORDS.any { kw -> tokens.any { editDistanceAtMostOne(it, kw) } }
    }

    private fun normalizeOcr(upperLine: String): String {
        return upperLine.map { LOOKALIKE[it] ?: it }.joinToString("")
    }

    private fun editDistanceAtMostOne(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val curr = IntArray(b.length + 1)
            curr[0] = i
            for (j in 1..b.length) {
                curr[j] = minOf(
                    prev[j] + 1,
                    curr[j - 1] + 1,
                    prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
                )
            }
            prev = curr
        }
        return prev[b.length] <= 1
    }

    // ── Дата ─────────────────────────────────────────────────────────

    private fun parseDate(lines: List<String>): Long? {
        for (line in lines) {
            DATE_DMY_PATTERN.matcher(line).let { m ->
                if (m.find()) {
                    val day = m.group(1).toIntOrNull() ?: return@let
                    val month = m.group(2).toIntOrNull() ?: return@let
                    val year = m.group(3).toIntOrNull() ?: return@let
                    return runCatching {
                        LocalDate.of(year, month, day)
                            .atStartOfDay(java.time.ZoneId.systemDefault())
                            .toInstant()
                            .toEpochMilli()
                    }.getOrNull()
                }
            }
            DATE_YMD_PATTERN.matcher(line).let { m ->
                if (m.find()) {
                    val year = m.group(1).toIntOrNull() ?: return@let
                    val month = m.group(2).toIntOrNull() ?: return@let
                    val day = m.group(3).toIntOrNull() ?: return@let
                    return runCatching {
                        LocalDate.of(year, month, day)
                            .atStartOfDay(java.time.ZoneId.systemDefault())
                            .toInstant()
                            .toEpochMilli()
                    }.getOrNull()
                }
            }
        }
        return null
    }

    // ── Продавец ─────────────────────────────────────────────────────

    private fun parseSeller(lines: List<String>): String? {
        // Строка с юридическим ключевым словом
        for (line in lines) {
            val upper = line.uppercase()
            if (SELLER_KEYWORDS.any { upper.contains(it) } && line.length in 3..80) {
                return line
            }
        }
        // Fallback — первая непустая строка разумной длины
        return lines.firstOrNull { it.length in 3..60 && !it.matches(Regex(".*\\d{2}[.,]\\d{2}.*")) }
    }

    // ── Позиции ──────────────────────────────────────────────────────

    private fun parseLineItems(lines: List<String>): List<LineItemDraft> {
        val items = mutableListOf<LineItemDraft>()
        for (line in lines) {
            if (items.size >= 50) break
            val upper = line.uppercase()
            if (isTotalLine(line)) continue
            if (PAYMENT_KEYWORDS.any { upper.contains(it) }) continue
            if (DATE_DMY_PATTERN.matcher(line).find() || DATE_YMD_PATTERN.matcher(line).find()) continue

            val masked = maskNonMoney(line)
            val matcher = MONEY_PATTERN.matcher(masked)
            var lastStart = -1
            var lastText: String? = null
            while (matcher.find()) {
                lastStart = matcher.start()
                lastText = matcher.group()
            }
            val totalKopecks = lastText?.let { moneyToKopecks(it) } ?: continue
            if (totalKopecks <= 0) continue

            val name = line.substring(0, lastStart).trim().trimEnd('-', '–', '—', ':')
            if (name.length < 2) continue
            // Пропускаем строки, похожие на адрес/телефон/ИНН
            if (name.matches(Regex(".*\\d{10,}.*"))) continue

            items.add(
                LineItemDraft(
                    id = UUID.randomUUID().toString(),
                    name = name.take(120),
                    quantityX1000 = 1000L,
                    priceKopecks = totalKopecks,
                    totalKopecks = totalKopecks,
                    sortOrder = items.size
                )
            )
        }
        return items
    }
}
