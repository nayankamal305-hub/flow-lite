package io.github.aedev.flow.ui.screens.home

/**
 * What Home does with the channels the viewer follows. With subscriptions on Home they are fetched
 * and ranked up ([boosted]); with it off none are fetched or boosted, and every one is [hidden].
 */
internal data class HomeSubscriptionScope(
    val boosted: Set<String>,
    val hidden: Set<String>,
) {
    companion object {
        /**
         * [of], but a followed channel the viewer has never watched is kept out of Home altogether:
         * only followed channels with at least one video in the watch history are boosted. With no
         * watch history yet nothing is hidden, so a new install still shows its subscriptions.
         */
        fun ofWatched(
            subscriptions: Set<String>,
            watchedChannels: Set<String>,
            showOnHome: Boolean,
        ): HomeSubscriptionScope {
            if (!showOnHome || watchedChannels.isEmpty()) return of(subscriptions, showOnHome)
            val watched = subscriptions.filterTo(HashSet()) { it in watchedChannels }
            return HomeSubscriptionScope(boosted = watched, hidden = subscriptions - watched)
        }

        fun of(
            subscriptions: Set<String>,
            showOnHome: Boolean,
        ): HomeSubscriptionScope =
            if (showOnHome) {
                HomeSubscriptionScope(boosted = subscriptions, hidden = emptySet())
            } else {
                HomeSubscriptionScope(boosted = emptySet(), hidden = subscriptions)
            }
    }
}
