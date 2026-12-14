package com.example.orderradar

import java.time.LocalDate
import java.time.Year
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

/** Offline-first parser. It splits a LINE notification into independent order blocks. */
data class ParsedOrder(
    val code: String?,
    val raw: String,
    val date: String?,
    val time: String?,
    val direction: Direction,
    val locationText: String,
    val originText: String,
    val destinationText: String,
    val price: Int?
)

enum class Direction { PICKUP, DROPOFF, UNKNOWN }

object OrderParser {
    private val orderHeader = Regex("(?m)^\\s*([A-Z]{1,3}\\d{1,3})\\.?\\s*$")
    private val dateHeading = Regex("(?i)^\\s*[=—–\\-＿_]*\\s*(\\d{1,4})\\s*[/年.月-]\\s*(\\d{1,2})(?:\\s*日?)?\\s*[=—–\\-＿_]*\\s*$")
    private val fullDate = Regex("(?<!\\d)(\\d{4})\\s*[-/.年]\\s*(\\d{1,2})\\s*[-/.月]\\s*(\\d{1,2})\\s*日?(?!\\d)")
    private val shortDate = Regex("(?<!\\d)(\\d{1,2})\\s*[/.-]\\s*(\\d{1,2})(?!\\d)")
    private val timePattern = Regex("(?<!\\d)([01]?\\d|2[0-3]):([0-5]\\d)(?!\\d)")
    private val pricePatterns = listOf(
        Regex("(?:現金|車資|報價|價格|費用|金額|NT\\$|NTD|TWD|＄|\\$)\\s*([1-9]\\d{0,2}(?:,\\d{3})+|[1-9]\\d{2,6})", RegexOption.IGNORE_CASE),
        Regex("([1-9]\\d{0,2}(?:,\\d{3})+|[1-9]\\d{2,6})\\s*(?:元|塊|\\$|＄)", RegexOption.IGNORE_CASE)
    )

    fun splitAndParse(message: String, today: LocalDate = LocalDate.now()): List<ParsedOrder> {
        val normalized = message.replace("\r", "").replace('\u3000', ' ')
        val lines = normalized.lines()
        val chunks = mutableListOf<Pair<String?, MutableList<String>>>()
        var inheritedDate: String? = null
        var currentCode: String? = null
        var current = mutableListOf<String>()

        fun flush() {
            if (current.any { it.isNotBlank() }) chunks.add(currentCode to current)
            current = mutableListOf()
        }

        for (line in lines) {
            val heading = dateHeading.matchEntire(line)
            if (heading != null) {
                // Date banners between orders apply to following orders.
                flush()
                val a = heading.groupValues[1].toIntOrNull()
                val b = heading.groupValues[2].toIntOrNull()
                if (a != null && b != null) inheritedDate = normalizeDateParts(a, b, today, yearFirst = a >= 1000)
                continue
            }
            val header = orderHeader.matchEntire(line)
            if (header != null) {
                flush()
                currentCode = header.groupValues[1]
                current.add("__INHERITED_DATE__:${inheritedDate.orEmpty()}")
            } else {
                if (current.isEmpty()) {
                    currentCode = null
                    current.add("__INHERITED_DATE__:${inheritedDate.orEmpty()}")
                }
                current.add(line)
            }
        }
        flush()

        // If there are no explicit order labels, keep the whole notification as one candidate.
        val usable = chunks.filter { (_, ls) -> ls.any { it.contains(timePattern) || it.contains("接機") || it.contains("送機") } }
        return (if (usable.isEmpty()) listOf(null to normalized.lines().toMutableList()) else usable).mapNotNull { (code, ls) ->
            val raw = ls.filterNot { it.startsWith("__INHERITED_DATE__:") }.joinToString("\n").trim()
            if (raw.isBlank()) return@mapNotNull null
            val inherited = ls.firstOrNull { it.startsWith("__INHERITED_DATE__:") }?.substringAfter(':')?.takeIf { it.isNotBlank() }
            parseBlock(code, raw, inherited, today)
        }
    }

