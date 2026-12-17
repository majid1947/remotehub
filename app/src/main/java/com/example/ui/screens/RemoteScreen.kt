package com.example.ui.screens

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.RemoteKey
import com.example.ui.RemoteViewModel
import com.example.ui.components.AdMobBannerBar
import com.example.ui.components.AdWatchFrontCard
import com.example.ui.components.ConnectionStatusBanner
import com.example.ui.components.NavigationPadSection
import com.example.ui.components.QuickActionRow
import com.example.ui.components.TopTvSelectorBar
import com.example.ui.components.VolumeChannelAndToolsDock
import com.example.ui.sheets.AppsLauncherBottomSheet
import com.example.ui.sheets.DevicePickerBottomSheet
import com.example.ui.sheets.KeyboardBottomSheet
import com.example.ui.sheets.NumpadBottomSheet
import com.example.ui.sheets.ShortcutPickerBottomSheet
import com.example.ui.theme.ObsidianBg

@Composable
fun RemoteScreen(
    viewModel: RemoteViewModel,
    onNavigateToSettings: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isSdkReady by viewModel.adMobManager.isSdkReady.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current

    var showDevicePicker by remember { mutableStateOf(false) }
    var showKeyboardSheet by remember { mutableStateOf(false) }
    var showNumpadSheet by remember { mutableStateOf(false) }
    var showAppsSheet by remember { mutableStateOf(false) }
    var editingLeftShortcut by remember { mutableStateOf<Boolean?>(null) }

    val anyModalOpen = showDevicePicker || showKeyboardSheet || showNumpadSheet ||
        showAppsSheet || editingLeftShortcut != null

    LaunchedEffect(anyModalOpen) {
        viewModel.setModalOverlayOpen(anyModalOpen)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.autoAdTrigger.collect {
            val activity = context as? Activity
            if (activity != null && !uiState.isAdFreeActive) {
                viewModel.adMobManager.showInterstitialIfReady(
                    activity = activity,
                    isAdFreeActive = uiState.isAdFreeActive,
                    onCompleted = { viewModel.onAutoAdFinished() }
                )
            } else {
                viewModel.onAutoAdFinished()
            }
        }
    }

    fun triggerKey(key: RemoteKey) {
        if (uiState.hapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        viewModel.sendKey(key)
    }

    Scaffold(
        containerColor = ObsidianBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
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
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TopTvSelectorBar(
                    activeTv = uiState.activeTv,
                    connectionStatus = uiState.connectionStatus,
                    onChooseTvClick = { showDevicePicker = true },
                    onSettingsClick = onNavigateToSettings
                )

                ConnectionStatusBanner(
                    activeTv = uiState.activeTv,
                    connectionStatus = uiState.connectionStatus,
                    statusMessage = uiState.statusMessage,
                    onReconnectClick = { viewModel.reconnectActiveTv() },
                    onScanClick = { showDevicePicker = true },
                    onDisconnectClick = { viewModel.disconnectTv() }
                )

                AdWatchFrontCard(
                    adFreeRemainingSeconds = uiState.adFreeRemainingSeconds,
                    autoAdCountdownSeconds = uiState.autoAdCountdownSeconds,
                    isRewardedAdLoading = uiState.isRewardedAdLoading,
                    onWatchAdClick = {
                        val activity = context as? Activity
                        if (activity != null) {
                            viewModel.adMobManager.showRewardedAd(
                                activity = activity,
                                onRewardEarned = { viewModel.grantAdFreeBreak() },
                                onUnavailable = { reason -> viewModel.notifyMessage(reason) }
                            )
                        }
                    }
                )

                QuickActionRow(
                    onKeyPress = ::triggerKey,
                    modifier = Modifier.padding(vertical = 2.dp)
                )

                NavigationPadSection(
                    controlMode = uiState.controlMode,
                    onControlModeChange = viewModel::setControlMode,
                    onKeyPress = ::triggerKey
                )

                VolumeChannelAndToolsDock(
                    leftShortcut = uiState.leftShortcut,
                    rightShortcut = uiState.rightShortcut,
                    onKeyPress = ::triggerKey,
                    onCustomizeShortcut = { isLeft -> editingLeftShortcut = isLeft },
                    onOpenKeyboard = { showKeyboardSheet = true },
                    onOpenNumpad = { showNumpadSheet = true },
                    onOpenApps = { showAppsSheet = true }
                )

                Spacer(modifier = Modifier.weight(1f, fill = false))

                AdMobBannerBar(
                    isAdFreeActive = uiState.isAdFreeActive,
                    isSdkReady = isSdkReady,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showDevicePicker) {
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
                val activity = context as? Activity
                if (activity != null) {
                    viewModel.adMobManager.showInterstitialIfReady(activity, uiState.isAdFreeActive)
                }
            },
            onRemoveSavedTv = viewModel::removeSavedTv,
            onDismiss = {
                viewModel.stopDiscovery()
                showDevicePicker = false
            }
        )
    }

    if (showKeyboardSheet) {
        KeyboardBottomSheet(
            onSendText = viewModel::sendKeyboardText,
            onKeyPress = ::triggerKey,
            onDismiss = { showKeyboardSheet = false }
        )
    }

    if (showNumpadSheet) {
        NumpadBottomSheet(
            onKeyPress = ::triggerKey,
            onDismiss = { showNumpadSheet = false }
        )
    }

    if (showAppsSheet) {
        AppsLauncherBottomSheet(
            onKeyPress = ::triggerKey,
            onDismiss = { showAppsSheet = false }
        )
    }

    editingLeftShortcut?.let { isLeft ->
        val current = if (isLeft) uiState.leftShortcut else uiState.rightShortcut
        ShortcutPickerBottomSheet(
            currentShortcut = current,
            onSelect = { option -> viewModel.assignShortcut(isLeft, option) },
            onDismiss = { editingLeftShortcut = null }
        )
    }
}
