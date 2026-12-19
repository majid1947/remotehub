package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Input
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VideogameAsset
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale
import com.example.data.ads.AdMobConfig
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ConnectionStatus
import com.example.model.ControlMode
import com.example.model.RemoteKey
import com.example.model.ShortcutOption
import com.example.model.TvDevice
import com.example.ui.theme.AmberGlowCenter
import com.example.ui.theme.AmberGlowOuter
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.AmberPrimaryPressed
import com.example.ui.theme.ConnectedGreen
import com.example.ui.theme.ConnectedGreenBg
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBgElevated
import com.example.ui.theme.PowerCrimson
import com.example.ui.theme.PowerCrimsonBg
import com.example.ui.theme.PowerCrimsonBorder
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceCardHover
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmBannerBg
import com.example.ui.theme.WarmBannerBorder
import kotlin.math.abs

@Composable
fun TopTvSelectorBar(
    activeTv: TvDevice?,
    connectionStatus: ConnectionStatus,
    onChooseTvClick: () -> Unit,
    onSettingsClick: () -> Unit,
    adFreeRemainingSeconds: Long = 0L,
    onAdFreeClick: () -> Unit = {},
    onDisconnectClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(28.dp))
                .clickable(onClick = onChooseTvClick)
                .testTag("choose_tv_button"),
            shape = RoundedCornerShape(28.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, SurfaceBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            if (connectionStatus == ConnectionStatus.CONNECTED) {
                                ConnectedGreenBg
                            } else {
                                SurfaceCardHover
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tv,
                        contentDescription = stringResource(R.string.cd_choose_tv),
                        tint = if (connectionStatus == ConnectionStatus.CONNECTED) {
                            ConnectedGreen
                        } else {
                            TextSecondary
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeTv?.name ?: stringResource(R.string.choose_a_tv),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val statusColor = when (connectionStatus) {
                            ConnectionStatus.CONNECTED -> ConnectedGreen
                            ConnectionStatus.CONNECTING -> AmberPrimary
                            else -> TextSecondary
                        }
                        if (activeTv != null) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = when {
                                activeTv == null -> stringResource(R.string.tap_to_pair)
                                connectionStatus == ConnectionStatus.CONNECTED ->
                                    "${activeTv.brand.protocolSummary} • Connected"
                                connectionStatus == ConnectionStatus.CONNECTING ->
                                    "Connecting..."
                                else -> "${activeTv.ipAddress} • Tap to switch"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (connectionStatus == ConnectionStatus.CONNECTED) {
                    // The old green "Ready" banner is gone; disconnect lives here instead.
                    IconButton(
                        onClick = onDisconnectClick,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("disconnect_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LinkOff,
                            contentDescription = "Disconnect TV",
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (adFreeRemainingSeconds > 0L) {
            AdFreeTimerBadge(
                remainingSeconds = adFreeRemainingSeconds,
                onClick = onAdFreeClick
            )
        }

        Surface(
            modifier = Modifier
                .size(54.dp)
                .testTag("settings_button"),
            shape = CircleShape,
            color = SurfaceCard,
            border = BorderStroke(1.dp, SurfaceBorder)
        ) {
            IconButton(
                onClick = onSettingsClick,
                modifier = Modifier.fillMaxSize()
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.cd_settings),
                    tint = TextPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

/** Small circle with a countdown ring, shown while ad-free mode is active. Tap for details. */
@Composable
fun AdFreeTimerBadge(
    remainingSeconds: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val total = (AdMobConfig.MAX_AD_FREE_MS / 1000L).toFloat()
    val progress = (remainingSeconds.toFloat() / total).coerceIn(0f, 1f)
    val minutes = remainingSeconds / 60L
    val seconds = remainingSeconds % 60L
    Box(
        modifier = modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(SurfaceCard)
            .clickable(onClick = onClick)
            .testTag("ad_free_timer_badge"),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            progress = { progress },
            modifier = Modifier.size(50.dp),
            color = ConnectedGreen,
            trackColor = ConnectedGreen.copy(alpha = 0.18f),
            strokeWidth = 3.dp
        )
        Text(
            text = String.format(Locale.US, "%d:%02d", minutes, seconds),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = ConnectedGreen,
            maxLines = 1
        )
    }
}

@Composable
fun ConnectionStatusBanner(
    activeTv: TvDevice?,
    connectionStatus: ConnectionStatus,
    statusMessage: String?,
    onReconnectClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = connectionStatus,
        label = "connection_banner_state",
        modifier = modifier.fillMaxWidth()
    ) { status ->
        when (status) {
            ConnectionStatus.CONNECTED -> {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = ConnectedGreenBg.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, ConnectedGreen.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Ready • ${activeTv?.name ?: "Smart TV"}",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = statusMessage ?: (activeTv?.ipAddress ?: "Connected"),
                                style = MaterialTheme.typography.labelSmall,
                                color = ConnectedGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onDisconnectClick,
                            modifier = Modifier.testTag("disconnect_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LinkOff,
                                contentDescription = "Disconnect TV",
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            ConnectionStatus.CONNECTING -> {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = WarmBannerBg,
                    border = BorderStroke(1.dp, WarmBannerBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Connecting to ${activeTv?.name ?: "TV"}...",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = AmberPrimary,
                            trackColor = WarmBannerBorder
                        )
                    }
                }
            }

            else -> {
                // No TV paired yet: the "Choose a TV" bar at the top is the single place to
                // scan / pair, so we do not show a second "Connect to any Smart TV" card.
                if (activeTv != null) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = WarmBannerBg,
                        border = BorderStroke(1.dp, WarmBannerBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.reconnect_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = statusMessage ?: stringResource(R.string.reconnect_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = onReconnectClick,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("reconnect_button"),
                                shape = RoundedCornerShape(24.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AmberPrimary,
                                    contentColor = Color.White
                                )
                            ) {
                                Text(
                                    text = stringResource(R.string.reconnect_button),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun QuickActionRow(
    onKeyPress: (RemoteKey) -> Unit,
    modifier: Modifier = Modifier,
    onVoiceClick: () -> Unit = {},
    onCastClick: () -> Unit = {}
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        RoundRemoteButton(
            icon = Icons.Rounded.PowerSettingsNew,
            label = stringResource(R.string.power),
            contentDescription = stringResource(R.string.cd_power),
            containerColor = PowerCrimsonBg,
            borderColor = PowerCrimsonBorder,
            iconTint = PowerCrimson,
            testTag = "btn_power",
            onClick = { onKeyPress(RemoteKey.POWER) }
        )
        RoundRemoteButton(
            icon = Icons.Outlined.Home,
            label = stringResource(R.string.home),
            contentDescription = stringResource(R.string.cd_home),
            testTag = "btn_home",
            onClick = { onKeyPress(RemoteKey.HOME) }
        )
        RoundRemoteButton(
            icon = Icons.Outlined.Replay,
            label = stringResource(R.string.back),
            contentDescription = stringResource(R.string.cd_back),
            testTag = "btn_back",
            onClick = { onKeyPress(RemoteKey.BACK) }
        )
        RoundRemoteButton(
            icon = Icons.Outlined.Input,
            label = stringResource(R.string.input),
            contentDescription = stringResource(R.string.cd_input),
            testTag = "btn_input",
            onClick = { onKeyPress(RemoteKey.INPUT) }
        )
        RoundRemoteButton(
            icon = Icons.Rounded.Mic,
            label = "Voice",
            contentDescription = "Voice command",
            testTag = "btn_voice",
            onClick = onVoiceClick
        )
        RoundRemoteButton(
            icon = Icons.Rounded.Cast,
            label = "Cast",
            contentDescription = "Cast phone screen to TV",
            testTag = "btn_cast",
            onClick = onCastClick
        )
    }
}

@Composable
private fun RoundRemoteButton(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
    containerColor: Color = SurfaceCard,
    borderColor: Color = SurfaceBorder,
    iconTint: Color = TextPrimary
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f),
        label = "btn_scale"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            modifier = Modifier
                .size(58.dp)
                .scale(scale)
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(bounded = true),
                    onClick = onClick
                )
                .testTag(testTag),
            shape = CircleShape,
            color = containerColor,
            border = BorderStroke(1.dp, borderColor)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary
        )
    }
}

@Composable
fun NavigationPadSection(
    controlMode: ControlMode,
    onControlModeChange: (ControlMode) -> Unit,
    onKeyPress: (RemoteKey) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Subtle D-Pad / Touchpad mode switcher
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, SurfaceBorder)
        ) {
            Row(
                modifier = Modifier.padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ModeToggleChip(
                    selected = controlMode == ControlMode.DPAD,
                    icon = Icons.Rounded.VideogameAsset,
                    label = "D-Pad",
                    testTag = "mode_dpad",
                    onClick = { onControlModeChange(ControlMode.DPAD) }
                )
                ModeToggleChip(
                    selected = controlMode == ControlMode.TOUCHPAD,
                    icon = Icons.Rounded.TouchApp,
                    label = "Touchpad",
                    testTag = "mode_touchpad",
                    onClick = { onControlModeChange(ControlMode.TOUCHPAD) }
                )
            }
        }

        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val padSize = (maxWidth * 0.68f).coerceIn(216.dp, 268.dp)
            val okSize = (padSize * 0.35f).coerceIn(76.dp, 96.dp)

            if (controlMode == ControlMode.DPAD) {
                Box(
                    modifier = Modifier
                        .size(padSize)
                        .clip(CircleShape)
                        .background(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFF1B2342),
                                    Color(0xFF121A33),
                                    Color(0xFF0D1226)
                                )
                            )
                        )
                        .border(1.dp, SurfaceBorder, CircleShape)
                        .drawBehind {
                            // Subtle warm glow radiating behind the OK center
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        AmberGlowOuter.copy(alpha = 0.6f),
                                        Color.Transparent
                                    ),
                                    center = center,
                                    radius = size.minDimension * 0.38f
                                )
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    // UP
                    IconButton(
                        onClick = { onKeyPress(RemoteKey.UP) },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                            .size(56.dp)
                            .testTag("dpad_up")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = stringResource(R.string.cd_dpad_up),
                            tint = TextSecondary,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    // DOWN
                    IconButton(
                        onClick = { onKeyPress(RemoteKey.DOWN) },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 10.dp)
                            .size(56.dp)
                            .testTag("dpad_down")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.cd_dpad_down),
                            tint = TextSecondary,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    // LEFT
                    IconButton(
                        onClick = { onKeyPress(RemoteKey.LEFT) },
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 10.dp)
                            .size(56.dp)
                            .testTag("dpad_left")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.cd_dpad_left),
                            tint = TextSecondary,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    // RIGHT
                    IconButton(
                        onClick = { onKeyPress(RemoteKey.RIGHT) },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 10.dp)
                            .size(56.dp)
                            .testTag("dpad_right")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.cd_dpad_right),
                            tint = TextSecondary,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    // Center OK Button
                    val okInteraction = remember { MutableInteractionSource() }
                    val okPressed by okInteraction.collectIsPressedAsState()
                    val okScale by animateFloatAsState(
                        targetValue = if (okPressed) 0.92f else 1f,
                        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
                        label = "ok_scale"
                    )
                    Surface(
                        modifier = Modifier
                            .size(okSize)
                            .scale(okScale)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = okInteraction,
                                indication = androidx.compose.material3.ripple(bounded = true),
                                onClick = { onKeyPress(RemoteKey.OK) }
                            )
                            .testTag("dpad_ok"),
                        shape = CircleShape,
                        color = AmberPrimary,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFFA99DFF), AmberPrimaryPressed)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.ok),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    }
                }
            } else {
                // Touchpad Mode
                var accumulatedX by remember { mutableFloatStateOf(0f) }
                var accumulatedY by remember { mutableFloatStateOf(0f) }
                val swipeThreshold = 58f

                Box(
                    modifier = Modifier
                        .size(padSize)
                        .clip(RoundedCornerShape(38.dp))
                        .background(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xFF1A2444), Color(0xFF0F1630))
                            )
                        )
                        .border(1.dp, SurfaceBorder, RoundedCornerShape(38.dp))
                        .drawBehind {
                            val step = 28.dp.toPx()
                            var x = step
                            while (x < size.width - step * 0.5f) {
                                var y = step
                                while (y < size.height - step * 0.5f) {
                                    drawCircle(
                                        color = SurfaceBorder.copy(alpha = 0.55f),
                                        radius = 1.5.dp.toPx(),
                                        center = Offset(x, y)
                                    )
                                    y += step
                                }
                                x += step
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { onKeyPress(RemoteKey.OK) }
                            )
                        }
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragEnd = {
                                    accumulatedX = 0f
                                    accumulatedY = 0f
                                },
                                onDragCancel = {
                                    accumulatedX = 0f
                                    accumulatedY = 0f
                                }
                            ) { change, dragAmount ->
                                change.consume()
                                accumulatedX += dragAmount.x
                                accumulatedY += dragAmount.y

                                if (abs(accumulatedX) > swipeThreshold && abs(accumulatedX) > abs(accumulatedY)) {
                                    onKeyPress(if (accumulatedX > 0) RemoteKey.RIGHT else RemoteKey.LEFT)
                                    accumulatedX = 0f
                                    accumulatedY = 0f
                                } else if (abs(accumulatedY) > swipeThreshold) {
                                    onKeyPress(if (accumulatedY > 0) RemoteKey.DOWN else RemoteKey.UP)
                                    accumulatedX = 0f
                                    accumulatedY = 0f
                                }
                            }
                        }
                        .testTag("touchpad_surface"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TouchApp,
                            contentDescription = null,
                            tint = AmberPrimary.copy(alpha = 0.85f),
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "Swipe to navigate",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextSecondary
                        )
                        Text(
                            text = "Tap for OK",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeToggleChip(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .heightIn(min = 36.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) SurfaceCardHover else Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) AmberPrimary else TextSecondary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) TextPrimary else TextSecondary
            )
        }
    }
}

