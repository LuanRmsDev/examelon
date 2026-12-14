package app.examelon.domain.billing

/**
 * Buying Premium inside the app. The real one wraps RevenueCat's SDK (Google Play, the App Store and Stripe on the web) and
 * needs the owner's accounts, products and keys first (`docs/engineering/payments.md`), so for now nothing can be bought and
 * [available] is false. The server decides who is Premium, from the payment provider's webhook; this only starts a purchase.
 */
interface Purchases {
    val available: Boolean
}

/** Used until the payment provider is set up: the paywall explains what Premium is and says it is not open yet. */
object NoPurchases : Purchases {
    override val available: Boolean = false
}
