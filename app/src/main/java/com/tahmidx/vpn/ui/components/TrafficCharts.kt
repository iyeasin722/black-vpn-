package com.tahmidx.vpn.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahmidx.vpn.R
import com.tahmidx.vpn.data.MetricFormat
import com.tahmidx.vpn.ui.stats.TrafficHistoryStats
import com.tahmidx.vpn.ui.stats.TrafficPoint
import com.tahmidx.vpn.ui.stats.VpnStatsPolicy
import com.tahmidx.vpn.ui.theme.LocalRewireChartColors
import kotlin.math.abs
import kotlin.math.max

/**
 * Real-time data transfer graph showing download and upload throughput.
 *
 * Uses clamped cubic curves with vertical area gradients, quantized animated
 * Y-axis scaling, selectable time windows (30s / 60s / 3m), live pulse heads,
 * peak/average summaries, and tap/drag scrubbing to inspect exact samples.
 * Never fabricates throughput data: when disconnected or counters are missing,
 * an honest empty or unavailable state is shown inside the calibrated frame.
 */
@Composable
fun LiveTrafficChart(
    history: List<TrafficPoint>,
    modifier: Modifier = Modifier,
    connected: Boolean = true,
    samplingUnavailable: Boolean = false,
    reduceMotion: Boolean = false,
    windowSeconds: Int = 60,
    onWindowChange: ((Int) -> Unit)? = null,
) {
    val colors = LocalRewireChartColors.current
    val scheme = MaterialTheme.colorScheme
    val secondary = scheme.onSurfaceVariant

    val summary = remember(history, windowSeconds) {
        TrafficHistoryStats.summarize(history, windowSeconds)
    }
    val visible = summary.visiblePoints
    val targetScale = TrafficHistoryStats.niceCeiling(summary.peakOverallBps)
    var sessionFloor by remember(connected) { mutableLongStateOf(1024L) }
    SideEffect {
        if (connected && targetScale > sessionFloor) sessionFloor = targetScale
    }
    val activeCeiling = if (connected) max(sessionFloor, targetScale) else 1024L
    val animatedScale by animateFloatAsState(
        targetValue = activeCeiling.toFloat(),
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 280),
        label = "traffic_scale",
    )
    val scaleMax = animatedScale.coerceAtLeast(1024f)

    val hasEnoughData = connected && visible.size >= 2
    var scrubbedIndex by remember(visible.size, windowSeconds, connected) {
        mutableStateOf<Int?>(null)
    }
    val inspectedPoint = scrubbedIndex?.let { index -> visible.getOrNull(index) }

    val pulseAlpha = if (hasEnoughData && !reduceMotion) {
        val infinite = rememberInfiniteTransition(label = "traffic_pulse")
        infinite.animateFloat(
            initialValue = 0.55f,
            targetValue = 0.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "traffic_pulse_alpha",
        ).value
    } else {
        0f
    }
    val pulseRadiusFactor = if (hasEnoughData && !reduceMotion) {
        1f + (1f - pulseAlpha / 0.55f).coerceIn(0f, 1f) * 2.2f
    } else {
        1f
    }

    val latestMillis = visible.lastOrNull()?.atElapsedMillis ?: 0L
    val chartDescription = when {
        !connected -> "Real-time traffic graph. Disconnected."
        samplingUnavailable -> "Real-time traffic graph. Tunnel counters unavailable."
        !hasEnoughData -> "Real-time traffic graph. Collecting live samples."
        else -> {
            val latest = visible.last()
            "Real-time traffic graph over $windowSeconds seconds. " +
                "Latest download ${MetricFormat.bytesPerSecond(latest.downloadBytesPerSecond)}, " +
                "upload ${MetricFormat.bytesPerSecond(latest.uploadBytesPerSecond)}."
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_traffic_graph"),
    ) {
        // Optional inspection readout or compact window switcher row.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (inspectedPoint != null) {
                val ageSeconds = ((latestMillis - inspectedPoint.atElapsedMillis) / 1_000L).coerceAtLeast(0L)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = if (ageSeconds == 0L) "Now" else "${ageSeconds}s ago",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = secondary,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "↓ ${MetricFormat.bytesPerSecond(inspectedPoint.downloadBytesPerSecond)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.download,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "↑ ${MetricFormat.bytesPerSecond(inspectedPoint.uploadBytesPerSecond)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.upload,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Text(
                    text = if (connected && hasEnoughData) "Hold & drag to inspect" else "Tunnel throughput",
                    style = MaterialTheme.typography.labelSmall,
                    color = secondary.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            if (onWindowChange != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    VpnStatsPolicy.WINDOW_OPTIONS_SECONDS.forEach { option ->
                        val selected = option == windowSeconds
                        val label = if (option >= 60 && option % 60 == 0 && option != 60) {
                            "${option / 60}m"
                        } else {
                            "${option}s"
                        }
                        Box(
                            modifier = Modifier
                                .testTag("traffic_window_$label")
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) scheme.surfaceVariant else Color.Transparent,
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) scheme.outline.copy(alpha = 0.45f) else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp),
                                )
                                .clickable(role = Role.Tab) { onWindowChange(option) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) scheme.onSurface else secondary,
                            )
                        }
                    }
                }
            }
        }

        // Main calibrated graph surface.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(scheme.surfaceVariant.copy(alpha = 0.34f))
                .border(
                    width = 1.dp,
                    color = colors.grid.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(14.dp),
                )
                .semantics { contentDescription = chartDescription }
                .pointerInput(visible, windowSeconds, hasEnoughData) {
                    if (!hasEnoughData) return@pointerInput
                    fun selectAtX(x: Float) {
                        val width = size.width.toFloat()
                        if (width <= 0f || visible.isEmpty()) return
                        val latest = visible.last().atElapsedMillis
                        val windowMillis = windowSeconds * 1_000f
                        val windowStart = latest - (windowMillis - 1_000f)
                        val fraction = (x / width).coerceIn(0f, 1f)
                        val targetTime = windowStart + fraction * windowMillis
                        val closest = visible.indices.minByOrNull { idx ->
                            abs(visible[idx].atElapsedMillis - targetTime)
                        }
                        scrubbedIndex = closest
                    }
                    detectTapGestures(
                        onPress = { offset ->
                            selectAtX(offset.x)
                            tryAwaitRelease()
                            scrubbedIndex = null
                        },
                    )
                }
                .pointerInput(visible, windowSeconds, hasEnoughData) {
                    if (!hasEnoughData) return@pointerInput
                    fun selectAtX(x: Float) {
                        val width = size.width.toFloat()
                        if (width <= 0f || visible.isEmpty()) return
                        val latest = visible.last().atElapsedMillis
                        val windowMillis = windowSeconds * 1_000f
                        val windowStart = latest - (windowMillis - 1_000f)
                        val fraction = (x / width).coerceIn(0f, 1f)
                        val targetTime = windowStart + fraction * windowMillis
                        scrubbedIndex = visible.indices.minByOrNull { idx ->
                            abs(visible[idx].atElapsedMillis - targetTime)
                        }
                    }
                    detectHorizontalDragGestures(
                        onDragStart = { offset -> selectAtX(offset.x) },
                        onDragEnd = { scrubbedIndex = null },
                        onDragCancel = { scrubbedIndex = null },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            selectAtX(change.position.x)
                        },
                    )
                },
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
            ) {
                val w = size.width
                val h = size.height
                val topPad = 14.dp.toPx()
                val bottomPad = 4.dp.toPx()
                val bottomY = h - bottomPad
                val plotHeight = (bottomY - topPad).coerceAtLeast(1f)
                val gridStroke = 1.dp.toPx()
                val dashGrid = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))

                // Calibrated horizontal grid lines (max, mid, baseline).
                drawLine(
                    color = colors.grid.copy(alpha = 0.55f),
                    start = Offset(0f, topPad),
                    end = Offset(w, topPad),
                    strokeWidth = gridStroke,
                    pathEffect = dashGrid,
                )
                drawLine(
                    color = colors.grid.copy(alpha = 0.55f),
                    start = Offset(0f, topPad + plotHeight * 0.5f),
                    end = Offset(w, topPad + plotHeight * 0.5f),
                    strokeWidth = gridStroke,
                    pathEffect = dashGrid,
                )
                drawLine(
                    color = colors.grid.copy(alpha = 0.9f),
                    start = Offset(0f, bottomY),
                    end = Offset(w, bottomY),
                    strokeWidth = gridStroke,
                )

                if (!hasEnoughData) return@Canvas

                val latest = visible.last().atElapsedMillis
                val windowMillis = windowSeconds * 1_000f
                val windowStart = latest - (windowMillis - 1_000f)

                fun xFor(at: Long): Float =
                    ((at - windowStart) / windowMillis * w).coerceIn(0f, w)
                fun yFor(value: Long): Float =
                    bottomY - (value.coerceAtLeast(0L).toFloat() / scaleMax).coerceIn(0f, 1f) * plotHeight

                val downloadOffsets = visible.map { Offset(xFor(it.atElapsedMillis), yFor(it.downloadBytesPerSecond)) }
                val uploadOffsets = visible.map { Offset(xFor(it.atElapsedMillis), yFor(it.uploadBytesPerSecond)) }

                val downloadPath = buildSmoothPath(downloadOffsets, topPad, bottomY)
                val uploadPath = buildSmoothPath(uploadOffsets, topPad, bottomY)

                val uploadFillPath = buildAreaPath(uploadPath, uploadOffsets, bottomY)
                drawPath(
                    path = uploadFillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            colors.upload.copy(alpha = 0.14f),
                            colors.upload.copy(alpha = 0.0f),
                        ),
                        startY = topPad,
                        endY = bottomY,
                    ),
                )

                val downloadFillPath = buildAreaPath(downloadPath, downloadOffsets, bottomY)
                drawPath(
                    path = downloadFillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            colors.download.copy(alpha = 0.28f),
                            colors.download.copy(alpha = 0.02f),
                        ),
                        startY = topPad,
                        endY = bottomY,
                    ),
                )

                drawPath(
                    path = uploadPath,
                    color = colors.upload,
                    style = Stroke(
                        width = 1.6.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
                    ),
                )
                drawPath(
                    path = downloadPath,
                    color = colors.download,
                    style = Stroke(
                        width = 2.2.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )

                val activeIdx = scrubbedIndex?.takeIf { it in visible.indices }
                if (activeIdx != null) {
                    val dlPt = downloadOffsets[activeIdx]
                    val ulPt = uploadOffsets[activeIdx]
                    drawLine(
                        color = scheme.onSurface.copy(alpha = 0.35f),
                        start = Offset(dlPt.x, topPad),
                        end = Offset(dlPt.x, bottomY),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())),
                    )
                    drawCircle(scheme.surface, 4.8.dp.toPx(), ulPt)
                    drawCircle(colors.upload, 3.2.dp.toPx(), ulPt)
                    drawCircle(scheme.surface, 5.4.dp.toPx(), dlPt)
                    drawCircle(colors.download, 3.6.dp.toPx(), dlPt)
                } else {
                    val lastDl = downloadOffsets.last()
                    val lastUl = uploadOffsets.last()
                    if (pulseAlpha > 0f) {
                        drawCircle(
                            color = colors.download.copy(alpha = pulseAlpha),
                            radius = 3.2.dp.toPx() * pulseRadiusFactor,
                            center = lastDl,
                        )
                    }
                    drawCircle(colors.upload, 2.6.dp.toPx(), lastUl)
                    drawCircle(colors.download, 3.2.dp.toPx(), lastDl)
                }
            }

            // Right-aligned tabular Y-axis labels.
            Text(
                text = MetricFormat.bytesPerSecond(activeCeiling),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum",
                    fontSize = 10.sp,
                ),
                color = secondary.copy(alpha = 0.78f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 8.dp),
            )
            Text(
                text = MetricFormat.bytesPerSecond(activeCeiling / 2L),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum",
                    fontSize = 10.sp,
                ),
                color = secondary.copy(alpha = 0.52f),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 8.dp),
            )

            if (!connected) {
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_pulse),
                        contentDescription = null,
                        tint = secondary.copy(alpha = 0.72f),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Connect to stream live tunnel throughput",
                        style = MaterialTheme.typography.bodySmall,
                        color = secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else if (samplingUnavailable) {
                Text(
                    text = "Tunnel counters unavailable on this device",
                    style = MaterialTheme.typography.bodySmall,
                    color = secondary,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else if (!hasEnoughData) {
                Text(
                    text = "Collecting live samples…",
                    style = MaterialTheme.typography.labelSmall,
                    color = secondary,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }

        // Compact legend & window stats bar.
        if (hasEnoughData) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                WindowStatBadge(
                    label = "Peak ↓",
                    value = MetricFormat.bytesPerSecond(summary.peakDownloadBps),
                    dotColor = colors.download,
                )
                WindowStatBadge(
                    label = "Peak ↑",
                    value = MetricFormat.bytesPerSecond(summary.peakUploadBps),
                    dotColor = colors.upload,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "Avg ↓ ${MetricFormat.bytesPerSecond(summary.avgDownloadBps)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun WindowStatBadge(
    label: String,
    value: String,
    dotColor: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = "$label $value",
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Builds a smooth cubic Bézier path through [points] with horizontal tangents
 * clamped inside [topBound, bottomBound] so curves never overshoot below zero
 * or above the calibrated scale ceiling.
 */
private fun buildSmoothPath(
    points: List<Offset>,
    topBound: Float,
    bottomBound: Float,
): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points.first().x, points.first().y)
    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]
        val midX = (prev.x + curr.x) * 0.5f
        val y1 = prev.y.coerceIn(topBound, bottomBound)
        val y2 = curr.y.coerceIn(topBound, bottomBound)
        path.cubicTo(midX, y1, midX, y2, curr.x, y2)
    }
    return path
}

