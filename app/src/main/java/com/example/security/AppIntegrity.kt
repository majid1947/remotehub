package com.example.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import android.os.Debug
import com.example.BuildConfig
import java.security.MessageDigest

/**
 * Lightweight anti-tamper / anti-clone guard (release builds only).
 *
 * It refuses to run when the app was re-signed or re-packaged:
 *  - the package name differs from the original,
 *  - the APK was made debuggable,
 *  - a debugger is attached,
 *  - the signing certificate is not one of the trusted SHA-256 fingerprints
 *    (set via EXPECTED_CERT_SHA256 at build time; empty = check skipped).
 *
 * No client-side check is unbreakable, but together with R8 obfuscation this stops
 * casual "re-sign and re-upload" copies from showing ads under your AdMob account.
 */
object AppIntegrity {

    @Volatile
    private var cachedResult: Boolean? = null

    fun isTrusted(context: Context): Boolean {
        cachedResult?.let { return it }
        val result = runCatching { evaluate(context.applicationContext) }.getOrDefault(false)
        cachedResult = result
        return result
    }

    private fun evaluate(context: Context): Boolean {
        if (BuildConfig.DEBUG) return true

        if (context.packageName != BuildConfig.APPLICATION_ID) return false

        val isDebuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (isDebuggable) return false
        if (Debug.isDebuggerConnected() || Debug.waitingForDebugger()) return false

        val trusted = BuildConfig.EXPECTED_CERT_SHA256
            .split(',', ';', ' ')
            .map { normalize(it) }
            .filter { it.isNotEmpty() }
        if (trusted.isEmpty()) return true

        val installed = signingCertFingerprints(context)
        return installed.isNotEmpty() && installed.all { it in trusted }
    }

    private fun normalize(value: String): String =
        value.replace(":", "").replace(" ", "").trim().uppercase()

    @Suppress("DEPRECATION")
    private fun signingCertFingerprints(context: Context): List<String> {
        val pm = context.packageManager
        val pkg = context.packageName
        val signatures: Array<Signature>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    pkg,
                    PackageManager.PackageInfoFlags.of(
                        PackageManager.GET_SIGNING_CERTIFICATES.toLong()
                    )
                )
            } else {
                pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
            }
            info.signingInfo?.apkContentsSigners
        } else {
            pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures
        }
        return signatures.orEmpty().map { sha256Hex(it.toByteArray()) }
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02X".format(it) }
}
