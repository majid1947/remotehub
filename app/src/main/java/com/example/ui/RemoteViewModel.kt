package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.ads.AdMobConfig
import com.example.data.ads.AdMobManager
import com.example.data.prefs.PreferencesStore
import com.example.data.tv.TvConnectionManager
import com.example.data.tv.TvDiscoveryManager
import com.example.model.CommandDispatchResult
import com.example.model.ConnectionStatus
import com.example.model.ControlMode
import com.example.model.RemoteKey
import com.example.model.ShortcutOption
import com.example.model.PairingMode
import com.example.model.PairingNeededException
import com.example.model.PairingPrompt
import com.example.model.TvBrand
import com.example.model.TvDevice
import com.example.model.requiresUnlock
import com.example.voice.VoiceAction
import com.example.voice.VoiceCommandParser
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RemoteUiState(
    val savedTvs: List<TvDevice> = emptyList(),
    val activeTv: TvDevice? = null,
    val discoveredTvs: List<TvDevice> = emptyList(),
    val isScanning: Boolean = false,
    val isWifiConnected: Boolean = true,
    val wifiIpAddress: String? = null,
    val hasIrEmitter: Boolean = false,
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val statusMessage: String? = null,
    val controlMode: ControlMode = ControlMode.DPAD,
    val hapticsEnabled: Boolean = true,
    val autoReconnect: Boolean = true,
    val leftShortcut: ShortcutOption? = null,
    val rightShortcut: ShortcutOption? = null,
    val adFreeRemainingSeconds: Long = 0L,
    val isRewardedAdReady: Boolean = false,
    val isRewardedAdLoading: Boolean = false,
    val lastKeyPressed: RemoteKey? = null,
    /** true once saved TVs/settings were read from disk (used to end the loading screen). */
    val isLoaded: Boolean = false,
    /** Seconds left of the daily free preview of the locked tools (Type, 123, Apps). */
    val previewRemainingSeconds: Long = 0L,
    /** Non-null while the "Pair your device" popup is open. */
    val pairingPrompt: PairingPrompt? = null,
    /** false until the first-run guide was finished (default true so nothing shows before prefs load). */
    val onboardingDone: Boolean = true,
    val showRatingPrompt: Boolean = false,
    val volumeButtonsControlTv: Boolean = true
) {
    val isAdFreeActive: Boolean
        get() = adFreeRemainingSeconds > 0L

    /** Type / 123 / Apps work only during the free preview or while an ad-free break is active. */
    val areToolsUnlocked: Boolean
        get() = !AdMobConfig.LOCK_ENABLED || isAdFreeActive || previewRemainingSeconds > 0L
}

/** The rating request appears after this many successful key presses (about a week of normal use). */
private const val RATING_AFTER_KEY_PRESSES = 80L

