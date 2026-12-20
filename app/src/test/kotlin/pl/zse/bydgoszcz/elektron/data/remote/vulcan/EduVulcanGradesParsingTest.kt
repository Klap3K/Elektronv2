package pl.zse.bydgoszcz.elektron.data.remote.vulcan

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EduVulcanGradesParsingTest {

    private val client = VulcanApiClient(OkHttpClient())

    @Test
    fun rejectIncompleteGradeResponsesButAcceptEmptyList() {
        fun parse(body: String) = client.parseEduVulcanGradesJson(body, "1", 1, true, 0, requireComplete = true)
        assertTrue(parse("[]").isEmpty())
        for (body in listOf(
            "", "[", "{}", """{"oceny":null}""", "[null]", "[{}]",
            """[{"przedmiot":"Chemia","ocenaRoczna":"5"},false]""",
            """[{"przedmiot":"Chemia","kolumny":[{"oceny":[null]}]}]""",
            """[{"przedmiot":"Chemia","OcenyCzastkowe":[{}]}]""",
            """[{"przedmiot":"Chemia","OcenyCzastkowe":"błąd"}]"""
        )) {
            assertTrue(runCatching { parse(body) }.exceptionOrNull() is java.io.IOException)
        }
    }

    @Test
    fun wrappedClassificationAcceptsAlternativeKeysAfterNullAndRespectsHiddenAverage() {
        val body = """{"Data":{
            "Ustawienia":{"IsSredniaAndPunkty":false},
            "OcenyPrzedmioty":[{"PrzedmiotNazwa":"Fizyka","Srednia":"3,5",
                "ocenaOkresowa":null,"ocenaKoncowa":"4",
                "ocenaRoczna":null,"OcenaRoczna":"5"}]
        }}"""
        val grade = client.parseEduVulcanGradesJson(body, "p2", 2, true, 0).single()
        assertEquals("4", grade.finalGrade)
        assertEquals("5", grade.annualFinalGrade)
        assertEquals(null, grade.apiSubjectAverage)
    }

    @Test
    fun nullFieldsDoNotMaskLegacyGradeAndClassification() {
        val body = """[{"przedmiot":"Chemia","ocenaOkresowa":null,"ocenaKoncowa":"5",
            "OcenyCzastkowe":[{"Wpis":null,"wpis":"4+"}]}]"""
        val grade = client.parseEduVulcanGradesJson(body, "p1", 1, true, 0).single()
        assertEquals("4+", grade.value)
        assertEquals("5", grade.finalGrade)
    }

    @Test
    fun gradeWeightsSupportCommaAndIgnoreNonFiniteValues() {
        val body = """[{"przedmiot":"Chemia","kolumny":[{"waga":"2,5","oceny":[
            {"wpis":"5","waga":"Infinity"},{"wpis":"4","waga":"1,5"}]}]}]"""
        val grades = client.parseEduVulcanGradesJson(body, "p1", 1, true, 0, requireComplete = true)
        assertEquals(listOf(2.5, 1.5), grades.map { it.weight })
    }

    @Test
    fun parseStandardFormatWithColumns() {
        val json = """
            {
                "ustawienia": { "isSredniaAndPunkty": true },
                "ocenyPrzedmioty": [
                    {
                        "przedmiotNazwa": "Matematyka",
                        "srednia": "4.50",
                        "proponowanaOcenaOkresowa": "5",
                        "ocenaOkresowa": "5",
                        "kolumnyOcenyCzastkowe": [
                            {
                                "idKolumny": "101",
                                "kategoriaKolumny": "Sprawdzian",
                                "nazwaKolumny": "Pochodne",
                                "waga": 3.0,
                                "oceny": [
                                    {
                                        "wpis": "5+",
                                        "dataOceny": "2026-10-15",
                                        "waga": 3.0,
                                        "nauczycielImieNazwisko": "Jan Kowalski",
                                        "idOcenaPoprawiona": null
                                    }
                                ]
                            }
                        ]
                    }
                ]
            }
        """.trimIndent()

        val grades = client.parseEduVulcanGradesJson(
            jsonStr = json,
            periodId = "p1",
            periodNumber = 1,
            isActivePeriod = true,
            nowSeconds = 1700000000L
        )

        assertEquals(1, grades.size)
        val g = grades[0]
        assertEquals("Matematyka", g.subject)
        assertEquals("5+", g.value)
        assertEquals(3.0, g.weight, 0.001)
        assertEquals("Sprawdzian", g.category)
        assertEquals("Pochodne", g.description)
        assertEquals("Jan Kowalski", g.teacher)
        assertEquals("15.10.2026", g.dateText)
        assertEquals(4.5, g.apiSubjectAverage ?: 0.0, 0.001)
        assertEquals("5", g.proposedGrade)
        assertEquals("5", g.finalGrade)
        assertEquals(false, g.isSuperseded)
    }

    @Test
    fun parsePascalCaseAndWrappedDataFormat() {
        val json = """
            {
                "Data": {
                    "Oceny": [
                        {
                            "PrzedmiotNazwa": "Fizyka",
                            "Srednia": "3,75",
                            "ProponowanaOcenaOkresowa": "4",
                            "OcenaOkresowa": "4",
                            "KolumnyOcenyCzastkowe": [
                                {
                                    "IdKolumny": "202",
                                    "KategoriaKolumny": "Kartkówka",
                                    "NazwaKolumny": "Dynamika",
                                    "Waga": 2.0,
                                    "Oceny": [
                                        {
                                            "Wpis": "4-",
                                            "DataOceny": "2026-10-16",
                                            "Waga": 2.0,
                                            "NauczycielImieNazwisko": "Adam Nowak",
                                            "IdOcenaPoprawiona": "999"
                                        }
                                    ]
                                }
                            ]
                        }
                    ]
                }
            }
        """.trimIndent()

        val grades = client.parseEduVulcanGradesJson(
            jsonStr = json,
            periodId = "p1",
            periodNumber = 1,
            isActivePeriod = true,
            nowSeconds = 1700000000L
        )

        assertEquals(1, grades.size)
        val g = grades[0]
        assertEquals("Fizyka", g.subject)
        assertEquals("4-", g.value)
        assertEquals(2.0, g.weight, 0.001)
        assertEquals("Kartkówka", g.category)
        assertEquals("Dynamika", g.description)
        assertEquals("Adam Nowak", g.teacher)
        assertEquals("16.10.2026", g.dateText)
        assertEquals(3.75, g.apiSubjectAverage ?: 0.0, 0.001)
        assertEquals(true, g.isSuperseded)
    }

    @Test
    fun parseDirectJsonArrayFormat() {
        val json = """
            [
                {
                    "przedmiot": "Informatyka",
                    "srednia": "5.00",
                    "kolumnyOcenyCzastkowe": [
                        {
                            "idKolumny": "301",
                            "kategoriaKolumny": "Projekt",
                            "nazwaKolumny": "Android App",
                            "waga": 4.0,
                            "oceny": [
                                {
                                    "wpis": "6",
                                    "data": "2026-10-17",
                                    "nauczyciel": "Piotr Wiśniewski"
                                }
                            ]
                        }
                    ]
                }
            ]
        """.trimIndent()

        val grades = client.parseEduVulcanGradesJson(
            jsonStr = json,
            periodId = "p2",
            periodNumber = 2,
            isActivePeriod = true,
            nowSeconds = 1700000000L
        )

        assertEquals(1, grades.size)
        val g = grades[0]
        assertEquals("Informatyka", g.subject)
        assertEquals("6", g.value)
        assertEquals(4.0, g.weight, 0.001)
        assertEquals("Projekt", g.category)
        assertEquals("Android App", g.description)
        assertEquals("Piotr Wiśniewski", g.teacher)
        assertEquals("17.10.2026", g.dateText)
    }

    @Test
    fun parseSubjectWithoutPartialGradesCreatesSummaryEntry() {
        val json = """
            {
                "ocenyPrzedmioty": [
                    {
                        "przedmiotNazwa": "Historia",
                        "srednia": "4.20",
                        "proponowanaOcenaOkresowa": "4",
                        "ocenaOkresowa": "4"
                    }
                ]
            }
        """.trimIndent()

        val grades = client.parseEduVulcanGradesJson(
            jsonStr = json,
            periodId = "p1",
            periodNumber = 1,
            isActivePeriod = true,
            nowSeconds = 1700000000L
        )

        assertEquals(1, grades.size)
        val g = grades[0]
        assertEquals("Historia", g.subject)
        assertEquals("", g.value)
        assertEquals(4.2, g.apiSubjectAverage ?: 0.0, 0.001)
        assertEquals("4", g.proposedGrade)
        assertEquals("4", g.finalGrade)
    }

    @Test
    fun parseSubjectSeparatesSemesterAndAnnualClassificationGrades() {
        val json = """
            {
                "ocenyPrzedmioty": [
                    {
                        "przedmiotNazwa": "Matematyka",
                        "proponowanaOcenaOkresowa": "4+",
                        "ocenaOkresowa": "5",
                        "proponowanaOcenaRoczna": "4",
                        "ocenaRoczna": "5"
                    }
                ]
            }
        """.trimIndent()

        val grades = client.parseEduVulcanGradesJson(
            jsonStr = json,
            periodId = "p2",
            periodNumber = 2,
            isActivePeriod = true,
            nowSeconds = 1700000000L
        )

        assertEquals(1, grades.size)
        val g = grades[0]
        assertEquals("4+", g.proposedGrade)
        assertEquals("5", g.finalGrade)
        assertEquals("4", g.annualProposedGrade)
        assertEquals("5", g.annualFinalGrade)
    }

    @Test
    fun parseContextJsonSupportsVariedIdDziennikKeys() {
        val contextJson = """
            {
                "uczniowie": [
                    {
                        "key": "test_key",
                        "uczen": "Jan Kowalski",
                        "IdDziennik": 12345,
                        "jednostka": "ZSE Bydgoszcz",
                        "oddzial": "4TP"
                    }
                ]
            }
        """.trimIndent()

        val sessionRes = EduVulcanWebAuthenticator.parseContextJson(
            domain = "eduvulcan.pl",
            symbol = "bydgoszcz",
            contextJson = contextJson,
            loginUsername = "user",
            loginPassword = "password"
        )

        assertTrue(sessionRes.isSuccess)
        val session = sessionRes.getOrThrow()
        assertEquals(12345, session.idDziennik)
        assertEquals("Jan Kowalski", session.pupilName)
    }
}
