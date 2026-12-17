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
 * Ad policy: only a banner and a user-started rewarded ad are used. No timer-based or
 * tap-triggered interstitials, so no ad ever appears unexpectedly.
 */
object AdMobConfig {
    // Debug builds always use Google's test units so you never click your own real ads.
    // Release builds use the real Remote Hub units.
    private const val TEST_BANNER = "ca-app-pub-3940256099942544/6300978111"
    private const val TEST_REWARDED = "ca-app-pub-3940256099942544/5224354917"

    private const val REAL_BANNER = "ca-app-pub-1859987896448977/6135458965"
    private const val REAL_REWARDED = "ca-app-pub-1859987896448977/7608468522"

    val BANNER_AD_UNIT_ID: String = if (BuildConfig.DEBUG) TEST_BANNER else REAL_BANNER
    val REWARDED_AD_UNIT_ID: String = if (BuildConfig.DEBUG) TEST_REWARDED else REAL_REWARDED
    const val AD_FREE_DURATION_MS = 30 * 60 * 1000L // one rewarded ad = 30 minutes
    const val MAX_AD_FREE_MS = 2 * 60 * 60 * 1000L // breaks can be stacked up to 2 hours

    // Free preview of the locked tools (Type, 123, Apps): starts when a TV connects.
    const val FREE_PREVIEW_MS = 10 * 60 * 1000L // 10 minutes
    const val FREE_PREVIEW_COOLDOWN_MS = 24 * 60 * 60 * 1000L // one free preview per day
}

class AdMobManager(private val appContext: Context) {

    companion object {
        private const val TAG = "AdMobManager"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var rewardedAd: RewardedAd? = null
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
}
