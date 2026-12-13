package app.examelon.ads

/**
 * What the learner's plan allows. Premium membership will implement this; until then nobody is premium.
 * It will move into its own feature package when that feature is built.
 */
interface Entitlements {
    /** True when the learner's plan removes every ad. */
    val adFree: Boolean
}

object NoEntitlements : Entitlements {
    override val adFree: Boolean = false
}
