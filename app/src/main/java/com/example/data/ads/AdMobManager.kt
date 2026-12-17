package com.example.data.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Official Google AdMob test unit IDs for development & verification.
 * Replace these unit IDs and the manifest APPLICATION_ID with your production AdMob IDs before Play release.
 */
object AdMobConfig {
    // Debug builds always use Google's test units so you never click your own real ads.
    // Release builds use the real Remote Hub units.
    private const val TEST_BANNER = "ca-app-pub-3940256099942544/6300978111"
    private const val TEST_REWARDED = "ca-app-pub-3940256099942544/5224354917"
    private const val TEST_INTERSTITIAL = "ca-app-pub-3940256099942544/1033173712"

    private const val REAL_BANNER = "ca-app-pub-1859987896448977/6135458965"
    private const val REAL_REWARDED = "ca-app-pub-1859987896448977/7608468522"
    private const val REAL_INTERSTITIAL = "ca-app-pub-1859987896448977/3070311924"

    val BANNER_AD_UNIT_ID: String = if (BuildConfig.DEBUG) TEST_BANNER else REAL_BANNER
    val REWARDED_AD_UNIT_ID: String = if (BuildConfig.DEBUG) TEST_REWARDED else REAL_REWARDED
    val INTERSTITIAL_AD_UNIT_ID: String = if (BuildConfig.DEBUG) TEST_INTERSTITIAL else REAL_INTERSTITIAL
    const val AD_FREE_DURATION_MS = 30 * 60 * 1000L // 30 minutes
    const val AUTO_AD_INTERVAL_SECONDS = 60L // Auto ad break interval when Watch Ad is not clicked
}

class AdMobManager(private val appContext: Context) {

    companion object {
        private const val TAG = "AdMobManager"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var rewardedAd: RewardedAd? = null
    private var interstitialAd: InterstitialAd? = null
    private var isInitializeStarted = false

    private val _isSdkReady = MutableStateFlow(false)
    val isSdkReady: StateFlow<Boolean> = _isSdkReady.asStateFlow()

    private val _isRewardedReady = MutableStateFlow(false)
    val isRewardedReady: StateFlow<Boolean> = _isRewardedReady.asStateFlow()

    private val _isRewardedLoading = MutableStateFlow(false)
    val isRewardedLoading: StateFlow<Boolean> = _isRewardedLoading.asStateFlow()

    fun initialize() {
        if (isInitializeStarted) return
        isInitializeStarted = true
        scope.launch(Dispatchers.IO) {
            runCatching {
                MobileAds.initialize(appContext) {
                    scope.launch(Dispatchers.Main.immediate) {
                        _isSdkReady.value = true
                        loadRewardedAd()
                        loadInterstitialAd()
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "MobileAds initialization skipped/failed: ${err.message}")
            }
        }
    }

    fun loadRewardedAd() {
        if (!_isSdkReady.value || _isRewardedLoading.value || rewardedAd != null) return
        _isRewardedLoading.value = true
        runCatching {
            val request = AdRequest.Builder().build()
            RewardedAd.load(
                appContext,
                AdMobConfig.REWARDED_AD_UNIT_ID,
                request,
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        rewardedAd = ad
                        _isRewardedReady.value = true
                        _isRewardedLoading.value = false
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        Log.d(TAG, "Rewarded ad load failed: ${error.message}")
                        rewardedAd = null
                        _isRewardedReady.value = false
                        _isRewardedLoading.value = false
                    }
                }
            )
        }.onFailure {
            _isRewardedLoading.value = false
            _isRewardedReady.value = false
        }
    }

    fun loadInterstitialAd() {
        if (!_isSdkReady.value || interstitialAd != null) return
        runCatching {
            val request = AdRequest.Builder().build()
            InterstitialAd.load(
                appContext,
                AdMobConfig.INTERSTITIAL_AD_UNIT_ID,
                request,
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        interstitialAd = ad
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        Log.d(TAG, "Interstitial ad load failed: ${error.message}")
                        interstitialAd = null
                    }
                }
            )
        }
    }

    fun showRewardedAd(
        activity: Activity,
        onRewardEarned: () -> Unit,
        onUnavailable: (String) -> Unit
    ) {
        val ad = rewardedAd
        if (ad == null) {
            loadRewardedAd()
            onUnavailable("Ad is still loading. Check your internet connection and try again in a moment.")
            return
        }

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                rewardedAd = null
                _isRewardedReady.value = false
                loadRewardedAd()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                rewardedAd = null
                _isRewardedReady.value = false
                loadRewardedAd()
                onUnavailable("Unable to display ad right now: ${adError.message}")
            }
        }

        ad.show(activity) {
            onRewardEarned()
        }
    }

    fun showInterstitialIfReady(
        activity: Activity,
        isAdFreeActive: Boolean,
        onCompleted: () -> Unit = {}
    ): Boolean {
        if (isAdFreeActive) {
            onCompleted()
            return false
        }
        val ad = interstitialAd ?: run {
            loadInterstitialAd()
            onCompleted()
            return false
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                interstitialAd = null
                loadInterstitialAd()
                onCompleted()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                interstitialAd = null
                loadInterstitialAd()
                onCompleted()
            }
        }
        ad.show(activity)
        return true
    }
}
