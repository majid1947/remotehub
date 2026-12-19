package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.OndemandVideo
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.ads.AdMobConfig
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.ConnectedGreen
import com.example.ui.theme.ConnectedGreenBg
import com.example.ui.theme.ObsidianBgElevated
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmBannerBg
import com.example.ui.theme.WarmBannerBorder
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import java.util.Locale

@Composable
fun AdWatchFrontCard(
    adFreeRemainingSeconds: Long,
    previewRemainingSeconds: Long,
    isRewardedAdLoading: Boolean,
    onWatchAdClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isAdFree = adFreeRemainingSeconds > 0L
    val isPreview = !isAdFree && previewRemainingSeconds > 0L
    // Opt-in only: the user can keep stacking 30-minute breaks up to the daily-friendly cap.
    val canExtend = isAdFree &&
        adFreeRemainingSeconds + AdMobConfig.AD_FREE_DURATION_MS / 1000L <=
        AdMobConfig.MAX_AD_FREE_MS / 1000L

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(enabled = !isAdFree && !isRewardedAdLoading, onClick = onWatchAdClick)
            .testTag("pause_ad_breaks_pill"),
        shape = RoundedCornerShape(20.dp),
        color = if (isAdFree) ConnectedGreenBg.copy(alpha = 0.7f) else SurfaceCard,
        border = BorderStroke(
            width = 1.dp,
            color = if (isAdFree) ConnectedGreen.copy(alpha = 0.5f) else WarmBannerBorder
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                if (isAdFree) ConnectedGreen.copy(alpha = 0.18f) else WarmBannerBg
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isAdFree) Icons.Rounded.CheckCircle else Icons.Outlined.OndemandVideo,
                            contentDescription = null,
                            tint = if (isAdFree) ConnectedGreen else AmberPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        Text(
                            text = when {
                                isAdFree -> "Pop-up ads off"
                                isPreview -> "Free preview active"
                                else -> "Stop pop-up ads for 30 minutes"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = null,
                                tint = if (isAdFree) ConnectedGreen else TextSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = when {
                                    isAdFree -> "No pop-up ads while the timer runs"
                                    isPreview -> String.format(
                                        Locale.US,
                                        "%02d:%02d left • then watch an ad",
                                        previewRemainingSeconds / 60L,
                                        previewRemainingSeconds % 60L
                                    )
                                    else -> "Watch 1 short ad • no pop-up ads for 30 min"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isAdFree) ConnectedGreen else TextSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                if (isAdFree) {
                    val mins = adFreeRemainingSeconds / 60L
                    val secs = adFreeRemainingSeconds % 60L
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ConnectedGreen.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, ConnectedGreen.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = String.format(Locale.US, "%02d:%02d", mins, secs),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = ConnectedGreen,
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("ad_free_timer_text")
                        )
                    }
                } else {
                    Button(
                        onClick = onWatchAdClick,
                        enabled = !isRewardedAdLoading,
                        modifier = Modifier
                            .heightIn(min = 42.dp)
                            .testTag("watch_ad_button"),
                        shape = RoundedCornerShape(21.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmberPrimary,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isRewardedAdLoading) "Loading" else "Watch Ad",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            if (isAdFree) {
                val totalSeconds = (AdMobConfig.MAX_AD_FREE_MS / 1000L).toFloat()
                val progress = (adFreeRemainingSeconds.toFloat() / totalSeconds).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = ConnectedGreen,
                    trackColor = ConnectedGreen.copy(alpha = 0.18f)
                )
                if (canExtend) {
                    TextButton(
                        onClick = onWatchAdClick,
                        enabled = !isRewardedAdLoading,
                        modifier = Modifier.testTag("extend_ad_free_button")
                    ) {
                        Text(
                            text = if (isRewardedAdLoading) "Loading" else "Watch ad again • +30 min",
                            style = MaterialTheme.typography.labelLarge,
                            color = AmberPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AdMobBannerBar(
    isAdFreeActive: Boolean,
    isSdkReady: Boolean,
    modifier: Modifier = Modifier
) {
    val isPreview = LocalInspectionMode.current

    AnimatedVisibility(
        visible = !isAdFreeActive && (isPreview || isSdkReady),
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        val context = LocalContext.current
        val screenWidthDp = LocalConfiguration.current.screenWidthDp
        val lifecycleOwner = LocalLifecycleOwner.current
        var adLoaded by remember { mutableStateOf(false) }
        var adFailed by remember { mutableStateOf(false) }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admob_banner_container"),
            shape = RoundedCornerShape(14.dp),
            color = ObsidianBgElevated,
            border = BorderStroke(1.dp, SurfaceBorder)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .padding(vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isPreview) {
                    Text(
                        text = "AdMob Banner",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                } else {
                    val adView = remember(context) {
                        AdView(context).apply {
                            setAdSize(
                                AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(
                                    context,
                                    (screenWidthDp - 36).coerceIn(320, 600)
                                )
                            )
                            adUnitId = AdMobConfig.BANNER_AD_UNIT_ID
                            adListener = object : AdListener() {
                                override fun onAdLoaded() {
                                    adLoaded = true
                                    adFailed = false
                                }

                                override fun onAdFailedToLoad(error: LoadAdError) {
                                    adLoaded = false
                                    adFailed = true
                                }
                            }
                            loadAd(AdRequest.Builder().build())
                        }
                    }

                    DisposableEffect(lifecycleOwner, adView) {
                        val observer = LifecycleEventObserver { _, event ->
                            when (event) {
                                Lifecycle.Event.ON_RESUME -> adView.resume()
                                Lifecycle.Event.ON_PAUSE -> adView.pause()
                                else -> Unit
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose {
                            lifecycleOwner.lifecycle.removeObserver(observer)
                            adView.destroy()
                        }
                    }

                    if (!adLoaded) {
                        Text(
                            text = if (adFailed) "AdMob • Tap Watch Ad for 30m without ads" else "AdMob • Loading ad...",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }

                    AndroidView(
                        factory = { adView },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
