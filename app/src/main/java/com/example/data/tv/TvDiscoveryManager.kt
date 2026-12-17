package com.example.data.tv

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import com.example.model.TvBrand
import com.example.model.TvDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class DiscoveryUpdate(
    val devices: List<TvDevice>,
    val isScanning: Boolean,
    val isWifiConnected: Boolean
)

class TvDiscoveryManager(
    private val context: Context,
    private val irTransmitter: IrTransmitter
) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(1500, TimeUnit.MILLISECONDS)
        .readTimeout(1500, TimeUnit.MILLISECONDS)
        .build()

    fun isWifiConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun getLocalIpv4Address(): String? {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return null
        val network = cm.activeNetwork ?: return null
        val linkProps = cm.getLinkProperties(network) ?: return null
        return linkProps.linkAddresses
            .mapNotNull { it.address?.hostAddress }
            .firstOrNull { addr -> !addr.contains(':') && addr != "127.0.0.1" }
    }

    fun hasIrEmitter(): Boolean = irTransmitter.hasIrEmitter()

    fun discoverTvs(scanDurationMs: Long = 5500L): Flow<DiscoveryUpdate> = callbackFlow {
        val wifiConnected = isWifiConnected()
        val foundMap = ConcurrentHashMap<String, TvDevice>()

        if (irTransmitter.hasIrEmitter()) {
            val irDevice = TvDevice(
                id = "ir_universal",
                name = "Universal IR TV",
                ipAddress = "IR Blaster",
                port = 0,
                brand = TvBrand.UNIVERSAL_IR,
                modelName = "Built-in Infrared",
                isIrFallback = true
            )
            foundMap[irDevice.id] = irDevice
        }

        trySend(
            DiscoveryUpdate(
                devices = foundMap.values.toList(),
                isScanning = wifiConnected,
                isWifiConnected = wifiConnected
            )
        )

        if (!wifiConnected) {
            close()
            awaitClose { }
            return@callbackFlow
        }

        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val multicastLock = runCatching {
            wifiManager?.createMulticastLock("tv_remote_ssdp")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()

        val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
        val activeNsdListeners = mutableListOf<NsdManager.DiscoveryListener>()

        fun emitCurrent(scanning: Boolean) {
            val sorted = foundMap.values.sortedWith(
                compareBy<TvDevice> { it.isIrFallback }.thenBy { it.name.lowercase(Locale.ROOT) }
            )
            trySend(
                DiscoveryUpdate(
                    devices = sorted,
                    isScanning = scanning,
                    isWifiConnected = true
                )
            )
        }

        val serviceTypes = listOf(
            "_googlecast._tcp." to TvBrand.ANDROID_TV,
            "_androidtvremote2._tcp." to TvBrand.ANDROID_TV,
            "_mi-connect._tcp." to TvBrand.XIAOMI_TV,
            "_roku._tcp." to TvBrand.ROKU,
            "_airplay._tcp." to TvBrand.GENERIC_DLNA
        )

        if (nsdManager != null) {
            serviceTypes.forEach { (serviceType, defaultBrand) ->
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(regType: String) {}
                    override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                        resolveNsdService(nsdManager, serviceInfo, defaultBrand) { device ->
                            foundMap.putIfAbsent(device.id, device)
                            emitCurrent(scanning = true)
                        }
                    }

                    override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
                    override fun onDiscoveryStopped(serviceType: String) {}
                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                }
                runCatching {
                    nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                    activeNsdListeners.add(listener)
                }
            }
        }

        val ssdpJob = launch(Dispatchers.IO) {
            runSsdpDiscovery(scanDurationMs - 400L) { device ->
                val existing = foundMap[device.id]
                if (existing == null || existing.modelName.isBlank()) {
                    foundMap[device.id] = device
                    emitCurrent(scanning = true)
                }
            }
        }

        delay(scanDurationMs)
        ssdpJob.cancel()
        activeNsdListeners.forEach { listener ->
            runCatching { nsdManager?.stopServiceDiscovery(listener) }
        }
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock.release()
        }
        emitCurrent(scanning = false)
        close()

        awaitClose {
            ssdpJob.cancel()
            activeNsdListeners.forEach { listener ->
                runCatching { nsdManager?.stopServiceDiscovery(listener) }
            }
            runCatching {
                if (multicastLock?.isHeld == true) multicastLock.release()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveNsdService(
        nsdManager: NsdManager,
        serviceInfo: NsdServiceInfo,
        defaultBrand: TvBrand,
        onResolved: (TvDevice) -> Unit
    ) {
        val listener = object : NsdManager.ResolveListener {
            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceResolved(resolved: NsdServiceInfo) {
                val host = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    resolved.hostAddresses.firstOrNull()?.hostAddress
                } else {
                    resolved.host?.hostAddress
                } ?: return
                val rawName = resolved.serviceName
                    .removeSuffix(".")
                    .replace(Regex("-[0-9a-fA-F]{6,}$"), "")
                    .ifBlank { defaultBrand.displayName }

                val brand = inferBrandFromStrings(rawName, resolved.serviceType) ?: defaultBrand
                val port = if (brand == TvBrand.ROKU) 8060 else brand.defaultPort
                onResolved(
                    TvDevice(
                        id = "${brand.name}_$host",
                        name = rawName,
                        ipAddress = host,
                        port = port,
                        brand = brand,
                        modelName = resolved.serviceType.trim('.')
                    )
                )
            }
        }
        runCatching { nsdManager.resolveService(serviceInfo, listener) }
    }

    private suspend fun runSsdpDiscovery(
        durationMs: Long,
        onFound: (TvDevice) -> Unit
    ) = withContext(Dispatchers.IO) {
        val searchTargets = listOf(
            "ssdp:all",
            "roku:ecp",
            "urn:dial-multiscreen-org:service:dial:1",
            "urn:samsung.com:device:RemoteControlReceiver:1",
            "urn:schemas-upnp-org:device:MediaRenderer:1"
        )

        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket(null).apply {
                reuseAddress = true
                bind(InetSocketAddress(0))
                soTimeout = 700
            }

            val group = InetAddress.getByName("239.255.255.250")
            for (st in searchTargets) {
                val query = buildString {
                    append("M-SEARCH * HTTP/1.1\r\n")
                    append("HOST: 239.255.255.250:1900\r\n")
                    append("MAN: \"ssdp:discover\"\r\n")
                    append("MX: 2\r\n")
                    append("ST: $st\r\n\r\n")
                }.toByteArray()
                val packet = DatagramPacket(query, query.size, group, 1900)
                runCatching { socket.send(packet) }
            }

            val deadline = System.currentTimeMillis() + durationMs.coerceAtLeast(1500L)
            val buffer = ByteArray(4096)
            val seenLocations = HashSet<String>()

            while (System.currentTimeMillis() < deadline) {
                val response = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(response)
                    val payload = String(response.data, 0, response.length)
                    val senderIp = response.address?.hostAddress ?: continue
                    val headers = parseSsdpHeaders(payload)
                    val location = headers["location"] ?: ""
                    val server = headers["server"] ?: ""
                    val st = headers["st"] ?: ""
                    val usn = headers["usn"] ?: ""

                    if (location.isNotBlank() && !seenLocations.add(location)) continue

                    val combinedHint = "$server $st $usn $location".lowercase(Locale.ROOT)
                    if (!isLikelyTvOrMediaDevice(combinedHint)) continue

                    val description = if (location.startsWith("http")) {
                        fetchUpnpDescription(location)
                    } else null

                    val brand = inferBrandFromStrings(
                        description?.manufacturer.orEmpty(),
                        "$combinedHint ${description?.friendlyName.orEmpty()}"
                    ) ?: TvBrand.GENERIC_DLNA

                    val deviceName = description?.friendlyName?.takeIf { it.isNotBlank() }
                        ?: "${brand.displayName} ($senderIp)"
                    val port = if (brand == TvBrand.ROKU) 8060 else brand.defaultPort

                    onFound(
                        TvDevice(
                            id = "${brand.name}_$senderIp",
                            name = deviceName,
                            ipAddress = senderIp,
                            port = port,
                            brand = brand,
                            modelName = description?.modelName.orEmpty()
                        )
                    )
                } catch (_: SocketTimeoutException) {
                    // Continue polling until deadline
                }
            }
        } catch (_: Exception) {
            // Network or multicast unavailable
        } finally {
            runCatching { socket?.close() }
        }
    }

    private data class UpnpDescription(
        val friendlyName: String,
        val manufacturer: String,
        val modelName: String
    )

    private fun fetchUpnpDescription(url: String): UpnpDescription? {
        return runCatching {
            val request = Request.Builder().url(url).get().build()
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string() ?: return null
                UpnpDescription(
                    friendlyName = extractXmlTag(body, "friendlyName"),
                    manufacturer = extractXmlTag(body, "manufacturer"),
                    modelName = extractXmlTag(body, "modelName")
                )
            }
        }.getOrNull()
    }

    private fun extractXmlTag(xml: String, tag: String): String {
        val regex = Regex("<$tag>(.*?)</$tag>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        return regex.find(xml)?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    private fun parseSsdpHeaders(raw: String): Map<String, String> {
        val map = HashMap<String, String>()
        raw.lines().forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0) {
                val key = line.substring(0, idx).trim().lowercase(Locale.ROOT)
                val value = line.substring(idx + 1).trim()
                map[key] = value
            }
        }
        return map
    }

    private fun isLikelyTvOrMediaDevice(hint: String): Boolean {
        val keywords = listOf(
            "tv", "samsung", "lge", "webos", "roku", "bravia", "sony",
            "xiaomi", "mitv", "redmi", "patchwall", "mibox",
            "dial", "mediarenderer", "chromecast", "android", "firetv",
            "tcl", "hisense", "vizio", "philips", "panasonic", "tizen"
        )
        return keywords.any { hint.contains(it) }
    }

    private fun inferBrandFromStrings(primary: String, secondary: String): TvBrand? {
        val text = "$primary $secondary".lowercase(Locale.ROOT)
        return when {
            text.contains("samsung") || text.contains("tizen") -> TvBrand.SAMSUNG
            text.contains("lge") || text.contains("lg ") || text.contains("webos") -> TvBrand.LG_WEBOS
            text.contains("xiaomi") || text.contains("mitv") || text.contains("mi tv") ||
                text.contains("redmi") || text.contains("patchwall") || text.contains("mibox") -> TvBrand.XIAOMI_TV
            text.contains("roku") -> TvBrand.ROKU
            text.contains("sony") || text.contains("bravia") -> TvBrand.SONY_BRAVIA
            text.contains("firetv") || text.contains("amazon") -> TvBrand.FIRE_TV
            text.contains("googlecast") || text.contains("androidtv") || text.contains("shield") -> TvBrand.ANDROID_TV
            else -> null
        }
    }
}
