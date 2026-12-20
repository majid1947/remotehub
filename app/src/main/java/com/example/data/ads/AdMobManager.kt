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
import kotlinx.coroutines.delay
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
    // Release builds use the real Remotio units.
    private const val TEST_BANNER = "ca-app-pub-3940256099942544/6300978111"
    private const val TEST_REWARDED = "ca-app-pub-3940256099942544/5224354917"
    private const val TEST_INTERSTITIAL = "ca-app-pub-3940256099942544/1033173712"

    private const val REAL_BANNER = "ca-app-pub-1859987896448977/6135458965"
    private const val REAL_REWARDED = "ca-app-pub-1859987896448977/7608468522"

    private const val REAL_INTERSTITIAL = "ca-app-pub-1859987896448977/3070311924"

    val INTERSTITIAL_AD_UNIT_ID: String = if (BuildConfig.DEBUG) TEST_INTERSTITIAL else REAL_INTERSTITIAL

    val BANNER_AD_UNIT_ID: String = if (BuildConfig.DEBUG) TEST_BANNER else REAL_BANNER
    val REWARDED_AD_UNIT_ID: String = if (BuildConfig.DEBUG) TEST_REWARDED else REAL_REWARDED
    // false = every button works for everyone. Ads are shown instead of locking features.
    // true  = old behaviour (some keys locked until a rewarded ad / free preview).
    const val LOCK_ENABLED = false

    // Interstitial (full-screen) ad: only after the user's own actions, never on app start/exit.
    // Pop-up ads appear only at natural breaks (closing the Apps / Type / Cast window, coming back from
    // Settings) and never in the middle of using the remote.
    const val INTERSTITIAL_MIN_ACTIONS = 3             // the user must have used the remote at least 3 times since the last ad
    const val INTERSTITIAL_QUIET_AFTER_KEY_MS = 4_000L // and not pressed any key in the last 4 seconds
    const val INTERSTITIAL_MIN_GAP_MS = 2 * 60 * 1000L // and never twice within 2 minutes
    const val INTERSTITIAL_START_GRACE_MS = 60 * 1000L // none during the first minute of a session

    // After a rewarded ad (30 minutes): pop-up (interstitial) ads stop and the "Watch ad" card is hidden
    // (a small timer circle shows the time left). The banner ad stays visible.
    const val HIDE_BANNER_WHEN_AD_FREE = false
    const val HIDE_WATCH_CARD_WHEN_AD_FREE = true

    const val AD_FREE_DURATION_MS = 30 * 60 * 1000L // one rewarded ad = 30 minutes
    const val MAX_AD_FREE_MS = 2 * 60 * 60 * 1000L // breaks can be stacked up to 2 hours

    // Free preview of the locked tools (Type, 123, Apps): starts when a TV connects.
    const val FREE_PREVIEW_MS = 10 * 60 * 1000L // 10 minutes
    const val FREE_PREVIEW_COOLDOWN_MS = 24 * 60 * 60 * 1000L // one free preview per day
}

class AdMobManager(private val appContext: Context) {

    companion object {
        private const val TAG = "AdMobManager"
        private const val AD_EXPIRY_MS = 55 * 60 * 1000L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var rewardedAd: RewardedAd? = null
    private var interstitialAd: InterstitialAd? = null
    private var interstitialLoadedAtMs = 0L
    private var isInterstitialLoading = false
    private var rewardedLoadedAtMs = 0L
    private var retryAttempt = 0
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
        // A loaded rewarded ad expires after ~1 hour: throw away a stale one and load a fresh one.
        if (rewardedAd != null && System.currentTimeMillis() - rewardedLoadedAtMs > AD_EXPIRY_MS) {
            rewardedAd = null
            _isRewardedReady.value = false
        }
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
                        rewardedLoadedAtMs = System.currentTimeMillis()
                        retryAttempt = 0
                        _isRewardedReady.value = true
                        _isRewardedLoading.value = false
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        Log.d(TAG, "Rewarded ad load failed: ${error.message}")
                        rewardedAd = null
                        _isRewardedReady.value = false
                        _isRewardedLoading.value = false
                        scheduleRetry()
                    }
                }
            )
        }.onFailure {
            _isRewardedLoading.value = false
            _isRewardedReady.value = false
            scheduleRetry()
        }
    }

    /** Keeps trying in the background (10s, 20s, 40s ... max 60s) so the ad is ready before the user asks. */
    private fun scheduleRetry() {
        retryAttempt++
        val delayMs = (10_000L * (1L shl (retryAttempt - 1).coerceAtMost(3))).coerceAtMost(60_000L)
        scope.launch {
            delay(delayMs)
            loadRewardedAd()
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
            onUnavailable("Ad is not ready yet, so nothing was unlocked. Check your internet and try again in a moment.")
            return
        }
        // Stale ads (older than 1 hour) cannot be shown: reload instead of showing a broken ad.
        if (System.currentTimeMillis() - rewardedLoadedAtMs > AD_EXPIRY_MS) {
            rewardedAd = null
            _isRewardedReady.value = false
            loadRewardedAd()
            onUnavailable("Ad expired and is reloading, so nothing was unlocked. Try again in a moment.")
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

    // ---------------- Interstitial ----------------

    fun loadInterstitialAd() {
        val unitId = AdMobConfig.INTERSTITIAL_AD_UNIT_ID
        if (unitId.isBlank() || !_isSdkReady.value || isInterstitialLoading) return
        if (interstitialAd != null &&
            System.currentTimeMillis() - interstitialLoadedAtMs <= AD_EXPIRY_MS
        ) return
        interstitialAd = null
        isInterstitialLoading = true
        runCatching {
            InterstitialAd.load(
                appContext,
                unitId,
                AdRequest.Builder().build(),
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        interstitialAd = ad
                        interstitialLoadedAtMs = System.currentTimeMillis()
                        isInterstitialLoading = false
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        Log.d(TAG, "Interstitial load failed: ${error.message}")
                        interstitialAd = null
                        isInterstitialLoading = false
                        scope.launch {
                            delay(60_000L)
                            loadInterstitialAd()
                        }
                    }
                }
            )
        }.onFailure { isInterstitialLoading = false }
    }

    /** Shows the interstitial if one is ready. Returns true when an ad was shown. */
    fun showInterstitialAd(activity: Activity, onShown: () -> Unit): Boolean {
        val ad = interstitialAd
        if (ad == null || System.currentTimeMillis() - interstitialLoadedAtMs > AD_EXPIRY_MS) {
            interstitialAd = null
            loadInterstitialAd()
            return false
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                onShown()
            }

            override fun onAdDismissedFullScreenContent() {
                interstitialAd = null
                loadInterstitialAd()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                interstitialAd = null
                loadInterstitialAd()
            }
        }
        ad.show(activity)
        return true
    }
}
