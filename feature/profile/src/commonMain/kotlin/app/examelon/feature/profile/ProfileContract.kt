package app.examelon.feature.profile

import app.examelon.shared.api.ProfileRequest
import app.examelon.shared.api.ProfileResponse

/**
 * What the app knows about the learner's own answers. [profile] is null until the server has answered; [ProfileResponse.completed]
 * is false for a learner who has not answered yet, and the app then asks the questions before showing anything else.
 */
data class ProfileState(
    val profile: ProfileResponse? = null,
    val loading: Boolean = false,
    /** The first load failed, so nothing is known: the app shows a "Try again" screen. */
    val failed: Boolean = false,
    /** Why the first load failed, in words for the learner, so the screen can say more than "try again". */
    val failure: String? = null,
    /** The server no longer accepts this sign-in: the app signs out so the learner can sign in again instead of retrying for ever. */
    val sessionEnded: Boolean = false,
    val saving: Boolean = false,
    /** Why the last save did not go through, in words for the learner. */
    val saveError: String? = null,
) {
    /** The answers are known and the learner has not given them yet. */
    val needsOnboarding: Boolean get() = profile?.completed == false
}

sealed interface ProfileIntent {
    /** Ask the server (after signing in, and from "Try again"). */
    data object Load : ProfileIntent

    /** Forget everything (after signing out), so one account's answers are never shown to the next. */
    data object Clear : ProfileIntent

    data class Save(val request: ProfileRequest) : ProfileIntent
}
