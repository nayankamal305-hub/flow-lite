package io.github.aedev.flow

import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The TV launcher entry: a TV lists an app from its LEANBACK_LAUNCHER filter and shows its banner.
 * Without either, Flow installs on a TV and never appears in the app row.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TvLauncherEntryTest {
    private val context = RuntimeEnvironment.getApplication()

    private fun launchers(category: String): List<ActivityInfo> =
        context.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), 0)
            .map { it.activityInfo }

    /** An entry opens Flow whether it is the activity itself or an icon alias for it. */
    private fun ActivityInfo.opensMain(): Boolean =
        name == MainActivity::class.java.name || targetActivity == MainActivity::class.java.name

    @Test
    fun `a TV lists Flow, with the banner the launcher shows`() {
        val entry = launchers(Intent.CATEGORY_LEANBACK_LAUNCHER).firstOrNull { it.name == TvActivity::class.java.name }

        assertThat(entry).isNotNull()
        assertThat(entry!!.exported).isTrue()
        assertThat(entry.banner).isNotEqualTo(0)
        assertThat(context.resources.getResourceEntryName(entry.banner)).isEqualTo("tv_banner")
    }

    @Test
    fun `the phone keeps its own launcher entry`() {
        val phone = launchers(Intent.CATEGORY_LAUNCHER)

        assertThat(phone).isNotEmpty()
        assertThat(phone.all { it.opensMain() }).isTrue()
    }
}
