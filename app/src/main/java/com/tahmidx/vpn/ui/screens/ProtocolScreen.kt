package com.tahmidx.vpn.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahmidx.vpn.R
import com.tahmidx.vpn.data.protocol.OpenVpnTransport
import com.tahmidx.vpn.data.protocol.ProtocolPortValidator
import com.tahmidx.vpn.data.protocol.VpnProtocol
import com.tahmidx.vpn.ui.components.RewireCard
import com.tahmidx.vpn.ui.components.RewireChip
import com.tahmidx.vpn.ui.components.RewireDivider
import com.tahmidx.vpn.ui.components.RewirePageHeader
import com.tahmidx.vpn.ui.components.RewirePrimaryButton
import com.tahmidx.vpn.ui.components.RewireSectionLabel
import com.tahmidx.vpn.ui.components.RewireSettingRow
import com.tahmidx.vpn.ui.components.RewireSwitch
import com.tahmidx.vpn.ui.protocol.ProtocolUiState
import com.tahmidx.vpn.ui.theme.LocalRewireAccent
import com.tahmidx.vpn.ui.theme.TahmidxSpacing
import com.tahmidx.vpn.vpn.VpnConnectionState

/**
 * Protocol & Port selection screen supporting WireGuard and OpenVPN
 * (UDP / TCP) with validated custom port overrides and preset shortcuts.
 */
