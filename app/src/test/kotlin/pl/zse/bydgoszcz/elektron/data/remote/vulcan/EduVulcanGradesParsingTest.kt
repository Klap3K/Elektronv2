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
        fun parse(body: String) = client.parseEduVulcanGradesJson(body, "1", 1, true, 0)
        assertTrue(parse("[]").isEmpty())
        for (body in listOf("", "[", "{}", """{"oceny":null}""")) {
            assertTrue(runCatching { parse(body) }.exceptionOrNull() is java.io.IOException)
        }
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
