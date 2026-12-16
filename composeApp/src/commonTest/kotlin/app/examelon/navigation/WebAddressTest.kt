
package app.examelon.navigation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WebAddressTest {
    @Test
    fun anAddressOpensItsScreen() {
        assertEquals(ListenRepeatRoute, routeForAddress("#/listen-repeat"))
        assertEquals(TestsRoute, routeForAddress("#/tests"))
        assertEquals(ListeningRoute(), routeForAddress("#/listening"))
        assertEquals(PracticeSettingsRoute, routeForAddress("#/practice-settings"))
        assertEquals(AccountRoute, routeForAddress("#/account"))
        assertEquals(SpeakingRoute, routeForAddress("#/speaking"))
        assertEquals(SpeakingHistoryRoute, routeForAddress("#/speaking-history"))
    }

    @Test
    fun spellingAroundTheNameDoesNotMatter() {
        assertEquals(ProfileRoute, routeForAddress("#/Profile/"))
        assertEquals(ProfileRoute, routeForAddress("#profile"))
        assertEquals(ProfileRoute, routeForAddress("#/profile?x=1"))
    }

    @Test
    fun anythingElseOpensNothing() {
        assertNull(routeForAddress(""))
        assertNull(routeForAddress("#/"))
        assertNull(routeForAddress("#/coming-soon"))
        assertNull(routeForAddress("#app.examelon.navigation.ListenRepeatRoute"))
        assertNull(routeForAddress("#/admin"))
    }
}