@Composable
fun ProtocolScreen(
    uiState: ProtocolUiState,
    connectionState: VpnConnectionState,
    onBack: () -> Unit,
    onSelectProtocol: (VpnProtocol) -> Unit,
    onSelectTransport: (OpenVpnTransport) -> Unit,
    onUseCustomPortChange: (Boolean) -> Unit,
    onPortInputChange: (String) -> Unit,
    onSelectPresetPort: (Int) -> Unit,
    onApplyCustomPort: () -> Unit,
    onResetDefaultPort: () -> Unit,
) {
    val prefs = uiState.preferences
    val accent = LocalRewireAccent.current
    val scheme = MaterialTheme.colorScheme
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val presets = remember(prefs.protocol, prefs.openVpnTransport) {
        ProtocolPortValidator.presetsFor(prefs.protocol, prefs.openVpnTransport)
    }
    val connected = connectionState is VpnConnectionState.Connected

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    top = topInset + TahmidxSpacing.sm,
                    bottom = bottomInset + TahmidxSpacing.xl,
                    start = TahmidxSpacing.lg,
                    end = TahmidxSpacing.lg,
                ),
        ) {
            RewirePageHeader(
                title = "Protocol & Port",
                subtitle = "Choose tunnel protocol and custom port override",
                onBack = onBack,
            )

            Spacer(Modifier.height(TahmidxSpacing.sm))

            // Active configuration summary card.
            RewireCard(
                modifier = Modifier.fillMaxWidth().testTag("protocol_summary_card"),
                shape = RoundedCornerShape(18.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(scheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_network),
                            contentDescription = null,
                            tint = accent.content,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "ACTIVE CONFIGURATION",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                            color = scheme.onSurfaceVariant,
                        )
                        Text(
                            text = prefs.summaryLabel,
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (prefs.useCustomPort) {
                                "Custom port override active"
                            } else {
                                "Default port (${prefs.defaultPort})"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (connected) {
                Text(
                    text = "You are currently connected. Changes apply the next time you connect.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, start = 4.dp),
                )
            }

            RewireSectionLabel("Tunnel Protocol")
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ProtocolOptionCard(
                    protocol = VpnProtocol.OPENVPN,
                    selected = prefs.protocol == VpnProtocol.OPENVPN,
                    title = "OpenVPN",
                    subtitle = "Mature TLS tunnel with UDP and TCP support for maximum firewall compatibility.",
                    badge = "Bundled engine",
                    highlightBadge = true,
                    testTag = "protocol_option_openvpn",
                    onClick = { onSelectProtocol(VpnProtocol.OPENVPN) },
                )
                ProtocolOptionCard(
                    protocol = VpnProtocol.WIREGUARD,
                    selected = prefs.protocol == VpnProtocol.WIREGUARD,
                    title = "WireGuard",
                    subtitle = "Modern lightweight UDP protocol designed for low overhead and fast handshakes.",
                    badge = "Engine not bundled",
                    highlightBadge = false,
                    testTag = "protocol_option_wireguard",
                    onClick = { onSelectProtocol(VpnProtocol.WIREGUARD) },
                )
            }

            AnimatedVisibility(
                visible = prefs.protocol == VpnProtocol.WIREGUARD,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Text(
                    text = "Your WireGuard and port preferences are saved locally, but this open-source build only includes the OpenVPN 3 engine. Connect with an .ovpn profile on OpenVPN until a native WireGuard backend is added.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp),
                )
            }

            // OpenVPN transport mode section (UDP vs TCP).
            AnimatedVisibility(
                visible = prefs.protocol == VpnProtocol.OPENVPN,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    RewireSectionLabel("OpenVPN Transport")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OpenVpnTransport.entries.forEach { transport ->
                            val selected = prefs.openVpnTransport == transport
                            RewireChip(
                                label = "${transport.label} · ${transport.defaultPort}",
                                selected = selected,
                                onClick = { onSelectTransport(transport) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("protocol_transport_${transport.name.lowercase()}"),
                            )
                        }
                    }
                    Text(
                        text = prefs.openVpnTransport.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                    )
                }
            }

            Spacer(Modifier.height(TahmidxSpacing.sm))
            RewireDivider(startInset = 0)

            RewireSectionLabel("Port Configuration")
            RewireSettingRow(
                iconRes = R.drawable.ic_privacy_lock,
                title = "Use custom port",
                subtitle = if (prefs.useCustomPort) {
                    "Override default port (${prefs.defaultPort}) with a custom value (1–65535)"
                } else {
                    "Automatic default port (${prefs.defaultPort})"
                },
                trailing = {
                    RewireSwitch(
                        checked = prefs.useCustomPort,
                        onCheckedChange = onUseCustomPortChange,
                        modifier = Modifier.testTag("protocol_custom_port_switch"),
                    )
                },
            )

            AnimatedVisibility(
                visible = prefs.useCustomPort,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = uiState.portInput,
                        onValueChange = onPortInputChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("protocol_custom_port_input"),
                        singleLine = true,
                        label = { Text("Custom port (1–65535)") },
                        placeholder = { Text(prefs.defaultPort.toString()) },
                        isError = uiState.portError != null,
                        supportingText = {
                            if (uiState.portError != null) {
                                Text(uiState.portError, color = scheme.error)
                            } else {
                                Text("Valid ports: 1 to 65535. Common firewall bypass: 443.")
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { onApplyCustomPort() }),
                        shape = RoundedCornerShape(14.dp),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent.content,
                            unfocusedBorderColor = scheme.outlineVariant.copy(alpha = 0.8f),
                            cursorColor = accent.content,
                            focusedLabelColor = accent.content,
                        ),
                    )

                    Text(
                        text = "Quick presets",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 2.dp),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        presets.forEach { preset ->
                            RewireChip(
                                label = preset.toString(),
                                selected = prefs.customPort == preset && prefs.useCustomPort,
                                onClick = { onSelectPresetPort(preset) },
                                modifier = Modifier.testTag("protocol_port_preset_$preset"),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RewirePrimaryButton(
                            text = "Apply port",
                            onClick = onApplyCustomPort,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("protocol_apply_port_button"),
                        )
                        TextButton(
                            onClick = onResetDefaultPort,
                            modifier = Modifier.testTag("protocol_reset_port_button"),
                        ) {
                            Text("Reset", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            if (uiState.statusMessage != null) {
                Spacer(Modifier.height(TahmidxSpacing.md))
                Text(
                    text = uiState.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = accent.content,
                    modifier = Modifier.padding(horizontal = 4.dp).testTag("protocol_status_message"),
                )
            }
        }
    }
}

@Composable
private fun ProtocolOptionCard(
    protocol: VpnProtocol,
    selected: Boolean,
    title: String,
    subtitle: String,
    badge: String,
    highlightBadge: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val accent = LocalRewireAccent.current
    val scheme = MaterialTheme.colorScheme
    val borderColor = if (selected) accent.fill else scheme.outlineVariant.copy(alpha = 0.65f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (selected) scheme.surfaceVariant.copy(alpha = 0.45f)
                else scheme.surfaceVariant.copy(alpha = 0.18f),
            )
            .border(width = if (selected) 1.5.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(18.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .border(
                        width = 1.6.dp,
                        color = if (selected) accent.content else scheme.outline,
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Canvas(Modifier.size(10.dp)) { drawCircle(color = accent.fill) }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "· ${protocol.defaultPort}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (highlightBadge) accent.fill.copy(alpha = 0.18f)
                                else scheme.surfaceVariant.copy(alpha = 0.8f),
                            )
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (highlightBadge) accent.content else scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}
