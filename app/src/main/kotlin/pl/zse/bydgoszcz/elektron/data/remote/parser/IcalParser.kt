package pl.zse.bydgoszcz.elektron.data.remote.parser

import pl.zse.bydgoszcz.elektron.domain.model.SchoolEvent
import pl.zse.bydgoszcz.elektron.domain.model.SchoolEventType
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.UUID

object IcalParser {

    private val DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val TIME_FORMATTER = DateTimeFormatter.ofPattern("HHmmss")

    private val ESCAPED = Regex("\\\\([nN,;\\\\])")
    private val SUBJECT_LINE = Regex("^\\s*przedmiot\\s*[:-]\\s*(.+)$", RegexOption.IGNORE_CASE)

    /** "test" tylko na początku wyrazu - "protest" to nie sprawdzian. */
    private val TYPE_KEYWORDS = listOf(
        Regex("sprawdzian|praca klasowa|klas[óo]wk|(?<!\\p{L})test") to SchoolEventType.EXAM,
        Regex("kartk[óo]wk") to SchoolEventType.QUIZ,
        Regex("zadanie domowe|praca domowa") to SchoolEventType.HOMEWORK
    )

    /**
     * Parsuje treść pliku iCalendar (.ics) i zwraca listę wydarzeń szkolnych.
     */
    fun parse(content: String): List<SchoolEvent> {
        val unfolded = unfoldLines(content)
        val events = mutableListOf<SchoolEvent>()

        var inEvent = false
        // Komponenty wewnątrz wydarzenia (VALARM) mają własne DESCRIPTION i SUMMARY.
        var nested = 0
        var currentProperties = mutableMapOf<String, String>()

        for (line in unfolded) {
            val trimmed = line.trim()
            if (trimmed.equals("BEGIN:VEVENT", ignoreCase = true)) {
                inEvent = true
                nested = 0
                currentProperties = mutableMapOf()
            } else if (trimmed.equals("END:VEVENT", ignoreCase = true)) {
                if (inEvent) {
                    parseEvent(currentProperties)?.let { events.add(it) }
                    inEvent = false
                }
            } else if (inEvent && trimmed.startsWith("BEGIN:", ignoreCase = true)) {
                nested++
            } else if (inEvent && trimmed.startsWith("END:", ignoreCase = true)) {
                nested = (nested - 1).coerceAtLeast(0)
            } else if (inEvent && nested == 0 && trimmed.isNotEmpty()) {
                val colonIdx = valueSeparator(trimmed)
                if (colonIdx > 0) {
                    val rawKey = trimmed.substring(0, colonIdx)
                    val rawValue = trimmed.substring(colonIdx + 1)
                    val keyName = rawKey.substringBefore(';').uppercase()
                    currentProperties[rawKey] = unescape(rawValue)
                    // Zapisz też pod samą nazwą klucza bez parametrów (np. DTSTART zamiast DTSTART;VALUE=DATE)
                    if (!currentProperties.containsKey(keyName)) {
                        currentProperties[keyName] = unescape(rawValue)
                    }
                }
            }
        }

        return events.sortedWith(compareBy({ it.date }, { it.timeFrom ?: LocalTime.MIN }))
    }

    /** Dwukropek przed wartością; ten w parametrze w cudzysłowie (np. ALTREP="cid:1") się nie liczy. */
    private fun valueSeparator(line: String): Int {
        var quoted = false
        line.forEachIndexed { i, c ->
            if (c == '"') quoted = !quoted else if (c == ':' && !quoted) return i
        }
        return -1
    }

    private fun unfoldLines(content: String): List<String> {
        val rawLines = content.lines()
        val result = mutableListOf<String>()
        val sb = StringBuilder()

        for (line in rawLines) {
            if (line.startsWith(" ") || line.startsWith("\t")) {
                if (sb.isNotEmpty()) {
                    sb.append(line.substring(1))
                }
            } else {
                if (sb.isNotEmpty()) {
                    result.add(sb.toString())
                    sb.setLength(0)
                }
                sb.append(line)
            }
        }
        if (sb.isNotEmpty()) {
            result.add(sb.toString())
        }
        return result
    }

    // Jeden przebieg: przy kolejnych replace() zapis "\\n" (ukośnik i litera n) zamieniał się w nowy wiersz.
    private fun unescape(value: String): String =
        ESCAPED.replace(value) { m -> if (m.groupValues[1].equals("n", ignoreCase = true)) "\n" else m.groupValues[1] }