class RemoteViewModel(
    private val preferencesStore: PreferencesStore,
    private val discoveryManager: TvDiscoveryManager,
    private val connectionManager: TvConnectionManager,
    val adMobManager: AdMobManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        RemoteUiState(
            isWifiConnected = discoveryManager.isWifiConnected(),
            wifiIpAddress = discoveryManager.getLocalIpv4Address(),
            hasIrEmitter = discoveryManager.hasIrEmitter()
        )
    )
    val uiState: StateFlow<RemoteUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    /** Emitted when a locked control is pressed while the remote is locked. */
    private val _unlockRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val unlockRequests: SharedFlow<Unit> = _unlockRequests.asSharedFlow()

    private var discoveryJob: Job? = null
    private var adFreeUntilMs: Long = 0L
    private var previewUntilMs: Long = 0L
    private var lastPreviewGrantMs: Long = 0L

    // ---- one-time rating request / phone volume buttons ----
    private var keyPressTotal = 0L
    private var ratingAlreadyAsked = true // stays true until saved prefs say otherwise
    private var lastVolumeKeyMs = 0L

    // ---- Interstitial pacing (ads after the user's own actions, never while ad-free) ----
    private val sessionStartMs = System.currentTimeMillis()
    private var actionsSinceAd = 0
    private var lastActionMs = 0L
    private var lastInterstitialMs = 0L
    private val _interstitialRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val interstitialRequests: SharedFlow<Unit> = _interstitialRequests.asSharedFlow()

    /** Call after a real user action. Asks the screen to show an ad when pacing rules allow it. */
    fun registerAdAction() {
        if (remainingAdFreeSeconds() > 0L) return // rewarded ad watched: no pop-up ads
        actionsSinceAd++
        lastActionMs = System.currentTimeMillis()
    }

    /**
     * A natural break: the user just closed a window or came back from Settings. A pop-up ad may be shown
     * here, but only if the user really used the remote since the last ad, is not in the middle of
     * pressing keys, and enough time has passed. Never while pairing, and never in ad-free time.
     */
    fun offerInterstitialBreak() {
        if (remainingAdFreeSeconds() > 0L) return
        if (_uiState.value.pairingPrompt != null) return
        val now = System.currentTimeMillis()
        if (actionsSinceAd < AdMobConfig.INTERSTITIAL_MIN_ACTIONS) return
        if (now - sessionStartMs < AdMobConfig.INTERSTITIAL_START_GRACE_MS) return
        if (now - lastActionMs < AdMobConfig.INTERSTITIAL_QUIET_AFTER_KEY_MS) return
        if (lastInterstitialMs != 0L && now - lastInterstitialMs < AdMobConfig.INTERSTITIAL_MIN_GAP_MS) return
        _interstitialRequests.tryEmit(Unit)
    }

    private var leftRemoteScreen = false

    /** Called when the user opens Settings. */
    fun onRemoteScreenLeft() {
        leftRemoteScreen = true
    }

    /** Called when the remote screen is shown; coming back from Settings is a natural break. */
    fun onRemoteScreenShown() {
        if (leftRemoteScreen) {
            leftRemoteScreen = false
            offerInterstitialBreak()
        }
    }

    /** Called only when an interstitial really appeared, so a missing ad does not waste the slot. */
    fun markInterstitialShown() {
        actionsSinceAd = 0
        lastInterstitialMs = System.currentTimeMillis()
    }
    private var didAttemptAutoReconnect = false

    init {
        observePreferences()
        observeAds()
        startAdTimersTicker()
    }

    /**
     * Remaining ad-free time, never more than the stacking cap (2 hours). Capping it stops a changed phone
     * clock (or edited saved data) from giving more than the 30 minutes that was really earned.
     */
    private fun remainingAdFreeSeconds(): Long =
        ((adFreeUntilMs - System.currentTimeMillis()) / 1000L)
            .coerceIn(0L, AdMobConfig.MAX_AD_FREE_MS / 1000L)

    private fun remainingPreviewSeconds(): Long =
        ((previewUntilMs - System.currentTimeMillis()) / 1000L)
            .coerceIn(0L, AdMobConfig.FREE_PREVIEW_MS / 1000L)

    /** Starts the free preview once per day, right after a TV connects successfully. */
    private fun maybeStartFreePreview() {
        if (!AdMobConfig.LOCK_ENABLED) return
        val now = System.currentTimeMillis()
        val sinceLast = now - lastPreviewGrantMs
        if (lastPreviewGrantMs != 0L && sinceLast in 0 until AdMobConfig.FREE_PREVIEW_COOLDOWN_MS) return
        if (lastPreviewGrantMs != 0L && sinceLast < 0L) return // clock moved back: no new preview
        previewUntilMs = now + AdMobConfig.FREE_PREVIEW_MS
        lastPreviewGrantMs = now
        val until = previewUntilMs
        viewModelScope.launch { preferencesStore.setFreePreview(until, now) }
        _uiState.update { it.copy(previewRemainingSeconds = remainingPreviewSeconds()) }
    }

    private fun observePreferences() {
        viewModelScope.launch {
            preferencesStore.preferencesFlow.collect { prefs ->
                val activeTv = prefs.savedTvs.firstOrNull { it.id == prefs.activeTvId }
                    ?: prefs.savedTvs.firstOrNull()
                adFreeUntilMs = prefs.adFreeUntilEpochMs
                previewUntilMs = prefs.previewUntilEpochMs
                lastPreviewGrantMs = prefs.lastPreviewGrantEpochMs
                keyPressTotal = maxOf(keyPressTotal, prefs.successfulKeyPresses)
                ratingAlreadyAsked = prefs.ratingAsked
                val remainingSec = remainingAdFreeSeconds()

                _uiState.update { state ->
                    state.copy(
                        savedTvs = prefs.savedTvs,
                        activeTv = activeTv,
                        hapticsEnabled = prefs.hapticsEnabled,
                        autoReconnect = prefs.autoReconnect,
                        onboardingDone = prefs.onboardingDone,
                        volumeButtonsControlTv = prefs.volumeButtonsControlTv,
                        leftShortcut = prefs.leftShortcut,
                        rightShortcut = prefs.rightShortcut,
                        adFreeRemainingSeconds = remainingSec,
                        previewRemainingSeconds = remainingPreviewSeconds(),
                        isLoaded = true
                    )
                }

                if (!didAttemptAutoReconnect && prefs.autoReconnect && activeTv != null) {
                    didAttemptAutoReconnect = true
                    connectToDevice(activeTv, silent = true)
                }
            }
        }
    }

    private fun observeAds() {
        viewModelScope.launch {
            adMobManager.isRewardedReady.collect { ready ->
                _uiState.update { it.copy(isRewardedAdReady = ready) }
            }
        }
        viewModelScope.launch {
            adMobManager.isRewardedLoading.collect { loading ->
                _uiState.update { it.copy(isRewardedAdLoading = loading) }
            }
        }
    }

    private fun startAdTimersTicker() {
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                val remainingFreeSec = remainingAdFreeSeconds()
                val remainingPreviewSec = remainingPreviewSeconds()
                val state = _uiState.value
                if (state.adFreeRemainingSeconds != remainingFreeSec ||
                    state.previewRemainingSeconds != remainingPreviewSec
                ) {
                    _uiState.update {
                        it.copy(
                            adFreeRemainingSeconds = remainingFreeSec,
                            previewRemainingSeconds = remainingPreviewSec
                        )
                    }
                }
            }
        }
    }

    fun refreshWifiStatus() {
        _uiState.update {
            it.copy(
                isWifiConnected = discoveryManager.isWifiConnected(),
                wifiIpAddress = discoveryManager.getLocalIpv4Address(),
                hasIrEmitter = discoveryManager.hasIrEmitter()
            )
        }
    }

    fun startDiscovery() {
        discoveryJob?.cancel()
        _uiState.update {
            it.copy(
                isScanning = true,
                isWifiConnected = discoveryManager.isWifiConnected(),
                wifiIpAddress = discoveryManager.getLocalIpv4Address(),
                hasIrEmitter = discoveryManager.hasIrEmitter()
            )
        }
        discoveryJob = viewModelScope.launch {
            discoveryManager.discoverTvs().collect { update ->
                _uiState.update { state ->
                    state.copy(
                        discoveredTvs = update.devices,
                        isScanning = update.isScanning,
                        isWifiConnected = update.isWifiConnected
                    )
                }
            }
        }
    }

    fun stopDiscovery() {
        discoveryJob?.cancel()
        _uiState.update { it.copy(isScanning = false) }
    }

    fun connectToDevice(requestedDevice: TvDevice, silent: Boolean = false) {
        viewModelScope.launch {
            // A TV picked from the scan list carries no saved pairing data. Keep what was saved before
            // (trusted flag, Samsung/LG token, Sony key) so the same TV never asks to be paired twice.
            val saved = _uiState.value.savedTvs.firstOrNull {
                it.id == requestedDevice.id ||
                    (it.ipAddress == requestedDevice.ipAddress && it.brand == requestedDevice.brand)
            }
            val device = if (saved == null) requestedDevice else requestedDevice.copy(
                clientKey = requestedDevice.clientKey ?: saved.clientKey,
                psk = requestedDevice.psk ?: saved.psk
            )
            val needsAllowOnTv = !silent && device.clientKey == null &&
                (device.brand == TvBrand.SAMSUNG || device.brand == TvBrand.LG_WEBOS)
            _uiState.update {
                it.copy(
                    activeTv = device,
                    connectionStatus = ConnectionStatus.CONNECTING,
                    statusMessage = "Connecting to ${device.name}...",
                    pairingPrompt = if (needsAllowOnTv) allowOnTvPrompt(device) else it.pairingPrompt
                )
            }
            preferencesStore.saveOrUpdateTv(device, makeActive = true)

            val result = connectionManager.connect(device) { updatedToken ->
                viewModelScope.launch {
                    val updatedDevice = device.copy(
                        clientKey = updatedToken,
                        lastConnectedEpochMs = System.currentTimeMillis()
                    )
                    preferencesStore.saveOrUpdateTv(updatedDevice, makeActive = true)
                }
            }

            result.onSuccess { connectedDevice ->
                preferencesStore.saveOrUpdateTv(connectedDevice, makeActive = true)
                _uiState.update {
                    it.copy(
                        activeTv = connectedDevice,
                        connectionStatus = ConnectionStatus.CONNECTED,
                        statusMessage = if (connectedDevice.isIrFallback) {
                            "Universal IR ready"
                        } else {
                            "Connected • ${connectedDevice.ipAddress}"
                        },
                        pairingPrompt = null
                    )
                }
                maybeStartFreePreview()
                if (!silent) {
                    _events.tryEmit("Connected to ${connectedDevice.name}")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        connectionStatus = if (err is PairingNeededException) {
                            ConnectionStatus.PAIRING_REQUIRED
                        } else {
                            ConnectionStatus.DISCONNECTED
                        },
                        statusMessage = err.message ?: "Make sure the TV is on and on the same Wi-Fi.",
                        // Keep the "accept on TV" popup open, but show what went wrong.
                        pairingPrompt = it.pairingPrompt
                            ?.takeIf { prompt -> prompt.mode == PairingMode.ACCEPT_ON_TV }
                            ?.copy(
                                isBusy = false,
                                error = err.message ?: "The TV did not respond. Try again."
                            )
                    )
                }
                if (err is PairingNeededException && !silent) {
                    startPairing(device)
                } else if (!silent) {
                    _events.tryEmit(err.message ?: "Could not connect to ${device.name}")
                }
            }
        }
    }

    fun connectManualIp(
        name: String,
        ipAddress: String,
        brand: TvBrand,
        psk: String? = null
    ) {
        val cleanIp = ipAddress.trim()
        if (cleanIp.isEmpty() && brand != TvBrand.UNIVERSAL_IR) {
            _events.tryEmit("Enter a valid TV IP address (e.g. 192.168.1.42)")
            return
        }
        val device = TvDevice(
            id = if (brand == TvBrand.UNIVERSAL_IR) "ir_universal" else "${brand.name}_$cleanIp",
            name = name.trim().ifBlank { brand.displayName },
            ipAddress = if (brand == TvBrand.UNIVERSAL_IR) "IR Blaster" else cleanIp,
            port = brand.defaultPort,
            brand = brand,
            psk = psk?.trim()?.takeIf { it.isNotBlank() },
            isIrFallback = brand == TvBrand.UNIVERSAL_IR
        )
        connectToDevice(device)
    }

    fun reconnectActiveTv() {
        val tv = _uiState.value.activeTv
        if (tv != null) {
            connectToDevice(tv)
        } else {
            _events.tryEmit("Choose or scan for a TV first")
        }
    }

    fun disconnectTv() {
        connectionManager.disconnect()
        _uiState.update {
            it.copy(
                connectionStatus = ConnectionStatus.DISCONNECTED,
                statusMessage = "Disconnected"
            )
        }
    }

    fun removeSavedTv(tvId: String) {
        viewModelScope.launch {
            if (_uiState.value.activeTv?.id == tvId) {
                connectionManager.disconnect()
                _uiState.update {
                    it.copy(connectionStatus = ConnectionStatus.DISCONNECTED, statusMessage = null)
                }
            }
            preferencesStore.removeTv(tvId)
        }
    }

    fun sendKey(key: RemoteKey) {
        val state = _uiState.value
        val activeTv = state.activeTv
        if (activeTv == null) {
            _events.tryEmit("Tap \"Choose a TV\" above to pair your Smart TV")
            return
        }

        _uiState.update { it.copy(lastKeyPressed = key) }
        viewModelScope.launch {
            if (state.connectionStatus != ConnectionStatus.CONNECTED) {
                val connectRes = connectionManager.connect(activeTv)
                if (connectRes.isFailure) {
                    val failure = connectRes.exceptionOrNull()
                    if (failure is PairingNeededException) {
                        startPairing(activeTv)
                        return@launch
                    }
                    val msg = failure?.message ?: "TV not connected. Tap Reconnect."
                    _events.tryEmit(msg)
                    return@launch
                } else {
                    _uiState.update {
                        it.copy(
                            connectionStatus = ConnectionStatus.CONNECTED,
                            statusMessage = "Connected • ${activeTv.ipAddress}"
                        )
                    }
                    maybeStartFreePreview()
                }
            }

            // Locked controls (Up/Down/Left/Right/OK/Back/Home/Input) need the free preview or an ad.
            if (AdMobConfig.LOCK_ENABLED && key.requiresUnlock() && !_uiState.value.areToolsUnlocked) {
                _unlockRequests.tryEmit(Unit)
                return@launch
            }

            when (val res = connectionManager.sendKey(key)) {
                is CommandDispatchResult.Sent -> {
                    if (key.requiresUnlock()) registerAdAction()
                    noteSuccessfulKeyPress()
                }
                is CommandDispatchResult.PairingRequired -> {
                    _uiState.update {
                        it.copy(
                            connectionStatus = ConnectionStatus.PAIRING_REQUIRED,
                            statusMessage = res.hint
                        )
                    }
                    if (activeTv.brand == TvBrand.ANDROID_TV || activeTv.brand == TvBrand.XIAOMI_TV ||
                        activeTv.brand == TvBrand.SONY_BRAVIA
                    ) {
                        startPairing(activeTv) // "Pair your device" popup
                    } else {
                        _events.tryEmit(res.hint)
                    }
                }
                is CommandDispatchResult.Failed -> {
                    // A TV that keeps a live session (Android TV / Xiaomi) silently retries and
                    // reconnects on the next key press by itself, so one rejected key (e.g. a
                    // keycode this particular TV doesn't support) shouldn't flip the whole UI to
                    // "Disconnected" while everything else is still working fine.
                    val staysConnected = activeTv.brand == TvBrand.ANDROID_TV ||
                        activeTv.brand == TvBrand.XIAOMI_TV
                    _uiState.update {
                        it.copy(
                            connectionStatus = if (staysConnected) {
                                ConnectionStatus.CONNECTED
                            } else {
                                ConnectionStatus.DISCONNECTED
                            },
                            statusMessage = if (staysConnected) it.statusMessage else res.message
                        )
                    }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun sendKeyboardText(text: String) {
        if (text.isBlank()) return
        if (AdMobConfig.LOCK_ENABLED && !_uiState.value.areToolsUnlocked) {
            _unlockRequests.tryEmit(Unit)
            return
        }
        viewModelScope.launch {
            when (val res = connectionManager.sendText(text)) {
                is CommandDispatchResult.Sent -> {
                    _events.tryEmit("Sent to TV")
                    registerAdAction()
                }
                is CommandDispatchResult.PairingRequired -> _events.tryEmit(res.hint)
                is CommandDispatchResult.Failed -> _events.tryEmit(res.message)
            }
        }
    }

    fun setControlMode(mode: ControlMode) {
        _uiState.update { it.copy(controlMode = mode) }
    }

    fun assignShortcut(isLeft: Boolean, option: ShortcutOption?) {
        viewModelScope.launch {
            preferencesStore.setShortcut(isLeft, option)
        }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setHapticsEnabled(enabled)
        }
    }

    fun setVolumeButtonsControlTv(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setVolumeButtonsControlTv(enabled) }
    }

    /** Phone volume buttons -> TV volume. Returns true when the key was used (so the phone volume stays unchanged). */
    fun onPhoneVolumeKey(up: Boolean): Boolean {
        val state = _uiState.value
        if (state.activeTv == null) return false
        if (!state.volumeButtonsControlTv || state.connectionStatus != ConnectionStatus.CONNECTED) return false
        if (state.pairingPrompt != null) return false
        val now = System.currentTimeMillis()
        if (now - lastVolumeKeyMs < 140L) return true // holding the button: do not flood the TV
        lastVolumeKeyMs = now
        sendKey(if (up) RemoteKey.VOL_UP else RemoteKey.VOL_DOWN)
        return true
    }

    fun finishOnboarding() {
        _uiState.update { it.copy(onboardingDone = true) }
        viewModelScope.launch { preferencesStore.setOnboardingDone() }
    }

    fun dismissRatingPrompt() {
        _uiState.update { it.copy(showRatingPrompt = false) }
    }

    /** Counts real use. After a lot of use the rating request is shown once, and never again. */
    private fun noteSuccessfulKeyPress() {
        keyPressTotal++
        if (keyPressTotal % 10L == 0L) {
            val total = keyPressTotal
            viewModelScope.launch { preferencesStore.setSuccessfulKeyPresses(total) }
        }
        val state = _uiState.value
        if (!ratingAlreadyAsked &&
            keyPressTotal >= RATING_AFTER_KEY_PRESSES &&
            state.onboardingDone &&
            state.pairingPrompt == null &&
            !state.showRatingPrompt
        ) {
            ratingAlreadyAsked = true
            viewModelScope.launch { preferencesStore.setRatingAsked() }
            _uiState.update { it.copy(showRatingPrompt = true) }
        }
    }

    fun setAutoReconnect(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setAutoReconnect(enabled)
        }
    }

    fun grantAdFreeBreak() {
        // Stack on top of any time left, capped at MAX_AD_FREE_MS.
        val now = System.currentTimeMillis()
        val base = maxOf(now, adFreeUntilMs)
        val until = minOf(base + AdMobConfig.AD_FREE_DURATION_MS, now + AdMobConfig.MAX_AD_FREE_MS)
        adFreeUntilMs = until
        viewModelScope.launch {
            preferencesStore.setAdFreeUntil(until)
        }
        _uiState.update {
            it.copy(adFreeRemainingSeconds = remainingAdFreeSeconds())
        }
    }

    // ---------------------------------------------------------------------------------
    // Pairing popup ("Pair your device") + device trust
    // ---------------------------------------------------------------------------------

    private fun allowOnTvPrompt(device: TvDevice) = PairingPrompt(
        device = device,
        mode = PairingMode.ACCEPT_ON_TV,
        message = "Look at your TV and choose Allow / Yes to trust this phone. You only do this once.",
        isBusy = true
    )

    /** Opens the "Pair your device" popup and starts the pairing for this TV. */
    fun startPairing(device: TvDevice? = _uiState.value.activeTv) {
        val tv = device ?: run {
            _events.tryEmit("Choose a TV first")
            return
        }
        when (tv.brand) {
            TvBrand.SAMSUNG, TvBrand.LG_WEBOS -> {
                _uiState.update { it.copy(pairingPrompt = allowOnTvPrompt(tv)) }
                connectToDevice(tv) // makes the TV show its Allow prompt
            }

            TvBrand.ANDROID_TV, TvBrand.XIAOMI_TV, TvBrand.SONY_BRAVIA -> viewModelScope.launch {
                _uiState.update {
                    it.copy(
                        pairingPrompt = PairingPrompt(
                            device = tv,
                            mode = PairingMode.ENTER_CODE,
                            message = "Contacting your TV…",
                            isBusy = true
                        )
                    )
                }
                connectionManager.startPairing(tv)
                    .onSuccess { challenge ->
                        _uiState.update {
                            it.copy(
                                pairingPrompt = PairingPrompt(
                                    device = tv,
                                    mode = PairingMode.ENTER_CODE,
                                    message = challenge.message,
                                    codeLength = challenge.codeLength,
                                    hexCode = challenge.hexCode,
                                    canEnterCode = true
                                )
                            )
                        }
                    }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(
                                pairingPrompt = PairingPrompt(
                                    device = tv,
                                    mode = PairingMode.ENTER_CODE,
                                    message = "We could not start pairing.",
                                    error = err.message ?: "The TV did not answer.",
                                    canEnterCode = false
                                )
                            )
                        }
                    }
            }

            else -> {
                _events.tryEmit("${tv.brand.displayName} needs no pairing code.")
                connectToDevice(tv)
            }
        }
    }

    /** The user typed the code that the TV shows. */
    fun submitPairingCode(code: String) {
        val prompt = _uiState.value.pairingPrompt ?: return
        if (prompt.mode != PairingMode.ENTER_CODE || prompt.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(pairingPrompt = prompt.copy(isBusy = true, error = null)) }
            connectionManager.finishPairing(prompt.device, code)
                .onSuccess { paired ->
                    preferencesStore.saveOrUpdateTv(paired, makeActive = true)
                    _uiState.update { it.copy(pairingPrompt = null, activeTv = paired) }
                    _events.tryEmit("Paired with ${paired.name}. This phone is now trusted - no code needed next time.")
                    connectToDevice(paired)
                }
                .onFailure { err ->
                    val retryable = err is IllegalArgumentException
                    _uiState.update {
                        it.copy(
                            pairingPrompt = prompt.copy(
                                isBusy = false,
                                error = err.message ?: "Pairing failed. Try again.",
                                canEnterCode = retryable
                            )
                        )
                    }
                }
        }
    }

    fun dismissPairing() {
        connectionManager.cancelPairing()
        _uiState.update { it.copy(pairingPrompt = null) }
    }

    // ---------------------------------------------------------------------------------
    // Voice control
    // ---------------------------------------------------------------------------------

    /** [results] are the alternatives returned by the phone's speech recognizer, best first. */
    fun handleVoiceResults(results: List<String>) {
        val spoken = results.firstOrNull { it.isNotBlank() } ?: return
        val match = results.firstNotNullOfOrNull { text ->
            VoiceCommandParser.parse(text).takeIf { it != VoiceAction.Unknown }?.let { text to it }
        }
        if (match == null) {
            _events.tryEmit("Didn't catch a command in \"$spoken\". Try \"volume up\" or \"open YouTube\".")
            return
        }
        val (text, action) = match
        _events.tryEmit("Heard: \"$text\"")
        when (action) {
            is VoiceAction.Keys -> viewModelScope.launch {
                action.keys.forEach { key ->
                    sendKey(key)
                    delay(180L)
                }
            }
            is VoiceAction.Text -> sendKeyboardText(action.text)
            VoiceAction.Unknown -> Unit
        }
    }

    fun notifyMessage(msg: String) {
        _events.tryEmit(msg)
    }

    override fun onCleared() {
        discoveryJob?.cancel()
        connectionManager.disconnect()
        super.onCleared()
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RemoteViewModel(
                preferencesStore = container.preferencesStore,
                discoveryManager = container.discoveryManager,
                connectionManager = container.connectionManager,
                adMobManager = container.adMobManager
            ) as T
        }
    }
}
