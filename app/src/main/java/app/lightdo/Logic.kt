package app.lightdo

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

// Pure date rules with no Android types, so they can be tested on a plain JVM.

/** A repeat rule is "unit:every[:dayOfMonth]" with unit d, w, m, y or wd (weekdays). */
fun repeatRule(unit: String, every: Int, due: LocalDate): String = "$unit:$every:${due.dayOfMonth}"

fun repeatLabel(rule: String): String {
    val parts = rule.split(":")
    val every = parts.getOrNull(1)?.toIntOrNull() ?: 1
    val unit = when (parts[0]) {
        "d" -> "day"; "w" -> "week"; "m" -> "month"; "y" -> "year"; "wd" -> return "Every weekday"
        else -> return "No repeat"
    }
    return if (every == 1) "Every $unit" else "Every $every ${unit}s"
}

private fun step(rule: String, date: LocalDate): LocalDate? {
    val parts = rule.split(":")
    val every = (parts.getOrNull(1)?.toIntOrNull() ?: 1).coerceAtLeast(1).toLong()
    // Remembering the day keeps "31st of each month" from sliding to the 28th after February.
    val anchor = parts.getOrNull(2)?.toIntOrNull() ?: date.dayOfMonth
    fun anchored(d: LocalDate) = d.withDayOfMonth(minOf(anchor, d.lengthOfMonth()))
    return when (parts[0]) {
        "d" -> date.plusDays(every)
        "w" -> date.plusWeeks(every)
        "m" -> anchored(date.plusMonths(every))
        "y" -> anchored(date.plusYears(every))
        "wd" -> generateSequence(date.plusDays(1)) { it.plusDays(1) }
            .first { it.dayOfWeek != DayOfWeek.SATURDAY && it.dayOfWeek != DayOfWeek.SUNDAY }
        else -> null
    }
}

/** The next date after [due] that is not already in the past, or null when [rule] does not repeat. */
fun nextDue(rule: String, due: LocalDate, today: LocalDate): LocalDate? {
    var next = step(rule, due) ?: return null
    while (next.isBefore(today)) next = step(rule, next) ?: return null
    return next
}

/** Days until a countdown date; a yearly one always points at its next anniversary. */
fun daysUntil(day: LocalDate, yearly: Boolean, today: LocalDate): Long {
    var target = day
    if (yearly && day.isBefore(today)) {
        target = day.plusYears((today.year - day.year).toLong())
        if (target.isBefore(today)) target = day.plusYears((today.year - day.year + 1).toLong())
    }
    return target.toEpochDay() - today.toEpochDay()
}

/** Consecutive scheduled days completed, ending today (an unfinished today does not break it). */
fun streak(done: Set<Long>, weekdays: Set<Int>, today: LocalDate): Int {
    if (weekdays.isEmpty()) return 0
    var count = 0
    var day = today
    val first = done.minOrNull() ?: return 0
    while (day.toEpochDay() >= first) {
        if (day.dayOfWeek.value in weekdays) {
            if (day.toEpochDay() in done) count++ else if (day != today) break
        }
        day = day.minusDays(1)
    }
    return count
}

data class Parsed(
    val title: String,
    val due: LocalDate? = null,
    val time: LocalTime? = null,
    val repeat: String = "",
    val quadrant: Int = 0,
    val tags: List<String> = emptyList(),
)

private val weekdayNames = mapOf(
    "senin" to 1, "selasa" to 2, "rabu" to 3, "kamis" to 4, "jumat" to 5, "sabtu" to 6,
    "monday" to 1, "tuesday" to 2, "wednesday" to 3, "thursday" to 4, "friday" to 5, "saturday" to 6, "sunday" to 7,
)
private val monthNames = mapOf(
    "januari" to 1, "february" to 2, "februari" to 2, "maret" to 3, "april" to 4, "mei" to 5, "juni" to 6,
    "juli" to 7, "agustus" to 8, "september" to 9, "oktober" to 10, "november" to 11, "desember" to 12,
    "january" to 1, "march" to 3, "may" to 5, "june" to 6, "july" to 7, "august" to 8, "october" to 10, "december" to 12,
)

