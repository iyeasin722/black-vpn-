package com.tahmidx.vpn.data.protocol

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

private val Context.protocolPreferencesContext by preferencesDataStore("protocol_preferences")

enum class VpnProtocol(
    val displayName: String,
    val defaultPort: Int,
    val engineBundled: Boolean,
) {
    WIREGUARD(displayName = "WireGuard", defaultPort = 51820, engineBundled = false),
    OPENVPN(displayName = "OpenVPN", defaultPort = 1194, engineBundled = true),
}

enum class OpenVpnTransport(
    val label: String,
    val defaultPort: Int,
    val description: String,
) {
    UDP(label = "UDP", defaultPort = 1194, description = "Faster throughput and lower latency"),
    TCP(label = "TCP", defaultPort = 443, description = "Better traversal on restrictive firewalls"),
}

sealed interface PortValidationResult {
    data class Valid(val port: Int) : PortValidationResult
    data object Empty : PortValidationResult
    data class Invalid(val message: String) : PortValidationResult
}

object ProtocolPortValidator {
    const val MIN_PORT = 1
    const val MAX_PORT = 65535

    val WIREGUARD_PRESETS = listOf(51820, 443, 123, 53)
    val OPENVPN_UDP_PRESETS = listOf(1194, 443, 53, 8080)
    val OPENVPN_TCP_PRESETS = listOf(443, 1194, 8443, 80)

    fun presetsFor(protocol: VpnProtocol, transport: OpenVpnTransport): List<Int> = when (protocol) {
        VpnProtocol.WIREGUARD -> WIREGUARD_PRESETS
        VpnProtocol.OPENVPN -> when (transport) {
            OpenVpnTransport.UDP -> OPENVPN_UDP_PRESETS
            OpenVpnTransport.TCP -> OPENVPN_TCP_PRESETS
        }
    }

    fun defaultPortFor(protocol: VpnProtocol, transport: OpenVpnTransport): Int = when (protocol) {
        VpnProtocol.WIREGUARD -> VpnProtocol.WIREGUARD.defaultPort
        VpnProtocol.OPENVPN -> transport.defaultPort
    }

    fun validate(raw: String): PortValidationResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return PortValidationResult.Empty
        if (trimmed.any { !it.isDigit() }) {
            return PortValidationResult.Invalid("Enter digits only ($MIN_PORT–$MAX_PORT).")
        }
        val parsed = trimmed.toIntOrNull()
            ?: return PortValidationResult.Invalid("Port must be between $MIN_PORT and $MAX_PORT.")
        if (parsed !in MIN_PORT..MAX_PORT) {
            return PortValidationResult.Invalid("Port must be between $MIN_PORT and $MAX_PORT.")
        }
        return PortValidationResult.Valid(parsed)
    }
}

data class ProtocolPreferences(
    val protocol: VpnProtocol = VpnProtocol.OPENVPN,
    val openVpnTransport: OpenVpnTransport = OpenVpnTransport.UDP,
    val useCustomPort: Boolean = false,
    val customPort: Int? = null,
) {
    val defaultPort: Int
        get() = ProtocolPortValidator.defaultPortFor(protocol, openVpnTransport)

    val effectivePort: Int
        get() = if (useCustomPort && customPort != null && customPort in ProtocolPortValidator.MIN_PORT..ProtocolPortValidator.MAX_PORT) {
            customPort
        } else {
            defaultPort
        }

    val summaryLabel: String
        get() = when (protocol) {
            VpnProtocol.WIREGUARD -> "${protocol.displayName} · $effectivePort"
            VpnProtocol.OPENVPN -> "${protocol.displayName} · ${openVpnTransport.label} · $effectivePort"
        }
}

interface ProtocolPreferencesStore {
    val state: Flow<ProtocolPreferences>
    suspend fun setProtocol(protocol: VpnProtocol)
    suspend fun setOpenVpnTransport(transport: OpenVpnTransport)
    suspend fun setUseCustomPort(enabled: Boolean)
    suspend fun setCustomPort(port: Int?)
}

class DataStoreProtocolPreferencesStore(context: Context) : ProtocolPreferencesStore {
    private val dataStore = context.applicationContext.protocolPreferencesContext

    override val state: Flow<ProtocolPreferences> = dataStore.data.map { stored ->
        val protocol = stored[PROTOCOL]?.let { raw ->
            VpnProtocol.entries.firstOrNull { it.name == raw }
        } ?: VpnProtocol.OPENVPN
        val transport = stored[OPENVPN_TRANSPORT]?.let { raw ->
            OpenVpnTransport.entries.firstOrNull { it.name == raw }
        } ?: OpenVpnTransport.UDP
        val customPort = stored[CUSTOM_PORT]?.takeIf {
            it in ProtocolPortValidator.MIN_PORT..ProtocolPortValidator.MAX_PORT
        }
        ProtocolPreferences(
            protocol = protocol,
            openVpnTransport = transport,
            useCustomPort = stored[USE_CUSTOM_PORT] ?: false,
            customPort = customPort,
        )
    }

    override suspend fun setProtocol(protocol: VpnProtocol) {
        dataStore.edit { it[PROTOCOL] = protocol.name }
    }

    override suspend fun setOpenVpnTransport(transport: OpenVpnTransport) {
        dataStore.edit { it[OPENVPN_TRANSPORT] = transport.name }
    }

    override suspend fun setUseCustomPort(enabled: Boolean) {
        dataStore.edit { it[USE_CUSTOM_PORT] = enabled }
    }

    override suspend fun setCustomPort(port: Int?) {
        dataStore.edit { prefs ->
            if (port != null && port in ProtocolPortValidator.MIN_PORT..ProtocolPortValidator.MAX_PORT) {
                prefs[CUSTOM_PORT] = port
                prefs[USE_CUSTOM_PORT] = true
            } else {
                prefs.remove(CUSTOM_PORT)
                prefs[USE_CUSTOM_PORT] = false
            }
        }
    }

    private companion object {
        val PROTOCOL = stringPreferencesKey("vpn_protocol")
        val OPENVPN_TRANSPORT = stringPreferencesKey("openvpn_transport")
        val USE_CUSTOM_PORT = booleanPreferencesKey("use_custom_port")
        val CUSTOM_PORT = intPreferencesKey("custom_port")
    }
}

/** In-memory store used by unit tests and previews. */
class InMemoryProtocolPreferencesStore(
    initial: ProtocolPreferences = ProtocolPreferences(),
) : ProtocolPreferencesStore {
    private val mutable = MutableStateFlow(initial)
    override val state: Flow<ProtocolPreferences> = mutable

    override suspend fun setProtocol(protocol: VpnProtocol) {
        mutable.value = mutable.value.copy(protocol = protocol)
    }

    override suspend fun setOpenVpnTransport(transport: OpenVpnTransport) {
        mutable.value = mutable.value.copy(openVpnTransport = transport)
    }

    override suspend fun setUseCustomPort(enabled: Boolean) {
        mutable.value = mutable.value.copy(useCustomPort = enabled)
    }

    override suspend fun setCustomPort(port: Int?) {
        mutable.value = if (port != null && port in ProtocolPortValidator.MIN_PORT..ProtocolPortValidator.MAX_PORT) {
            mutable.value.copy(customPort = port, useCustomPort = true)
        } else {
            mutable.value.copy(customPort = null, useCustomPort = false)
        }
    }
}
