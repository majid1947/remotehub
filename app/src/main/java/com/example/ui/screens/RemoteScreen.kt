package com.example.ui.screens

import android.app.Activity
import com.example.data.ads.AdMobConfig
import com.example.ui.components.openPlayStorePage
import com.example.ui.components.RatePromptDialog
import com.example.ui.components.OnboardingGuideDialog
import com.example.MainActivity
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.compose.runtime.DisposableEffect
import com.example.voice.SpeechCapture
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.speech.RecognizerIntent
import android.content.Intent
import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.model.ConnectionStatus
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
import com.example.ui.sheets.CastBottomSheet
import com.example.ui.sheets.PairingBottomSheet
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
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
    var showUnlockDialog by remember { mutableStateOf(false) }
    var showAdFreeDialog by remember { mutableStateOf(false) }
    var showCastSheet by remember { mutableStateOf(false) }
    val toolsUnlocked = uiState.areToolsUnlocked

    fun watchRewardedAd() {
        val activity = context as? Activity
        if (activity != null) {
            viewModel.adMobManager.showRewardedAd(
                activity = activity,
                onRewardEarned = { viewModel.grantAdFreeBreak() },
                onUnavailable = { reason -> viewModel.notifyMessage(reason) }
            )
        }
    }

    // Interstitial ad after the user's own actions (paced by the ViewModel).
    LaunchedEffect(Unit) {
        viewModel.interstitialRequests.collect {
            val activity = context as? Activity ?: return@collect
            viewModel.adMobManager.showInterstitialAd(activity) { viewModel.markInterstitialShown() }
        }
    }


    // Voice control. 1st choice: the phone's own voice screen. If the phone has none, listen inside the app.
    val speech = remember { SpeechCapture(context) }
    var isListening by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { speech.stop() } }

    // Phone volume buttons control the TV volume while this screen is open.
    DisposableEffect(Unit) {
        val activity = context as? MainActivity
        activity?.volumeKeyHandler = { up -> viewModel.onPhoneVolumeKey(up) }
        onDispose { activity?.volumeKeyHandler = null }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val heard = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                .orEmpty()
            if (heard.isEmpty()) {
                viewModel.notifyMessage("Didn't catch that. Try again.")
            } else {
                viewModel.handleVoiceResults(heard)
            }
        } else {
            // The phone's voice screen closed without a result (cancelled, no mic
            // permission at the OS level, or no network) - previously this showed
            // nothing at all, which looked like the button did nothing.
            viewModel.notifyMessage("Voice search was closed. Try again, or check the phone's microphone permission.")
        }
    }

    fun listenInsideApp() {
        isListening = true
        speech.start(
            onHeard = { heard ->
                isListening = false
                viewModel.handleVoiceResults(heard)
            },
            onFailure = { message ->
                isListening = false
                viewModel.notifyMessage(message)
            }
        )
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) listenInsideApp()
        else viewModel.notifyMessage("Allow the microphone to use voice commands.")
    }

    fun startVoiceControl() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a command, e.g. \"volume up\"")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 4)
        }
        try {
            speechLauncher.launch(intent)
        } catch (e: ActivityNotFoundException) {
            if (!speech.isAvailable()) {
                viewModel.notifyMessage(SpeechCapture.UNAVAILABLE_MESSAGE)
            } else if (
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                listenInsideApp()
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    // A locked control was pressed -> explain and offer the rewarded ad.
    LaunchedEffect(Unit) {
        viewModel.unlockRequests.collect { showUnlockDialog = true }
    }

    // When the free preview / ad-free time ends, close the locked sheets (Type, Apps).
    LaunchedEffect(toolsUnlocked) {
        if (!toolsUnlocked) {
            showKeyboardSheet = false
            showAppsSheet = false
        } else {
            showUnlockDialog = false
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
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
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            // Banner is pinned to the bottom so it is always visible (not hidden below the
            // scroll). Gap above it keeps it away from the remote buttons (no accidental taps).
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AdMobBannerBar(
                    isAdFreeActive = uiState.isAdFreeActive && AdMobConfig.HIDE_BANNER_WHEN_AD_FREE,
                    isSdkReady = isSdkReady,
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 6.dp)
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                ),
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
                    onSettingsClick = onNavigateToSettings,
                    adFreeRemainingSeconds = if (AdMobConfig.HIDE_WATCH_CARD_WHEN_AD_FREE) uiState.adFreeRemainingSeconds else 0L,
                    onAdFreeClick = { showAdFreeDialog = true },
                    onDisconnectClick = { viewModel.disconnectTv() }
                )

                // The TV name + status already sit in the bar above, so the extra green
                // "Ready" banner is no longer shown while connected.
                if (uiState.connectionStatus != ConnectionStatus.CONNECTED) {
                    ConnectionStatusBanner(
                        activeTv = uiState.activeTv,
                        connectionStatus = uiState.connectionStatus,
                        statusMessage = uiState.statusMessage,
                        onReconnectClick = { viewModel.reconnectActiveTv() },
                        onDisconnectClick = { viewModel.disconnectTv() }
                    )
                }

                // After a rewarded ad the big card disappears; a small timer circle in the
                // top bar shows the remaining ad-free time instead.
                if (!uiState.isAdFreeActive || !AdMobConfig.HIDE_WATCH_CARD_WHEN_AD_FREE) {
                    AdWatchFrontCard(
                        adFreeRemainingSeconds = uiState.adFreeRemainingSeconds,
                        previewRemainingSeconds = uiState.previewRemainingSeconds,
                        isRewardedAdLoading = uiState.isRewardedAdLoading,
                        onWatchAdClick = { watchRewardedAd() }
                    )
                }

                QuickActionRow(
                    onKeyPress = ::triggerKey,
                    onVoiceClick = { startVoiceControl() },
                    onCastClick = { showCastSheet = true },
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
                    onOpenKeyboard = {
                        if (toolsUnlocked) {
                            showKeyboardSheet = true
                        } else showUnlockDialog = true
                    },
                    onOpenNumpad = { showNumpadSheet = true },
                    onOpenApps = {
                        if (toolsUnlocked) {
                            showAppsSheet = true
                        } else showUnlockDialog = true
                    },
                    toolsLocked = !toolsUnlocked
                )

            }
        }
    }

    if (uiState.isLoaded && !uiState.onboardingDone) {
        OnboardingGuideDialog(onFinish = viewModel::finishOnboarding)
    }

    if (uiState.showRatingPrompt && uiState.onboardingDone) {
        RatePromptDialog(
            onRate = {
                openPlayStorePage(context)
                viewModel.dismissRatingPrompt()
            },
            onLater = viewModel::dismissRatingPrompt
        )
    }

    // Natural breaks for pop-up ads: closing the Apps / Type / Cast window, or returning from Settings.
    var wasSheetOpen by remember { mutableStateOf(false) }
    val anySheetOpen = showKeyboardSheet || showAppsSheet || showCastSheet
    LaunchedEffect(anySheetOpen) {
        if (wasSheetOpen && !anySheetOpen) viewModel.offerInterstitialBreak()
        wasSheetOpen = anySheetOpen
    }
    LaunchedEffect(Unit) { viewModel.onRemoteScreenShown() }

    if (isListening) {
        AlertDialog(
            onDismissRequest = {
                speech.stop()
                isListening = false
            },
            containerColor = SurfaceCard,
            title = { Text("Listening…", color = TextPrimary) },
            text = {
                Text(
                    "Say a command, e.g. \"volume up\", \"mute\" or \"open YouTube\".",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        speech.stop()
                        isListening = false
                    }
                ) { Text("Cancel", color = AmberPrimary) }
            }
        )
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
            },
            onRemoveSavedTv = viewModel::removeSavedTv,
            onDismiss = {
                viewModel.stopDiscovery()
                showDevicePicker = false
            }
        )
    }

    uiState.pairingPrompt?.let { prompt ->
        PairingBottomSheet(
            prompt = prompt,
            onSubmitCode = { code -> viewModel.submitPairingCode(code) },
            onRetry = { viewModel.startPairing(prompt.device) },
            onDismiss = { viewModel.dismissPairing() }
        )
    }

    if (showCastSheet) {
        CastBottomSheet(
            activeTv = uiState.activeTv,
            onDismiss = { showCastSheet = false }
        )
    }

    if (showAdFreeDialog && uiState.isAdFreeActive) {
        val remaining = uiState.adFreeRemainingSeconds
        val canExtend = remaining + com.example.data.ads.AdMobConfig.AD_FREE_DURATION_MS / 1000L <=
            com.example.data.ads.AdMobConfig.MAX_AD_FREE_MS / 1000L
        AlertDialog(
            onDismissRequest = { showAdFreeDialog = false },
            containerColor = SurfaceCard,
            title = { Text("Pop-up ads off", color = TextPrimary) },
            text = {
                Text(
                    String.format(
                        java.util.Locale.US,
                        "%d:%02d left. No pop-up ads until the timer ends.%s",
                        remaining / 60L,
                        remaining % 60L,
                        if (canExtend) "" else " You have reached the maximum of 2 hours."
                    ),
                    color = TextSecondary
                )
            },
            confirmButton = {
                if (canExtend) {
                    TextButton(
                        onClick = {
                            showAdFreeDialog = false
                            watchRewardedAd()
                        }
                    ) { Text("Watch ad • +30 min", color = AmberPrimary) }
                }
            },
            dismissButton = {
                TextButton(onClick = { showAdFreeDialog = false }) {
                    Text("Close", color = TextSecondary)
                }
            }
        )
    }

    if (showUnlockDialog && !toolsUnlocked) {
        AlertDialog(
            onDismissRequest = { showUnlockDialog = false },
            containerColor = SurfaceCard,
            title = { Text("Unlock the remote", color = TextPrimary) },
            text = {
                Text(
                    "Up, Down, Left, Right, OK, Back, Home, Input, Type and Apps need a short ad. " +
                        "Watch one to unlock everything for 30 minutes and stop pop-up ads. " +
                        "Power, Volume, Channel and 123 always stay free.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUnlockDialog = false
                        watchRewardedAd()
                    }
                ) { Text("Watch ad", color = AmberPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { showUnlockDialog = false }) {
                    Text("Not now", color = TextSecondary)
                }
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
