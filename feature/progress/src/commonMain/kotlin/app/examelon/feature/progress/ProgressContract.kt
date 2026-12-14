package app.examelon.feature.progress

import app.examelon.shared.api.ProgressResponse

/** What the screens show about the learner's level. [progress] is `null` until the server has answered. */
data class ProgressState(
    val progress: ProgressResponse? = null,
    val loading: Boolean = false,
    val failed: Boolean = false,
) {
    /** True while the first answer is still on its way: Home waits instead of showing the placement card to someone who took it. */
    val waiting: Boolean get() = progress == null && !failed
}

sealed interface ProgressIntent {
    /** Ask the server (after signing in, after a test, when a screen opens, from "Try again"). */
    data object Load : ProgressIntent

    /** Forget it (after signing out). */
    data object Clear : ProgressIntent
}
