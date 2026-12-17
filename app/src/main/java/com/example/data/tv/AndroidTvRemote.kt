package com.example.data.tv

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.example.model.PairingNeededException
import com.example.model.RemoteKey
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.math.BigInteger
import java.net.InetAddress
import java.net.Socket
import java.security.cert.CertificateException
import java.net.InetSocketAddress
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.util.Date
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.SSLEngine
import javax.net.ssl.X509ExtendedTrustManager
import javax.security.auth.x500.X500Principal

/*
 * Android TV / Google TV "Remote Service v2" client.
 *
 *  - Pairing (port 6467): the TV shows a 6-character code, the user types it in the app.
 *  - Remote  (port 6466): keys are sent over TLS once the phone's certificate is trusted.
 *
 * The phone's certificate lives in the Android Keystore, so after the first pairing the TV
 * trusts this phone ("device trust") and no code is needed again.
 */

internal const val ATV_PAIRING_PORT = 6467
internal const val ATV_REMOTE_PORT = 6466

// ---------------------------------------------------------------------------------------------
// Phone identity (certificate kept in the Android Keystore)
// ---------------------------------------------------------------------------------------------

internal object AtvIdentity {
    private const val ALIAS = "remote_hub_androidtv_client"
    private const val PROVIDER = "AndroidKeyStore"

    private fun keyStore(): KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }

    @Synchronized
    fun ensureIdentity() {
        val ks = keyStore()
        if (ks.containsAlias(ALIAS)) return
        val now = System.currentTimeMillis()
        val spec = KeyGenParameterSpec.Builder(
            ALIAS,
            KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
        )
            .setKeySize(2048)
            .setDigests(
                KeyProperties.DIGEST_SHA1,
                KeyProperties.DIGEST_SHA256,
                KeyProperties.DIGEST_SHA384,
                KeyProperties.DIGEST_SHA512
            )
            .setSignaturePaddings(
                KeyProperties.SIGNATURE_PADDING_RSA_PKCS1,
                KeyProperties.SIGNATURE_PADDING_RSA_PSS
            )
            .setCertificateSubject(X500Principal("CN=Remote Hub"))
            .setCertificateSerialNumber(BigInteger.valueOf(now))
            .setCertificateNotBefore(Date(now - 24L * 3600L * 1000L))
            .setCertificateNotAfter(Date(now + 20L * 365L * 24L * 3600L * 1000L))
            .build()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, PROVIDER)
            .apply { initialize(spec) }
            .generateKeyPair()
    }

    fun clientPublicKey(): RSAPublicKey {
        ensureIdentity()
        return keyStore().getCertificate(ALIAS).publicKey as RSAPublicKey
    }

    fun sslContext(): SSLContext {
        ensureIdentity()
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            .apply { init(keyStore(), null) }
        // TVs use self-signed certificates, so there is no CA to check. The TV is accepted only when it
        // is on the user's own home network (see HomeNetworkTrustManager); everything else is refused.
        val trust = arrayOf<TrustManager>(HomeNetworkTrustManager())
        return SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, trust, SecureRandom()) }
    }
}

/**
 * Accepts a TV's self-signed certificate only when the TV is on a private home-network address.
 * Servers anywhere else (the internet) are always refused, so this is not a "trust everything" manager.
 */
