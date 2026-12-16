package app.examelon.screens

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DeletePhraseTest {
    @Test
    fun onlyThePhraseConfirmsAndCaseAndSpacesDoNotMatter() {
        assertTrue(matchesDeletePhrase("delete my account"))
        assertTrue(matchesDeletePhrase("  Delete My Account "))
        assertFalse(matchesDeletePhrase(""))
        assertFalse(matchesDeletePhrase("delete"))
        assertFalse(matchesDeletePhrase("delete my accounts"))
    }
}
