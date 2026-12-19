package com.example.ui.screens

import android.app.Activity
import com.example.ui.components.FEEDBACK_EMAIL
import com.example.ui.components.openPlayStorePage
import com.example.ui.components.sendFeedbackEmail
import com.example.ui.components.SettingsActionCard
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OndemandVideo
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.ConnectionStatus
import com.example.ui.RemoteViewModel
import com.example.ui.sheets.DevicePickerBottomSheet
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.ConnectedGreen
import com.example.ui.theme.ConnectedGreenBg
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PowerCrimson
import com.example.ui.theme.PowerCrimsonBg
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: RemoteViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showWifiTvPicker by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        viewModel.refreshWifiStatus()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshWifiStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    fun openSystemWifiSettings() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_WIFI)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
        }
    }

    Scaffold(
        containerColor = ObsidianBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineSmall
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to remote"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ObsidianBg,
                    titleContentColor = TextPrimary,
                    navigationIconContentColor = TextPrimary
                ),
                modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "WI-FI & TV CONNECTION",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceCard,
                    border = BorderStroke(1.dp, SurfaceBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (uiState.isWifiConnected) ConnectedGreenBg else PowerCrimsonBg
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (uiState.isWifiConnected) {
                                        Icons.Outlined.Wifi
                                    } else {
                                        Icons.Outlined.WifiOff
                                    },
                                    contentDescription = null,
                                    tint = if (uiState.isWifiConnected) ConnectedGreen else PowerCrimson,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (uiState.isWifiConnected) {
                                        "Wi-Fi Connected"
                                    } else {
                                        "Wi-Fi Not Connected"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = when {
                                        !uiState.isWifiConnected ->
                                            "Connect phone & Smart TV to the same Wi-Fi network"
                                        uiState.wifiIpAddress != null ->
                                            "Device IP: ${uiState.wifiIpAddress}"
                                        else -> "Ready to scan local Smart TVs"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (uiState.isWifiConnected) ConnectedGreen else TextSecondary
                                )
                            }
                            IconButton(
                                onClick = { viewModel.refreshWifiStatus() },
                                modifier = Modifier.testTag("refresh_wifi_status")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh Wi-Fi status",
                                    tint = TextSecondary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { openSystemWifiSettings() },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("open_wifi_settings_button"),
                                shape = RoundedCornerShape(24.dp),
                                border = BorderStroke(1.dp, SurfaceBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SettingsEthernet,
                                    contentDescription = null,
                                    tint = AmberPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Wi-Fi Settings", style = MaterialTheme.typography.labelLarge)
                            }

                            Button(
                                onClick = { showWifiTvPicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_connect_tv_wifi_button"),
                                shape = RoundedCornerShape(24.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AmberPrimary,
                                    contentColor = Color.White
                                )
                            ) {
                                if (uiState.isScanning) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.Tv,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Connect TV", style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        if (uiState.activeTv != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ObsidianBg,
                                border = BorderStroke(1.dp, SurfaceBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showWifiTvPicker = true }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Active: ${uiState.activeTv?.name} (${uiState.activeTv?.brand?.displayName})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (uiState.connectionStatus == ConnectionStatus.CONNECTED) {
                                            "Connected"
                                        } else {
                                            "Pair / Switch"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (uiState.connectionStatus == ConnectionStatus.CONNECTED) {
                                            ConnectedGreen
                                        } else {
                                            AmberPrimary
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "REMOTE PREFERENCES",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )

                SettingsToggleCard(
                    icon = Icons.Outlined.Vibration,
                    title = "Haptic Feedback",
                    subtitle = "Vibrate gently when pressing remote keys",
                    checked = uiState.hapticsEnabled,
                    onCheckedChange = viewModel::setHapticsEnabled,
                    testTag = "toggle_haptics"
                )

                SettingsToggleCard(
                    icon = Icons.Outlined.Wifi,
                    title = "Auto-Reconnect on Launch",
                    subtitle = "Automatically connect to your last paired Smart TV",
                    checked = uiState.autoReconnect,
                    onCheckedChange = viewModel::setAutoReconnect,
                    testTag = "toggle_auto_reconnect"
                )

                SettingsToggleCard(
                    icon = Icons.Outlined.Tv,
                    title = "Phone Volume Buttons",
                    subtitle = "Use your phone's volume buttons to change the TV volume",
                    checked = uiState.volumeButtonsControlTv,
                    onCheckedChange = viewModel::setVolumeButtonsControlTv,
                    testTag = "toggle_volume_buttons"
                )

                val castContext = androidx.compose.ui.platform.LocalContext.current
                SettingsActionCard(
                    icon = Icons.Rounded.Cast,
                    title = "Cast phone screen to TV",
                    subtitle = "Mirror what you see on your phone on the TV screen",
                    onClick = {
                        if (!com.example.cast.CastLauncher.openPhoneCast(castContext)) {
                            viewModel.notifyMessage("Swipe down from the top of your screen and tap Cast, Smart View or Screen Cast.")
                        }
                    }
                )

                Text(
                    text = "HELP & FEEDBACK",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )

                val feedbackContext = androidx.compose.ui.platform.LocalContext.current
                SettingsActionCard(
                    icon = Icons.Outlined.Info,
                    title = "Send feedback",
                    subtitle = "Report a problem or suggest an idea by e-mail",
                    onClick = {
                        if (!sendFeedbackEmail(feedbackContext)) {
                            viewModel.notifyMessage("No e-mail app found. Write to $FEEDBACK_EMAIL")
                        }
                    }
                )

                SettingsActionCard(
                    icon = Icons.Outlined.Info,
                    title = "Rate this app",
                    subtitle = "Open Remotio on Google Play",
                    onClick = { openPlayStorePage(feedbackContext) }
                )

                Text(
                    text = "POP-UP AD BREAKS (ADMOB)",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceCard,
                    border = BorderStroke(1.dp, SurfaceBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.OndemandVideo,
                                contentDescription = null,
                                tint = if (uiState.isAdFreeActive) ConnectedGreen else AmberPrimary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (uiState.isAdFreeActive) {
                                        "30-Min Pop-up Ad Break Active"
                                    } else {
                                        "Pause Pop-up Ads"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = if (uiState.isAdFreeActive) {
                                        val mins = uiState.adFreeRemainingSeconds / 60L
                                        val secs = uiState.adFreeRemainingSeconds % 60L
                                        String.format(Locale.US, "Time left: %02d:%02d", mins, secs)
                                    } else {
                                        "Watch one short rewarded video to stop pop-up ads for 30 minutes."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (uiState.isAdFreeActive) ConnectedGreen else TextSecondary
                                )
                            }
                        }

                        if (!uiState.isAdFreeActive) {
                            Button(
                                onClick = {
                                    val activity = context as? Activity
                                    if (activity != null) {
                                        viewModel.adMobManager.showRewardedAd(
                                            activity = activity,
                                            onRewardEarned = { viewModel.grantAdFreeBreak() },
                                            onUnavailable = { msg -> viewModel.notifyMessage(msg) }
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                shape = RoundedCornerShape(24.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AmberPrimary,
                                    contentColor = Color.White
                                )
                            ) {
                                Text("Watch Rewarded Ad (30 min no pop-ups)")
                            }
                        }
                    }
                }

                if (uiState.savedTvs.isNotEmpty()) {
                    Text(
                        text = "PAIRED & SAVED TVS",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )

                    uiState.savedTvs.forEach { tv ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = SurfaceCard,
                            border = BorderStroke(1.dp, SurfaceBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Tv,
                                    contentDescription = null,
                                    tint = if (uiState.activeTv?.id == tv.id) AmberPrimary else TextSecondary
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 12.dp)
                                ) {
                                    Text(tv.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                    Text(
                                        text = "${tv.brand.displayName} • ${tv.ipAddress}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                                IconButton(onClick = { viewModel.removeSavedTv(tv.id) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Forget TV",
                                        tint = TextMuted
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "SUPPORTED SMART TV BRANDS",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceCard,
                    border = BorderStroke(1.dp, SurfaceBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = AmberPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Quick Connection Tips",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                        }
                        Text(
                            text = "• Xiaomi / Mi TV / Redmi TV: Connects over Wi-Fi (port 6095 or Android TV LAN).\n" +
                                "• Samsung & LG: Accept the pairing prompt shown on your TV screen the first time you connect.\n" +
                                "• Roku / TCL / Hisense: Instant control over Wi-Fi (port 8060).\n" +
                                "• Sony Bravia: Enable IP Control in TV Network Settings.\n" +
                                "• Android TV / Google TV / Fire TV: Works over the same Wi-Fi LAN.\n" +
                                "• Built-in IR Blaster: ${if (uiState.hasIrEmitter) "Supported on this phone!" else "Not present on this phone; Wi-Fi control active."}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }

                Text(
                    text = "Remotio is an independent app and is not affiliated with, endorsed by, or sponsored by Samsung, LG, Sony, Roku, Xiaomi, Amazon, Google, TCL, Hisense, or any other TV manufacturer. All brand names and trademarks belong to their respective owners and are used only to describe compatibility.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )

                Spacer(modifier = Modifier.heightIn(min = 12.dp))
            }
        }
    }

    if (showWifiTvPicker) {
        DevicePickerBottomSheet(
            discoveredTvs = uiState.discoveredTvs,
            savedTvs = uiState.savedTvs,
            activeTv = uiState.activeTv,
            isScanning = uiState.isScanning,
            isWifiConnected = uiState.isWifiConnected,
            hasIrEmitter = uiState.hasIrEmitter,
            onStartScan = { viewModel.startDiscovery() },
            onSelectTv = { device ->
                viewModel.connectToDevice(device)
            },
            onManualConnect = { name, ip, brand, psk ->
                viewModel.connectManualIp(name, ip, brand, psk)
            },
            onRemoveSavedTv = viewModel::removeSavedTv,
            onDismiss = {
                viewModel.stopDiscovery()
                showWifiTvPicker = false
            }
        )
    }
}

@Composable
private fun SettingsToggleCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, SurfaceBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = AmberPrimary,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag(testTag),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = AmberPrimary,
                    uncheckedThumbColor = TextSecondary,
                    uncheckedTrackColor = ObsidianBg
                )
            )
        }
    }
}