    private fun parseEvent(props: Map<String, String>): SchoolEvent? {
        val summary = props["SUMMARY"]?.trim() ?: return null
        if (props["STATUS"]?.trim().equals("CANCELLED", ignoreCase = true)) return null
        val description = props["DESCRIPTION"]?.trim()
        val location = props["LOCATION"]?.trim()

        // Odczyt daty rozpoczęcia
        val dtStartEntry = props.entries.firstOrNull { it.key.startsWith("DTSTART", ignoreCase = true) }
            ?: return null
        val dtStartRaw = dtStartEntry.value.trim()

        // Bez UID identyfikator z treści (stały między synchronizacjami). Zmienione wystąpienie serii
        // ma to samo UID co seria - bez RECURRENCE-ID zostawało tylko jedno z nich.
        val uid = props["UID"]?.trim()?.takeIf { it.isNotEmpty() }
            ?: UUID.nameUUIDFromBytes("$summary|$dtStartRaw|${description.orEmpty()}".toByteArray()).toString()
        val id = props["RECURRENCE-ID"]?.trim()?.takeIf { it.isNotEmpty() }?.let { "$uid#$it" } ?: uid

        val parsedStart = parseDateTime(dtStartRaw) ?: return null
        val date = parsedStart.first
        val timeFrom = parsedStart.second

        val dtEndEntry = props.entries.firstOrNull { it.key.startsWith("DTEND", ignoreCase = true) }
        val timeTo = dtEndEntry?.value?.trim()?.let { parseDateTime(it)?.second }

        val (type, subject) = classifyEvent(summary, description)

        return SchoolEvent(
            id = id,
            title = summary,
            description = description,
            type = type,
            subject = subject,
            date = date,
            timeFrom = timeFrom,
            timeTo = timeTo,
            location = location,
            rawSummary = summary
        )
    }

    /**
     * Parsuje ciąg znaków daty i opcjonalnego czasu z formatu iCalendar:
     * - 20261015 (sama data)
     * - 20261015T080000 (data i czas lokalny)
     * - 20261015T080000Z (data i czas UTC)
     */
    fun parseDateTime(raw: String): Pair<LocalDate, LocalTime?>? {
        val clean = raw.trim()
        if (clean.length < 8) return null

        val isUtc = clean.endsWith("Z", ignoreCase = true)
        val datePart = clean.substring(0, 8)
        val date = runCatching { LocalDate.parse(datePart, DATE_FORMATTER) }.getOrNull() ?: return null

        if (clean.length >= 15 && clean[8] == 'T') {
            val timePart = clean.substring(9, 15)
            val time = runCatching { LocalTime.parse(timePart, TIME_FORMATTER) }.getOrNull()
            if (time != null && isUtc) {
                val utcDateTime = java.time.LocalDateTime.of(date, time).atZone(java.time.ZoneOffset.UTC)
                val localDateTime = utcDateTime.withZoneSameInstant(java.time.ZoneId.systemDefault())
                return localDateTime.toLocalDate() to localDateTime.toLocalTime()
            }
            return date to time
        }

        return date to null
    }

    /**
     * Klasyfikuje wydarzenie na podstawie tytułu i opisu oraz próbuje wyodrębnić nazwę przedmiotu.
     */
    fun classifyEvent(summary: String, description: String?): Pair<SchoolEventType, String?> {
        // Najpierw tytuł: "Kartkówka" z opisem "test ze słówek" to nadal kartkówka.
        val type = typeOf(summary) ?: description?.let(::typeOf) ?: SchoolEventType.OTHER

        val subject = extractSubject(summary, description)
        return type to subject
    }

    /** Rodzaj według słowa, które w tekście pada pierwsze. */
    private fun typeOf(text: String): SchoolEventType? {
        val lower = text.lowercase()
        return TYPE_KEYWORDS.mapNotNull { (regex, type) -> regex.find(lower)?.let { it.range.first to type } }
            .minByOrNull { it.first }?.second
    }

    private fun extractSubject(summary: String, description: String?): String? {
        // VULCAN często generuje SUMMARY w postaci:
        // "Sprawdzian: Matematyka"
        // "Kartkówka - Język polski"
        // "Matematyka - sprawdzian"
        val delimiters = listOf(":", " - ", " – ")
        for (delimiter in delimiters) {
            if (summary.contains(delimiter)) {
                val parts = summary.split(delimiter, limit = 2)
                val part0 = parts[0].trim()
                val part1 = parts[1].trim()

                val isKeyword0 = isEventKeyword(part0)
                val isKeyword1 = isEventKeyword(part1)

                if (isKeyword0 && !isKeyword1) {
                    return cleanSubjectCandidate(part1)
                } else if (!isKeyword0 && isKeyword1) {
                    return cleanSubjectCandidate(part0)
                }
            }
        }

        // Sprawdź czy w opisie jest wzmianka o przedmiocie (np. "Przedmiot: Fizyka")
        if (description != null) {
            val descLines = description.lines()
            for (line in descLines) {
                SUBJECT_LINE.find(line)?.let { return cleanSubjectCandidate(it.groupValues[1]) }
            }
        }

        return null
    }

    private fun isEventKeyword(text: String): Boolean {
        val lower = text.lowercase().trim()
        return lower in listOf(
            "sprawdzian", "kartkówka", "kartkowka", "praca klasowa",
            "test", "zadanie domowe", "praca domowa", "terminarz"
        )
    }

    private fun cleanSubjectCandidate(text: String): String {
        return text
            .replace(Regex("\\(gr\\.?\\s*\\d+\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\(sala\\s*[^)]+\\)", RegexOption.IGNORE_CASE), "")
            .trim()
    }
}
