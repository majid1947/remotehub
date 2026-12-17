package com.example.voice

import com.example.model.RemoteKey

/** What a spoken sentence means for the remote. */
sealed interface VoiceAction {
    data class Keys(val keys: List<RemoteKey>) : VoiceAction
    data class Text(val text: String) : VoiceAction
    data object Unknown : VoiceAction
}

/**
 * Turns a spoken sentence into remote actions. Pure Kotlin so it can be unit tested.
 *
 * Examples: "volume up 5", "mute", "go back", "open YouTube", "channel 12",
 * "pause", "search for funny cats". A few Hindi/Urdu words (awaz badhao / awaz kam) also work.
 */
object VoiceCommandParser {

    private val numberWords = mapOf(
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
        "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10
    )

    private val textPrefixes = listOf("search for ", "search ", "type ", "write ")

    fun parse(raw: String): VoiceAction {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return VoiceAction.Unknown

        // Typing / searching: keep the original spelling of the text.
        val lowerRaw = trimmed.lowercase()
        for (prefix in textPrefixes) {
            if (lowerRaw.startsWith(prefix)) {
                val text = trimmed.substring(prefix.length).trim()
                if (text.isNotEmpty()) return VoiceAction.Text(text)
            }
        }

        val t = lowerRaw
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (t.isEmpty()) return VoiceAction.Unknown
        val words = t.split(" ").toSet()

        fun has(phrase: String) = if (' ' in phrase) t.contains(phrase) else phrase in words
        fun hasAny(vararg phrases: String) = phrases.any { has(it) }

        val count: Int = (
            Regex("\\b(\\d{1,2})\\b").find(t)?.value?.toIntOrNull()
                ?: t.split(" ").firstNotNullOfOrNull { numberWords[it] }
                ?: 1
            ).coerceIn(1, 20)

        fun repeat(key: RemoteKey): VoiceAction = VoiceAction.Keys(List(count) { key })
        fun once(key: RemoteKey): VoiceAction = VoiceAction.Keys(listOf(key))

        // Apps
        when {
            has("youtube") -> return once(RemoteKey.YOUTUBE)
            has("netflix") -> return once(RemoteKey.NETFLIX)
            hasAny("prime", "amazon") -> return once(RemoteKey.PRIME_VIDEO)
            has("disney") -> return once(RemoteKey.DISNEY_PLUS)
            has("spotify") -> return once(RemoteKey.SPOTIFY)
        }

        // Channel number: "channel 12", "go to channel 5"
        Regex("channel (\\d{1,4})").find(t)?.let { match ->
            val keys = match.groupValues[1].map { digitKey(it) }
            return VoiceAction.Keys(keys)
        }
        if (hasAny("next channel", "channel up")) return once(RemoteKey.CH_UP)
        if (hasAny("previous channel", "channel down", "last channel")) return once(RemoteKey.CH_DOWN)

        // Volume
        val volumeWord = hasAny("volume", "louder", "quieter", "softer", "awaz", "awaaz", "sound")
        if (volumeWord) {
            val up = hasAny("up", "increase", "raise", "louder", "higher", "more", "badhao", "badha", "zyada")
            val down = hasAny("down", "decrease", "lower", "reduce", "quieter", "softer", "less", "kam", "ghatao", "ghata")
            if (up && !down) return repeat(RemoteKey.VOL_UP)
            if (down && !up) return repeat(RemoteKey.VOL_DOWN)
        }
        if (hasAny("mute", "unmute", "silence")) return once(RemoteKey.MUTE)

        // Power
        if (hasAny("power", "turn off", "turn on", "switch off", "switch on", "shut down", "tv off", "tv on")) {
            return once(RemoteKey.POWER)
        }

        // Navigation
        if (hasAny("home", "main menu")) return once(RemoteKey.HOME)
        if (hasAny("back", "go back", "return")) return once(RemoteKey.BACK)
        if (hasAny("input", "source", "hdmi")) return once(RemoteKey.INPUT)
        if (hasAny("settings", "menu")) return once(RemoteKey.SETTINGS_MENU)
        if (hasAny("ok", "okay", "select", "enter", "confirm", "click")) return once(RemoteKey.OK)
        if (has("up")) return repeat(RemoteKey.UP)
        if (has("down")) return repeat(RemoteKey.DOWN)
        if (has("left")) return repeat(RemoteKey.LEFT)
        if (has("right")) return repeat(RemoteKey.RIGHT)

        // Playback
        if (hasAny("fast forward", "forward")) return once(RemoteKey.FAST_FORWARD)
        if (has("rewind")) return once(RemoteKey.REWIND)
        if (hasAny("pause", "play", "resume", "stop")) return once(RemoteKey.PLAY_PAUSE)
        if (hasAny("subtitles", "captions")) return once(RemoteKey.CAPTIONS)

        return VoiceAction.Unknown
    }

    private fun digitKey(c: Char): RemoteKey = when (c) {
        '0' -> RemoteKey.NUM_0
        '1' -> RemoteKey.NUM_1
        '2' -> RemoteKey.NUM_2
        '3' -> RemoteKey.NUM_3
        '4' -> RemoteKey.NUM_4
        '5' -> RemoteKey.NUM_5
        '6' -> RemoteKey.NUM_6
        '7' -> RemoteKey.NUM_7
        '8' -> RemoteKey.NUM_8
        else -> RemoteKey.NUM_9
    }
}
