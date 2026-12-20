package pl.zse.bydgoszcz.elektron.presentation.common

import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zse.bydgoszcz.elektron.domain.model.SubjectStyle

class PersonalizationTest {
    @Test
    fun journalShowsAliasOnlyForMatchingSubject() {
        val personal = Personalization(mapOf("Matematyka" to SubjectStyle("Matma")))
        assertEquals("Matma", personal.journalSubjectName("matematyka"))
        assertEquals("Matematyka rozszerzona", personal.journalSubjectName("Matematyka rozszerzona"))
    }

    @Test
    fun exactSpellingWinsAndAmbiguousNamesKeepTheirSourceLabel() {
        val personal = Personalization(mapOf("WF" to SubjectStyle("Sport"), "wf" to SubjectStyle("Basen")))
        assertEquals("Sport", personal.journalSubjectName("WF"))
        assertEquals("Wf", personal.journalSubjectName("Wf"))
    }
}