    private fun parseBlock(code: String?, raw: String, inheritedDate: String?, today: LocalDate): ParsedOrder {
        val date = parseDate(raw, today) ?: inheritedDate
        val timeMatch = timePattern.find(raw)
        val time = timeMatch?.let { "%02d:%02d".format(Locale.US, it.groupValues[1].toInt(), it.groupValues[2].toInt()) }
        val direction = when {
            raw.contains("接機") || raw.contains("接机") || raw.contains("接送機") -> Direction.PICKUP
            raw.contains("送機") || raw.contains("送机") -> Direction.DROPOFF
            else -> Direction.UNKNOWN
        }
        val price = parsePrice(raw)
        val location = raw.lineSequence().map { line ->
            line.replace(Regex("^\\s*(?:送機|送机|接機|接机)\\s*[-：:]?\\s*"), "").trim()
        }.filter { line ->
            line.isNotBlank() && !line.contains(timePattern) && !line.contains(dateTokenRegex()) &&
                !line.contains("人") && !line.contains("行李") && !line.contains("現金") &&
                !line.contains("接機") && !line.contains("接机") && !line.contains("送機") && !line.contains("送机") &&
                !line.matches(Regex("[A-Z]{2}\\d{2,4}")) &&
                !line.contains(Regex("(?:現金|車資|報價|價格|費用|金額).*\\d"))
        }.joinToString(" ").trim()
        val airportAliases = "桃園機場 桃機 桃机 TPE 機場"
        val origin = when (direction) { Direction.PICKUP -> airportAliases; Direction.DROPOFF -> location; Direction.UNKNOWN -> location }
        val destination = when (direction) { Direction.PICKUP -> location; Direction.DROPOFF -> airportAliases; Direction.UNKNOWN -> location }
        return ParsedOrder(code, raw, date, time, direction, location, origin, destination, price)
    }

    private fun parseDate(text: String, today: LocalDate): String? {
        fullDate.find(text)?.let { m ->
            val y = m.groupValues[1].toInt()
            val d = safeDate(if (y < 1911) y + 1911 else y, m.groupValues[2].toInt(), m.groupValues[3].toInt())
            if (d != null) return d.toString()
        }
        shortDate.find(text)?.let { m ->
            val d = normalizeDateParts(m.groupValues[1].toInt(), m.groupValues[2].toInt(), today, yearFirst = false)
            if (d != null) return d
        }
        return null
    }

    private fun normalizeDateParts(a: Int, b: Int, today: LocalDate, yearFirst: Boolean): String? {
        if (yearFirst) return safeDate(if (a < 1911) a + 1911 else a, b, 1)?.toString()
        val month = a
        val day = b
        var year = today.year
        var candidate = safeDate(year, month, day) ?: return null
        // A month/day far behind today's date is most likely next year's booking.
        if (candidate.isBefore(today.minusDays(180))) {
            year += 1
            candidate = safeDate(year, month, day) ?: return null
        }
        return candidate.toString()
    }

    private fun safeDate(y: Int, m: Int, d: Int): LocalDate? = try { LocalDate.of(y, m, d) } catch (_: DateTimeParseException) { null } catch (_: Exception) { null }
    private fun dateTokenRegex() = Regex("\\d{1,4}\\s*[/.-]\\s*\\d{1,2}(?:\\s*[/.-]\\s*\\d{1,4})?")

    private fun parsePrice(text: String): Int? {
        for (pattern in pricePatterns) {
            val m = pattern.find(text) ?: continue
            val candidate = m.groupValues[1].ifBlank { m.groupValues.getOrNull(2).orEmpty() }
            candidate.replace(",", "").toIntOrNull()?.let { if (it > 0) return it }
        }
        return null
    }
}
