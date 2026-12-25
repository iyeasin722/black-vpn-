package com.tahmidx.vpn.data.local

/** Parsed gateway endpoint details extracted from a validated OpenVPN profile. */
data class OvpnGatewayMetadata(
    val host: String = "",
    val port: Int = 0,
    val protocol: String = "openvpn",
) {
    val endpointLabel: String?
        get() = if (host.isNotBlank() && port in 1..65535) "$host:$port" else host.ifBlank { null }
}

/**
 * Extracts real `remote` and `proto` metadata from `.ovpn` client config text
 * so gateway cards display genuine host, port, and transport details and
 * on-demand TCP latency probes can target the real endpoint.
 */
object OvpnMetadataParser {
    private const val DEFAULT_OPENVPN_PORT = 1194

    fun parse(content: String): OvpnGatewayMetadata {
        var host = ""
        var port = 0
        var protoFromDirective: String? = null
        var protoFromRemote: String? = null
        var inInlineBlock: String? = null

        for (raw in content.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith('#') || line.startsWith(';')) continue

            if (inInlineBlock != null) {
                if (line.equals("</$inInlineBlock>", ignoreCase = true)) {
                    inInlineBlock = null
                }
                continue
            }
            if (line.startsWith('<') && line.endsWith('>') && !line.startsWith("</")) {
                inInlineBlock = line.removePrefix("<").removeSuffix(">").lowercase()
                continue
            }

            // Strip trailing inline comments starting with '#' or ';'.
            val clean = line.substringBefore('#').substringBefore(';').trim()
            if (clean.isEmpty()) continue
            val tokens = clean.split(Regex("\\s+"))
            when (tokens[0].lowercase()) {
                "proto" -> if (protoFromDirective == null && tokens.size >= 2) {
                    protoFromDirective = normalizeProtocol(tokens[1])
                }
                "remote" -> if (host.isEmpty() && tokens.size >= 2) {
                    host = tokens[1].trim()
                    val parsedPort = tokens.getOrNull(2)?.toIntOrNull()
                    port = if (parsedPort != null && parsedPort in 1..65535) parsedPort else DEFAULT_OPENVPN_PORT
                    if (tokens.size >= 4) {
                        protoFromRemote = normalizeProtocol(tokens[3])
                    }
                }
            }
        }

        val protocol = protoFromRemote ?: protoFromDirective ?: "openvpn"
        return OvpnGatewayMetadata(
            host = host,
            port = if (host.isNotBlank()) port else 0,
            protocol = protocol,
        )
    }

    private fun normalizeProtocol(raw: String): String {
        val lower = raw.trim().lowercase()
        return when {
            lower.startsWith("udp") -> "udp"
            lower.startsWith("tcp") -> "tcp"
            else -> lower.ifBlank { "openvpn" }
        }
    }
}
