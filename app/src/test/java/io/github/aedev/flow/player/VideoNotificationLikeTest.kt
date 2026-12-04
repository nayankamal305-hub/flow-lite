package io.github.aedev.flow.player

import android.app.Application
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.R
import io.mockk.mockk
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class VideoNotificationLikeTest {
    private val context = RuntimeEnvironment.getApplication()
    private var likes = 0

    private fun buttons() =
        VideoSessionButtons(
            context = context,
            currentState = { VideoSessionControls.State(false, false, false, 1) },
            onLoop = {},
            onShuffle = {},
            onLike = { likes++ },
            onMediaKey = { false },
        )

    @Test
    fun `the video notification offers a Like button, filled once liked`() {
        val plain = buttons().buttons(VideoSessionControls.State(false, false, false, 1, liked = false))
        val liked = buttons().buttons(VideoSessionControls.State(false, false, false, 1, liked = true))
        assertThat(plain.first().sessionCommand?.customAction).isEqualTo(VideoSessionButtons.LIKE_ACTION)
        assertThat(plain.first().displayName.toString()).isEqualTo(context.getString(R.string.like))
        assertThat(liked.first().displayName.toString()).isEqualTo(context.getString(R.string.unlike))
    }

    @Test
    fun `tapping Like in the notification reaches the like handler`() {
        val b = buttons()
        b.callback.onCustomCommand(
            mockk<MediaSession>(relaxed = true),
            mockk<MediaSession.ControllerInfo>(relaxed = true),
            SessionCommand(VideoSessionButtons.LIKE_ACTION, android.os.Bundle.EMPTY),
            android.os.Bundle.EMPTY,
        )
        assertThat(likes).isEqualTo(1)
    }
}
