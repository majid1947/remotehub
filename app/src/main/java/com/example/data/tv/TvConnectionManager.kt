package com.example.data.tv

import android.util.Base64
import com.example.model.CommandDispatchResult
import com.example.model.RemoteKey
import com.example.model.TvBrand
import com.example.model.TvDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLEncoder
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import com.example.model.PairingChallenge
import com.example.model.PairingNeededException
import okhttp3.Credentials
import org.json.JSONArray
import java.net.InetAddress
import java.security.KeyStore
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedTrustManager
import javax.net.ssl.X509TrustManager

class TvConnectionManager(
    private val irTransmitter: IrTransmitter
) {

    private val plainClient = OkHttpClient.Builder()
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(2500, TimeUnit.MILLISECONDS)
        .writeTimeout(2500, TimeUnit.MILLISECONDS)
        .build()

    // Used only for local LAN WSS connections (e.g., Samsung port 8002 / LG port 3001) that use TV self-signed certs
    private val lanWssClient: OkHttpClient by lazy {
        val systemTrust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            .apply { init(null as KeyStore?) }
            .trustManagers.filterIsInstance<X509TrustManager>().first()
        val lanTrust = LanAwareTrustManager(systemTrust)
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(lanTrust), SecureRandom())
        }
        OkHttpClient.Builder()
            .sslSocketFactory(sslContext.socketFactory, lanTrust)
            .hostnameVerifier { host, session ->
                isPrivateLanHost(host) ||
                    HttpsURLConnection.getDefaultHostnameVerifier().verify(host, session)
            }
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()
    }

    private var activeWebSocket: WebSocket? = null
    private var atvSession: AtvRemoteSession? = null
    private var pendingAtvPairing: AtvPairingSession? = null
    private var activeDevice: TvDevice? = null
    private var isSocketOpen = false
    private var lastClientKey: String? = null
    private var lgRequestId = 1

    suspend fun connect(
        device: TvDevice,
        onClientKeyUpdated: (String) -> Unit = {}
    ): Result<TvDevice> = withContext(Dispatchers.IO) {
        disconnect()
        activeDevice = device

        if (device.isIrFallback || device.brand == TvBrand.UNIVERSAL_IR) {
            return@withContext if (irTransmitter.hasIrEmitter()) {
                Result.success(device.copy(lastConnectedEpochMs = System.currentTimeMillis()))
            } else {
                Result.failure(IllegalStateException("This phone does not have a built-in IR blaster."))
            }
        }

        when (device.brand) {
            TvBrand.ROKU -> {
                val reachable = checkHttpReachable("http://${device.ipAddress}:${device.port}/query/device-info")
                    || checkTcpReachable(device.ipAddress, device.port)
                if (reachable) {
                    Result.success(device.copy(lastConnectedEpochMs = System.currentTimeMillis()))
                } else {
                    Result.failure(IllegalStateException("Could not reach Roku TV at ${device.ipAddress}:${device.port}."))
                }
            }

            TvBrand.SAMSUNG -> {
                val connected = openSamsungWebSocket(device, useSsl = false, onClientKeyUpdated)
                    || openSamsungWebSocket(device, useSsl = true, onClientKeyUpdated)
                if (connected) {
                    Result.success(
                        device.copy(
                            clientKey = lastClientKey ?: device.clientKey,
                            lastConnectedEpochMs = System.currentTimeMillis()
                        )
                    )
                } else {
                    Result.failure(IllegalStateException("Samsung TV did not respond on port 8001/8002. Check TV is on and same Wi-Fi."))
                }
            }

            TvBrand.LG_WEBOS -> {
                val connected = openLgWebSocket(device, onClientKeyUpdated)
                if (connected) {
                    Result.success(
                        device.copy(
                            clientKey = lastClientKey ?: device.clientKey,
                            lastConnectedEpochMs = System.currentTimeMillis()
                        )
                    )
                } else {
                    Result.failure(IllegalStateException("LG webOS TV did not respond on port ${device.port}. Enable LG Connect Apps on TV."))
                }
            }

            TvBrand.SONY_BRAVIA -> {
                val reachable = checkTcpReachable(device.ipAddress, device.port)
                if (reachable) {
                    Result.success(device.copy(lastConnectedEpochMs = System.currentTimeMillis()))
                } else {
                    Result.failure(IllegalStateException("Sony Bravia TV unreachable at ${device.ipAddress}:${device.port}."))
                }
            }

            TvBrand.XIAOMI_TV -> {
                if (usesAndroidTvProtocol(device)) {
                    // Already paired with the code (or newer Mi TV): Android TV Remote v2.
                    connectAndroidTv(device)
                } else if (checkHttpReachable("http://${device.ipAddress}:6095/request?action=isalive")
                    || checkTcpReachable(device.ipAddress, 6095)
                ) {
                    // Older Mi TV with the open Mi Wi-Fi remote API: no pairing needed.
                    Result.success(device.copy(port = 6095, lastConnectedEpochMs = System.currentTimeMillis()))
                } else if (checkTcpReachable(device.ipAddress, ATV_REMOTE_PORT)) {
                    // Mi TV on Android / Google TV: needs the one-time code (popup opens).
                    connectAndroidTv(device)
                } else {
                    Result.failure(IllegalStateException("Xiaomi / Mi TV unreachable at ${device.ipAddress}. Make sure it is on and on the same Wi-Fi."))
                }
            }

            TvBrand.ANDROID_TV -> connectAndroidTv(device)

            TvBrand.FIRE_TV, TvBrand.GENERIC_DLNA -> {
                val portsToTry = listOf(device.port, 8008, 8009, 6466, 5555).distinct()
                val openPort = portsToTry.firstOrNull { checkTcpReachable(device.ipAddress, it) }
                if (openPort != null) {
                    Result.success(
                        device.copy(
                            port = openPort,
                            lastConnectedEpochMs = System.currentTimeMillis()
                        )
                    )
                } else {
                    Result.failure(IllegalStateException("TV unreachable at ${device.ipAddress}. Make sure it is awake on the same Wi-Fi."))
                }
            }

            TvBrand.UNIVERSAL_IR -> Result.failure(IllegalStateException("IR mode not active"))
        }
    }

    fun disconnect() {
        runCatching { atvSession?.close() }
        atvSession = null
        runCatching { activeWebSocket?.close(1000, "Disconnected") }
        activeWebSocket = null
        activeDevice = null
        isSocketOpen = false
    }

    suspend fun sendKey(key: RemoteKey): CommandDispatchResult = withContext(Dispatchers.IO) {
        val device = activeDevice ?: return@withContext CommandDispatchResult.Failed("No TV selected.")

        if (device.isIrFallback || device.brand == TvBrand.UNIVERSAL_IR) {
            return@withContext if (irTransmitter.sendKey(key)) {
                CommandDispatchResult.Sent
            } else {
                CommandDispatchResult.Failed("This key is not supported over IR.")
            }
        }

        when (device.brand) {
            TvBrand.ROKU -> sendRokuKey(device, key)
            TvBrand.SAMSUNG -> sendSamsungKey(device, key)
            TvBrand.LG_WEBOS -> sendLgKey(device, key)
            TvBrand.XIAOMI_TV -> if (usesAndroidTvProtocol(device)) sendAndroidTvKey(device, key) else sendXiaomiKey(device, key)
            TvBrand.SONY_BRAVIA -> sendSonyIrccKey(device, key)
            TvBrand.ANDROID_TV -> sendAndroidTvKey(device, key)
            TvBrand.FIRE_TV, TvBrand.GENERIC_DLNA -> sendDialOrLanKey(device, key)
            TvBrand.UNIVERSAL_IR -> CommandDispatchResult.Failed("IR unavailable")
        }
    }

    suspend fun sendText(text: String): CommandDispatchResult = withContext(Dispatchers.IO) {
        val device = activeDevice ?: return@withContext CommandDispatchResult.Failed("No TV selected.")
        if (text.isEmpty()) return@withContext CommandDispatchResult.Sent

        when (device.brand) {
            TvBrand.ROKU -> {
                var allOk = true
                for (ch in text) {
                    val encoded = URLEncoder.encode(ch.toString(), "UTF-8")
                    val req = Request.Builder()
                        .url("http://${device.ipAddress}:${device.port}/keypress/Lit_$encoded")
                        .post(ByteArray(0).toRequestBody(null))
                        .build()
                    val ok = runCatching {
                        plainClient.newCall(req).execute().use { it.isSuccessful }
                    }.getOrDefault(false)
                    if (!ok) {
                        allOk = false
                        break
                    }
                }
                if (allOk) CommandDispatchResult.Sent
                else CommandDispatchResult.Failed("Failed to send text to Roku TV.")
            }

            TvBrand.SAMSUNG -> {
                val ws = activeWebSocket
                if (ws != null && isSocketOpen) {
                    val b64Text = Base64.encodeToString(text.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                    val payload = JSONObject().apply {
                        put("method", "ms.remote.control")
                        put(
                            "params",
                            JSONObject().apply {
                                put("Cmd", b64Text)
                                put("DataOfCmd", "base64")
                                put("TypeOfRemote", "SendInputString")
                            }
                        )
                    }.toString()
                    if (ws.send(payload)) CommandDispatchResult.Sent
                    else CommandDispatchResult.Failed("Samsung WebSocket disconnected.")
                } else {
                    CommandDispatchResult.Failed("Reconnect to Samsung TV first.")
                }
            }

            TvBrand.LG_WEBOS -> {
                val ws = activeWebSocket
                if (ws != null && isSocketOpen) {
                    val msg = JSONObject().apply {
                        put("id", "req_${lgRequestId++}")
                        put("type", "request")
                        put("uri", "ssap://com.webos.service.ime/insertText")
                        put(
                            "payload",
                            JSONObject().apply {
                                put("text", text)
                                put("replace", 0)
                            }
                        )
                    }.toString()
                    if (ws.send(msg)) CommandDispatchResult.Sent
                    else CommandDispatchResult.Failed("LG WebSocket disconnected.")
                } else {
                    CommandDispatchResult.Failed("Reconnect to LG TV first.")
                }
            }

            TvBrand.ANDROID_TV, TvBrand.XIAOMI_TV -> {
                val session = atvSession?.takeIf { it.alive }
                if (session != null && session.typeText(text)) CommandDispatchResult.Sent
                else CommandDispatchResult.Failed("Reconnect to your Android TV first.")
            }

            else -> CommandDispatchResult.Failed("Live text entry requires Roku, Samsung, LG or Android TV.")
        }
    }

    private fun checkHttpReachable(url: String): Boolean {
        return runCatching {
            val req = Request.Builder().url(url).get().build()
            plainClient.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    private fun checkTcpReachable(host: String, port: Int): Boolean {
        if (port <= 0) return false
        return runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 1500)
                true
            }
        }.getOrDefault(false)
    }

    private suspend fun openSamsungWebSocket(
        device: TvDevice,
        useSsl: Boolean,
        onClientKeyUpdated: (String) -> Unit
    ): Boolean {
        val appNameB64 = Base64.encodeToString("Remotio".toByteArray(), Base64.NO_WRAP)
        val scheme = if (useSsl) "wss" else "ws"
        val port = if (useSsl) 8002 else 8001
        val tokenParam = device.clientKey?.let { "&token=$it" }.orEmpty()
        val url = "$scheme://${device.ipAddress}:$port/api/v2/channels/samsung.remote.control?name=$appNameB64$tokenParam"

        var opened = false
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                opened = true
                isSocketOpen = true
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching {
                    val json = JSONObject(text)
                    val data = json.optJSONObject("data")
                    val token = data?.optString("token")?.takeIf { it.isNotBlank() }
                    if (token != null) {
                        lastClientKey = token
                        onClientKeyUpdated(token)
                    }
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                isSocketOpen = false
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                isSocketOpen = false
            }
        }

        val client = if (useSsl) lanWssClient else plainClient
        activeWebSocket = client.newWebSocket(Request.Builder().url(url).build(), listener)

        val deadline = System.currentTimeMillis() + 2200L
        while (!opened && System.currentTimeMillis() < deadline) {
            delay(100)
        }
        if (!opened) {
            runCatching { activeWebSocket?.cancel() }
            activeWebSocket = null
        }
        return opened
    }

    private suspend fun openLgWebSocket(
        device: TvDevice,
        onClientKeyUpdated: (String) -> Unit
    ): Boolean {
        val url = "ws://${device.ipAddress}:${if (device.port > 0) device.port else 3000}"
        var opened = false

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                opened = true
                isSocketOpen = true
                val registerMsg = JSONObject().apply {
                    put("type", "register")
                    put("id", "register_0")
                    put(
                        "payload",
                        JSONObject().apply {
                            put("pairingType", "PROMPT")
                            device.clientKey?.let { put("client-key", it) }
                        }
                    )
                }.toString()
                webSocket.send(registerMsg)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching {
                    val json = JSONObject(text)
                    val clientKey = json.optJSONObject("payload")?.optString("client-key")
                    if (!clientKey.isNullOrBlank()) {
                        lastClientKey = clientKey
                        onClientKeyUpdated(clientKey)
                    }
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                isSocketOpen = false
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                isSocketOpen = false
            }
        }

        activeWebSocket = plainClient.newWebSocket(Request.Builder().url(url).build(), listener)
        val deadline = System.currentTimeMillis() + 2200L
        while (!opened && System.currentTimeMillis() < deadline) {
            delay(100)
        }
        if (!opened) {
            runCatching { activeWebSocket?.cancel() }
            activeWebSocket = null
        }
        return opened
    }

    private fun sendRokuKey(device: TvDevice, key: RemoteKey): CommandDispatchResult {
        val appId = when (key) {
            RemoteKey.YOUTUBE -> "837"
            RemoteKey.NETFLIX -> "12"
            RemoteKey.PRIME_VIDEO -> "13"
            RemoteKey.DISNEY_PLUS -> "291097"
            RemoteKey.SPOTIFY -> "22297"
            else -> null
        }

        val url = if (appId != null) {
            "http://${device.ipAddress}:${device.port}/launch/$appId"
        } else {
            val rokuKey = when (key) {
                RemoteKey.POWER -> "Power"
                RemoteKey.HOME -> "Home"
                RemoteKey.BACK -> "Back"
                RemoteKey.INPUT -> "InputHDMI1"
                RemoteKey.UP -> "Up"
                RemoteKey.DOWN -> "Down"
                RemoteKey.LEFT -> "Left"
                RemoteKey.RIGHT -> "Right"
                RemoteKey.OK -> "Select"
                RemoteKey.VOL_UP -> "VolumeUp"
                RemoteKey.VOL_DOWN -> "VolumeDown"
                RemoteKey.MUTE -> "VolumeMute"
                RemoteKey.CH_UP -> "ChannelUp"
                RemoteKey.CH_DOWN -> "ChannelDown"
                RemoteKey.PLAY_PAUSE -> "Play"
                RemoteKey.REWIND -> "Rev"
                RemoteKey.FAST_FORWARD -> "Fwd"
                RemoteKey.CAPTIONS -> "Info"
                RemoteKey.SETTINGS_MENU -> "Info"
                RemoteKey.NUM_0 -> "Lit_0"
                RemoteKey.NUM_1 -> "Lit_1"
                RemoteKey.NUM_2 -> "Lit_2"
                RemoteKey.NUM_3 -> "Lit_3"
                RemoteKey.NUM_4 -> "Lit_4"
                RemoteKey.NUM_5 -> "Lit_5"
                RemoteKey.NUM_6 -> "Lit_6"
                RemoteKey.NUM_7 -> "Lit_7"
                RemoteKey.NUM_8 -> "Lit_8"
                RemoteKey.NUM_9 -> "Lit_9"
                else -> "Select"
            }
            "http://${device.ipAddress}:${device.port}/keypress/$rokuKey"
        }

        return runCatching {
            val req = Request.Builder()
                .url(url)
                .post(ByteArray(0).toRequestBody(null))
                .build()
            plainClient.newCall(req).execute().use { res ->
                if (res.isSuccessful) CommandDispatchResult.Sent
                else CommandDispatchResult.Failed("Roku returned HTTP ${res.code}")
            }
        }.getOrElse { err ->
            CommandDispatchResult.Failed("Could not reach Roku TV: ${err.message}")
        }
    }

    private fun sendSamsungKey(device: TvDevice, key: RemoteKey): CommandDispatchResult {
        val ws = activeWebSocket
        if (ws == null || !isSocketOpen) {
            return CommandDispatchResult.Failed("Disconnected from ${device.name}. Tap Reconnect.")
        }

        val samsungKey = when (key) {
            RemoteKey.POWER -> "KEY_POWER"
            RemoteKey.HOME -> "KEY_HOME"
            RemoteKey.BACK -> "KEY_RETURN"
            RemoteKey.INPUT -> "KEY_SOURCE"
            RemoteKey.UP -> "KEY_UP"
            RemoteKey.DOWN -> "KEY_DOWN"
            RemoteKey.LEFT -> "KEY_LEFT"
            RemoteKey.RIGHT -> "KEY_RIGHT"
            RemoteKey.OK -> "KEY_ENTER"
            RemoteKey.VOL_UP -> "KEY_VOLUP"
            RemoteKey.VOL_DOWN -> "KEY_VOLDOWN"
            RemoteKey.MUTE -> "KEY_MUTE"
            RemoteKey.CH_UP -> "KEY_CHUP"
            RemoteKey.CH_DOWN -> "KEY_CHDOWN"
            RemoteKey.PLAY_PAUSE -> "KEY_PLAY"
            RemoteKey.REWIND -> "KEY_REWIND"
            RemoteKey.FAST_FORWARD -> "KEY_FF"
            RemoteKey.CAPTIONS -> "KEY_CAPTION"
            RemoteKey.SETTINGS_MENU -> "KEY_MENU"
            RemoteKey.NUM_0 -> "KEY_0"
            RemoteKey.NUM_1 -> "KEY_1"
            RemoteKey.NUM_2 -> "KEY_2"
            RemoteKey.NUM_3 -> "KEY_3"
            RemoteKey.NUM_4 -> "KEY_4"
            RemoteKey.NUM_5 -> "KEY_5"
            RemoteKey.NUM_6 -> "KEY_6"
            RemoteKey.NUM_7 -> "KEY_7"
            RemoteKey.NUM_8 -> "KEY_8"
            RemoteKey.NUM_9 -> "KEY_9"
            RemoteKey.YOUTUBE -> "KEY_APPS"
            RemoteKey.NETFLIX -> "KEY_NETFLIX"
            RemoteKey.PRIME_VIDEO -> "KEY_AMAZON"
            RemoteKey.DISNEY_PLUS -> "KEY_APPS"
            RemoteKey.SPOTIFY -> "KEY_APPS"
        }

        val payload = JSONObject().apply {
            put("method", "ms.remote.control")
            put(
                "params",
                JSONObject().apply {
                    put("Cmd", "Click")
                    put("DataOfCmd", samsungKey)
                    put("Option", "false")
                    put("TypeOfRemote", "SendRemoteKey")
                }
            )
        }.toString()

        return if (ws.send(payload)) CommandDispatchResult.Sent
        else CommandDispatchResult.Failed("Samsung TV socket closed.")
    }

    private fun sendLgKey(device: TvDevice, key: RemoteKey): CommandDispatchResult {
        val ws = activeWebSocket
        if (ws == null || !isSocketOpen) {
            return CommandDispatchResult.Failed("Disconnected from ${device.name}. Tap Reconnect.")
        }

        val (uri, payloadObj) = when (key) {
            RemoteKey.POWER -> "ssap://system/turnOff" to null
            RemoteKey.HOME -> "ssap://system.launcher/launch" to JSONObject().put("id", "com.webos.app.home")
            RemoteKey.VOL_UP -> "ssap://audio/volumeUp" to null
            RemoteKey.VOL_DOWN -> "ssap://audio/volumeDown" to null
            RemoteKey.MUTE -> "ssap://audio/setMute" to JSONObject().put("mute", true)
            RemoteKey.CH_UP -> "ssap://tv/channelUp" to null
            RemoteKey.CH_DOWN -> "ssap://tv/channelDown" to null
            RemoteKey.PLAY_PAUSE -> "ssap://media.controls/play" to null
            RemoteKey.REWIND -> "ssap://media.controls/rewind" to null
            RemoteKey.FAST_FORWARD -> "ssap://media.controls/fastForward" to null
            RemoteKey.YOUTUBE -> "ssap://system.launcher/launch" to JSONObject().put("id", "youtube.leanback.v4")
            RemoteKey.NETFLIX -> "ssap://system.launcher/launch" to JSONObject().put("id", "netflix")
            RemoteKey.PRIME_VIDEO -> "ssap://system.launcher/launch" to JSONObject().put("id", "amazon")
            RemoteKey.DISNEY_PLUS -> "ssap://system.launcher/launch" to JSONObject().put("id", "com.disney.disneyplus-prod")
            RemoteKey.SPOTIFY -> "ssap://system.launcher/launch" to JSONObject().put("id", "spotify-beehive")
            else -> "ssap://com.webos.service.ime/sendEnterKey" to null
        }

        val msg = JSONObject().apply {
            put("id", "req_${lgRequestId++}")
            put("type", "request")
            put("uri", uri)
            if (payloadObj != null) put("payload", payloadObj)
        }.toString()

        return if (ws.send(msg)) CommandDispatchResult.Sent
        else CommandDispatchResult.Failed("LG webOS socket closed.")
    }

    private fun sendSonyIrccKey(device: TvDevice, key: RemoteKey): CommandDispatchResult {
        val code = when (key) {
            RemoteKey.POWER -> "AAAAAQAAAAEAAAAVAw=="
            RemoteKey.HOME -> "AAAAAQAAAAEAAABgAw=="
            RemoteKey.BACK -> "AAAAAgAAAJcAAAAjAw=="
            RemoteKey.INPUT -> "AAAAAQAAAAEAAAAlAw=="
            RemoteKey.UP -> "AAAAAQAAAAEAAAB0Aw=="
            RemoteKey.DOWN -> "AAAAAQAAAAEAAAB1Aw=="
            RemoteKey.LEFT -> "AAAAAQAAAAEAAAA0Aw=="
            RemoteKey.RIGHT -> "AAAAAQAAAAEAAAAzAw=="
            RemoteKey.OK -> "AAAAAQAAAAEAAABlAw=="
            RemoteKey.VOL_UP -> "AAAAAQAAAAEAAAASAw=="
            RemoteKey.VOL_DOWN -> "AAAAAQAAAAEAAAATAw=="
            RemoteKey.MUTE -> "AAAAAQAAAAEAAAAUAw=="
            RemoteKey.CH_UP -> "AAAAAQAAAAEAAAAQAw=="
            RemoteKey.CH_DOWN -> "AAAAAQAAAAEAAAARAw=="
            RemoteKey.PLAY_PAUSE -> "AAAAAgAAAJcAAAAaAw=="
            RemoteKey.REWIND -> "AAAAAgAAAJcAAAAbAw=="
            RemoteKey.FAST_FORWARD -> "AAAAAgAAAJcAAAAcAw=="
            RemoteKey.CAPTIONS -> "AAAAAgAAAJcAAAAoAw=="
            RemoteKey.SETTINGS_MENU -> "AAAAAgAAAJcAAAA2Aw=="
            else -> "AAAAAQAAAAEAAABlAw=="
        }

        val soapBody = """
            <?xml version="1.0"?>
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
              <s:Body>
                <u:X_SendIRCC xmlns:u="urn:schemas-sony-com:service:IRCC:1">
                  <IRCCCode>$code</IRCCCode>
                </u:X_SendIRCC>
              </s:Body>
            </s:Envelope>
        """.trimIndent()

        return runCatching {
            val reqBuilder = Request.Builder()
                .url("http://${device.ipAddress}:${if (device.port > 0) device.port else 80}/sony/ircc")
                .addHeader("Content-Type", "text/xml; charset=utf-8")
                .addHeader("SOAPACTION", "\"urn:schemas-sony-com:service:IRCC:1#X_SendIRCC\"")
            device.psk?.takeIf { it.isNotBlank() }?.let {
                reqBuilder.addHeader("X-Auth-PSK", it)
            }
            // Cookie obtained by PIN pairing ("device trust") - used when no PSK is set.
            if (device.psk.isNullOrBlank()) {
                device.clientKey?.takeIf { it.startsWith("auth=") }?.let {
                    reqBuilder.addHeader("Cookie", it)
                }
            }
            val req = reqBuilder
                .post(soapBody.toRequestBody("text/xml; charset=utf-8".toMediaType()))
                .build()
            plainClient.newCall(req).execute().use { res ->
                when {
                    res.isSuccessful -> CommandDispatchResult.Sent
                    res.code == 403 || res.code == 401 ->
                        CommandDispatchResult.PairingRequired("Sony TV needs a one-time pairing (PIN shown on the TV).")
                    else -> CommandDispatchResult.Failed("Sony TV returned HTTP ${res.code}")
                }
            }
        }.getOrElse { err ->
            CommandDispatchResult.Failed("Sony TV unreachable: ${err.message}")
        }
    }

    // ------------------------------------------------------------------------------------------
    // Android TV (Remote Service v2)
    // ------------------------------------------------------------------------------------------

    /** True for Android TV and for Xiaomi / Mi TVs that were paired with the on-screen code. */
    private fun usesAndroidTvProtocol(device: TvDevice): Boolean =
        device.brand == TvBrand.ANDROID_TV ||
            (device.brand == TvBrand.XIAOMI_TV &&
                (device.clientKey == "trusted" || device.port == ATV_REMOTE_PORT))

    private fun connectAndroidTv(device: TvDevice): Result<TvDevice> {
        if (!checkTcpReachable(device.ipAddress, ATV_REMOTE_PORT)) {
            return Result.failure(
                IllegalStateException("Android TV unreachable at ${device.ipAddress}. Make sure it is awake on the same Wi-Fi.")
            )
        }
        return openAtvSession(device).map { session ->
            atvSession = session
            device.copy(
                port = ATV_REMOTE_PORT,
                clientKey = device.clientKey ?: "trusted",
                lastConnectedEpochMs = System.currentTimeMillis()
            )
        }
    }

    /**
     * Opens the remote channel. A TV that is only waking up (or on weak Wi-Fi) must not be mistaken for a
     * TV that forgot this phone, otherwise the "Pair your device" popup would keep coming back.
     * A TV that was paired before gets a few quiet retries; only a TV that keeps refusing is re-paired.
     */
    private fun openAtvSession(device: TvDevice): Result<AtvRemoteSession> {
        val pairedBefore = device.clientKey == "trusted"
        val attempts = if (pairedBefore) 3 else 1
        var last: Result<AtvRemoteSession> = AtvRemoteSession.open(device.ipAddress)
        var tried = 1
        while (last.isFailure && tried < attempts) {
            Thread.sleep(1500)
            last = AtvRemoteSession.open(device.ipAddress)
            tried++
        }
        return last
    }

    private fun sendAndroidTvKey(device: TvDevice, key: RemoteKey): CommandDispatchResult {
        val appLink = AtvKeys.appLink(key)
        val keyCode = AtvKeys.keyCode(key)
        if (appLink == null && keyCode == null) {
            return CommandDispatchResult.Failed("This key is not supported on Android TV.")
        }

        // Two tries: if the TV dropped the connection while idle, reconnect silently and send the key again.
        repeat(2) {
            val existing = atvSession?.takeIf { it.alive }
            val session = existing ?: openAtvSession(device).fold(
                onSuccess = { opened ->
                    atvSession = opened
                    opened
                },
                onFailure = { err ->
                    return if (err is PairingNeededException) {
                        CommandDispatchResult.PairingRequired(err.message ?: "Pairing required.")
                    } else {
                        CommandDispatchResult.Failed(err.message ?: "Android TV unreachable.")
                    }
                }
            )
            val delivered = if (appLink != null) session.launchApp(appLink) else session.sendKeyCode(keyCode!!)
            if (delivered) return CommandDispatchResult.Sent
            runCatching { session.close() }
            atvSession = null
        }

        // Some Android TV firmware (notably on budget/Xiaomi boxes) doesn't support the
        // Remote-protocol app-link launch even though basic key presses work fine. Chromecast
        // built-in TVs still almost always answer the older, more universal DIAL protocol on
        // port 8008, so try that before giving up on an app-launch key.
        if (appLink != null) {
            val dialResult = sendDialOrLanKey(device, key)
            if (dialResult is CommandDispatchResult.Sent) return dialResult
        }
        return CommandDispatchResult.Failed(
            if (appLink != null) {
                "${device.name} didn't open the app. This TV may not support launching apps remotely."
            } else {
                "Connection to the TV was lost. Tap Reconnect."
            }
        )
    }

    // ------------------------------------------------------------------------------------------
    // One-time pairing (PIN / code shown on the TV) -> device trust
    // ------------------------------------------------------------------------------------------

    /** Asks the TV to show its pairing code. Returns what the user has to type. */
    suspend fun startPairing(device: TvDevice): Result<PairingChallenge> = withContext(Dispatchers.IO) {
        cancelPairing()
        when (device.brand) {
            TvBrand.ANDROID_TV, TvBrand.XIAOMI_TV -> runCatching {
                pendingAtvPairing = AtvPairingSession.start(device.ipAddress)
                PairingChallenge(
                    message = "Enter the 6-character code shown on your TV.",
                    codeLength = 6,
                    hexCode = true
                )
            }.recoverCatching { err ->
                throw IllegalStateException(
                    "Could not start pairing: ${err.message ?: "TV did not answer"}. Make sure the TV is on and on the same Wi-Fi."
                )
            }

            TvBrand.SONY_BRAVIA -> runCatching {
                plainClient.newCall(sonyRegisterRequest(device, pin = null)).execute().use { res ->
                    when (res.code) {
                        401 -> PairingChallenge(
                            message = "Enter the 4-digit PIN shown on your TV.",
                            codeLength = 4,
                            hexCode = false
                        )
                        403 -> throw IllegalStateException(
                            "Sony TV blocked the request. On the TV open Settings > Network > Home network > IP control and set Authentication to \"Normal and Pre-Shared Key\"."
                        )
                        else -> throw IllegalStateException(
                            "Sony TV did not show a PIN (HTTP ${res.code}). Use a Pre-Shared Key in Manual connect instead."
                        )
                    }
                }
            }.recoverCatching { err ->
                if (err is IllegalStateException) throw err
                throw IllegalStateException("Sony TV unreachable: ${err.message}")
            }

            else -> Result.failure(IllegalStateException("${device.brand.displayName} does not need a pairing code."))
        }
    }

    /** Sends the code typed by the user. On success the returned device carries the trust credential. */
    suspend fun finishPairing(device: TvDevice, code: String): Result<TvDevice> = withContext(Dispatchers.IO) {
        when (device.brand) {
            TvBrand.ANDROID_TV, TvBrand.XIAOMI_TV -> {
                val session = pendingAtvPairing
                    ?: return@withContext Result.failure(
                        IllegalStateException("Pairing session expired. Tap Try again.")
                    )
                session.submitCode(code)
                    .map {
                        session.close()
                        pendingAtvPairing = null
                        device.copy(port = ATV_REMOTE_PORT, clientKey = "trusted")
                    }
                    .onFailure { err ->
                        // A mistyped code can be retried; anything else ends the session.
                        if (err !is IllegalArgumentException) cancelPairing()
                    }
            }

            TvBrand.SONY_BRAVIA -> runCatching {
                val pin = code.trim()
                require(pin.length == 4 && pin.all { it.isDigit() }) { "Enter the 4-digit PIN shown on your TV." }
                plainClient.newCall(sonyRegisterRequest(device, pin)).execute().use { res ->
                    if (res.code == 401) throw IllegalArgumentException("Wrong PIN. Check your TV and try again.")
                    if (!res.isSuccessful) throw IllegalStateException("Sony TV returned HTTP ${res.code}.")
                    val cookie = res.headers("Set-Cookie")
                        .firstOrNull { it.trim().startsWith("auth=") }
                        ?.substringBefore(';')
                        ?.trim()
                        ?: throw IllegalStateException("Sony TV did not return a trust token.")
                    device.copy(clientKey = cookie, psk = null)
                }
            }

            else -> Result.failure(IllegalStateException("${device.brand.displayName} does not need a pairing code."))
        }
    }

    fun cancelPairing() {
        runCatching { pendingAtvPairing?.close() }
        pendingAtvPairing = null
    }

    private fun sonyRegisterRequest(device: TvDevice, pin: String?): Request {
        val clientId = "RemoteHub:${device.id}"
        val body = JSONObject().apply {
            put("method", "actRegister")
            put("id", 8)
            put("version", "1.0")
            put(
                "params",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("clientid", clientId)
                            put("nickname", "Remotio")
                            put("level", "private")
                        }
                    )
                    put(
                        JSONArray().apply {
                            put(
                                JSONObject().apply {
                                    put("clientid", clientId)
                                    put("value", "yes")
                                    put("nickname", "Remotio")
                                    put("function", "WOL")
                                }
                            )
                        }
                    )
                }
            )
        }.toString()
        val builder = Request.Builder()
            .url("http://${device.ipAddress}:${if (device.port > 0) device.port else 80}/sony/accessControl")
            .post(body.toRequestBody("application/json; charset=UTF-8".toMediaType()))
        if (pin != null) builder.header("Authorization", Credentials.basic("", pin))
        return builder.build()
    }

    private fun sendDialOrLanKey(device: TvDevice, key: RemoteKey): CommandDispatchResult {
        val dialApp = when (key) {
            RemoteKey.YOUTUBE -> "YouTube"
            RemoteKey.NETFLIX -> "Netflix"
            RemoteKey.PRIME_VIDEO -> "AmazonInstantVideo"
            RemoteKey.SPOTIFY -> "Spotify"
            else -> null
        }

        if (dialApp != null) {
            // This is specifically an app-launch key: report exactly what DIAL said rather than
            // falling through to a generic "reachable" check, which used to wrongly report
            // success even when the app never actually opened.
            val outcome = runCatching {
                val req = Request.Builder()
                    .url("http://${device.ipAddress}:8008/apps/$dialApp")
                    .post(ByteArray(0).toRequestBody(null))
                    .build()
                plainClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful || resp.code == 201) null else "HTTP ${resp.code}"
                }
            }.getOrElse { err -> err.message ?: err.javaClass.simpleName }

            return if (outcome == null) {
                CommandDispatchResult.Sent
            } else {
                CommandDispatchResult.Failed(
                    "${device.name} didn't open $dialApp ($outcome). This TV may not expose DIAL app launching."
                )
            }
        }

        // Verify LAN socket reachability before confirming
        val reachable = checkTcpReachable(device.ipAddress, device.port)
        return if (reachable) {
            CommandDispatchResult.Sent
        } else {
            CommandDispatchResult.Failed("${device.name} is offline or changed IP address.")
        }
    }

    private fun sendXiaomiKey(device: TvDevice, key: RemoteKey): CommandDispatchResult {
        if (device.port != 6095) {
            return sendDialOrLanKey(device, key)
        }

        val keyCode = when (key) {
            RemoteKey.POWER -> "power"
            RemoteKey.HOME -> "home"
            RemoteKey.BACK -> "back"
            RemoteKey.UP -> "up"
            RemoteKey.DOWN -> "down"
            RemoteKey.LEFT -> "left"
            RemoteKey.RIGHT -> "right"
            RemoteKey.OK -> "enter"
            RemoteKey.VOL_UP -> "volumeup"
            RemoteKey.VOL_DOWN -> "volumedown"
            RemoteKey.MUTE -> "mute"
            RemoteKey.SETTINGS_MENU, RemoteKey.INPUT -> "menu"
            else -> "enter"
        }

        val url = "http://${device.ipAddress}:6095/controller?action=keyevent&keycode=$keyCode"
        return runCatching {
            val req = Request.Builder().url(url).get().build()
            plainClient.newCall(req).execute().use { res ->
                if (res.isSuccessful) CommandDispatchResult.Sent
                else CommandDispatchResult.Failed("Xiaomi TV returned HTTP ${res.code}")
            }
        }.getOrElse { err ->
            CommandDispatchResult.Failed("Xiaomi TV unreachable: ${err.message}")
        }
    }
}


