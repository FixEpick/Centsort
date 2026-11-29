package com.centsort.app.data.backup

import java.io.BufferedReader

object CsvUtil {
    const val SEPARATOR = ';'
    const val BOM = "\uFEFF"

    fun writeLine(values: List<String?>): String {
        val sb = StringBuilder()
        values.forEachIndexed { index, value ->
            if (index > 0) sb.append(SEPARATOR)
            sb.append(escape(value))
        }
        sb.append('\n')
        return sb.toString()
    }

    private fun escape(value: String?): String {
        if (value == null) return ""
        val needsQuotes = value.contains(SEPARATOR) ||
            value.contains('"') ||
            value.contains('\n') ||
            value.contains('\r')
        if (!needsQuotes) return value
        return "\"" + value.replace("\"", "\"\"") + "\""
    }

    fun parseLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                inQuotes -> {
                    if (c == '"') {
                        if (i + 1 < line.length && line[i + 1] == '"') {
                            sb.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        sb.append(c)
                    }
                }
                c == '"' -> inQuotes = true
                c == SEPARATOR -> {
                    result.add(sb.toString())
                    sb.setLength(0)
                }
                else -> sb.append(c)
            }
            i++
        }
        result.add(sb.toString())
        return result
    }

    fun readAllLines(reader: BufferedReader): List<List<String>> {
        val lines = mutableListOf<List<String>>()
        var first = true
        reader.useLines { sequence ->
            sequence.forEach { raw ->
                var line = raw
                if (first) {
                    first = false
                    if (line.startsWith(BOM)) line = line.removePrefix(BOM)
                }
                if (line.isEmpty()) return@forEach
                lines.add(parseLine(line))
            }
        }
        return lines
    }
}
