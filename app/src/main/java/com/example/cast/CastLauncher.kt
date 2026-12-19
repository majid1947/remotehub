package com.example.cast

import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * Screen mirroring ("Cast") cannot be started silently by an app on Android - the phone's own
 * Cast / Smart View panel has to do it. This opens that panel directly, whatever the phone brand.
 */
object CastLauncher {

    private val vendorPackages = listOf(
        "com.samsung.android.smartmirroring", // Samsung Smart View
        "com.milink.service"                  // Xiaomi / Redmi / POCO Cast
    )

    /** Returns true when a Cast screen could be opened. */
    fun openPhoneCast(context: Context): Boolean {
        val intents = buildList {
            add(Intent(Settings.ACTION_CAST_SETTINGS))
            vendorPackages.forEach { pkg ->
                context.packageManager.getLaunchIntentForPackage(pkg)?.let { add(it) }
            }
        }
        for (intent in intents) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: Exception) {
                // try the next option
            }
        }
        return false
    }
}
