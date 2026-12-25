package com.tahmidx.vpn

import com.tahmidx.vpn.data.AppConfig
import com.tahmidx.vpn.data.AutoConnectTarget
import com.tahmidx.vpn.data.CatalogRepository
import com.tahmidx.vpn.data.CatalogResult
import com.tahmidx.vpn.data.CatalogServer
import com.tahmidx.vpn.data.Country
import com.tahmidx.vpn.data.InMemoryServerPreferencesStore
import com.tahmidx.vpn.data.Page
import com.tahmidx.vpn.data.ServerAvailability
import com.tahmidx.vpn.ui.catalog.CatalogViewModel
import com.tahmidx.vpn.vpn.StartupAutoConnectPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StartupAutoConnectTest {
    private val dispatcher = StandardTestDispatcher()
    private val sg = Country(1, "Singapore", "SG", 1)
    private val sgSlow = server(1L, "SG-1")
    private val sgFast = server(2L, "SG-2")
    private val sgMaint = server(3L, "SG-Maint", available = false)

    private fun server(id: Long, name: String, available: Boolean = true) = CatalogServer(
        id = id,
        country = sg,
        name = name,
        protocol = "udp",
        description = "gw$id.example.org:1194",
        displayOrder = id.toInt(),
        availability = if (available) ServerAvailability.Available else ServerAvailability.Maintenance,
        connectionAvailable = available,
        hostnameOrIp = "gw$id.example.org",
        port = 1194,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun shouldAttemptRequiresAllGuards() {
        assertTrue(
            StartupAutoConnectPolicy.shouldAttempt(
                enabled = true,
                alreadyAttempted = false,
                isIdle = true,
                serversLoaded = true,
                splitPolicyValid = true,
                hasEligibleServer = true,
            ),
        )
        assertFalse(
            StartupAutoConnectPolicy.shouldAttempt(
                enabled = false,
                alreadyAttempted = false,
                isIdle = true,
                serversLoaded = true,
                splitPolicyValid = true,
                hasEligibleServer = true,
            ),
        )
        assertFalse(
            StartupAutoConnectPolicy.shouldAttempt(
                enabled = true,
                alreadyAttempted = true,
                isIdle = true,
                serversLoaded = true,
                splitPolicyValid = true,
                hasEligibleServer = true,
            ),
        )
        assertFalse(
            StartupAutoConnectPolicy.shouldAttempt(
                enabled = true,
                alreadyAttempted = false,
                isIdle = false,
                serversLoaded = true,
                splitPolicyValid = true,
                hasEligibleServer = true,
            ),
        )
    }

    @Test
    fun chooseTargetHonorsFastestAndLastUsedWithSafeFallbacks() {
        val candidates = listOf(sgSlow, sgFast, sgMaint)
        val latencies = mapOf(sgSlow.id to 140L, sgFast.id to 38L, sgMaint.id to 10L)

        assertEquals(
            sgFast.id,
            StartupAutoConnectPolicy.chooseTarget(
                target = AutoConnectTarget.FASTEST,
                candidates = candidates,
                lastConnectedServerId = sgSlow.id,
                latencies = latencies,
            )?.id,
        )
        assertEquals(
            sgSlow.id,
            StartupAutoConnectPolicy.chooseTarget(
                target = AutoConnectTarget.LAST_USED,
                candidates = candidates,
                lastConnectedServerId = sgSlow.id,
                latencies = latencies,
            )?.id,
        )
        // Missing/maintenance last-used falls back to fastest measured eligible node.
        assertEquals(
            sgFast.id,
            StartupAutoConnectPolicy.chooseTarget(
                target = AutoConnectTarget.LAST_USED,
                candidates = candidates,
                lastConnectedServerId = sgMaint.id,
                latencies = latencies,
            )?.id,
        )
        assertNull(
            StartupAutoConnectPolicy.chooseTarget(
                target = AutoConnectTarget.FASTEST,
                candidates = listOf(sgMaint),
                lastConnectedServerId = null,
                latencies = latencies,
            ),
        )
    }

    @Test
    fun catalogViewModelPersistsStartupAutoConnectPreferences() = runTest {
        val prefsStore = InMemoryServerPreferencesStore()
        val vm = CatalogViewModel(FakeRepo(listOf(sgSlow, sgFast)), prefsStore)
        advanceUntilIdle()

        assertFalse(vm.state.value.autoConnectOnStartup)
        assertEquals(AutoConnectTarget.LAST_USED, vm.state.value.autoConnectTarget)

        vm.setAutoConnectOnStartup(true)
        vm.setAutoConnectTarget(AutoConnectTarget.FASTEST)
        advanceUntilIdle()

        assertTrue(vm.state.value.autoConnectOnStartup)
        assertEquals(AutoConnectTarget.FASTEST, vm.state.value.autoConnectTarget)
    }

    private class FakeRepo(private val servers: List<CatalogServer>) : CatalogRepository {
        private val country = servers.first().country
        override suspend fun appConfig() = CatalogResult.Success(AppConfig("Black VPN"))
        override suspend fun countries(page: Int) = CatalogResult.Success(Page(listOf(country), 1, 1, 1))
        override suspend fun servers(page: Int) = CatalogResult.Success(Page(servers, 1, 1, servers.size))
        override suspend fun profile(serverId: Long) = CatalogResult.Success("client\nremote gw.example.org 1194")
    }
}
