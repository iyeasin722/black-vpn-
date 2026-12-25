package com.tahmidx.vpn.ui.stats

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tahmidx.vpn.data.net.EgressProbe
import com.tahmidx.vpn.data.net.HttpsEgressProbe
import com.tahmidx.vpn.vpn.TrafficRateCalculator
import com.tahmidx.vpn.vpn.TrafficSample
import com.tahmidx.vpn.vpn.TrafficSource
import com.tahmidx.vpn.vpn.TunTrafficSource
import com.tahmidx.vpn.vpn.VpnConnectionManager
import com.tahmidx.vpn.vpn.VpnConnectionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

data class TrafficPoint(
    val downloadBytesPerSecond: Long,
    val uploadBytesPerSecond: Long,
    val atElapsedMillis: Long,
)

data class TrafficWindowSummary(
    val visiblePoints: List<TrafficPoint> = emptyList(),
    val peakDownloadBps: Long = 0L,
    val peakUploadBps: Long = 0L,
    val avgDownloadBps: Long = 0L,
    val avgUploadBps: Long = 0L,
) {
    val peakOverallBps: Long get() = max(peakDownloadBps, peakUploadBps)
}

/** Pure helpers for slicing real traffic history and summarizing a time window. */
object TrafficHistoryStats {
    fun filterWindow(history: List<TrafficPoint>, windowSeconds: Int): List<TrafficPoint> {
        if (history.isEmpty() || windowSeconds <= 0) return emptyList()
        val latest = history.last().atElapsedMillis
        val windowMillis = windowSeconds * 1_000L
        val windowStart = latest - (windowMillis - 1_000L).coerceAtLeast(0L)
        return history.filter { it.atElapsedMillis >= windowStart }
    }

    fun summarize(history: List<TrafficPoint>, windowSeconds: Int): TrafficWindowSummary {
        val visible = filterWindow(history, windowSeconds)
        if (visible.isEmpty()) return TrafficWindowSummary()
        var peakDown = 0L
        var peakUp = 0L
        var sumDown = 0L
        var sumUp = 0L
        visible.forEach { point ->
            val down = point.downloadBytesPerSecond.coerceAtLeast(0L)
            val up = point.uploadBytesPerSecond.coerceAtLeast(0L)
            if (down > peakDown) peakDown = down
            if (up > peakUp) peakUp = up
            sumDown += down
            sumUp += up
        }
        val count = visible.size.toLong()
        return TrafficWindowSummary(
            visiblePoints = visible,
            peakDownloadBps = peakDown,
            peakUploadBps = peakUp,
            avgDownloadBps = sumDown / count,
            avgUploadBps = sumUp / count,
        )
    }

    fun niceCeiling(peak: Long): Long {
        if (peak <= 1024L) return 1024L
        val exponent = kotlin.math.floor(kotlin.math.log10(peak.toDouble())).toInt()
        val base = Math.pow(10.0, exponent.toDouble())
        val fraction = peak / base
        val nice = when {
            fraction <= 1.0 -> 1.0
            fraction <= 2.0 -> 2.0
            fraction <= 5.0 -> 5.0
            else -> 10.0
        }
        return (nice * base).toLong().coerceAtLeast(1024L)
    }
}

data class VpnStatsUiState(
    val downloadBytesPerSecond: Long? = null,
    val uploadBytesPerSecond: Long? = null,
    val peakDownloadBytesPerSecond: Long = 0L,
    val peakUploadBytesPerSecond: Long = 0L,
    val avgDownloadBytesPerSecond: Long = 0L,
    val avgUploadBytesPerSecond: Long = 0L,
    val totalRxBytes: Long? = null,
    val totalTxBytes: Long? = null,
    val sessionSeconds: Long? = null,
    val publicIp: String? = null,
    val ipChecked: Boolean = false,
    val pingMs: Long? = null,
    val samplingUnavailable: Boolean = false,
    val history: List<TrafficPoint> = emptyList(),
)

object VpnStatsPolicy {
    const val MAX_HISTORY_POINTS = 180
    val WINDOW_OPTIONS_SECONDS = listOf(30, 60, 180)
    fun shouldPoll(foreground: Boolean, connected: Boolean): Boolean = foreground && connected
    fun cleared(): VpnStatsUiState = VpnStatsUiState()
}

/**
 * Live tunnel statistics.
 *
 * Throughput comes from the real tunnel interface counters created by the
 * OpenVPN engine (`tun0`), sampled once per second on [Dispatchers.IO] while
 * the app is visible and connected. The exit IP and HTTPS round-trip time come
 * from one measured request, refreshed rarely. The sample loop stops entirely
 * when disconnected or backgrounded, so no polling runs when statistics are not
 * on screen.
 */
