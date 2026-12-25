package com.tahmidx.vpn.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tahmidx.vpn.R
import com.tahmidx.vpn.ui.theme.LocalRewireAccent
import com.tahmidx.vpn.ui.theme.TahmidxSpacing

/**
 * Unified import method chooser supporting `.ovpn` file picking, raw text
 * paste, and offline camera QR code scanning.
 */
@Composable
fun ImportProfileDialog(
    onDismiss: () -> Unit,
    onPickFile: () -> Unit,
    onPasteText: () -> Unit,
    onScanQr: () -> Unit,
) {
    RewireGlassDialog(
        onDismissRequest = onDismiss,
        title = "Add VPN profile",
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("import_dialog_cancel"),
            ) {
                Text("Cancel")
            }
        },
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Choose how to import your OpenVPN (.ovpn) gateway profile:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                RewireDivider(startInset = 0)
                RewireSettingRow(
                    iconRes = R.drawable.ic_data_usage,
                    title = "Choose .ovpn file",
                    subtitle = "Import from device storage or Downloads",
                    onClick = onPickFile,
                    modifier = Modifier.testTag("import_method_file"),
                )
                RewireDivider(startInset = 0)
                RewireSettingRow(
                    iconRes = R.drawable.ic_info,
                    title = "Paste config text",
                    subtitle = "Paste raw OpenVPN client configuration",
                    onClick = onPasteText,
                    modifier = Modifier.testTag("import_method_paste"),
                )
                RewireDivider(startInset = 0)
                RewireSettingRow(
                    iconRes = R.drawable.ic_privacy_shield,
                    title = "Scan QR code",
                    subtitle = "Read a profile QR code with your camera",
                    onClick = onScanQr,
                    modifier = Modifier.testTag("import_method_qr"),
                )
            }
        },
    )
}

/**
 * Dialog allowing users to name and paste a raw OpenVPN `.ovpn` configuration
 * (also pre-filled when a QR scan decodes a config payload).
 */
@Composable
fun PasteProfileDialog(
    initialName: String = "",
    initialContent: String = "",
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onSubmit: (name: String, content: String) -> Unit,
) {
    val accent = LocalRewireAccent.current
    val scheme = MaterialTheme.colorScheme
    var name by remember(initialName) { mutableStateOf(initialName) }
    var content by remember(initialContent) { mutableStateOf(initialContent) }

    RewireGlassDialog(
        onDismissRequest = onDismiss,
        title = if (initialContent.isNotBlank()) "Confirm scanned profile" else "Paste .ovpn profile",
        confirmButton = {
            RewirePrimaryButton(
                text = "Import",
                enabled = content.isNotBlank(),
                onClick = {
                    val safeName = name.trim().ifBlank { "Imported profile" }.take(120)
                    onSubmit(safeName, content)
                },
                modifier = Modifier.testTag("paste_profile_import_button"),
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("paste_profile_cancel_button"),
            ) {
                Text("Cancel")
            }
        },
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(TahmidxSpacing.sm),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(120) },
                    singleLine = true,
                    label = { Text("Profile name") },
                    placeholder = { Text("e.g. Singapore Edge") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("paste_profile_name_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent.content,
                        unfocusedBorderColor = scheme.outlineVariant,
                        cursorColor = accent.content,
                        focusedLabelColor = accent.content,
                    ),
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("OpenVPN configuration") },
                    placeholder = { Text("client\nremote host.example.com 1194\nremote-cert-tls server") },
                    minLines = 5,
                    maxLines = 8,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    shape = RoundedCornerShape(12.dp),
                    isError = errorMessage != null,
                    modifier = Modifier.fillMaxWidth().testTag("paste_profile_content_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent.content,
                        unfocusedBorderColor = scheme.outlineVariant,
                        cursorColor = accent.content,
                        focusedLabelColor = accent.content,
                    ),
                )
                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.error,
                    )
                } else {
                    Text(
                        text = "Stored encrypted on this device only.",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        },
    )
}
