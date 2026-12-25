package pl.zse.bydgoszcz.elektron.domain.model

import kotlin.math.roundToInt

/**
 * Pojedyncza ocena cząstkowa (lub podsumowanie przedmiotu) z dziennika eduVULCAN / dodana ręcznie.
 */
data class StudentGrade(
    val id: String,
    val subject: String,
    val value: String,
    val weight: Double = 1.0,
    val category: String? = null,
    val description: String? = null,
    val teacher: String? = null,
    val dateText: String? = null,
    val periodNumber: Int = 1,
    val isActivePeriod: Boolean = true,
    val isSuperseded: Boolean = false,
    val apiSubjectAverage: Double? = null,
    val proposedGrade: String? = null,
    val finalGrade: String? = null,
    val annualProposedGrade: String? = null,
    val annualFinalGrade: String? = null,
    val updatedAtEpochSeconds: Long = 0L
) {
    /** Wartość liczbowa w skali 1.0–6.0 (lub null dla np/nb/+/procentów). */
    val numericValue: Double?
        get() = GradeCalculator.parseNumericGrade(value)

    /** Wpis z telefonu (dodany ręcznie albo z powiadomienia), a nie z dziennika. */
    val isLocalEntry: Boolean get() = isLocalId(id)

    companion object {
        const val MANUAL_ID_PREFIX = "manual_"
        const val NOTIFICATION_ID_PREFIX = "notif_"

        fun isLocalId(id: String): Boolean =
            id.startsWith(MANUAL_ID_PREFIX) || id.startsWith(NOTIFICATION_ID_PREFIX)
    }
}

/**
 * Wirtualna ocena w symulatorze ocen „Co jeśli”.
 * Nie jest zapisywana trwale w bazie danych, służy do natychmiastowego
 * podglądu wpływu nowej oceny na średnią ważoną danego przedmiotu i średnią ogólną.
 */
data class VirtualGrade(
    val id: String = java.util.UUID.randomUUID().toString(),
    val subject: String,
    val value: String,
    val weight: Double = 1.0,
    val description: String = "Symulacja",
    /** Okres, w którym dodano symulację - bez tego przechodziła do drugiego semestru. */
    val periodNumber: Int = 1
) {
    /** Wartość liczbowa w skali 1.0–6.0 (lub null dla niepoprawnych wpisów). */
    val numericValue: Double?
        get() = GradeCalculator.parseNumericGrade(value)
}

/**
 * Podsumowanie ocen z jednego przedmiotu w wybranym okresie klasyfikacyjnym (semestrze).
 */
data class SubjectGradesSummary(
    val subject: String,
    val periodNumber: Int,
    val grades: List<StudentGrade>,
    val average: Double?,
    val proposedGrade: String?,
    val finalGrade: String?,
    val annualProposedGrade: String? = null,
    val annualFinalGrade: String? = null
)

/**
 * Oceny klasyfikacyjne przedmiotu w jednym okresie (semestrze).
 */
data class PeriodClassificationGrades(
    val periodNumber: Int,
    val proposedGrade: String?,
    val finalGrade: String?
)

/**
 * Zestawienie ocen semestralnych i rocznych (wraz z proponowanymi) dla jednego przedmiotu.
 */
data class SubjectClassificationSummary(
    val subject: String,
    val periodGrades: List<PeriodClassificationGrades>,
    val annualProposedGrade: String?,
    val annualFinalGrade: String?
) {
    fun forPeriod(periodNumber: Int): PeriodClassificationGrades? =
        periodGrades.firstOrNull { it.periodNumber == periodNumber }
}

/**
 * Wyliczone średnie arytmetyczne dla jednego okresu (semestru).
 */
data class PeriodClassificationAverage(
    val periodNumber: Int,
    val proposedAverage: Double?,
    val proposedCount: Int,
    val finalAverage: Double?,
    val finalCount: Int
)

/**
 * Zbiorcze średnie klasyfikacyjne (semestralne i roczne, z proponowanych i końcowych),
 * wyliczane z ocen liczbowych (bez Zachowania).
 */
data class ClassificationAverages(
    val periodAverages: List<PeriodClassificationAverage>,
    val annualProposedAverage: Double?,
    val annualProposedCount: Int,
    val annualFinalAverage: Double?,
    val annualFinalCount: Int,
    val totalCountableSubjects: Int
)

object GradeCalculator {

    private val WORD_GRADES = mapOf(
        "celujący" to 6.0, "celujacy" to 6.0, "celująca" to 6.0, "cel" to 6.0,
        "bardzo dobry" to 5.0, "bardzo dobra" to 5.0, "bdb" to 5.0,
        "dobry" to 4.0, "dobra" to 4.0, "db" to 4.0,
        "dostateczny" to 3.0, "dostateczna" to 3.0, "dst" to 3.0,
        "dopuszczający" to 2.0, "dopuszczajacy" to 2.0, "dopuszczająca" to 2.0, "dop" to 2.0,
        "mierny" to 2.0, "mierna" to 2.0,
        "niedostateczny" to 1.0, "niedostateczna" to 1.0, "ndst" to 1.0
    )

