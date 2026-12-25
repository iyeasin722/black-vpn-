package com.tahmidx.vpn.vpn

import com.tahmidx.vpn.data.protocol.OpenVpnTransport
import com.tahmidx.vpn.data.protocol.ProtocolPortValidator
import com.tahmidx.vpn.data.protocol.ProtocolPreferences
import com.tahmidx.vpn.data.protocol.VpnProtocol

/**
 * Applies OpenVPN transport (`udp` / `tcp-client`) and custom port overrides
 * strictly in memory right before connecting, leaving stored `.ovpn` files
 * untouched.
 *
 * Inline blocks (`<ca>`, `<cert>`, `<key>`, `<tls-crypt>`, etc.) and comments
 * are preserved verbatim. When [VpnProtocol.WIREGUARD] is selected (engine not
 * bundled in this build), the original config text is returned unchanged.
 */
object OpenVpnProtocolOverride {
    fun apply(configText: String, preferences: ProtocolPreferences): String {
        if (preferences.protocol != VpnProtocol.OPENVPN) return configText

        val targetProto = when (preferences.openVpnTransport) {
            OpenVpnTransport.UDP -> "udp"
            OpenVpnTransport.TCP -> "tcp-client"
        }
        val customPort = preferences.customPort?.takeIf {
            preferences.useCustomPort && it in ProtocolPortValidator.MIN_PORT..ProtocolPortValidator.MAX_PORT
        }

        val lines = configText.lines()
        val output = ArrayList<String>(lines.size + 1)
        var inInlineBlock: String? = null
        var sawProto = false

        for (raw in lines) {
            val trimmed = raw.trim()
            if (inInlineBlock != null) {
                output += raw
                if (trimmed.equals("</$inInlineBlock>", ignoreCase = true)) {
                    inInlineBlock = null
                }
                continue
            }
            if (trimmed.startsWith('<') && trimmed.endsWith('>') && !trimmed.startsWith("</")) {
                inInlineBlock = trimmed.removePrefix("<").removeSuffix(">").lowercase()
                output += raw
                continue
            }
            if (trimmed.isEmpty() || trimmed.startsWith('#') || trimmed.startsWith(';')) {
                output += raw
                continue
            }

            val parts = trimmed.split(Regex("\\s+"), limit = 2)
            val directive = parts[0].lowercase()
            when (directive) {
                "proto" -> {
                    if (!sawProto) {
                        output += "proto $targetProto"
                        sawProto = true
                    }
                }
                "remote" -> {
                    val tokens = trimmed.substringBefore('#').substringBefore(';').trim().split(Regex("\\s+"))
                    if (tokens.size >= 2) {
                        val host = tokens[1]
                        val port = customPort
                            ?: tokens.getOrNull(2)?.toIntOrNull()?.takeIf {
                                it in ProtocolPortValidator.MIN_PORT..ProtocolPortValidator.MAX_PORT
                            }
                            ?: ProtocolPortValidator.defaultPortFor(VpnProtocol.OPENVPN, preferences.openVpnTransport)
                        output += "remote $host $port"
                    } else {
                        output += raw
                    }
                }
                else -> output += raw
            }
        }

        if (!sawProto) {
            val insertAt = output.indexOfFirst { line ->
                val t = line.trim()
                t.startsWith("remote ", ignoreCase = true) || t.startsWith("<")
            }.takeIf { it >= 0 } ?: output.size
            output.add(insertAt, "proto $targetProto")
        }

        return output.joinToString("\n")
    }

    /** Convenience overload returning a [CharArray] suitable for [VpnConnectionManager.setPendingProfile]. */
    fun applyChars(rawProfile: CharArray, preferences: ProtocolPreferences): CharArray {
        if (preferences.protocol != VpnProtocol.OPENVPN) return rawProfile
        val original = String(rawProfile)
        return try {
            apply(original, preferences).toCharArray()
        } finally {
            rawProfile.fill('\u0000')
        }
    }
}
