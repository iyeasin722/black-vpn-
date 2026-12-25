package com.tahmidx.vpn.ui.locations

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tahmidx.vpn.data.CatalogServer
import com.tahmidx.vpn.data.net.UnderlyingNetwork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

enum class LatencyQuality {
    EXCELLENT,
    GOOD,
    FAIR,
    SLOW,
}

sealed interface ServerLatencyState {
    data object Idle : ServerLatencyState
    data object Testing : ServerLatencyState
    data class Reachable(val latencyMs: Long, val measuredAtMillis: Long) : ServerLatencyState
    data object Unreachable : ServerLatencyState
    data object Unavailable : ServerLatencyState
}

data class PingSummary(
    val testableCount: Int = 0,
    val testingCount: Int = 0,
    val reachableCount: Int = 0,
    val unreachableCount: Int = 0,
    val fastestMs: Long? = null,
    val averageMs: Long? = null,
)

/** Pure helpers for classifying live ping latency and summarizing a server list. */
object LatencyEvaluator {
    fun canProbe(server: CatalogServer): Boolean =
        server.connectionAvailable && server.hostnameOrIp.isNotBlank() && server.port in 1..65535

    fun qualityFor(latencyMs: Long): LatencyQuality = when {
        latencyMs < 60L -> LatencyQuality.EXCELLENT
        latencyMs < 120L -> LatencyQuality.GOOD
        latencyMs < 250L -> LatencyQuality.FAIR
        else -> LatencyQuality.SLOW
    }

    fun barsFor(latencyMs: Long): Int = when (qualityFor(latencyMs)) {
        LatencyQuality.EXCELLENT -> 4
        LatencyQuality.GOOD -> 3
        LatencyQuality.FAIR -> 2
        LatencyQuality.SLOW -> 1
    }

    fun summarize(
        servers: Collection<CatalogServer>,
        states: Map<Long, ServerLatencyState>,
    ): PingSummary {
        var testable = 0
        var testing = 0
        var reachable = 0
        var unreachable = 0
        var fastest: Long? = null
        var totalMs = 0L

        servers.forEach { server ->
            if (!canProbe(server)) return@forEach
            testable += 1
            when (val status = states[server.id]) {
                is ServerLatencyState.Testing -> testing += 1
                is ServerLatencyState.Reachable -> {
                    reachable += 1
                    val ms = status.latencyMs.coerceAtLeast(1L)
                    totalMs += ms
                    if (fastest == null || ms < fastest!!) fastest = ms
                }
                is ServerLatencyState.Unreachable -> unreachable += 1
                ServerLatencyState.Idle,
                ServerLatencyState.Unavailable,
                null,
                -> Unit
            }
        }

        return PingSummary(
            testableCount = testable,
            testingCount = testing,
            reachableCount = reachable,
            unreachableCount = unreachable,
            fastestMs = fastest,
            averageMs = if (reachable > 0) totalMs / reachable else null,
        )
    }
}

/**
 * Live on-demand TCP connect ping tester for VPN gateway locations.
 *
 * Probes run on [Dispatchers.IO] bound to the underlying non-VPN network and
 * never fabricate a value: unreachable nodes honestly report [ServerLatencyState.Unreachable]
 * and servers without a valid host/port report [ServerLatencyState.Unavailable].
 */
class LatencyViewModel(application: Application) : AndroidViewModel(application) {
    private val mutableLatencies = MutableStateFlow<Map<Long, Long>>(emptyMap())
    val latencies: StateFlow<Map<Long, Long>> = mutableLatencies.asStateFlow()

    private val mutableStatuses = MutableStateFlow<Map<Long, ServerLatencyState>>(emptyMap())
    val statuses: StateFlow<Map<Long, ServerLatencyState>> = mutableStatuses.asStateFlow()

    private val activeProbes = MutableStateFlow(0)
    private val mutableProbing = MutableStateFlow(false)
    val probing: StateFlow<Boolean> = mutableProbing.asStateFlow()

    private val measuredAt = mutableMapOf<Long, Long>()
    private val attempted = mutableSetOf<Long>()
    private val inFlight = mutableSetOf<Long>()
    private val gate = Semaphore(3)

    /** Automatically probes unmeasured or stale nodes when expanded/displayed. */
    fun request(servers: List<CatalogServer>) {
        launchProbes(servers, force = false)
    }

    /** Re-tests live ping for every testable node in [servers], bypassing cache. */
    fun refresh(servers: List<CatalogServer>) {
        launchProbes(servers, force = true)
    }

    /** Immediately tests or re-tests live ping latency for a single server node. */
    fun testServer(server: CatalogServer) {
        launchProbes(listOf(server), force = true)
    }

    private fun launchProbes(servers: List<CatalogServer>, force: Boolean) {
        val now = SystemClock.elapsedRealtime()
        servers.forEach { server ->
            if (!LatencyEvaluator.canProbe(server)) {
                mutableStatuses.update { current ->
                    if (current[server.id] == ServerLatencyState.Unavailable) current
                    else current + (server.id to ServerLatencyState.Unavailable)
                }
                return@forEach
            }
            if (server.id in inFlight) return@forEach
            val last = measuredAt[server.id]
            if (!force && last != null && now - last < CACHE_MILLIS) return@forEach
            if (!force && server.id in attempted && last == null) return@forEach

            measuredAt[server.id] = now
            attempted += server.id
            inFlight += server.id
            activeProbes.update { it + 1 }
            mutableProbing.value = true
            mutableStatuses.update { it + (server.id to ServerLatencyState.Testing) }

            viewModelScope.launch {
                try {
                    val latency = gate.withPermit { probe(server.hostnameOrIp, server.port) }
                    val completedAt = SystemClock.elapsedRealtime()
                    measuredAt[server.id] = completedAt
                    if (latency != null) {
                        mutableLatencies.update { it + (server.id to latency) }
                        mutableStatuses.update {
                            it + (server.id to ServerLatencyState.Reachable(latency, completedAt))
                        }
                    } else {
                        mutableLatencies.update { it - server.id }
                        mutableStatuses.update { it + (server.id to ServerLatencyState.Unreachable) }
                    }
                } finally {
                    inFlight -= server.id
                    val remaining = (activeProbes.value - 1).coerceAtLeast(0)
                    activeProbes.value = remaining
                    mutableProbing.value = remaining > 0
                }
            }
        }
    }

    private suspend fun probe(host: String, port: Int): Long? = withContext(Dispatchers.IO) {
        runCatching {
            val socket = Socket()
            try {
                UnderlyingNetwork.current(getApplication())?.let { network ->
                    runCatching { network.bindSocket(socket) }
                }
                val started = System.nanoTime()
                socket.connect(InetSocketAddress(host, port), TIMEOUT_MILLIS)
                ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(1L)
            } finally {
                runCatching { socket.close() }
            }
        }.getOrNull()
    }

    private companion object {
        const val TIMEOUT_MILLIS = 1_500
        const val CACHE_MILLIS = 5 * 60_000L
    }
}
