package io.github.aedev.flow.ui.screens.settings.index

import io.github.aedev.flow.R
import io.github.aedev.flow.ui.components.music.section.MusicHomeShelf
import io.github.aedev.flow.ui.components.settings.SettingEntry
import io.github.aedev.flow.ui.components.settings.SettingsDestination

internal object MusicHomeIndex {
    private val entries: Map<MusicHomeShelf, SettingEntry> =
        MusicHomeShelf.entries.associateWith { shelf ->
            SettingEntry(
                key = "music_home.${shelf.name.lowercase()}",
                title = shelf.labelRes,
                section = R.string.settings_music_home_sections,
                destination = SettingsDestination.MUSIC_HOME,
            )
        }

    fun entry(shelf: MusicHomeShelf): SettingEntry = entries.getValue(shelf)

    private val languageTitles =
        mapOf(
            "hi" to R.string.settings_music_lang_hi,
            "pa" to R.string.settings_music_lang_pa,
            "bho" to R.string.settings_music_lang_bho,
            "mr" to R.string.settings_music_lang_mr,
            "gu" to R.string.settings_music_lang_gu,
            "bn" to R.string.settings_music_lang_bn,
            "ta" to R.string.settings_music_lang_ta,
            "te" to R.string.settings_music_lang_te,
            "ml" to R.string.settings_music_lang_ml,
            "kn" to R.string.settings_music_lang_kn,
        )

    /** One switch per song language; the ones turned on are the only languages music recommendations show. */
    val languages: List<Pair<String, SettingEntry>> =
        languageTitles.map { (code, title) ->
            code to
                SettingEntry(
                    key = "music_home.language.$code",
                    title = title,
                    summary = R.string.settings_music_lang_summary,
                    section = R.string.settings_music_languages_header,
                    destination = SettingsDestination.MUSIC_HOME,
                )
        }

    val all: List<SettingEntry> = MusicHomeShelf.entries.map(::entry) + languages.map { it.second }
}
