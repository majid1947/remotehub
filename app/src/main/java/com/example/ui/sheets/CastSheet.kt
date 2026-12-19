package com.example.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.cast.CastLauncher
import com.example.model.TvBrand
import com.example.model.TvDevice
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.ObsidianBgElevated
import com.example.ui.theme.PowerCrimson
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** "Cast your phone screen" popup: TV-specific steps + a button that opens the phone's Cast panel. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CastBottomSheet(
    activeTv: TvDevice?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var openFailed by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ObsidianBgElevated,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("cast_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Cast,
                    contentDescription = null,
                    tint = AmberPrimary,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = "Cast your phone screen",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
            }
            Text(
                text = "Show what you see on your phone on the TV screen - videos, photos, games and more.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )

            castSteps(activeTv?.brand).forEachIndexed { index, step ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${index + 1}.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = AmberPrimary
                    )
                    Text(
                        text = step,
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextPrimary
                    )
                }
            }

            if (openFailed) {
                Text(
                    text = "Could not open Cast automatically. Swipe down from the top of your screen " +
                        "and tap Cast, Smart View or Screen Cast.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PowerCrimson
                )
            }

            Button(
                onClick = {
                    val opened = CastLauncher.openPhoneCast(context)
                    openFailed = !opened
                    if (opened) onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("cast_open_button"),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AmberPrimary,
                    contentColor = Color.White
                )
            ) {
                Text("Open phone Cast")
            }

            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text("Close", color = TextSecondary)
            }
        }
    }
}

private fun castSteps(brand: TvBrand?): List<String> {
    val tvStep = when (brand) {
        TvBrand.ANDROID_TV, TvBrand.XIAOMI_TV ->
            "Your TV has Chromecast built in - nothing to set up on the TV."
        TvBrand.SAMSUNG ->
            "On the TV press Source and choose Screen Mirroring (or Smart View)."
        TvBrand.LG_WEBOS ->
            "On the TV open the Screen Share app (Home > Screen Share)."
        TvBrand.SONY_BRAVIA ->
            "On the TV press Input and choose Screen mirroring."
        TvBrand.ROKU ->
            "On the Roku open Settings > System > Screen mirroring and choose Prompt or Always allow."
        TvBrand.FIRE_TV ->
            "On the Fire TV hold the Home button and choose Mirroring."
        else ->
            "Turn on Screen Mirroring, Miracast or Chromecast on your TV."
    }
    return listOf(
        "Connect your phone and TV to the same Wi-Fi network.",
        tvStep,
        "Tap \"Open phone Cast\" below and pick your TV from the list."
    )
}