@Composable
fun VolumeChannelAndToolsDock(
    leftShortcut: ShortcutOption?,
    rightShortcut: ShortcutOption?,
    onKeyPress: (RemoteKey) -> Unit,
    onCustomizeShortcut: (isLeft: Boolean) -> Unit,
    onOpenKeyboard: () -> Unit,
    onOpenNumpad: () -> Unit,
    onOpenApps: () -> Unit,
    toolsLocked: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Main Volume Rocker | Quick Shortcuts (+ / +) | Channel Rocker
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            RockerPill(
                topLabel = "+",
                centerLabel = "VOL",
                bottomLabel = "−",
                topCd = stringResource(R.string.cd_vol_up),
                bottomCd = stringResource(R.string.cd_vol_down),
                topTestTag = "btn_vol_up",
                bottomTestTag = "btn_vol_down",
                onTopClick = { onKeyPress(RemoteKey.VOL_UP) },
                onBottomClick = { onKeyPress(RemoteKey.VOL_DOWN) }
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ShortcutArchButton(
                    shortcut = leftShortcut,
                    testTag = "shortcut_left",
                    onTap = {
                        if (leftShortcut != null) onKeyPress(leftShortcut.key)
                        else onCustomizeShortcut(true)
                    },
                    onLongPress = { onCustomizeShortcut(true) }
                )
                ShortcutArchButton(
                    shortcut = rightShortcut,
                    testTag = "shortcut_right",
                    onTap = {
                        if (rightShortcut != null) onKeyPress(rightShortcut.key)
                        else onCustomizeShortcut(false)
                    },
                    onLongPress = { onCustomizeShortcut(false) }
                )
            }

            RockerPill(
                topLabel = "▲",
                centerLabel = "CH",
                bottomLabel = "▼",
                topCd = stringResource(R.string.cd_ch_up),
                bottomCd = stringResource(R.string.cd_ch_down),
                topTestTag = "btn_ch_up",
                bottomTestTag = "btn_ch_down",
                onTopClick = { onKeyPress(RemoteKey.CH_UP) },
                onBottomClick = { onKeyPress(RemoteKey.CH_DOWN) }
            )
        }

        // Utility Tool Chips: Mute, Keyboard, Numpad, Apps
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UtilityChip(
                icon = Icons.AutoMirrored.Rounded.VolumeOff,
                label = "Mute",
                testTag = "btn_mute",
                onClick = { onKeyPress(RemoteKey.MUTE) },
                modifier = Modifier.weight(1f)
            )
            UtilityChip(
                icon = Icons.Rounded.Keyboard,
                label = "Type",
                testTag = "btn_keyboard",
                locked = toolsLocked,
                onClick = onOpenKeyboard,
                modifier = Modifier.weight(1f)
            )
            UtilityChip(
                icon = Icons.Rounded.Dialpad,
                label = "123",
                testTag = "btn_numpad",
                onClick = onOpenNumpad,
                modifier = Modifier.weight(1f)
            )
            UtilityChip(
                icon = Icons.Rounded.Apps,
                label = "Apps",
                testTag = "btn_apps",
                locked = toolsLocked,
                onClick = onOpenApps,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun RockerPill(
    topLabel: String,
    centerLabel: String,
    bottomLabel: String,
    topCd: String,
    bottomCd: String,
    topTestTag: String,
    bottomTestTag: String,
    onTopClick: () -> Unit,
    onBottomClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, SurfaceBorder),
        modifier = Modifier.width(64.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onTopClick)
                    .testTag(topTestTag),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = topLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onBottomClick)
                    .testTag(bottomTestTag),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = bottomLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }
        }
    }
}

