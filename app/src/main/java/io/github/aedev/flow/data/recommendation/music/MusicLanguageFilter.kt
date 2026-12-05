package io.github.aedev.flow.data.recommendation.music

import io.github.aedev.flow.data.music.model.MusicTrack

/**
 * Language of a song, guessed from what a track carries: the script of its title, artist and album,
 * then explicit language words and a few well known South Indian labels and artists. YouTube Music
 * gives no language field, so a song written in Latin letters with no hint stays unknown, and an
 * unknown song is never hidden.
 */
object MusicLanguageFilter {
    /** Language codes the settings page offers, with their display names. */
    val languages: List<Pair<String, String>> =
        listOf(
            "hi" to "Hindi",
            "pa" to "Punjabi",
            "bho" to "Bhojpuri / Haryanvi",
            "mr" to "Marathi",
            "gu" to "Gujarati",
            "bn" to "Bengali",
            "ta" to "Tamil",
            "te" to "Telugu",
            "ml" to "Malayalam",
            "kn" to "Kannada",
        )

    private val scriptRanges: List<Pair<IntRange, String>> =
        listOf(
            0x0900..0x097F to "hi", // Devanagari: Hindi, Marathi and Nepali share it, so it counts as Hindi
            0x0A00..0x0A7F to "pa", // Gurmukhi
            0x0A80..0x0AFF to "gu",
            0x0980..0x09FF to "bn",
            0x0B80..0x0BFF to "ta",
            0x0C00..0x0C7F to "te",
            0x0D00..0x0D7F to "ml",
            0x0C80..0x0CFF to "kn",
        )

    // Whole-word hints. Only words that name a language or that almost only appear in one.
    private val wordHints: Map<String, String> =
        mapOf(
            "hindi" to "hi",
            "punjabi" to "pa",
            "panjabi" to "pa",
            "bhojpuri" to "bho",
            "haryanvi" to "bho",
            "marathi" to "mr",
            "gujarati" to "gu",
            "bengali" to "bn",
            "bangla" to "bn",
            "tamil" to "ta",
            "telugu" to "te",
            "malayalam" to "ml",
            "kannada" to "kn",
            "tollywood" to "te",
            "kollywood" to "ta",
            "mollywood" to "ml",
            "sandalwood" to "kn",
            "kadhal" to "ta",
            "kaadhal" to "ta",
            "nenjam" to "ta",
            "thalapathy" to "ta",
            "thalaiva" to "ta",
            "vennila" to "ta",
            "kanmani" to "ta",
            "nuvvu" to "te",
            "nenu" to "te",
            "pilla" to "te",
            "ammayi" to "te",
            "premalo" to "te",
            "ponnu" to "ta",
            "chinnadana" to "te",
            "mazha" to "ml",
            "ente" to "ml",
            "olavina" to "kn",
            "preethi" to "kn",
            "hudugi" to "kn",
        )

    // Substring hints for labels and artists, checked on the lower-cased artist and title.
    private val nameHints: Map<String, String> =
        mapOf(
            "sony music south" to "ta",
            "aditya music" to "te",
            "lahari music" to "kn",
            "mango music" to "te",
            "think music" to "ta",
            "saregama tamil" to "ta",
            "saregama telugu" to "te",
            "saregama malayalam" to "ml",
            "muzik247" to "ta",
            "tips telugu" to "te",
            "tips tamil" to "ta",
            "anirudh" to "ta",
            "yuvan shankar raja" to "ta",
            "harris jayaraj" to "ta",
            "ilaiyaraaja" to "ta",
            "devi sri prasad" to "te",
            "thaman s" to "te",
            "sid sriram" to "ta",
            "vijay antony" to "ta",
            "g. v. prakash" to "ta",
            "gv prakash" to "ta",
            "santhosh narayanan" to "ta",
            "sam c. s" to "ta",
            "ghibran" to "ta",
            "justin prabhakaran" to "ta",
            "mickey j meyer" to "te",
            "gopi sundar" to "ml",
            "vidyasagar" to "ta",
            "ajaneesh loknath" to "kn",
            "arjun janya" to "kn",
            "ravi basrur" to "kn",
        )

    private val splitter = Regex("[^\\p{L}\\p{N}]+")

    /** Language code of [text] by script, or null when it is Latin or mixed with nothing to go on. */
    internal fun byScript(text: String): String? {
        val counts = HashMap<String, Int>()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            i += Character.charCount(cp)
            val lang = scriptRanges.firstOrNull { cp in it.first }?.second ?: continue
            counts[lang] = (counts[lang] ?: 0) + 1
        }
        return counts.maxByOrNull { it.value }?.key
    }

    /** Language code of [track], or null when it cannot be told. */
    fun detect(track: MusicTrack): String? {
        val joined = "${track.title} ${track.artist} ${track.album}"
        byScript(joined)?.let { return it }
        val lower = joined.lowercase()
        nameHints.entries.firstOrNull { lower.contains(it.key) }?.let { return it.value }
        return lower.split(splitter).firstNotNullOfOrNull { wordHints[it] }
    }

    /**
     * True when [track] may show: no language chosen, or its language is unknown or chosen. Hindi also
     * covers Marathi in Devanagari, so choosing Marathi admits Devanagari titles too.
     */
    fun admits(
        track: MusicTrack,
        chosen: Set<String>,
    ): Boolean {
        if (chosen.isEmpty()) return true
        val lang = detect(track) ?: return true
        if (lang in chosen) return true
        return lang == "hi" && ("mr" in chosen || "bho" in chosen)
    }

    fun filter(
        tracks: List<MusicTrack>,
        chosen: Set<String>,
    ): List<MusicTrack> = if (chosen.isEmpty() || tracks.isEmpty()) tracks else tracks.filter { admits(it, chosen) }
}
