package com.tahmidx.vpn

import com.tahmidx.vpn.ui.stats.TrafficHistoryStats
import com.tahmidx.vpn.ui.stats.TrafficPoint
import com.tahmidx.vpn.ui.stats.TrafficWindowSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrafficHistoryStatsTest {

    @Test
    fun filterWindow_returnsEmptyForEmptyHistoryOrNonPositiveWindow() {
        val sample = listOf(TrafficPoint(downloadBytesPerSecond = 500L, uploadBytesPerSecond = 100L, atElapsedMillis = 1_000L))
        assertTrue(TrafficHistoryStats.filterWindow(emptyList(), 30).isEmpty())
        assertTrue(TrafficHistoryStats.filterWindow(sample, 0).isEmpty())
        assertTrue(TrafficHistoryStats.filterWindow(sample, -10).isEmpty())
    }

    @Test
    fun filterWindow_slicesTo30s60sAnd180sWindows() {
        val points = (0 until 200).map { second ->
            TrafficPoint(
                downloadBytesPerSecond = (second + 1) * 10L,
                uploadBytesPerSecond = (second + 1) * 5L,
                atElapsedMillis = second * 1_000L,
            )
        }

        val w30 = TrafficHistoryStats.filterWindow(points, 30)
        val w60 = TrafficHistoryStats.filterWindow(points, 60)
        val w180 = TrafficHistoryStats.filterWindow(points, 180)

        assertEquals(30, w30.size)
        assertEquals(170_000L, w30.first().atElapsedMillis)
        assertEquals(199_000L, w30.last().atElapsedMillis)

        assertEquals(60, w60.size)
        assertEquals(140_000L, w60.first().atElapsedMillis)

        assertEquals(180, w180.size)
        assertEquals(20_000L, w180.first().atElapsedMillis)
    }

    @Test
    fun summarize_computesPeaksAveragesAndClampsNegatives() {
        val points = listOf(
            TrafficPoint(downloadBytesPerSecond = -200L, uploadBytesPerSecond = 100L, atElapsedMillis = 1_000L),
            TrafficPoint(downloadBytesPerSecond = 400L, uploadBytesPerSecond = -50L, atElapsedMillis = 2_000L),
            TrafficPoint(downloadBytesPerSecond = 800L, uploadBytesPerSecond = 500L, atElapsedMillis = 3_000L),
        )

        val summary = TrafficHistoryStats.summarize(points, 60)

        assertEquals(3, summary.visiblePoints.size)
        assertEquals(800L, summary.peakDownloadBps)
        assertEquals(500L, summary.peakUploadBps)
        assertEquals(800L, summary.peakOverallBps)
        assertEquals(400L, summary.avgDownloadBps)
        assertEquals(200L, summary.avgUploadBps)
    }

    @Test
    fun summarize_emptyReturnsDefaults() {
        val summary = TrafficHistoryStats.summarize(emptyList(), 60)
        assertEquals(TrafficWindowSummary(), summary)
    }

    @Test
    fun niceCeiling_quantizesToCalibratedSteps() {
        assertEquals(1_024L, TrafficHistoryStats.niceCeiling(0L))
        assertEquals(1_024L, TrafficHistoryStats.niceCeiling(500L))
        assertEquals(1_024L, TrafficHistoryStats.niceCeiling(1_024L))
        assertEquals(2_000L, TrafficHistoryStats.niceCeiling(1_500L))
        assertEquals(5_000L, TrafficHistoryStats.niceCeiling(2_100L))
        assertEquals(10_000L, TrafficHistoryStats.niceCeiling(5_100L))
        assertEquals(10_000L, TrafficHistoryStats.niceCeiling(9_000L))
        assertEquals(2_000_000L, TrafficHistoryStats.niceCeiling(1_500_000L))
    }
}
