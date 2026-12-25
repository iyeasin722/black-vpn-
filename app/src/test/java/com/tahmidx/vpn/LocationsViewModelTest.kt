package com.tahmidx.vpn

import com.tahmidx.vpn.data.CatalogServer
import com.tahmidx.vpn.data.Country
import com.tahmidx.vpn.data.ServerAvailability
import com.tahmidx.vpn.ui.locations.GatewayProtocolFilter
import com.tahmidx.vpn.ui.locations.GatewaySortOrder
import com.tahmidx.vpn.ui.locations.LocationsFilterLogic
import com.tahmidx.vpn.ui.locations.LocationsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationsViewModelTest {
    private val sg = Country(1, "Singapore", "SG", 1)
    private val de = Country(2, "Germany", "DE", 2)

    private val sgUdp = server(10, sg, "SG-Edge", "udp", "sg.example.org", 1194)
    private val sgTcp = server(11, sg, "SG-Relay", "tcp", "sg-tcp.example.org", 443)
    private val deUdp = server(20, de, "DE-Core", "udp", "de.example.org", 1194)
    private val deMaint = server(21, de, "DE-Alpha", "udp", "de-m.example.org", 1194, available = false)

    private val grouped = mapOf(
        sg.id to listOf(sgUdp, sgTcp),
        de.id to listOf(deUdp, deMaint),
    )

    private fun server(
        id: Long,
        country: Country,
        name: String,
        protocol: String,
        host: String,
        port: Int,
        available: Boolean = true,
    ) = CatalogServer(
        id = id,
        country = country,
        name = name,
        protocol = protocol,
        description = "$host:$port",
        displayOrder = 0,
        availability = if (available) ServerAvailability.Available else ServerAvailability.Maintenance,
        connectionAvailable = available,
        hostnameOrIp = host,
        port = port,
    )

    @Test
    fun filtersByProtocolAndSearchByHost() {
        val vm = LocationsViewModel()
        vm.setProtocolFilter(GatewayProtocolFilter.TCP)

        val tcpOnly = LocationsFilterLogic.filterAndSort(
            countries = listOf(sg, de),
            serversByCountry = grouped,
            uiState = vm.state.value,
            favoriteIds = emptySet(),
            latencies = emptyMap(),
        )
        assertEquals(1, tcpOnly.size)
        assertEquals(listOf("SG-Relay"), tcpOnly.single().second.map { it.name })

        vm.resetFilters()
        vm.onQueryChange("de.example")
        val byHost = LocationsFilterLogic.filterAndSort(
            countries = listOf(sg, de),
            serversByCountry = grouped,
            uiState = vm.state.value,
            favoriteIds = emptySet(),
            latencies = emptyMap(),
        )
        assertEquals(1, byHost.size)
        assertEquals(listOf("DE-Core"), byHost.single().second.map { it.name })
    }

    @Test
    fun sortsByLatencyPuttingMeasuredAvailableNodesFirst() {
        val vm = LocationsViewModel()
        vm.setSortOrder(GatewaySortOrder.LATENCY)

        val latencies = mapOf(
            sgTcp.id to 42L,
            sgUdp.id to 118L,
        )
        val result = LocationsFilterLogic.filterAndSort(
            countries = listOf(sg, de),
            serversByCountry = grouped,
            uiState = vm.state.value,
            favoriteIds = emptySet(),
            latencies = latencies,
        )
        assertEquals(listOf("SG-Relay", "SG-Edge"), result.first().second.map { it.name })
        // Available nodes always precede maintenance nodes.
        assertEquals(listOf("DE-Core", "DE-Alpha"), result.last().second.map { it.name })
    }

    @Test
    fun sortsByNameAndResetsFiltersCleanly() {
        val vm = LocationsViewModel()
        vm.setFavoritesOnly(true)
        vm.setProtocolFilter(GatewayProtocolFilter.UDP)
        vm.onQueryChange("Edge")
        assertTrue(vm.state.value.hasActiveFilters)

        vm.resetFilters()
        assertFalse(vm.state.value.hasActiveFilters)
        assertEquals("", vm.state.value.query)
        assertEquals(GatewayProtocolFilter.ALL, vm.state.value.protocolFilter)

        vm.setSortOrder(GatewaySortOrder.NAME)
        val result = LocationsFilterLogic.filterAndSort(
            countries = listOf(sg, de),
            serversByCountry = grouped,
            uiState = vm.state.value,
            favoriteIds = emptySet(),
            latencies = emptyMap(),
        )
        assertEquals(listOf("SG-Edge", "SG-Relay"), result.first().second.map { it.name })
    }

    @Test
    fun togglesAndAutoExpandsSingleGroup() {
        val vm = LocationsViewModel()
        vm.ensureExpandedIfSingle(listOf(1L, 2L))
        assertTrue(vm.state.value.expandedCountryIds.isEmpty())

        vm.ensureExpandedIfSingle(listOf(1L))
        assertEquals(setOf(1L), vm.state.value.expandedCountryIds)

        vm.toggleCountry(1L)
        assertTrue(vm.state.value.expandedCountryIds.isEmpty())

        vm.toggleCountry(2L)
        assertEquals(setOf(2L), vm.state.value.expandedCountryIds)
    }
}