/** True only for private home-network addresses (192.168.x.x, 10.x.x.x, 172.16-31.x.x, 169.254.x.x, 127.x.x.x). */
private fun isPrivateLanHost(host: String): Boolean {
    val parts = host.split(".")
    if (parts.size != 4) return false
    val n = parts.map { it.toIntOrNull() ?: return false }
    if (n.any { it !in 0..255 }) return false
    return n[0] == 10 ||
        n[0] == 127 ||
        (n[0] == 192 && n[1] == 168) ||
        (n[0] == 172 && n[1] in 16..31) ||
        (n[0] == 169 && n[1] == 254)
}

private fun isPrivateLanAddress(address: InetAddress?): Boolean =
    address != null && (address.isSiteLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress)

/**
 * Normal internet servers are verified with the system trust store as usual.
 * Only servers on the user's own home network (smart TVs with self-signed certificates)
 * are accepted without a trusted CA.
 */
private class LanAwareTrustManager(
    private val system: X509TrustManager
) : X509ExtendedTrustManager() {

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
        system.checkClientTrusted(chain, authType)

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, socket: java.net.Socket?) =
        system.checkClientTrusted(chain, authType)

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine?) =
        system.checkClientTrusted(chain, authType)

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) =
        system.checkServerTrusted(chain, authType)

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, socket: java.net.Socket?) {
        if (chain.isNotEmpty() && isPrivateLanAddress(socket?.inetAddress)) return
        system.checkServerTrusted(chain, authType)
    }

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine?) =
        system.checkServerTrusted(chain, authType)

    override fun getAcceptedIssuers(): Array<X509Certificate> = system.acceptedIssuers
}
