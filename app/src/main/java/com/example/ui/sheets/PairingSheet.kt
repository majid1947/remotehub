package com.example.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.PairingMode
import com.example.model.PairingPrompt
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.ConnectedGreen
import com.example.ui.theme.ObsidianBgElevated
import com.example.ui.theme.PowerCrimson
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * "Pair your device" popup. Opens automatically when a TV needs pairing (on any control tap)
 * and runs the whole pairing flow: code entry for Android TV / Sony, "Allow on TV" for Samsung / LG.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PairingBottomSheet(
    prompt: PairingPrompt,
    onSubmitCode: (String) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    var code by remember(prompt.device.id, prompt.canEnterCode) { mutableStateOf("") }
    val codeReady = code.length == prompt.codeLength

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
                .testTag("pairing_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Pair your device",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
            Text(
                text = "${prompt.device.name} • ${prompt.device.brand.displayName}",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )

            Text(
                text = prompt.message,
                style = MaterialTheme.typography.bodyLarge,
                color = TextPrimary
            )

            if (prompt.isBusy) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = AmberPrimary
                    )
                    Text(
                        text = if (prompt.mode == PairingMode.ACCEPT_ON_TV) {
                            "Waiting for you to approve on the TV…"
                        } else {
                            "Please wait…"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            if (prompt.mode == PairingMode.ENTER_CODE && prompt.canEnterCode) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { input ->
                        val allowed = input.filter { ch ->
                            if (prompt.hexCode) ch.isDigit() || ch.uppercaseChar() in 'A'..'F' else ch.isDigit()
                        }.uppercase()
                        code = allowed.take(prompt.codeLength)
                    },
                    enabled = !prompt.isBusy,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.headlineSmall.copy(
                        textAlign = TextAlign.Center,
                        letterSpacing = 6.sp
                    ),
                    placeholder = {
                        Text(
                            text = "•".repeat(prompt.codeLength),
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                            color = TextMuted
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (prompt.hexCode) KeyboardType.Ascii else KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { if (codeReady) onSubmitCode(code) }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AmberPrimary,
                        unfocusedBorderColor = SurfaceBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = AmberPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pairing_code_field")
                )
            }

            prompt.error?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = PowerCrimson,
                    modifier = Modifier.testTag("pairing_error")
                )
            }

            if (prompt.mode == PairingMode.ENTER_CODE && prompt.canEnterCode) {
                Button(
                    onClick = { onSubmitCode(code) },
                    enabled = codeReady && !prompt.isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("pairing_submit"),
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberPrimary,
                        contentColor = Color.White
                    )
                ) {
                    Text("Pair")
                }
            } else if (!prompt.isBusy) {
                OutlinedButton(
                    onClick = onRetry,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("pairing_retry"),
                    shape = RoundedCornerShape(26.dp)
                ) {
                    Text("Try again", color = AmberPrimary)
                }
            }

            Text(
                text = "Pair once and your TV remembers this phone - no code needed next time.",
                style = MaterialTheme.typography.bodySmall,
                color = ConnectedGreen
            )

            Spacer(modifier = Modifier.height(2.dp))
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text("Cancel", color = TextSecondary)
            }
        }
    }
}