    private val PERCENT_SUFFIX_REGEX = Regex("""\s*\(\s*\d{1,3}(?:[.,]\d+)?\s*%\s*\)$""")
    private val SLASH_GRADE_REGEX = Regex("""^([1-6])\s*/\s*([1-6])$""")
    private val NUMERIC_GRADE_REGEX = Regex("""^([1-6])(?:[.,](\d+))?([+-])?$""")

    /**
     * Zamienia zapis oceny (np. "4+", "5-", "3,5", "4/5", "bardzo dobry") na wartość liczbową 1.0..6.0.
     * Zwraca `null` dla ocen procentowych ("75%"), znaków aktywności ("+", "-") oraz "np", "nb", "bz".
     */
    fun parseNumericGrade(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        var cleaned = raw.trim()
        // Usuń ewentualny dopisek procentowy na końcu np. "4 (78%)"
        cleaned = cleaned.replace(PERCENT_SUFFIX_REGEX, "").trim()
        val lower = cleaned.lowercase()
        if (lower in WORD_GRADES) return WORD_GRADES[lower]
        if (lower.contains('%') || lower == "np" || lower == "nb" || lower == "bz" || lower == "zw") {
            return null
        }

        SLASH_GRADE_REGEX.matchEntire(lower)?.let { m ->
            val a = m.groupValues[1].toInt()
            val b = m.groupValues[2].toInt()
            return minOf(a, b).toDouble()
        }

        NUMERIC_GRADE_REGEX.matchEntire(lower)?.let { m ->
            var v = m.groupValues[1].toDouble()
            val dec = m.groupValues[2]
            val sign = m.groupValues[3]
            if (dec.isNotEmpty()) {
                v += ("0.$dec").toDoubleOrNull() ?: 0.0
            } else if (sign == "+") {
                v += 0.5
            } else if (sign == "-") {
                v -= 0.25
            }
            return v.coerceIn(1.0, 6.0)
        }

        return null
    }

    /**
     * Bieżący okres. Decydują wpisy z dziennika: własna ocena zapisana w poprzednim semestrze
     * zachowuje znacznik "aktywny" i przełączała widok na miniony okres.
     */
    fun activePeriod(allGrades: List<StudentGrade>): Int =
        allGrades.firstOrNull { it.isActivePeriod && !it.isLocalEntry }?.periodNumber
            ?: allGrades.firstOrNull { it.isActivePeriod }?.periodNumber
            ?: allGrades.maxOfOrNull { it.periodNumber }
            ?: 1

    /**
     * Grupuje listę ocen po przedmiocie i wylicza średnią ważoną (lub pobiera średnią z API Vulcana).
     */
    fun summarizeBySubject(
        allGrades: List<StudentGrade>,
        periodNumber: Int? = null
    ): List<SubjectGradesSummary> {
        if (allGrades.isEmpty()) return emptyList()

        val targetPeriod = periodNumber ?: activePeriod(allGrades)

        val filtered = allGrades.filter { it.periodNumber == targetPeriod }
        return filtered
            .groupBy { it.subject }
            .map { (subject, items) ->
                val visibleGrades = items.filter { it.value.isNotBlank() }
                val apiAvg = items.firstNotNullOfOrNull { it.apiSubjectAverage?.takeIf { avg -> avg > 0.0 } }
                val proposed = items.firstNotNullOfOrNull { it.proposedGrade?.takeIf { p -> p.isNotBlank() } }
                val finalG = items.firstNotNullOfOrNull { it.finalGrade?.takeIf { f -> f.isNotBlank() } }
                val annualProposed = items.firstNotNullOfOrNull { it.annualProposedGrade?.takeIf { p -> p.isNotBlank() } }
                val annualFinal = items.firstNotNullOfOrNull { it.annualFinalGrade?.takeIf { f -> f.isNotBlank() } }

                val calculatedAvg = apiAvg ?: run {
                    var weightedSum = 0.0
                    var weightTotal = 0.0
                    for (g in visibleGrades) {
                        if (g.isSuperseded) continue
                        val num = g.numericValue ?: continue
                        val w = if (g.weight > 0.0) g.weight else 1.0
                        weightedSum += num * w
                        weightTotal += w
                    }
                    if (weightTotal > 0.0) {
                        ((weightedSum / weightTotal) * 100.0).roundToInt() / 100.0
                    } else {
                        null
                    }
                }

                SubjectGradesSummary(
                    subject = subject,
                    periodNumber = targetPeriod,
                    grades = visibleGrades,
                    average = calculatedAvg,
                    proposedGrade = proposed,
                    finalGrade = finalG,
                    annualProposedGrade = annualProposed,
                    annualFinalGrade = annualFinal
                )
            }
            .sortedBy { it.subject.lowercase() }
    }

