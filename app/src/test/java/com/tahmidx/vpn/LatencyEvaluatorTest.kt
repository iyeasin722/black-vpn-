package com.tahmidx.vpn

import com.tahmidx.vpn.data.CatalogServer
import com.tahmidx.vpn.data.Country
import com.tahmidx.vpn.data.ServerAvailability
import com.tahmidx.vpn.ui.locations.LatencyEvaluator
import com.tahmidx.vpn.ui.locations.LatencyQuality
import com.tahmidx.vpn.ui.locations.ServerLatencyState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LatencyEvaluatorTest {
    private val sg = Country(1, "Singapore", "SG", 1)

    private fun node(
        id: Long,
        host: String = "gw$id.example.org",
        port: Int = 1194,
        available: Boolean = true,
    ) = CatalogServer(
        id = id,
        country = sg,
        name = "Node $id",
        protocol = "tcp",
        description = "$host:$port",
        displayOrder = id.toInt(),
        availability = if (available) ServerAvailability.Available else ServerAvailability.Maintenance,
        connectionAvailable = available,
        hostnameOrIp = host,
        port = port,
    )

    @Test
    fun qualityAndBarsMapLatencyThresholds() {
        assertEquals(LatencyQuality.EXCELLENT, LatencyEvaluator.qualityFor(35L))
        assertEquals(4, LatencyEvaluator.barsFor(35L))

        assertEquals(LatencyQuality.GOOD, LatencyEvaluator.qualityFor(95L))
        assertEquals(3, LatencyEvaluator.barsFor(95L))

        assertEquals(LatencyQuality.FAIR, LatencyEvaluator.qualityFor(180L))
        assertEquals(2, LatencyEvaluator.barsFor(180L))

        assertEquals(LatencyQuality.SLOW, LatencyEvaluator.qualityFor(320L))
        assertEquals(1, LatencyEvaluator.barsFor(320L))
    }

    @Test
    fun canProbeValidatesHostPortAndAvailability() {
        assertTrue(LatencyEvaluator.canProbe(node(1L)))
        assertFalse(LatencyEvaluator.canProbe(node(2L, host = "")))
        assertFalse(LatencyEvaluator.canProbe(node(3L, port = 0)))
        assertFalse(LatencyEvaluator.canProbe(node(4L, port = 70000)))
        assertFalse(LatencyEvaluator.canProbe(node(5L, available = false)))
    }

    @Test
    fun summarizeComputesFastestAverageAndCounts() {
        val servers = listOf(
            node(1L),
            node(2L),
            node(3L),
            node(4L),
            node(5L, host = ""),
        )
        val states = mapOf(
            1L to ServerLatencyState.Reachable(40L, 100L),
            2L to ServerLatencyState.Reachable(100L, 110L),
            3L to ServerLatencyState.Unreachable,
            4L to ServerLatencyState.Testing,
            5L to ServerLatencyState.Unavailable,
        )

        val summary = LatencyEvaluator.summarize(servers, states)

        assertEquals(4, summary.testableCount)
        assertEquals(1, summary.testingCount)
        assertEquals(2, summary.reachableCount)
        assertEquals(1, summary.unreachableCount)
        assertEquals(40L, summary.fastestMs)
        assertEquals(70L, summary.averageMs)
    }

    @Test
    fun summarizeHandlesNoReachableNodes() {
        val servers = listOf(node(1L), node(2L))
        val states = mapOf(
            1L to ServerLatencyState.Unreachable,
            2L to ServerLatencyState.Idle,
        )

        val summary = LatencyEvaluator.summarize(servers, states)

        assertEquals(2, summary.testableCount)
        assertEquals(0, summary.reachableCount)
        assertEquals(1, summary.unreachableCount)
        assertNull(summary.fastestMs)
        assertNull(summary.averageMs)
    }
}
