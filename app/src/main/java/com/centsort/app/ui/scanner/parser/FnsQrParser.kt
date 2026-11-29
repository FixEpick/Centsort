package com.centsort.app.ui.scanner.parser

import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val QR_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmm")

data class ParsedReceipt(
    val fn: String,
    val fd: String,
    val fp: String,
    val totalKopecks: Long,
    val purchaseAtMillis: Long,
    val rawQr: String,
    val operationType: Int
)

object FnsQrParser {

    fun parse(qr: String): ParsedReceipt? {
        val trimmed = qr.trim()
        if (!trimmed.startsWith("t=")) return null

        val params = trimmed.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null else pair.substring(0, idx) to pair.substring(idx + 1)
        }.toMap()

        val t = params["t"] ?: return null
        val s = params["s"] ?: return null
        val fn = params["fn"] ?: return null
        val fd = params["i"] ?: return null
        val fp = params["fp"] ?: return null
        val n = params["n"]?.toIntOrNull() ?: 1

        val totalKopecks = try {
            BigDecimal(s).movePointRight(2).longValueExact()
        } catch (e: Exception) {
            return null
        }

        // QR ФНС не содержит часовой пояс — считаем локальное время устройства
        val purchaseAtMillis = try {
            LocalDateTime.parse(t, QR_TIME_FORMAT)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        } catch (e: Exception) {
            return null
        }

        if (totalKopecks <= 0) return null
        if (fn.length < 10) return null
        if (fd.isEmpty() || fp.isEmpty()) return null

        return ParsedReceipt(
            fn = fn,
            fd = fd,
            fp = fp,
            totalKopecks = totalKopecks,
            purchaseAtMillis = purchaseAtMillis,
            rawQr = trimmed,
            operationType = n
        )
    }
}
