package app.examelon.core.ads

import app.examelon.core.storage.KeyValueStore

private const val DAY_MS = 86_400_000L

/**
 * What the app has already shown, so the policy can keep to its limits: counts and times per placement for this session,
 * and a per-day count kept on the device across launches. Nothing here leaves the device and it holds no learner content.
 */
class AdHistory(private val store: KeyValueStore, private val now: () -> Long) {
    private val shown = mutableMapOf<AdPlacement, Int>()
    private val last = mutableMapOf<AdPlacement, Long>()

    /** Exercises and tests the learner finished since the app opened. Interstitials wait for some of them. */
    var actionsThisSession: Int = 0
        private set

    fun shownThisSession(placement: AdPlacement): Int = shown[placement] ?: 0

    fun lastShownAt(placement: AdPlacement): Long? = last[placement]

    fun shownToday(placement: AdPlacement): Int {
        val saved = store.getString(key(placement))?.split(":") ?: return 0
        val day = saved.getOrNull(0)?.toLongOrNull() ?: return 0
        val count = saved.getOrNull(1)?.toIntOrNull() ?: return 0
        return if (day == today()) count else 0
    }

    fun recordShown(placement: AdPlacement) {
        val todays = shownToday(placement) + 1
        shown[placement] = shownThisSession(placement) + 1
        last[placement] = now()
        store.putString(key(placement), "${today()}:$todays")
    }

    fun recordAction() {
        actionsThisSession++
    }

    private fun today() = now() / DAY_MS
    private fun key(placement: AdPlacement) = "ads.daily.${placement.name}"
}