private fun buildAreaPath(
    linePath: Path,
    points: List<Offset>,
    bottomY: Float,
): Path {
    val area = Path()
    if (points.size < 2) return area
    area.addPath(linePath)
    area.lineTo(points.last().x, bottomY)
    area.lineTo(points.first().x, bottomY)
    area.close()
    return area
}

/**
 * Paired daily download/upload bars. Keep labels and axes outside the plot in
 * the parent layout so both themes stay crisp and accessible.
 */
@Composable
fun UsageDailyBarChart(
    days: List<Pair<Long, Long>>,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRewireChartColors.current
    Canvas(modifier = modifier.fillMaxWidth().height(136.dp)) {
        val w = size.width
        val h = size.height
        val guide = 1.dp.toPx()
        for (i in 0..2) {
            val y = h * i / 2f
            drawLine(colors.grid, Offset(0f, y), Offset(w, y), guide)
        }
        if (days.isEmpty()) return@Canvas
        val maxTotal = max(1L, days.maxOf { it.first + it.second })
        val slot = w / days.size
        val pairWidth = (slot * 0.56f).coerceAtLeast(2.5.dp.toPx())
        val gap = (pairWidth * 0.14f).coerceAtLeast(0.8.dp.toPx())
        val barWidth = ((pairWidth - gap) / 2f).coerceAtLeast(1.dp.toPx())
        days.forEachIndexed { index, (rx, tx) ->
            val startX = slot * index + (slot - pairWidth) / 2f
            val rxHeight = (rx.toFloat() / maxTotal) * (h - 2.dp.toPx())
            val txHeight = (tx.toFloat() / maxTotal) * (h - 2.dp.toPx())
            if (rx > 0L) {
                drawRoundRect(
                    color = colors.download,
                    topLeft = Offset(startX, h - rxHeight),
                    size = Size(barWidth, rxHeight),
                    cornerRadius = CornerRadius(1.5.dp.toPx()),
                )
            }
            if (tx > 0L) {
                drawRoundRect(
                    color = colors.upload,
                    topLeft = Offset(startX + barWidth + gap, h - txHeight),
                    size = Size(barWidth, txHeight),
                    cornerRadius = CornerRadius(1.5.dp.toPx()),
                )
            }
        }
    }
}
