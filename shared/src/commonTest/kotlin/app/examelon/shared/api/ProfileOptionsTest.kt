package app.examelon.shared.api

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProfileOptionsTest {
    private val countries = ProfileOptions.countries

    @Test
    fun theListHasEveryCountryOnceAndKeepsTheCodesAlreadyInUse() {
        assertTrue(countries.size > 240, "only ${countries.size} countries")
        assertEquals(countries.size, countries.map { it.code }.toSet().size, "a code is listed twice")
        assertEquals(countries.size, countries.map { it.label }.toSet().size, "a name is listed twice")
        for (code in listOf("BR", "PT", "US", "GB", "CA", "AU", "IE", "NZ", "ES", "MX", "TR", "SA", "AE", "IN", "ZA", "NG", "KE", "UA", "RU")) {
            assertTrue(countries.any { it.code == code }, "$code is gone")
        }
        assertEquals(ProfileOptions.OTHER_COUNTRY, countries.last().code)
    }

    @Test
    fun theServerAcceptsAnyListedCountryAndNothingElse() {
        val base = ProfileRequest("pt", listOf("exam"), ProfileOptions.exams.first().code, 20, null, 1998, "FJ")
        assertEquals(null, ProfileOptions.problem(base, 2026))
        assertEquals("Choose your country from the list.", ProfileOptions.problem(base.copy(country = "XX"), 2026))
    }

    @Test
    fun searchFindsByAnyPartOfTheNameIgnoringCapitalsAndAccents() {
        fun found(q: String) = ProfileOptions.search(countries, q).map { it.code }
        assertEquals(countries, ProfileOptions.search(countries, "  "))
        assertTrue("TR" in found("turkiye"))
        assertTrue("TR" in found("TURKEY"))
        assertTrue("CI" in found("cote d'ivoire"))
        assertTrue("BA" in found("herzegovina"))
        assertEquals(listOf("BR"), found("brazil"))
        assertEquals(emptyList(), found("atlantis"))
    }

    @Test
    fun namesThatStartWithTheTextComeBeforeThoseThatOnlyContainIt() {
        val found = ProfileOptions.search(countries, "ni").map { it.label }
        assertTrue(found.indexOf("Niger") in 0 until found.indexOf("Benin"), "starts-with first: $found")
        assertTrue(found.first().startsWith("Ni"))
    }
}