/** Reads dates, times, repeats, #tags and !1..!4 out of a quick-add line (Indonesian and English). */
fun parseQuickAdd(input: String, today: LocalDate): Parsed {
    var text = " $input "
    var due: LocalDate? = null
    var time: LocalTime? = null
    var repeat = ""
    var quadrant = 0
    val tags = mutableListOf<String>()

    /** Removes the first match that [use] accepts. */
    fun take(pattern: String, use: (List<String>) -> Boolean): Boolean {
        val regex = Regex("(?i)(?<=\\s)(?:$pattern)(?=\\s)")
        val match = regex.findAll(text).firstOrNull { use(it.groupValues) } ?: return false
        text = text.removeRange(match.range)
        return true
    }
    fun upcoming(weekday: Int): LocalDate {
        val ahead = (weekday - today.dayOfWeek.value + 7) % 7
        return today.plusDays(if (ahead == 0) 7L else ahead.toLong())
    }
    fun date(day: Int, month: Int, year: Int?): LocalDate? = runCatching {
        val result = LocalDate.of(year ?: today.year, month, day)
        if (year == null && result.isBefore(today)) result.plusYears(1) else result
    }.getOrNull()

    while (take("#([\\p{L}\\p{N}_-]+)") { tags.add(it[1]) }) Unit
    take("!([1-4])") { quadrant = it[1].toInt(); true }

    val days = weekdayNames.keys.joinToString("|")
    take("(?:tiap|setiap|every) (?:hari )?($days)") {
        due = upcoming(weekdayNames.getValue(it[1].lowercase())); repeat = "w:1"; true
    }
    if (repeat.isEmpty()) take("(?:(?:tiap|setiap) (hari kerja|hari|minggu|bulan|tahun)|every (weekday|day|week|month|year))") {
        repeat = when (it[1].ifEmpty { it[2] }.lowercase()) {
            "hari kerja", "weekday" -> "wd:1"
            "hari", "day" -> "d:1"
            "minggu", "week" -> "w:1"
            "bulan", "month" -> "m:1"
            else -> "y:1"
        }
        true
    }

    take("hari ini|today") { due = today; true }
        || take("besok|tomorrow") { due = today.plusDays(1); true }
        || take("lusa") { due = today.plusDays(2); true }
        || take("minggu depan|next week") { due = today.plusWeeks(1); true }
        || take("bulan depan|next month") { due = today.plusMonths(1); true }
        || take("hari minggu") { due = upcoming(7); true }
        || take("(?:(?:hari|on|next) )?($days)") { due = upcoming(weekdayNames.getValue(it[1].lowercase())); true }
        || take("(?:tanggal |tgl )?(\\d{1,2}) (${monthNames.keys.joinToString("|")})(?: (\\d{4}))?") {
            date(it[1].toInt(), monthNames.getValue(it[2].lowercase()), it[3].toIntOrNull())?.also { d -> due = d } != null
        }
        || take("(\\d{1,2})/(\\d{1,2})(?:/(\\d{4}))?") {
            date(it[1].toInt(), it[2].toInt(), it[3].toIntOrNull())?.also { d -> due = d } != null
        }

    fun clock(hour: Int, minute: Int, suffix: String): Boolean {
        var h = hour
        when (suffix.lowercase()) {
            "pm", "sore", "malam" -> if (h < 12) h += 12
            "am", "pagi" -> if (h == 12) h = 0
            "siang" -> if (h in 1..6) h += 12
        }
        if (h > 23 || minute > 59) return false
        time = LocalTime.of(h, minute)
        return true
    }
    val suffix = "am|pm|pagi|siang|sore|malam"
    take("(?:jam|pukul|at) (\\d{1,2})(?:[:.](\\d{2}))?(?: ?($suffix))?") { clock(it[1].toInt(), it[2].toIntOrNull() ?: 0, it[3]) }
        || take("(\\d{1,2})(?::(\\d{2}))? ?(am|pm)") { clock(it[1].toInt(), it[2].toIntOrNull() ?: 0, it[3]) }

    if (due == null && (time != null || repeat.isNotEmpty())) due = today
    if (repeat == "wd:1" && due != null && due!!.dayOfWeek.value > 5) due = upcoming(1)
    val title = text.trim().replace(Regex("\\s+"), " ")
    return Parsed(title, due, time, if (repeat.isEmpty()) "" else "$repeat:${due!!.dayOfMonth}", quadrant, tags)
}
