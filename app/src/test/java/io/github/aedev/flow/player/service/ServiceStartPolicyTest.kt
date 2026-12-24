package io.github.aedev.flow.player.service

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * The nightly.40 report showed eight onStartCommand calls for one video: every ask opened a new
 * controller when the previous connection had failed. The policy is what collapses that burst.
 */
class ServiceStartPolicyTest {
    @Test
    fun `the first start goes through`() {
        assertThat(ServiceStartPolicy.shouldStart(connected = false, lastAttemptMs = 0L, nowMs = 5_000L)).isTrue()
    }

    @Test
    fun `a connected controller is not started again`() {
        assertThat(ServiceStartPolicy.shouldStart(connected = true, lastAttemptMs = 0L, nowMs = 5_000L)).isFalse()
    }

    @Test
    fun `a start right after a failed one is skipped`() {
        assertThat(ServiceStartPolicy.shouldStart(connected = false, lastAttemptMs = 5_000L, nowMs = 5_400L)).isFalse()
    }

    @Test
    fun `a start once the gap has passed is allowed`() {
        assertThat(ServiceStartPolicy.shouldStart(connected = false, lastAttemptMs = 5_000L, nowMs = 7_000L)).isTrue()
    }

    @Test
    fun `a burst of asks inside the gap opens one controller`() {
        var last = 1_000L
        var attempts = 0
        for (now in 1_000L..3_800L step 400L) {
            if (ServiceStartPolicy.shouldStart(connected = false, lastAttemptMs = last, nowMs = now)) {
                last = now
                attempts++
            }
        }
        assertThat(attempts).isEqualTo(1)
    }
}