private class HomeNetworkTrustManager : X509ExtendedTrustManager() {

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {
        throw CertificateException("Client certificates are not accepted here")
    }

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket?) {
        throw CertificateException("Client certificates are not accepted here")
    }

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine?) {
        throw CertificateException("Client certificates are not accepted here")
    }

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
        throw CertificateException("Cannot verify the TV without a connection")
    }

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine?) {
        throw CertificateException("Cannot verify the TV without a connection")
    }

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket?) {
        if (chain.isEmpty()) throw CertificateException("The TV sent no certificate")
        val address = socket?.inetAddress
        val onHomeNetwork = address != null &&
            (address.isSiteLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress)
        if (!onHomeNetwork) throw CertificateException("The TV is not on your home network")
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

private fun openTlsSocket(host: String, port: Int): SSLSocket {
    val address = InetAddress.getByName(host)
    require(address.isSiteLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress) {
        "The TV must be on your home Wi-Fi network."
    }
    val context = AtvIdentity.sslContext()

    fun attempt(protocols: Array<String>?): SSLSocket {
        val socket = context.socketFactory.createSocket() as SSLSocket
        try {
            socket.keepAlive = true // lets Android notice a dead Wi-Fi link instead of staying silent
            if (protocols != null) socket.enabledProtocols = protocols
            socket.connect(InetSocketAddress(address, port), 4000)
            socket.soTimeout = 8000
            socket.startHandshake()
            return socket
        } catch (e: Exception) {
            runCatching { socket.close() }
            throw e
        }
    }

    return try {
        attempt(arrayOf("TLSv1.2"))
    } catch (e: Exception) {
        attempt(null)
    }
}

// ---------------------------------------------------------------------------------------------
// Tiny protobuf helpers (no extra library needed)
// ---------------------------------------------------------------------------------------------

private class PbWriter {
    private val out = ByteArrayOutputStream()

    fun varint(value: Long) {
        var v = value
        while (v and 0x7FL.inv() != 0L) {
            out.write(((v and 0x7F) or 0x80).toInt())
            v = v ushr 7
        }
        out.write(v.toInt())
    }

    private fun tag(field: Int, wire: Int) = varint(((field shl 3) or wire).toLong())

    fun int(field: Int, value: Int) {
        tag(field, 0)
        varint(value.toLong())
    }

    fun bytes(field: Int, value: ByteArray) {
        tag(field, 2)
        varint(value.size.toLong())
        out.write(value)
    }

    fun string(field: Int, value: String) = bytes(field, value.toByteArray(Charsets.UTF_8))

    fun message(field: Int, block: PbWriter.() -> Unit) =
        bytes(field, PbWriter().apply(block).toByteArray())

    fun toByteArray(): ByteArray = out.toByteArray()
}

private class PbField(val number: Int, val value: Long, val data: ByteArray?)

private fun parseProto(data: ByteArray): List<PbField> {
    val fields = ArrayList<PbField>()
    var pos = 0

    fun readVarint(): Long {
        var result = 0L
        var shift = 0
        while (true) {
            if (pos >= data.size) throw IOException("Truncated message")
            val b = data[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
            if (shift > 63) throw IOException("Bad varint")
        }
    }

    while (pos < data.size) {
        val key = readVarint()
        val number = (key ushr 3).toInt()
        when ((key and 7).toInt()) {
            0 -> fields.add(PbField(number, readVarint(), null))
            2 -> {
                val len = readVarint().toInt()
                if (len < 0 || pos + len > data.size) throw IOException("Truncated field")
                fields.add(PbField(number, 0L, data.copyOfRange(pos, pos + len)))
                pos += len
            }
            1 -> pos += 8
            5 -> pos += 4
            else -> throw IOException("Unsupported field type")
        }
    }
    return fields
}

private fun writeFrame(out: OutputStream, payload: ByteArray) {
    val header = PbWriter().apply { varint(payload.size.toLong()) }.toByteArray()
    out.write(header)
    out.write(payload)
    out.flush()
}

private fun readFrame(input: InputStream): ByteArray {
    var length = 0
    var shift = 0
    while (true) {
        val b = input.read()
        if (b < 0) throw EOFException()
        length = length or ((b and 0x7F) shl shift)
        if (b and 0x80 == 0) break
        shift += 7
        if (shift > 28) throw IOException("Bad frame length")
    }
    if (length < 0 || length > 1_000_000) throw IOException("Bad frame length")
    val buffer = ByteArray(length)
    var read = 0
    while (read < length) {
        val n = input.read(buffer, read, length - read)
        if (n < 0) throw EOFException()
        read += n
    }
    return buffer
}

private fun unsignedBytes(value: BigInteger): ByteArray {
    val raw = value.toByteArray()
    var start = 0
    while (start < raw.size - 1 && raw[start].toInt() == 0) start++
    return raw.copyOfRange(start, raw.size)
}

private fun hexToBytes(hex: String): ByteArray =
    ByteArray(hex.length / 2) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }

// ---------------------------------------------------------------------------------------------
// Pairing (port 6467)
// ---------------------------------------------------------------------------------------------

internal class AtvPairingSession private constructor(
    private val socket: SSLSocket,
    private val clientKey: RSAPublicKey,
    private val serverKey: RSAPublicKey
) {
    /** Sends the code the user read from the TV. A wrong code keeps the session open for a retry. */
    fun submitCode(rawCode: String): Result<Unit> = runCatching {
        val code = rawCode.trim().uppercase()
        require(code.length == 6 && code.all { it in '0'..'9' || it in 'A'..'F' }) {
            "Enter the 6-character code from your TV (0-9 and A-F)."
        }
        val codeBytes = hexToBytes(code)
        val digest = MessageDigest.getInstance("SHA-256").apply {
            update(unsignedBytes(clientKey.modulus))
            update(unsignedBytes(clientKey.publicExponent))
            update(unsignedBytes(serverKey.modulus))
            update(unsignedBytes(serverKey.publicExponent))
            update(codeBytes, 1, 2)
        }.digest()
        require(digest[0] == codeBytes[0]) { "That code is not correct. Check your TV and try again." }

        writeFrame(socket.outputStream, pairingMessage { message(40) { bytes(1, digest) } })
        val reply = parseProto(readFrame(socket.inputStream))
        val status = reply.firstOrNull { it.number == 2 }?.value
        if (status != 200L || reply.none { it.number == 41 }) {
            throw IOException("The TV rejected the code. Start pairing again.")
        }
    }

    fun close() {
        runCatching { socket.close() }
    }

    companion object {
        private fun pairingMessage(payload: PbWriter.() -> Unit): ByteArray =
            PbWriter().apply {
                int(1, 2)      // protocol version
                int(2, 200)    // status OK
                payload()
            }.toByteArray()

        /** Opens the pairing channel; when this returns, the TV is showing its code. */
        fun start(host: String): AtvPairingSession {
            val socket = openTlsSocket(host, ATV_PAIRING_PORT)
            try {
                val serverKey = (socket.session.peerCertificates.first() as X509Certificate)
                    .publicKey as RSAPublicKey
                val input = socket.inputStream
                val output = socket.outputStream

                fun exchange(message: ByteArray, expectField: Int) {
                    writeFrame(output, message)
                    val reply = parseProto(readFrame(input))
                    val status = reply.firstOrNull { it.number == 2 }?.value
                    if (status != 200L || reply.none { it.number == expectField }) {
                        throw IOException("The TV did not accept the pairing request.")
                    }
                }

                // 1) who we are
                exchange(
                    pairingMessage {
                        message(10) {
                            string(1, "atvremote")
                            string(2, "Remote Hub")
                        }
                    },
                    expectField = 11
                )
                // 2) code format we can handle: 6 hex symbols, we type (INPUT role)
                exchange(
                    pairingMessage {
                        message(20) {
                            message(1) { int(1, 3); int(2, 6) }
                            int(3, 1)
                        }
                    },
                    expectField = 20
                )
                // 3) confirm configuration -> the TV now displays the code
                exchange(
                    pairingMessage {
                        message(30) {
                            message(1) { int(1, 3); int(2, 6) }
                            int(2, 1)
                        }
                    },
                    expectField = 31
                )
                return AtvPairingSession(socket, AtvIdentity.clientPublicKey(), serverKey)
            } catch (e: Exception) {
                runCatching { socket.close() }
                throw e
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Remote control session (port 6466)
// ---------------------------------------------------------------------------------------------

internal class AtvRemoteSession private constructor(private val socket: SSLSocket) {

    @Volatile
    var alive: Boolean = true
        private set

    @Volatile
    private var receivedAny = false
    private val firstMessage = CountDownLatch(1)
    private val writeLock = Any()

    private fun send(message: ByteArray) {
        synchronized(writeLock) { writeFrame(socket.outputStream, message) }
    }

    private fun startReader() {
        Thread({
            try {
                val input = socket.inputStream
                while (alive) {
                    val fields = parseProto(readFrame(input))
                    receivedAny = true
                    firstMessage.countDown()
                    for (field in fields) {
                        val data = field.data ?: continue
                        when (field.number) {
                            1 -> send(configureMessage())
                            2 -> send(PbWriter().apply { message(2) { int(1, 622) } }.toByteArray())
                            8 -> {
                                val value = parseProto(data).firstOrNull { it.number == 1 }?.value ?: 0L
                                send(PbWriter().apply { message(9) { int(1, value.toInt()) } }.toByteArray())
                            }
                            3 -> alive = false
                        }
                    }
                }
            } catch (_: Exception) {
                // connection closed
            } finally {
                alive = false
                firstMessage.countDown()
            }
        }, "atv-remote-reader").apply {
            isDaemon = true
            start()
        }
    }

    private fun configureMessage(): ByteArray = PbWriter().apply {
        message(1) {
            int(1, 622)
            message(2) {
                string(1, "Remote Hub")
                string(2, "Remote Hub")
                int(3, 1)
                string(4, "1")
                string(5, "androidtv-remote")
                string(6, "1.0.0")
            }
        }
    }.toByteArray()

    fun sendKeyCode(code: Int): Boolean = runCatching {
        send(PbWriter().apply { message(10) { int(1, code); int(2, 3) } }.toByteArray())
    }.isSuccess

    fun launchApp(link: String): Boolean = runCatching {
        send(PbWriter().apply { message(90) { string(1, link) } }.toByteArray())
    }.isSuccess

    fun typeText(text: String): Boolean {
        for (ch in text.lowercase()) {
            val code = AtvKeys.charCode(ch) ?: continue
            if (!sendKeyCode(code)) return false
            Thread.sleep(45)
        }
        return true
    }

    fun close() {
        alive = false
        runCatching { socket.close() }
    }

    companion object {
        /**
         * Opens the remote channel. Fails with [PairingNeededException] when the TV does not
         * trust this phone yet (it closes the connection without sending anything).
         */
        fun open(host: String): Result<AtvRemoteSession> {
            val socket = try {
                openTlsSocket(host, ATV_REMOTE_PORT)
            } catch (e: SSLException) {
                return Result.failure(
                    PairingNeededException("Your TV needs a one-time pairing with this phone.")
                )
            } catch (e: Exception) {
                return Result.failure(
                    IllegalStateException("Android TV unreachable at $host. Make sure it is awake on the same Wi-Fi.")
                )
            }
            runCatching { socket.soTimeout = 0 }
            val session = AtvRemoteSession(socket)
            session.startReader()
            val gotData = session.firstMessage.await(4, TimeUnit.SECONDS)
            if (!gotData || !session.receivedAny || !session.alive) {
                session.close()
                return Result.failure(
                    PairingNeededException("Your TV needs a one-time pairing with this phone.")
                )
            }
            return Result.success(session)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Key mapping
// ---------------------------------------------------------------------------------------------

internal object AtvKeys {
    fun keyCode(key: RemoteKey): Int? = when (key) {
        RemoteKey.POWER -> 26
        RemoteKey.HOME -> 3
        RemoteKey.BACK -> 4
        RemoteKey.INPUT -> 178
        RemoteKey.UP -> 19
        RemoteKey.DOWN -> 20
        RemoteKey.LEFT -> 21
        RemoteKey.RIGHT -> 22
        RemoteKey.OK -> 23
        RemoteKey.VOL_UP -> 24
        RemoteKey.VOL_DOWN -> 25
        RemoteKey.MUTE -> 164
        RemoteKey.CH_UP -> 166
        RemoteKey.CH_DOWN -> 167
        RemoteKey.PLAY_PAUSE -> 85
        RemoteKey.REWIND -> 89
        RemoteKey.FAST_FORWARD -> 90
        RemoteKey.CAPTIONS -> 175
        RemoteKey.SETTINGS_MENU -> 176
        RemoteKey.NUM_0 -> 7
        RemoteKey.NUM_1 -> 8
        RemoteKey.NUM_2 -> 9
        RemoteKey.NUM_3 -> 10
        RemoteKey.NUM_4 -> 11
        RemoteKey.NUM_5 -> 12
        RemoteKey.NUM_6 -> 13
        RemoteKey.NUM_7 -> 14
        RemoteKey.NUM_8 -> 15
        RemoteKey.NUM_9 -> 16
        else -> null
    }

    fun appLink(key: RemoteKey): String? = when (key) {
        RemoteKey.YOUTUBE -> "https://www.youtube.com"
        RemoteKey.NETFLIX -> "https://www.netflix.com/title"
        RemoteKey.PRIME_VIDEO -> "https://app.primevideo.com"
        RemoteKey.DISNEY_PLUS -> "https://www.disneyplus.com"
        RemoteKey.SPOTIFY -> "https://open.spotify.com"
        else -> null
    }

    fun charCode(c: Char): Int? = when (c) {
        in 'a'..'z' -> 29 + (c - 'a')
        in '0'..'9' -> 7 + (c - '0')
        ' ' -> 62
        else -> null
    }
}
