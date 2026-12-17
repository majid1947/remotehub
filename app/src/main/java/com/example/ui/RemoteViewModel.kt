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
import com.example.model.TvBrand
import com.example.model.TvDevice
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
    val autoAdCountdownSeconds: Long = AdMobConfig.AUTO_AD_INTERVAL_SECONDS,
    val isRewardedAdReady: Boolean = false,
    val isRewardedAdLoading: Boolean = false,
    val lastKeyPressed: RemoteKey? = null
) {
    val isAdFreeActive: Boolean
        get() = adFreeRemainingSeconds > 0L
}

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

    private val _autoAdTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val autoAdTrigger: SharedFlow<Unit> = _autoAdTrigger.asSharedFlow()

    private var discoveryJob: Job? = null
    private var adFreeUntilMs: Long = 0L
    private var didAttemptAutoReconnect = false
    private var isModalOpen = false
    private var isAutoAdShowing = false

    init {
        observePreferences()
        observeAds()
        startAdTimersTicker()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            preferencesStore.preferencesFlow.collect { prefs ->
                val activeTv = prefs.savedTvs.firstOrNull { it.id == prefs.activeTvId }
                    ?: prefs.savedTvs.firstOrNull()
                adFreeUntilMs = prefs.adFreeUntilEpochMs
                val remainingSec = ((adFreeUntilMs - System.currentTimeMillis()) / 1000L)
                    .coerceAtLeast(0L)

                _uiState.update { state ->
                    state.copy(
                        savedTvs = prefs.savedTvs,
                        activeTv = activeTv,
                        hapticsEnabled = prefs.hapticsEnabled,
                        autoReconnect = prefs.autoReconnect,
                        leftShortcut = prefs.leftShortcut,
                        rightShortcut = prefs.rightShortcut,
                        adFreeRemainingSeconds = remainingSec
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
                val remainingFreeSec = ((adFreeUntilMs - System.currentTimeMillis()) / 1000L)
                    .coerceAtLeast(0L)

                if (remainingFreeSec > 0L) {
                    _uiState.update {
                        it.copy(
                            adFreeRemainingSeconds = remainingFreeSec,
                            autoAdCountdownSeconds = AdMobConfig.AUTO_AD_INTERVAL_SECONDS
                        )
                    }
                } else {
                    val currentAuto = _uiState.value.autoAdCountdownSeconds
                    if (!isModalOpen && !isAutoAdShowing) {
                        val nextAuto = (currentAuto - 1L).coerceAtLeast(0L)
                        _uiState.update {
                            it.copy(
                                adFreeRemainingSeconds = 0L,
                                autoAdCountdownSeconds = nextAuto
                            )
                        }
                        if (nextAuto == 0L) {
                            isAutoAdShowing = true
                            _autoAdTrigger.tryEmit(Unit)
                        }
                    } else if (_uiState.value.adFreeRemainingSeconds != 0L) {
                        _uiState.update { it.copy(adFreeRemainingSeconds = 0L) }
                    }
                }
            }
        }
    }

    fun setModalOverlayOpen(open: Boolean) {
        isModalOpen = open
    }

    fun onAutoAdFinished() {
        isAutoAdShowing = false
        _uiState.update {
            it.copy(autoAdCountdownSeconds = AdMobConfig.AUTO_AD_INTERVAL_SECONDS)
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

    fun connectToDevice(device: TvDevice, silent: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    activeTv = device,
                    connectionStatus = ConnectionStatus.CONNECTING,
                    statusMessage = "Connecting to ${device.name}..."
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
                        }
                    )
                }
                if (!silent) {
                    _events.tryEmit("Connected to ${connectedDevice.name}")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        connectionStatus = ConnectionStatus.DISCONNECTED,
                        statusMessage = err.message ?: "Make sure the TV is on and on the same Wi-Fi."
                    )
                }
                if (!silent) {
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
                    val msg = connectRes.exceptionOrNull()?.message
                        ?: "TV not connected. Tap Reconnect."
                    _events.tryEmit(msg)
                    return@launch
                } else {
                    _uiState.update {
                        it.copy(
                            connectionStatus = ConnectionStatus.CONNECTED,
                            statusMessage = "Connected • ${activeTv.ipAddress}"
                        )
                    }
                }
            }

            when (val res = connectionManager.sendKey(key)) {
                is CommandDispatchResult.Sent -> Unit
                is CommandDispatchResult.PairingRequired -> {
                    _uiState.update {
                        it.copy(
                            connectionStatus = ConnectionStatus.PAIRING_REQUIRED,
                            statusMessage = res.hint
                        )
                    }
                    _events.tryEmit(res.hint)
                }
                is CommandDispatchResult.Failed -> {
                    _uiState.update {
                        it.copy(
                            connectionStatus = ConnectionStatus.DISCONNECTED,
                            statusMessage = res.message
                        )
                    }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun sendKeyboardText(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            when (val res = connectionManager.sendText(text)) {
                is CommandDispatchResult.Sent -> _events.tryEmit("Sent to TV")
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

    fun setAutoReconnect(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setAutoReconnect(enabled)
        }
    }

    fun grantAdFreeBreak() {
        val until = System.currentTimeMillis() + AdMobConfig.AD_FREE_DURATION_MS
        adFreeUntilMs = until
        isAutoAdShowing = false
        viewModelScope.launch {
            preferencesStore.setAdFreeUntil(until)
        }
        _uiState.update {
            it.copy(
                adFreeRemainingSeconds = AdMobConfig.AD_FREE_DURATION_MS / 1000L,
                autoAdCountdownSeconds = AdMobConfig.AUTO_AD_INTERVAL_SECONDS
            )
        }
        _events.tryEmit("Ad breaks paused for 30 minutes!")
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