@Composable
private fun ShortcutArchButton(
    shortcut: ShortcutOption?,
    testTag: String,
    onTap: () -> Unit,
    onLongPress: () -> Unit
) {
    val shape = RoundedCornerShape(
        topStart = 28.dp,
        topEnd = 28.dp,
        bottomStart = 14.dp,
        bottomEnd = 14.dp
    )
    Surface(
        modifier = Modifier
            .size(width = 68.dp, height = 74.dp)
            .clip(shape)
            .pointerInput(shortcut) {
                detectTapGestures(
                    onTap = { onTap() },
                    onLongPress = { onLongPress() }
                )
            }
            .testTag(testTag),
        shape = shape,
        color = SurfaceCard,
        border = BorderStroke(1.dp, if (shortcut != null) AmberPrimary.copy(alpha = 0.4f) else SurfaceBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            val icon = when (shortcut) {
                ShortcutOption.MUTE -> Icons.AutoMirrored.Rounded.VolumeOff
                ShortcutOption.PLAY_PAUSE -> Icons.Rounded.PlayArrow
                ShortcutOption.CAPTIONS -> Icons.Rounded.ClosedCaption
                ShortcutOption.MENU -> Icons.Rounded.Menu
                ShortcutOption.YOUTUBE, ShortcutOption.NETFLIX, ShortcutOption.PRIME_VIDEO -> Icons.Rounded.Apps
                null -> Icons.Rounded.Add
            }
            Icon(
                imageVector = icon,
                contentDescription = shortcut?.label ?: stringResource(R.string.cd_shortcut_slot),
                tint = if (shortcut != null) AmberPrimary else TextSecondary,
                modifier = Modifier.size(22.dp)
            )
            if (shortcut != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = shortcut.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun UtilityChip(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    locked: Boolean = false
) {
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = ObsidianBgElevated,
        border = BorderStroke(1.dp, SurfaceBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = TextSecondary,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                maxLines = 1
            )
            if (locked) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Locked",
                    tint = AmberPrimary,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}
