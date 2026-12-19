package pl.zse.bydgoszcz.elektron.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClassificationGradesTest {

    @Test
    fun summarizeClassification_groupsPeriodsAndAnnualGradesExcludingZachowanieFromAverage() {
        val grades = listOf(
            StudentGrade(
                id = "1",
                subject = "Matematyka",
                value = "5",
                periodNumber = 1,
                proposedGrade = "4+",
                finalGrade = "5"
            ),
            StudentGrade(
                id = "2",
                subject = "Matematyka",
                value = "4",
                periodNumber = 2,
                proposedGrade = "4",
                finalGrade = "4",
                annualProposedGrade = "4+",
                annualFinalGrade = "5"
            ),
            StudentGrade(
                id = "3",
                subject = "Fizyka",
                value = "3",
                periodNumber = 1,
                proposedGrade = "3",
                finalGrade = "3"
            ),
            StudentGrade(
                id = "4",
                subject = "Fizyka",
                value = "4",
                periodNumber = 2,
                proposedGrade = "3+",
                finalGrade = "4",
                annualProposedGrade = "3+",
                annualFinalGrade = "4"
            ),
            StudentGrade(
                id = "5",
                subject = "Zachowanie",
                value = "",
                periodNumber = 2,
                proposedGrade = "bardzo dobry",
                finalGrade = "bardzo dobry",
                annualProposedGrade = "celujący",
                annualFinalGrade = "celujący"
            )
        )

        val summaries = GradeCalculator.summarizeClassification(grades)
        assertEquals(listOf("Fizyka", "Matematyka", "Zachowanie"), summaries.map { it.subject })

        val math = summaries.first { it.subject == "Matematyka" }
        assertEquals("4+", math.forPeriod(1)?.proposedGrade)
        assertEquals("5", math.forPeriod(1)?.finalGrade)
        assertEquals("4", math.forPeriod(2)?.proposedGrade)
        assertEquals("4", math.forPeriod(2)?.finalGrade)
        assertEquals("4+", math.annualProposedGrade)
        assertEquals("5", math.annualFinalGrade)

        val averages = GradeCalculator.calculateClassificationAverages(summaries)
        assertEquals(2, averages.totalCountableSubjects)

        val p1 = averages.periodAverages.first { it.periodNumber == 1 }
        // (4.5 + 3.0) / 2 = 3.75; (5.0 + 3.0) / 2 = 4.00
        assertEquals(3.75, p1.proposedAverage!!, 0.001)
        assertEquals(2, p1.proposedCount)
        assertEquals(4.0, p1.finalAverage!!, 0.001)
        assertEquals(2, p1.finalCount)

        val p2 = averages.periodAverages.first { it.periodNumber == 2 }
        // (4.0 + 3.5) / 2 = 3.75; (4.0 + 4.0) / 2 = 4.00
        assertEquals(3.75, p2.proposedAverage!!, 0.001)
        assertEquals(4.0, p2.finalAverage!!, 0.001)

        // Annual: proposed (4.5 + 3.5) / 2 = 4.00; final (5.0 + 4.0) / 2 = 4.50
        assertEquals(4.0, averages.annualProposedAverage!!, 0.001)
        assertEquals(2, averages.annualProposedCount)
        assertEquals(4.5, averages.annualFinalAverage!!, 0.001)
        assertEquals(2, averages.annualFinalCount)
    }

    @Test
    fun calculateClassificationAverages_ignoresNonNumericGradesAndEmptyInput() {
        val emptyAverages = GradeCalculator.calculateClassificationAverages(emptyList())
        assertNull(emptyAverages.annualFinalAverage)
        assertNull(emptyAverages.annualProposedAverage)
        assertEquals(0, emptyAverages.totalCountableSubjects)

        val summaries = GradeCalculator.summarizeClassification(
            listOf(
                StudentGrade(
                    id = "1",
                    subject = "WF",
                    value = "",
                    periodNumber = 2,
                    proposedGrade = "zw",
                    finalGrade = "zw",
                    annualProposedGrade = "zw",
                    annualFinalGrade = "zw"
                ),
                StudentGrade(
                    id = "2",
                    subject = "Język polski",
                    value = "",
                    periodNumber = 2,
                    proposedGrade = "4",
                    finalGrade = "4",
                    annualProposedGrade = "4",
                    annualFinalGrade = "5"
                )
            )
        )
        val averages = GradeCalculator.calculateClassificationAverages(summaries)
        assertEquals(4.0, averages.annualProposedAverage!!, 0.001)
        assertEquals(1, averages.annualProposedCount)
        assertEquals(5.0, averages.annualFinalAverage!!, 0.001)
        assertEquals(1, averages.annualFinalCount)
    }
}
