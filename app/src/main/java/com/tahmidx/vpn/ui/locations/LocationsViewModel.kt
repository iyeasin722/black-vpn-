package com.tahmidx.vpn.ui.locations

import androidx.lifecycle.ViewModel
import com.tahmidx.vpn.data.CatalogServer
import com.tahmidx.vpn.data.Country
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class GatewayProtocolFilter(val label: String) {
    ALL("All protocols"),
    UDP("UDP"),
    TCP("TCP"),
}

enum class GatewaySortOrder(val label: String) {
    DEFAULT("Default"),
    LATENCY("Fastest"),
    NAME("A–Z"),
}

data class LocationsUiState(
    val query: String = "",
    val favoritesOnly: Boolean = false,
    val protocolFilter: GatewayProtocolFilter = GatewayProtocolFilter.ALL,
    val sortOrder: GatewaySortOrder = GatewaySortOrder.DEFAULT,
    val expandedCountryIds: Set<Long> = emptySet(),
) {
    val hasActiveFilters: Boolean
        get() = query.isNotBlank() || favoritesOnly || protocolFilter != GatewayProtocolFilter.ALL
}

/**
 * State holder for the server location selection screen.
 *
 * Keeps search, favorites, protocol filtering, sorting, and country expansion
 * state out of MainActivity and Composables so switching between VPN gateway
 * nodes survives configuration changes and remains unit-testable.
 */
class LocationsViewModel : ViewModel() {
    private val mutableState = MutableStateFlow(LocationsUiState())
    val state: StateFlow<LocationsUiState> = mutableState.asStateFlow()

    fun onQueryChange(value: String) {
        mutableState.update { it.copy(query = value) }
    }

    fun clearQuery() {
        mutableState.update { it.copy(query = "") }
    }

    fun setFavoritesOnly(enabled: Boolean) {
        mutableState.update { it.copy(favoritesOnly = enabled) }
    }

    fun setProtocolFilter(filter: GatewayProtocolFilter) {
        mutableState.update { it.copy(protocolFilter = filter) }
    }

    fun setSortOrder(order: GatewaySortOrder) {
        mutableState.update { it.copy(sortOrder = order) }
    }

    fun toggleCountry(countryId: Long) {
        mutableState.update { current ->
            val next = if (countryId in current.expandedCountryIds) {
                current.expandedCountryIds - countryId
            } else {
                current.expandedCountryIds + countryId
            }
            current.copy(expandedCountryIds = next)
        }
    }

    fun ensureExpandedIfSingle(countryIds: Collection<Long>) {
        if (countryIds.size != 1) return
        val onlyId = countryIds.single()
        mutableState.update { current ->
            if (current.expandedCountryIds.isEmpty()) {
                current.copy(expandedCountryIds = setOf(onlyId))
            } else {
                current
            }
        }
    }

    fun resetFilters() {
        mutableState.update {
            it.copy(
                query = "",
                favoritesOnly = false,
                protocolFilter = GatewayProtocolFilter.ALL,
            )
        }
    }
}

/** Pure filtering and sorting logic for VPN gateway node selection. */
object LocationsFilterLogic {
    fun filterAndSort(
        countries: Collection<Country>,
        serversByCountry: Map<Long, List<CatalogServer>>,
        uiState: LocationsUiState,
        favoriteIds: Set<Long>,
        latencies: Map<Long, Long>,
    ): List<Pair<Country, List<CatalogServer>>> {
        val needle = uiState.query.trim()
        return countries
            .sortedWith(compareBy({ it.displayOrder }, { it.name }))
            .mapNotNull { country ->
                val allServers = serversByCountry[country.id].orEmpty()
                val afterFavorites = if (uiState.favoritesOnly) {
                    allServers.filter { it.id in favoriteIds }
                } else {
                    allServers
                }
                val afterProtocol = when (uiState.protocolFilter) {
                    GatewayProtocolFilter.ALL -> afterFavorites
                    GatewayProtocolFilter.UDP -> afterFavorites.filter {
                        it.protocol.startsWith("udp", ignoreCase = true)
                    }
                    GatewayProtocolFilter.TCP -> afterFavorites.filter {
                        it.protocol.startsWith("tcp", ignoreCase = true)
                    }
                }
                if ((uiState.favoritesOnly || uiState.protocolFilter != GatewayProtocolFilter.ALL) &&
                    afterProtocol.isEmpty()
                ) {
                    return@mapNotNull null
                }

                val countryMatches = needle.isEmpty() || country.name.contains(needle, ignoreCase = true)
                val filtered = when {
                    needle.isEmpty() -> afterProtocol
                    countryMatches -> afterProtocol
                    else -> afterProtocol.filter { server ->
                        server.name.contains(needle, ignoreCase = true) ||
                            server.protocol.contains(needle, ignoreCase = true) ||
                            server.hostnameOrIp.contains(needle, ignoreCase = true)
                    }
                }
                if (!countryMatches && filtered.isEmpty()) return@mapNotNull null

                val sorted = sortServers(filtered, uiState.sortOrder, latencies)
                country to sorted
            }
    }

    private fun sortServers(
        servers: List<CatalogServer>,
        order: GatewaySortOrder,
        latencies: Map<Long, Long>,
    ): List<CatalogServer> = when (order) {
        GatewaySortOrder.DEFAULT -> servers.sortedWith(
            compareByDescending<CatalogServer> { it.connectionAvailable }
                .thenBy { it.displayOrder }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
        )
        GatewaySortOrder.LATENCY -> servers.sortedWith(
            compareByDescending<CatalogServer> { it.connectionAvailable }
                .thenBy { latencies[it.id] ?: Long.MAX_VALUE }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
        )
        GatewaySortOrder.NAME -> servers.sortedWith(
            compareByDescending<CatalogServer> { it.connectionAvailable }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
        )
    }
}
