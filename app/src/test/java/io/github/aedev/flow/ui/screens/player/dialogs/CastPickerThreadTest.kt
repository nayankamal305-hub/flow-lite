package io.github.aedev.flow.ui.screens.player.dialogs

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File

/**
 * The cast picker registers its cast sources on an IO dispatcher, and ExoPlayer may only be read on
 * the thread that built it. Reading the duration inside that block crashed the app with "Player is
 * accessed on the wrong thread" the moment a cast device was picked (nightly.40), so every player
 * read stays on the main thread and only plain values cross into the IO block.
 */
class CastPickerThreadTest {
    private val source =
        File("src/main/java/io/github/aedev/flow/ui/screens/player/dialogs/PlayerDialogsContainer.kt")

    private val playerReads =
        listOf(
            "getDuration(",
            "getCurrentPosition(",
            "getPlayer()",
            "getCastVideoStreams(",
            "getCastAudioStreams(",
            ".duration",
            ".currentPosition",
        )

    /** The bodies of every `withContext(Dispatchers.IO) { ... }` in [text]. */
    private fun ioBlocks(text: String): List<String> {
        val blocks = mutableListOf<String>()
        var index = text.indexOf("withContext(Dispatchers.IO)")
        while (index >= 0) {
            val open = text.indexOf('{', index)
            if (open < 0) break
            var depth = 0
            var end = text.length - 1
            for (i in open until text.length) {
                when (text[i]) {
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) {
                            end = i
                            break
                        }
                    }
                }
            }
            blocks += text.substring(open, minOf(end + 1, text.length))
            index = text.indexOf("withContext(Dispatchers.IO)", end)
        }
        return blocks
    }

    @Test
    fun `the picker still hands the player's duration to the cast source`() {
        assertThat(source.readText()).contains("playerManager.getDuration()")
    }

    @Test
    fun `no player read happens on the io dispatcher`() {
        val blocks = ioBlocks(source.readText())
        assertThat(blocks).isNotEmpty()
        val offenders = blocks.filter { block -> playerReads.any { block.contains(it) } }
        assertThat(offenders).isEmpty()
    }
}