    /**
     * Wylicza ogólną średnią ze wszystkich przedmiotów (bez Zachowania).
     */
    fun overallAverage(summaries: List<SubjectGradesSummary>): Double? {
        val valid = summaries
            .filter { !it.subject.equals("Zachowanie", ignoreCase = true) }
            .mapNotNull { summary ->
                summary.finalGrade?.let(::parseNumericGrade)
                    ?: summary.proposedGrade?.let(::parseNumericGrade)
                    ?: summary.average
            }
        if (valid.isEmpty()) return null
        return ((valid.average()) * 100.0).roundToInt() / 100.0
    }

    /**
     * Buduje zestawienie ocen semestralnych (per okres) i rocznych (wraz z proponowanymi)
     * dla wszystkich przedmiotów.
     */
    fun summarizeClassification(allGrades: List<StudentGrade>): List<SubjectClassificationSummary> {
        if (allGrades.isEmpty()) return emptyList()
        val periods = allGrades.map { it.periodNumber }.distinct().sorted()
        return allGrades
            .filter { it.subject.isNotBlank() }
            .groupBy { it.subject }
            .map { (subject, items) ->
                val byPeriod = items.groupBy { it.periodNumber }
                val periodGrades = periods.map { period ->
                    val periodItems = byPeriod[period].orEmpty()
                    PeriodClassificationGrades(
                        periodNumber = period,
                        proposedGrade = periodItems.firstNotNullOfOrNull { it.proposedGrade?.takeIf { p -> p.isNotBlank() } },
                        finalGrade = periodItems.firstNotNullOfOrNull { it.finalGrade?.takeIf { f -> f.isNotBlank() } }
                    )
                }
                val sortedDesc = items.sortedByDescending { it.periodNumber }
                val annualProposed = sortedDesc.firstNotNullOfOrNull { it.annualProposedGrade?.takeIf { p -> p.isNotBlank() } }
                val annualFinal = sortedDesc.firstNotNullOfOrNull { it.annualFinalGrade?.takeIf { f -> f.isNotBlank() } }

                SubjectClassificationSummary(
                    subject = subject,
                    periodGrades = periodGrades,
                    annualProposedGrade = annualProposed,
                    annualFinalGrade = annualFinal
                )
            }
            .sortedWith(
                compareBy<SubjectClassificationSummary> { it.subject.equals("Zachowanie", ignoreCase = true) }
                    .thenBy { it.subject.lowercase() }
            )
    }

    /**
     * Wylicza średnie arytmetyczne z ocen semestralnych i rocznych (oraz proponowanych),
     * z pominięciem Zachowania oraz ocen nieklasyfikowanych/opisowych (np. "zw", "nk").
     */
    fun calculateClassificationAverages(
        summaries: List<SubjectClassificationSummary>
    ): ClassificationAverages {
        val countable = summaries.filter { !it.subject.equals("Zachowanie", ignoreCase = true) }
        val periods = summaries.flatMap { s -> s.periodGrades.map { it.periodNumber } }.distinct().sorted()

        val periodAverages = periods.map { period ->
            val proposed = averageOfGrades(countable.map { it.forPeriod(period)?.proposedGrade })
            val finalG = averageOfGrades(countable.map { it.forPeriod(period)?.finalGrade })
            PeriodClassificationAverage(
                periodNumber = period,
                proposedAverage = proposed.first,
                proposedCount = proposed.second,
                finalAverage = finalG.first,
                finalCount = finalG.second
            )
        }

        val annualProposed = averageOfGrades(countable.map { it.annualProposedGrade })
        val annualFinal = averageOfGrades(countable.map { it.annualFinalGrade })

        return ClassificationAverages(
            periodAverages = periodAverages,
            annualProposedAverage = annualProposed.first,
            annualProposedCount = annualProposed.second,
            annualFinalAverage = annualFinal.first,
            annualFinalCount = annualFinal.second,
            totalCountableSubjects = countable.size
        )
    }

    private fun averageOfGrades(rawGrades: List<String?>): Pair<Double?, Int> {
        val numeric = rawGrades.mapNotNull(::parseNumericGrade)
        if (numeric.isEmpty()) return null to 0
        val avg = ((numeric.average()) * 100.0).roundToInt() / 100.0
        return avg to numeric.size
    }

    /**
     * Oblicza symulowaną średnią ważoną przedmiotu z uwzględnieniem ocen wirtualnych („Co jeśli”).
     */
    fun calculateWeightedAverageWithVirtual(
        existingGrades: List<StudentGrade>,
        virtualGrades: List<VirtualGrade>
    ): Double? {
        var weightedSum = 0.0
        var weightTotal = 0.0
        for (g in existingGrades) {
            if (g.isSuperseded) continue
            val num = g.numericValue ?: continue
            val w = if (g.weight > 0.0) g.weight else 1.0
            weightedSum += num * w
            weightTotal += w
        }
        for (vg in virtualGrades) {
            val num = vg.numericValue ?: continue
            val w = if (vg.weight > 0.0) vg.weight else 1.0
            weightedSum += num * w
            weightTotal += w
        }
        return if (weightTotal > 0.0) {
            ((weightedSum / weightTotal) * 100.0).roundToInt() / 100.0
        } else {
            null
        }
    }
}
