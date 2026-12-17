package com.example.ui.sheets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.SettingsRemote
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.RemoteKey
import com.example.model.ShortcutOption
import com.example.model.TvBrand
import com.example.model.TvDevice
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.ConnectedGreen
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBgElevated
import com.example.ui.theme.PowerCrimson
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceCardHover
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicePickerBottomSheet(
    discoveredTvs: List<TvDevice>,
    savedTvs: List<TvDevice>,
    activeTv: TvDevice?,
    isScanning: Boolean,
    isWifiConnected: Boolean,
    hasIrEmitter: Boolean,
    onStartScan: () -> Unit,
    onSelectTv: (TvDevice) -> Unit,
    onManualConnect: (name: String, ip: String, brand: TvBrand, psk: String?) -> Unit,
    onRemoveSavedTv: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showManualForm by remember { mutableStateOf(false) }
    var manualIp by remember { mutableStateOf("") }
    var manualName by remember { mutableStateOf("") }
    var manualPsk by remember { mutableStateOf("") }
    var selectedBrand by remember { mutableStateOf(TvBrand.SAMSUNG) }

    LaunchedEffect(Unit) {
        onStartScan()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianBgElevated,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Choose a Smart TV",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isWifiConnected) Icons.Outlined.Wifi else Icons.Outlined.WifiOff,
                            contentDescription = null,
                            tint = if (isWifiConnected) ConnectedGreen else PowerCrimson,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isWifiConnected) {
                                if (isScanning) "Scanning Wi-Fi for Smart TVs..." else "Wi-Fi scan complete"
                            } else {
                                "Wi-Fi off — connect Wi-Fi or use IR"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }

                IconButton(
                    onClick = onStartScan,
                    enabled = !isScanning,
                    modifier = Modifier.testTag("rescan_tvs_button")
                ) {
                    if (isScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = AmberPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Rescan Wi-Fi",
                            tint = AmberPrimary
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (discoveredTvs.isNotEmpty()) {
                    item {
                        Text(
                            text = "NEARBY TVS",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                    items(discoveredTvs, key = { "disc_${it.id}" }) { device ->
                        TvDeviceRow(
                            device = device,
                            isSelected = activeTv?.id == device.id,
                            onClick = {
                                onSelectTv(device)
                                onDismiss()
                            }
                        )
                    }
                } else if (!isScanning) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = SurfaceCard,
                            border = BorderStroke(1.dp, SurfaceBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "No TVs auto-detected yet",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Ensure your TV is turned on and on the exact same Wi-Fi network, or add it manually by IP below.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }

                if (savedTvs.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "SAVED TVS",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                    items(savedTvs, key = { "saved_${it.id}" }) { device ->
                        TvDeviceRow(
                            device = device,
                            isSelected = activeTv?.id == device.id,
                            onClick = {
                                onSelectTv(device)
                                onDismiss()
                            },
                            onDelete = { onRemoveSavedTv(device.id) }
                        )
                    }
                }
            }

            // Toggle Manual IP Entry
            OutlinedButton(
                onClick = { showManualForm = !showManualForm },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("toggle_manual_ip_button"),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, SurfaceBorder),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary)
            ) {
                Icon(
                    imageVector = if (showManualForm) Icons.Rounded.Close else Icons.Rounded.Add,
                    contentDescription = null,
                    tint = AmberPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (showManualForm) "Hide Manual Setup" else "Add TV Manually by IP / Brand",
                    style = MaterialTheme.typography.titleSmall
                )
            }

            AnimatedVisibility(visible = showManualForm) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceCard,
                    border = BorderStroke(1.dp, SurfaceBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Select TV Brand",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val availableBrands = TvBrand.entries.filter {
                                it != TvBrand.UNIVERSAL_IR || hasIrEmitter
                            }
                            availableBrands.forEach { brand ->
                                FilterChip(
                                    selected = selectedBrand == brand,
                                    onClick = { selectedBrand = brand },
                                    label = { Text(brand.displayName, style = MaterialTheme.typography.labelMedium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = AmberPrimary.copy(alpha = 0.2f),
                                        selectedLabelColor = AmberPrimary
                                    )
                                )
                            }
                        }

                        if (selectedBrand != TvBrand.UNIVERSAL_IR) {
                            OutlinedTextField(
                                value = manualIp,
                                onValueChange = { manualIp = it },
                                label = { Text("TV IP Address (e.g. 192.168.1.50)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Next
                                ),
                                colors = darkTextFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("manual_ip_input")
                            )
                        }

                        OutlinedTextField(
                            value = manualName,
                            onValueChange = { manualName = it },
                            label = { Text("Room / TV Name (optional)") },
                            singleLine = true,
                            colors = darkTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (selectedBrand == TvBrand.SONY_BRAVIA) {
                            OutlinedTextField(
                                value = manualPsk,
                                onValueChange = { manualPsk = it },
                                label = { Text("Sony Pre-Shared Key (optional)") },
                                singleLine = true,
                                colors = darkTextFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Button(
                            onClick = {
                                onManualConnect(manualName, manualIp, selectedBrand, manualPsk)
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("connect_manual_button"),
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AmberPrimary,
                                contentColor = Color.White
                            )
                        ) {
                            Text("Connect TV", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvDeviceRow(
    device: TvDevice,
    isSelected: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) SurfaceCardHover else SurfaceCard,
        border = BorderStroke(1.dp, if (isSelected) AmberPrimary.copy(alpha = 0.6f) else SurfaceBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) AmberPrimary.copy(alpha = 0.16f) else ObsidianBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (device.isIrFallback) Icons.Outlined.SettingsRemote else Icons.Outlined.Tv,
                    contentDescription = null,
                    tint = if (isSelected) AmberPrimary else TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${device.brand.displayName} • ${device.ipAddress}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Selected",
                    tint = AmberPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Remove saved TV",
                        tint = TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeyboardBottomSheet(
    onSendText: (String) -> Unit,
    onKeyPress: (RemoteKey) -> Unit,
    onDismiss: () -> Unit
) {
    var inputText by remember { mutableStateOf("") }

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
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "TV Keyboard",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
            Text(
                text = "Type search terms or passwords to send directly to your Smart TV.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Search movies, shows, YouTube...") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank()) {
                                onSendText(inputText)
                                inputText = ""
                            }
                        }
                    ),
                    colors = darkTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            onSendText(inputText)
                            inputText = ""
                        }
                    },
                    modifier = Modifier.heightIn(min = 52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = Color.White)
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = "Send text")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onKeyPress(RemoteKey.BACK) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, SurfaceBorder)
                ) {
                    Text("Back", color = TextPrimary)
                }
                Button(
                    onClick = { onKeyPress(RemoteKey.OK) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceCardHover, contentColor = AmberPrimary)
                ) {
                    Text("Enter / OK", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NumpadBottomSheet(
    onKeyPress: (RemoteKey) -> Unit,
    onDismiss: () -> Unit
) {
    val rows = listOf(
        listOf(RemoteKey.NUM_1 to "1", RemoteKey.NUM_2 to "2", RemoteKey.NUM_3 to "3"),
        listOf(RemoteKey.NUM_4 to "4", RemoteKey.NUM_5 to "5", RemoteKey.NUM_6 to "6"),
        listOf(RemoteKey.NUM_7 to "7", RemoteKey.NUM_8 to "8", RemoteKey.NUM_9 to "9")
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ObsidianBgElevated,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Channel Keypad",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    row.forEach { (key, label) ->
                        NumpadKeyButton(
                            label = label,
                            onClick = { onKeyPress(key) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NumpadKeyButton(
                    label = "Back",
                    onClick = { onKeyPress(RemoteKey.BACK) },
                    modifier = Modifier.weight(1f),
                    tint = TextSecondary
                )
                NumpadKeyButton(
                    label = "0",
                    onClick = { onKeyPress(RemoteKey.NUM_0) },
                    modifier = Modifier.weight(1f)
                )
                NumpadKeyButton(
                    label = "OK",
                    onClick = { onKeyPress(RemoteKey.OK) },
                    modifier = Modifier.weight(1f),
                    tint = AmberPrimary
                )
            }
        }
    }
}

@Composable
private fun NumpadKeyButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = TextPrimary
) {
    Surface(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, SurfaceBorder)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = tint
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsLauncherBottomSheet(
    onKeyPress: (RemoteKey) -> Unit,
    onDismiss: () -> Unit
) {
    val apps = listOf(
        Triple(RemoteKey.YOUTUBE, "YouTube", Color(0xFFFF2D2D)),
        Triple(RemoteKey.NETFLIX, "Netflix", Color(0xFFE50914)),
        Triple(RemoteKey.PRIME_VIDEO, "Prime Video", Color(0xFF00A8E1)),
        Triple(RemoteKey.DISNEY_PLUS, "Disney+", Color(0xFF113CCF)),
        Triple(RemoteKey.SPOTIFY, "Spotify", Color(0xFF1DB954)),
        Triple(RemoteKey.SETTINGS_MENU, "TV Menu", AmberPrimary)
    )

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
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Quick Launch & Media",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )

            // Playback transport strip
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceCard,
                border = BorderStroke(1.dp, SurfaceBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { onKeyPress(RemoteKey.REWIND) }) {
                        Icon(Icons.Rounded.FastRewind, contentDescription = "Rewind", tint = TextPrimary)
                    }
                    IconButton(onClick = { onKeyPress(RemoteKey.PLAY_PAUSE) }) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Play or Pause", tint = AmberPrimary, modifier = Modifier.size(30.dp))
                    }
                    IconButton(onClick = { onKeyPress(RemoteKey.FAST_FORWARD) }) {
                        Icon(Icons.Rounded.FastForward, contentDescription = "Fast forward", tint = TextPrimary)
                    }
                }
            }

            apps.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { (key, title, badgeColor) ->
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    onKeyPress(key)
                                    onDismiss()
                                },
                            shape = RoundedCornerShape(16.dp),
                            color = SurfaceCard,
                            border = BorderStroke(1.dp, SurfaceBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(badgeColor)
                                )
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShortcutPickerBottomSheet(
    currentShortcut: ShortcutOption?,
    onSelect: (ShortcutOption?) -> Unit,
    onDismiss: () -> Unit
) {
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
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Customize Quick Button",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
            Text(
                text = "Pick an action to pin to this shortcut slot (long-press anytime to change).",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )

            ShortcutOption.entries.forEach { option ->
                val selected = currentShortcut == option
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            onSelect(option)
                            onDismiss()
                        },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) SurfaceCardHover else SurfaceCard,
                    border = BorderStroke(1.dp, if (selected) AmberPrimary else SurfaceBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(option.label, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = AmberPrimary)
                        }
                    }
                }
            }

            if (currentShortcut != null) {
                TextButton(
                    onClick = {
                        onSelect(null)
                        onDismiss()
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("Reset to Empty (+)", color = TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun darkTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = AmberPrimary,
    unfocusedBorderColor = SurfaceBorder,
    focusedLabelColor = AmberPrimary,
    unfocusedLabelColor = TextSecondary,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = AmberPrimary
)
