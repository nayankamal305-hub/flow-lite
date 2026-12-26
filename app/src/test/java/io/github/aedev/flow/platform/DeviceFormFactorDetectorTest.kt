package io.github.aedev.flow.platform

import android.app.Application
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Which interface a device gets: the TV one on a television, the phone one everywhere else, and the
 * user's own choice over both.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DeviceFormFactorDetectorTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    private fun uiMode(): UiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager

    @Test
    fun `a phone stays a phone`() {
        assertThat(DeviceFormFactorDetector.detect(context)).isEqualTo(DeviceFormFactor.MOBILE)
    }

    @Test
    fun `a television is a TV`() {
        shadowOf(uiMode()).setCurrentModeType(Configuration.UI_MODE_TYPE_TELEVISION)

        assertThat(DeviceFormFactorDetector.detect(context)).isEqualTo(DeviceFormFactor.TV)
    }

    @Test
    fun `a desk or car dock is not a TV`() {
        shadowOf(uiMode()).setCurrentModeType(Configuration.UI_MODE_TYPE_DESK)
        assertThat(DeviceFormFactorDetector.detect(context)).isEqualTo(DeviceFormFactor.MOBILE)

        shadowOf(uiMode()).setCurrentModeType(Configuration.UI_MODE_TYPE_CAR)
        assertThat(DeviceFormFactorDetector.detect(context)).isEqualTo(DeviceFormFactor.MOBILE)
    }

    @Test
    fun `a leanback device is a TV even when its ui mode says nothing`() {
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_LEANBACK, true)

        assertThat(DeviceFormFactorDetector.detect(context)).isEqualTo(DeviceFormFactor.TV)
    }

    @Test
    fun `the interface setting wins over what the device reports`() {
        assertThat(AppUiMode.AUTOMATIC.resolve(DeviceFormFactor.TV)).isEqualTo(AppUiRoot.TV)
        assertThat(AppUiMode.AUTOMATIC.resolve(DeviceFormFactor.MOBILE)).isEqualTo(AppUiRoot.MOBILE)
        assertThat(AppUiMode.MOBILE.resolve(DeviceFormFactor.TV)).isEqualTo(AppUiRoot.MOBILE)
        assertThat(AppUiMode.TV.resolve(DeviceFormFactor.MOBILE)).isEqualTo(AppUiRoot.TV)
    }

    @Test
    fun `a stored override that no longer exists falls back to automatic`() {
        assertThat(AppUiMode.fromStorage("TV")).isEqualTo(AppUiMode.TV)
        assertThat(AppUiMode.fromStorage(null)).isEqualTo(AppUiMode.AUTOMATIC)
        assertThat(AppUiMode.fromStorage("TABLET")).isEqualTo(AppUiMode.AUTOMATIC)
    }
}
