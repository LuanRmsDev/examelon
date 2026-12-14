package app.examelon.core.ads

/**
 * What the learner's plan allows, as the ads need to know it. The server decides the plan; `plan/ServerEntitlements` implements this from its answer.
 */
interface Entitlements {
    /** True when the learner's plan removes every ad. */
    val adFree: Boolean

    /** False until the plan is known. No ad is shown, and no ad SDK starts, before that. */
    val known: Boolean get() = true
}
