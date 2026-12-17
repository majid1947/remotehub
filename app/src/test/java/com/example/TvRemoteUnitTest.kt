package com.example

import com.example.data.ads.AdMobConfig
import com.example.model.RemoteKey
import com.example.voice.VoiceAction
import com.example.voice.VoiceCommandParser
import com.example.model.ShortcutOption
import com.example.model.TvBrand
import com.example.model.requiresUnlock
import com.example.ui.RemoteUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvRemoteUnitTest {

    @Test
    fun brandDefaults_haveValidPortsIncludingXiaomi() {
        assertEquals(8001, TvBrand.SAMSUNG.defaultPort)
        assertEquals(3000, TvBrand.LG_WEBOS.defaultPort)
        assertEquals(6095, TvBrand.XIAOMI_TV.defaultPort)
        assertEquals(8060, TvBrand.ROKU.defaultPort)
        assertEquals(80, TvBrand.SONY_BRAVIA.defaultPort)
        assertEquals(0, TvBrand.UNIVERSAL_IR.defaultPort)
    }

    @Test
    fun remoteUiState_adFreeAndAutoAdDefaults() {
        val defaultState = RemoteUiState()
        assertFalse(defaultState.isAdFreeActive)

        val adFreeState = RemoteUiState(adFreeRemainingSeconds = 1800L)
        assertTrue(adFreeState.isAdFreeActive)
    }

    @Test
    fun adMobConfig_usesGoogleTestIdsAnd30MinBreak() {
        assertTrue(AdMobConfig.BANNER_AD_UNIT_ID.startsWith("ca-app-pub-"))
        assertTrue(AdMobConfig.REWARDED_AD_UNIT_ID.startsWith("ca-app-pub-"))
        assertEquals(30 * 60 * 1000L, AdMobConfig.AD_FREE_DURATION_MS)
        assertEquals(2 * 60 * 60 * 1000L, AdMobConfig.MAX_AD_FREE_MS)
        assertTrue(ShortcutOption.entries.isNotEmpty())
    }

    @Test
    fun remoteUiState_startsInLoadingState() {
        // The branded loading screen stays up until saved settings have been read.
        assertFalse(RemoteUiState().isLoaded)
        assertTrue(RemoteUiState(isLoaded = true).isLoaded)
    }

    @Test
    fun lockedKeys_navigationLocked_butPowerVolumeAndNumbersFree() {
        assertTrue(RemoteKey.UP.requiresUnlock())
        assertTrue(RemoteKey.BACK.requiresUnlock())
        assertTrue(RemoteKey.HOME.requiresUnlock())
        assertTrue(RemoteKey.OK.requiresUnlock())
        assertFalse(RemoteKey.POWER.requiresUnlock())
        assertFalse(RemoteKey.VOL_UP.requiresUnlock())
        assertFalse(RemoteKey.NUM_5.requiresUnlock())
    }

    @Test
    fun toolsUnlocked_alwaysWhenLockDisabled() {
        // Features are always open now (AdMobConfig.LOCK_ENABLED = false); ads are shown instead.
        assertTrue(RemoteUiState().areToolsUnlocked)
        assertTrue(RemoteUiState(previewRemainingSeconds = 60L).areToolsUnlocked)
        assertTrue(RemoteUiState(adFreeRemainingSeconds = 60L).areToolsUnlocked)
    }

    @Test
    fun voiceParser_understandsCommonCommands() {
        assertEquals(VoiceAction.Keys(listOf(RemoteKey.MUTE)), VoiceCommandParser.parse("mute"))
        assertEquals(
            VoiceAction.Keys(List(3) { RemoteKey.VOL_UP }),
            VoiceCommandParser.parse("Volume up 3")
        )
        assertEquals(
            VoiceAction.Keys(listOf(RemoteKey.VOL_DOWN)),
            VoiceCommandParser.parse("turn the volume down")
        )
        assertEquals(VoiceAction.Keys(listOf(RemoteKey.BACK)), VoiceCommandParser.parse("go back"))
        assertEquals(VoiceAction.Keys(listOf(RemoteKey.YOUTUBE)), VoiceCommandParser.parse("open YouTube"))
        assertEquals(VoiceAction.Keys(listOf(RemoteKey.PLAY_PAUSE)), VoiceCommandParser.parse("pause"))
        assertEquals(
            VoiceAction.Keys(listOf(RemoteKey.NUM_1, RemoteKey.NUM_2)),
            VoiceCommandParser.parse("go to channel 12")
        )
        assertEquals(VoiceAction.Text("funny cats"), VoiceCommandParser.parse("search for funny cats"))
        assertEquals(VoiceAction.Unknown, VoiceCommandParser.parse("blah blah"))
    }
}
