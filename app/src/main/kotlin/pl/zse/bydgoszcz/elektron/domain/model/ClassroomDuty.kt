package pl.zse.bydgoszcz.elektron.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Informacja o dyżurze klasowym ucznia.
 */
data class ClassroomDuty(
    val studentNumber: Int?,
    val classSize: Int,
    val currentDutyNumber1: Int,
    val currentDutyNumber2: Int,
    val isDutyToday: Boolean,
    val isDutyThisWeek: Boolean,
    val daysUntilDuty: Int?,
    val duties: List<String> = DEFAULT_DUTIES
) {
    companion object {
        val DEFAULT_DUTIES = listOf(
            "Przygotowanie i starcie tablicy przed lekcją",
            "Przewietrzenie sali podczas przerw",
            "Zgłoszenie nieobecności nauczycielowi w razie potrzeby",
            "Dbanie o porządek w klasie i sprawdzenie czystości po zakończeniu zajęć"
        )

        /**
         * Oblicza stan dyżuru dla podanej daty [date], numeru ucznia [studentNumber] i liczebności klasy [classSize].
         */
        fun calculate(date: LocalDate, studentNumber: Int?, classSize: Int = 30): ClassroomDuty {
            val safeClassSize = classSize.coerceAtLeast(1)
            // Wyznacz początek roku szkolnego dla daty
            val schoolYearStartYear = if (date.monthValue < 9) date.year - 1 else date.year
            val schoolStartMonday = LocalDate.of(schoolYearStartYear, 9, 1)
                .with(DayOfWeek.MONDAY)

            val currentMonday = date.with(DayOfWeek.MONDAY)
            val weekIndex = ChronoUnit.WEEKS.between(schoolStartMonday, currentMonday).coerceAtLeast(0)

            // Dwoje uczniów na tydzień
            val duty1 = ((weekIndex * 2) % safeClassSize).toInt() + 1
            val duty2 = ((weekIndex * 2 + 1) % safeClassSize).toInt() + 1

            val isSchoolDay = date.dayOfWeek != DayOfWeek.SATURDAY && date.dayOfWeek != DayOfWeek.SUNDAY
            val isDutyThisWeek = studentNumber != null && (studentNumber == duty1 || studentNumber == duty2)
            val isDutyToday = isDutyThisWeek && isSchoolDay

            val daysUntilDuty = if (studentNumber == null || studentNumber !in 1..safeClassSize) {
                null
            } else if (isDutyToday) {
                0
            } else if (isDutyThisWeek) {
                if (date.dayOfWeek == DayOfWeek.SATURDAY) 2 else 1
            } else {
                val weeksDiff = (1..safeClassSize).firstOrNull { w ->
                    val idx = weekIndex + w
                    val d1 = ((idx * 2) % safeClassSize).toInt() + 1
                    val d2 = ((idx * 2 + 1) % safeClassSize).toInt() + 1
                    studentNumber == d1 || studentNumber == d2
                }
                weeksDiff?.let { w ->
                    ChronoUnit.DAYS.between(date, currentMonday.plusWeeks(w.toLong())).toInt().coerceAtLeast(1)
                }
            }

            return ClassroomDuty(
                studentNumber = studentNumber,
                classSize = safeClassSize,
                currentDutyNumber1 = duty1,
                currentDutyNumber2 = duty2,
                isDutyToday = isDutyToday,
                isDutyThisWeek = isDutyThisWeek,
                daysUntilDuty = daysUntilDuty,
                duties = DEFAULT_DUTIES
            )
        }
    }
}
