package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

const val FEEDBACK_EMAIL = "majidhussain0786990@gmail.com"

/** Opens this app's Play Store page (used by the one-time rating request and by Settings). */
fun openPlayStorePage(context: Context) {
    val pkg = context.packageName
    val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(market)
    } catch (e: ActivityNotFoundException) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

/** Opens the e-mail app with the developer's address and basic (non-personal) app/phone info. Returns false if no e-mail app exists. */
fun sendFeedbackEmail(context: Context): Boolean {
    val version = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: "?"
    val body = "\n\n---\nPlease write your message above this line.\n" +
        "App: Remote Hub $version\n" +
        "Phone: ${Build.MANUFACTURER} ${Build.MODEL}\n" +
        "Android: ${Build.VERSION.RELEASE}"
    val intent = Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse("mailto:")
        putExtra(Intent.EXTRA_EMAIL, arrayOf(FEEDBACK_EMAIL))
        putExtra(Intent.EXTRA_SUBJECT, "Remote Hub feedback")
        putExtra(Intent.EXTRA_TEXT, body)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}

private data class GuidePage(val title: String, val text: String)

private val guidePages = listOf(
    GuidePage(
        "1. Same Wi-Fi",
        "Turn your TV on and connect your phone and TV to the same Wi-Fi network. " +
            "Turn VPN off on the phone."
    ),
    GuidePage(
        "2. Choose your TV",
        "Tap \"Choose a TV\" and pick your TV from the list. The first time, the TV shows a 6-character " +
            "code (Android TV) or an \"Allow\" box (Samsung / LG). Enter or accept it once - " +
            "after that your phone is trusted and no code is needed again."
    ),
    GuidePage(
        "3. Use it",
        "Your phone's volume buttons change the TV volume while the app is open. " +
            "Tap the mic for voice commands such as \"volume up\" or \"open YouTube\". " +
            "TV not found? Check the same Wi-Fi, that the TV is on, and try again."
    )
)

/** Short first-run guide, shown once. */
@Composable
fun OnboardingGuideDialog(onFinish: () -> Unit) {
    var page by remember { mutableIntStateOf(0) }
    val current = guidePages[page]
    val isLast = page == guidePages.lastIndex
    AlertDialog(
        onDismissRequest = {},
        containerColor = SurfaceCard,
        title = { Text("Welcome to Remote Hub", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    current.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = AmberPrimary
                )
                Text(current.text, color = TextSecondary)
                Text("${page + 1} / ${guidePages.size}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
        },
        confirmButton = {
            TextButton(onClick = { if (isLast) onFinish() else page++ }) {
                Text(if (isLast) "Start" else "Next", color = AmberPrimary)
            }
        },
        dismissButton = {
            if (!isLast) {
                TextButton(onClick = onFinish) { Text("Skip", color = TextSecondary) }
            }
        }
    )
}

/** Asked only once, after the user has used the remote a lot. Neutral wording (no leading question). */
@Composable
fun RatePromptDialog(onRate: () -> Unit, onLater: () -> Unit) {
    AlertDialog(
        onDismissRequest = onLater,
        containerColor = SurfaceCard,
        title = { Text("Rate Remote Hub", color = TextPrimary) },
        text = {
            Text(
                "Your rating on Google Play helps other people find the app. It takes a few seconds.",
                color = TextSecondary
            )
        },
        confirmButton = {
            TextButton(onClick = onRate) { Text("Rate on Google Play", color = AmberPrimary) }
        },
        dismissButton = {
            TextButton(onClick = onLater) { Text("Not now", color = TextSecondary) }
        }
    )
}

/** A tappable settings row (used for "Send feedback" and "Rate this app"). */
@Composable
fun SettingsActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, SurfaceBorder),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = AmberPrimary)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
    }
}
