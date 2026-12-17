package com.example.model

import com.squareup.moshi.JsonClass

enum class TvBrand(
    val displayName: String,
    val defaultPort: Int,
    val protocolSummary: String
) {
    SAMSUNG("Samsung TV", 8001, "Tizen Wi-Fi"),
    LG_WEBOS("LG webOS", 3000, "webOS SSAP"),
    XIAOMI_TV("Xiaomi / Mi TV", 6095, "Mi TV Wi-Fi"),
    ROKU("Roku / TCL / Hisense", 8060, "Roku ECP"),
    ANDROID_TV("Android / Google TV", 6466, "mDNS / DIAL"),
    SONY_BRAVIA("Sony Bravia", 80, "Bravia IRCC"),
    FIRE_TV("Amazon Fire TV", 8009, "Fire LAN"),
    GENERIC_DLNA("Smart TV (DLNA/DIAL)", 8008, "Wi-Fi DIAL"),
    UNIVERSAL_IR("Universal IR Blaster", 0, "Infrared")
}

enum class RemoteKey {
    POWER,
    HOME,
    BACK,
    INPUT,
    UP,
    DOWN,
    LEFT,
    RIGHT,
    OK,
    VOL_UP,
    VOL_DOWN,
    MUTE,
    CH_UP,
    CH_DOWN,
    PLAY_PAUSE,
    REWIND,
    FAST_FORWARD,
    CAPTIONS,
    SETTINGS_MENU,
    NUM_0,
    NUM_1,
    NUM_2,
    NUM_3,
    NUM_4,
    NUM_5,
    NUM_6,
    NUM_7,
    NUM_8,
    NUM_9,
    YOUTUBE,
    NETFLIX,
    PRIME_VIDEO,
    DISNEY_PLUS,
    SPOTIFY
}

/**
 * Keys that need the remote to be unlocked (free preview or a watched rewarded ad).
 * Power, Volume, Mute, Channel and the number pad (123) always stay free.
 * Change this one set to decide what is locked.
 */
val LOCKED_REMOTE_KEYS: Set<RemoteKey> = setOf(
    RemoteKey.UP,
    RemoteKey.DOWN,
    RemoteKey.LEFT,
    RemoteKey.RIGHT,
    RemoteKey.OK,
    RemoteKey.BACK,
    RemoteKey.HOME,
    RemoteKey.INPUT
)

fun RemoteKey.requiresUnlock(): Boolean = this in LOCKED_REMOTE_KEYS

enum class ShortcutOption(
    val key: RemoteKey,
    val label: String
) {
    MUTE(RemoteKey.MUTE, "Mute"),
    PLAY_PAUSE(RemoteKey.PLAY_PAUSE, "Play/Pause"),
    CAPTIONS(RemoteKey.CAPTIONS, "Captions"),
    YOUTUBE(RemoteKey.YOUTUBE, "YouTube"),
    NETFLIX(RemoteKey.NETFLIX, "Netflix"),
    PRIME_VIDEO(RemoteKey.PRIME_VIDEO, "Prime"),
    MENU(RemoteKey.SETTINGS_MENU, "TV Menu")
}

enum class ConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    PAIRING_REQUIRED,
    CONNECTED,
    ERROR
}

enum class ControlMode {
    DPAD,
    TOUCHPAD
}

@JsonClass(generateAdapter = true)
data class TvDevice(
    val id: String,
    val name: String,
    val ipAddress: String,
    val port: Int,
    val brand: TvBrand,
    val modelName: String = "",
    val clientKey: String? = null,
    val psk: String? = null,
    val isIrFallback: Boolean = false,
    val lastConnectedEpochMs: Long = 0L
)

sealed interface CommandDispatchResult {
    data object Sent : CommandDispatchResult
    data class PairingRequired(val hint: String) : CommandDispatchResult
    data class Failed(val message: String) : CommandDispatchResult
}


/** Thrown when a TV needs a one-time pairing (PIN / code shown on the TV) before it can be controlled. */
class PairingNeededException(message: String) : IllegalStateException(message)

/** What the TV is asking for during pairing. */
data class PairingChallenge(
    val message: String,
    val codeLength: Int,
    /** true = 0-9 and A-F (Android TV), false = digits only (Sony). */
    val hexCode: Boolean
)

enum class PairingMode { ENTER_CODE, ACCEPT_ON_TV }

/** State of the "Pair your device" popup. */
data class PairingPrompt(
    val device: TvDevice,
    val mode: PairingMode,
    val message: String,
    val isBusy: Boolean = false,
    val error: String? = null,
    val codeLength: Int = 6,
    val hexCode: Boolean = true,
    /** false while the TV has not shown a code yet (or the session died): show "Try again". */
    val canEnterCode: Boolean = false
)
