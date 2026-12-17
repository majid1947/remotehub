package com.example

import com.example.data.ads.AdMobConfig
import com.example.model.ShortcutOption
import com.example.model.TvBrand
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
        assertEquals(AdMobConfig.AUTO_AD_INTERVAL_SECONDS, defaultState.autoAdCountdownSeconds)

        val adFreeState = RemoteUiState(adFreeRemainingSeconds = 1800L)
        assertTrue(adFreeState.isAdFreeActive)
    }

    @Test
    fun adMobConfig_usesGoogleTestIdsAnd30MinBreak() {
        assertTrue(AdMobConfig.BANNER_AD_UNIT_ID.startsWith("ca-app-pub-"))
        assertTrue(AdMobConfig.REWARDED_AD_UNIT_ID.startsWith("ca-app-pub-"))
        assertTrue(AdMobConfig.INTERSTITIAL_AD_UNIT_ID.startsWith("ca-app-pub-"))
        assertEquals(30 * 60 * 1000L, AdMobConfig.AD_FREE_DURATION_MS)
        assertEquals(60L, AdMobConfig.AUTO_AD_INTERVAL_SECONDS)
        assertTrue(ShortcutOption.entries.isNotEmpty())
    }
}
