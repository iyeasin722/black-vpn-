package com.tahmidx.vpn.ui.protocol

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tahmidx.vpn.data.protocol.InMemoryProtocolPreferencesStore
import com.tahmidx.vpn.data.protocol.OpenVpnTransport
import com.tahmidx.vpn.data.protocol.PortValidationResult
import com.tahmidx.vpn.data.protocol.ProtocolPortValidator
import com.tahmidx.vpn.data.protocol.ProtocolPreferences
import com.tahmidx.vpn.data.protocol.ProtocolPreferencesStore
import com.tahmidx.vpn.data.protocol.VpnProtocol
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProtocolUiState(
    val preferences: ProtocolPreferences = ProtocolPreferences(),
    val portInput: String = "",
    val portError: String? = null,
    val statusMessage: String? = null,
)

/**
 * State holder for the WireGuard / OpenVPN protocol and custom port screen.
 */
class ProtocolViewModel(
    private val store: ProtocolPreferencesStore = InMemoryProtocolPreferencesStore(),
) : ViewModel() {
    private val mutableState = MutableStateFlow(ProtocolUiState())
    val state: StateFlow<ProtocolUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            store.state.collect { prefs ->
                mutableState.update { current ->
                    val shouldSeedInput = current.portInput.isEmpty() && prefs.customPort != null
                    current.copy(
                        preferences = prefs,
                        portInput = if (shouldSeedInput) prefs.customPort.toString() else current.portInput,
                    )
                }
            }
        }
    }

    fun selectProtocol(protocol: VpnProtocol) {
        mutableState.update { current ->
            current.copy(
                preferences = current.preferences.copy(protocol = protocol),
                portError = null,
                statusMessage = if (protocol == VpnProtocol.WIREGUARD) {
                    "WireGuard preference saved. This build currently bundles the OpenVPN 3 engine."
                } else {
                    "OpenVPN selected."
                },
            )
        }
        viewModelScope.launch { store.setProtocol(protocol) }
    }

    fun selectOpenVpnTransport(transport: OpenVpnTransport) {
        mutableState.update { current ->
            current.copy(
                preferences = current.preferences.copy(openVpnTransport = transport),
                statusMessage = "OpenVPN transport set to ${transport.label}.",
            )
        }
        viewModelScope.launch { store.setOpenVpnTransport(transport) }
    }

    fun setUseCustomPort(enabled: Boolean) {
        mutableState.update { current ->
            val seededInput = if (enabled && current.portInput.isBlank()) {
                (current.preferences.customPort ?: current.preferences.defaultPort).toString()
            } else {
                current.portInput
            }
            current.copy(
                preferences = current.preferences.copy(useCustomPort = enabled),
                portInput = seededInput,
                portError = null,
                statusMessage = if (!enabled) "Using default port ${current.preferences.defaultPort}." else null,
            )
        }
        viewModelScope.launch { store.setUseCustomPort(enabled) }
    }

    fun onPortInputChange(raw: String) {
        // Keep typing responsive and strip whitespace; only show numeric errors after 5+ chars or on submit.
        val filtered = raw.filter { it.isDigit() }.take(5)
        val validation = ProtocolPortValidator.validate(filtered)
        val error = if (validation is PortValidationResult.Invalid) validation.message else null
        mutableState.update {
            it.copy(
                portInput = filtered,
                portError = error,
                statusMessage = null,
            )
        }
    }

    fun selectPresetPort(port: Int) {
        if (port !in ProtocolPortValidator.MIN_PORT..ProtocolPortValidator.MAX_PORT) return
        mutableState.update { current ->
            current.copy(
                preferences = current.preferences.copy(useCustomPort = true, customPort = port),
                portInput = port.toString(),
                portError = null,
                statusMessage = "Custom port set to $port.",
            )
        }
        viewModelScope.launch { store.setCustomPort(port) }
    }

    fun applyCustomPort() {
        when (val result = ProtocolPortValidator.validate(mutableState.value.portInput)) {
            PortValidationResult.Empty -> {
                mutableState.update {
                    it.copy(portError = "Enter a port between ${ProtocolPortValidator.MIN_PORT} and ${ProtocolPortValidator.MAX_PORT}.")
                }
            }
            is PortValidationResult.Invalid -> {
                mutableState.update { it.copy(portError = result.message) }
            }
            is PortValidationResult.Valid -> {
                mutableState.update { current ->
                    current.copy(
                        preferences = current.preferences.copy(useCustomPort = true, customPort = result.port),
                        portError = null,
                        statusMessage = "Custom port ${result.port} saved.",
                    )
                }
                viewModelScope.launch { store.setCustomPort(result.port) }
            }
        }
    }

    fun resetDefaultPort() {
        mutableState.update { current ->
            current.copy(
                preferences = current.preferences.copy(useCustomPort = false, customPort = null),
                portInput = "",
                portError = null,
                statusMessage = "Port reset to default (${current.preferences.defaultPort}).",
            )
        }
        viewModelScope.launch { store.setCustomPort(null) }
    }

    fun dismissStatusMessage() {
        mutableState.update { it.copy(statusMessage = null) }
    }

    companion object {
        fun factory(store: ProtocolPreferencesStore): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ProtocolViewModel(store) as T
            }
    }
}