class VpnStatsViewModel(application: Application) : AndroidViewModel(application) {
    private val source: TrafficSource = TunTrafficSource()
    private val egressProbe: EgressProbe = HttpsEgressProbe()

    private val foreground = MutableStateFlow(false)
    private val mutableState = MutableStateFlow(VpnStatsUiState())
    val state: StateFlow<VpnStatsUiState> = mutableState.asStateFlow()

    private var loop: Job? = null
    private var egressJob: Job? = null

    init {
        viewModelScope.launch {
            combine(VpnConnectionManager.state, foreground) { connection, visible ->
                VpnStatsPolicy.shouldPoll(visible, connection is VpnConnectionState.Connected)
            }
                .distinctUntilChanged()
                .collect { active -> if (active) startLoop() else stopLoop() }
        }
    }

    fun setForeground(visible: Boolean) {
        foreground.value = visible
    }

    private fun startLoop() {
        if (loop?.isActive == true) return
        loop = viewModelScope.launch { poll() }
    }

    private fun stopLoop() {
        loop?.cancel()
        loop = null
        egressJob?.cancel()
        egressJob = null
        mutableState.value = VpnStatsPolicy.cleared()
    }

    private suspend fun poll() {
        val sessionStartElapsed = VpnConnectionManager.connectedSinceElapsed.value
            ?: SystemClock.elapsedRealtime()
        var previous: TrafficSample? = null
        var lastEgressProbe = 0L
        var consecutiveNullSamples = 0
        mutableState.value = VpnStatsUiState()

        while (currentCoroutineContext().isActive) {
            val now = SystemClock.elapsedRealtime()
            val sample = withContext(Dispatchers.IO) { source.sample() }
            if (sample == null) {
                consecutiveNullSamples += 1
            } else {
                consecutiveNullSamples = 0
            }
            val rates = sample?.let { TrafficRateCalculator.rates(previous, it) }
            if (sample != null) previous = sample

            mutableState.update { current ->
                val history = if (rates != null) {
                    (current.history + TrafficPoint(
                        downloadBytesPerSecond = rates.downloadBytesPerSecond,
                        uploadBytesPerSecond = rates.uploadBytesPerSecond,
                        atElapsedMillis = now,
                    )).takeLast(VpnStatsPolicy.MAX_HISTORY_POINTS)
                } else {
                    current.history
                }
                val summary = if (history.isNotEmpty()) {
                    TrafficHistoryStats.summarize(history, VpnStatsPolicy.MAX_HISTORY_POINTS)
                } else {
                    TrafficWindowSummary()
                }
                val sessionTotals = VpnConnectionManager.sessionTraffic.value
                current.copy(
                    downloadBytesPerSecond = rates?.downloadBytesPerSecond ?: current.downloadBytesPerSecond,
                    uploadBytesPerSecond = rates?.uploadBytesPerSecond ?: current.uploadBytesPerSecond,
                    peakDownloadBytesPerSecond = summary.peakDownloadBps,
                    peakUploadBytesPerSecond = summary.peakUploadBps,
                    avgDownloadBytesPerSecond = summary.avgDownloadBps,
                    avgUploadBytesPerSecond = summary.avgUploadBps,
                    totalRxBytes = sessionTotals.rxBytes,
                    totalTxBytes = sessionTotals.txBytes,
                    sessionSeconds = ((now - sessionStartElapsed) / 1000L).coerceAtLeast(0L),
                    samplingUnavailable = consecutiveNullSamples >= UNAVAILABLE_THRESHOLD && history.isEmpty(),
                    history = history,
                )
            }

            if (egressJob?.isActive != true && now - lastEgressProbe >= EGRESS_INTERVAL_MS) {
                lastEgressProbe = now
                egressJob = viewModelScope.launch {
                    val egress = withContext(Dispatchers.IO) { egressProbe.probe() }
                    mutableState.update {
                        it.copy(
                            publicIp = egress?.publicIp,
                            pingMs = egress?.elapsedMs,
                            ipChecked = true,
                        )
                    }
                }
            }

            delay(SAMPLE_INTERVAL_MS)
        }
    }

    private companion object {
        const val SAMPLE_INTERVAL_MS = 1_000L
        const val EGRESS_INTERVAL_MS = 20_000L
        const val UNAVAILABLE_THRESHOLD = 3
    }
}
