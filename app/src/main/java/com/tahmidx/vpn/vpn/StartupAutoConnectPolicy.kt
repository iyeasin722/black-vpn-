package com.tahmidx.vpn.vpn

import com.tahmidx.vpn.data.AutoConnectTarget
import com.tahmidx.vpn.data.CatalogServer

/**
 * Pure policy for deciding if and which VPN gateway node to connect to when
 * the app launches with auto-connect enabled.
 */
object StartupAutoConnectPolicy {
    fun shouldAttempt(
        enabled: Boolean,
        alreadyAttempted: Boolean,
        isIdle: Boolean,
        serversLoaded: Boolean,
        splitPolicyValid: Boolean,
        hasEligibleServer: Boolean,
    ): Boolean = enabled &&
        !alreadyAttempted &&
        isIdle &&
        serversLoaded &&
        splitPolicyValid &&
        hasEligibleServer

    fun chooseTarget(
        target: AutoConnectTarget,
        candidates: List<CatalogServer>,
        lastConnectedServerId: Long?,
        latencies: Map<Long, Long>,
    ): CatalogServer? {
        val pool = AutoServerSelector.eligible(candidates)
        if (pool.isEmpty()) return null

        val lastUsed = lastConnectedServerId?.let { id -> pool.firstOrNull { it.id == id } }
        val fastest = pool
            .mapNotNull { server -> latencies[server.id]?.let { ms -> server to ms } }
            .minByOrNull { it.second }
            ?.first

        return when (target) {
            AutoConnectTarget.LAST_USED -> lastUsed ?: fastest ?: pool.first()
            AutoConnectTarget.FASTEST -> fastest ?: lastUsed ?: pool.first()
        }
    }
}
