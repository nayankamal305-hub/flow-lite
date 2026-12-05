package io.github.aedev.flow.ui.screens.home

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HomeSubscriptionScopeWatchedTest {
    private val subs = setOf("a", "b", "c")

    @Test
    fun `followed channels never watched are hidden`() {
        val scope = HomeSubscriptionScope.ofWatched(subs, watchedChannels = setOf("a", "x"), showOnHome = true)
        assertThat(scope.boosted).containsExactly("a")
        assertThat(scope.hidden).containsExactly("b", "c")
    }

    @Test
    fun `no watch history hides nothing`() {
        val scope = HomeSubscriptionScope.ofWatched(subs, emptySet(), showOnHome = true)
        assertThat(scope.boosted).isEqualTo(subs)
        assertThat(scope.hidden).isEmpty()
    }

    @Test
    fun `subscriptions turned off on Home still hide all`() {
        val scope = HomeSubscriptionScope.ofWatched(subs, setOf("a"), showOnHome = false)
        assertThat(scope.hidden).isEqualTo(subs)
        assertThat(scope.boosted).isEmpty()
    }
}
