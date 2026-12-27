package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.analytics.AnalyticsEngine
import com.example.data.analytics.ChartPoint
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldPositive
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.NavyPrimary
import kotlin.math.abs

@Composable
fun InteractiveLineChartCard(
    title: String,
    points: List<ChartPoint>,
    lineColor: Color = EmeraldPositive,
    modifier: Modifier = Modifier,
) {
    var selectedIdx by remember(points) { mutableStateOf(if (points.isNotEmpty()) points.lastIndex else -1) }
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (selectedIdx in points.indices) {
                    val p = points[selectedIdx]
                    Surface(shape = RoundedCornerShape(8.dp), color = lineColor.copy(alpha = 0.12f)) {
                        Text(
                            text = AnalyticsEngine.formatPct(p.value),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                            color = lineColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            if (selectedIdx in points.indices) {
                val p = points[selectedIdx]
                Text(
                    text = listOf(p.label, p.subtitle).filter { it.isNotBlank() }.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(12.dp))
            if (points.isEmpty()) {
                Text("No normalized score data yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .pointerInput(points) {
                            detectTapGestures { offset ->
                                val padX = 28f
                                val usableW = (size.width - padX * 2).coerceAtLeast(1f)
                                val best = points.indices.minByOrNull { idx ->
                                    val px = if (points.size == 1) size.width / 2f
                                    else padX + (idx.toFloat() / (points.size - 1)) * usableW
                                    abs(px - offset.x)
                                } ?: -1
                                selectedIdx = best
                            }
                        }
                ) {
                    val padX = 28f
                    val padY = 18f
                    val w = size.width
                    val h = size.height
                    val usableW = (w - padX * 2).coerceAtLeast(1f)
                    val usableH = (h - padY * 2).coerceAtLeast(1f)

                    // Horizontal 0 / 50 / 100 gridlines
                    listOf(0f, 0.5f, 1f).forEach { frac ->
                        val gy = padY + (1f - frac) * usableH
                        drawLine(gridColor, Offset(padX, gy), Offset(w - padX, gy), strokeWidth = 1.5f)
                    }

                    val coords = points.mapIndexed { idx, pt ->
                        val x = if (points.size == 1) w / 2f else padX + (idx.toFloat() / (points.size - 1)) * usableW
                        val norm = (pt.value / 100.0).toFloat().coerceIn(0f, 1f)
                        val y = padY + (1f - norm) * usableH
                        Offset(x, y)
                    }

                    if (coords.size >= 2) {
                        val area = Path().apply {
                            moveTo(coords.first().x, h - padY)
                            coords.forEach { lineTo(it.x, it.y) }
                            lineTo(coords.last().x, h - padY)
                            close()
                        }
                        drawPath(
                            area,
                            brush = Brush.verticalGradient(
                                colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.02f)),
                                startY = padY,
                                endY = h - padY,
                            )
                        )
                        val linePath = Path().apply {
                            moveTo(coords.first().x, coords.first().y)
                            for (i in 1 until coords.size) {
                                lineTo(coords[i].x, coords[i].y)
                            }
                        }
                        drawPath(
                            linePath,
                            color = lineColor,
                            style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }

                    coords.forEachIndexed { idx, pt ->
                        val isSel = idx == selectedIdx
                        if (isSel) {
                            drawCircle(lineColor.copy(alpha = 0.2f), radius = 18f, center = pt)
                        }
                        drawCircle(Color.White, radius = if (isSel) 10f else 7f, center = pt)
                        drawCircle(lineColor, radius = if (isSel) 7f else 4.5f, center = pt)
                    }
                }

                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                ) {
                    points.take(5).forEach { pt ->
                        Text(
                            text = pt.label.take(8),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InteractiveBarChartCard(
    title: String,
    points: List<ChartPoint>,
    modifier: Modifier = Modifier,
) {
    var selectedIdx by remember(points) { mutableStateOf(if (points.isNotEmpty()) 0 else -1) }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (selectedIdx in points.indices) {
                val p = points[selectedIdx]
                Text(
                    text = "${p.label}: ${AnalyticsEngine.formatPct(p.value)}" + if (p.subtitle.isNotBlank()) " • ${p.subtitle}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = performanceColor(p.value),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(12.dp))
            if (points.isEmpty()) {
                Text("No comparison data yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                points.forEachIndexed { idx, pt ->
                    val barColor = performanceColor(pt.value)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .pointerInput(idx) {
                                detectTapGestures { selectedIdx = idx }
                            },
                    ) {
                        Text(
                            text = pt.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(104.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Canvas(
                            modifier = Modifier
                                .weight(1f)
                                .height(18.dp)
                        ) {
                            drawRoundRect(
                                color = trackColor,
                                cornerRadius = CornerRadius(9f, 9f),
                                size = size,
                            )
                            val frac = (pt.value / 100.0).toFloat().coerceIn(0.02f, 1f)
                            drawRoundRect(
                                color = barColor,
                                cornerRadius = CornerRadius(9f, 9f),
                                size = Size(size.width * frac, size.height),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = AnalyticsEngine.formatPct(pt.value),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                            color = barColor,
                            modifier = Modifier.width(54.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PassFailDonutCard(
    title: String,
    passCount: Int,
    failCount: Int,
    absentCount: Int,
    modifier: Modifier = Modifier,
) {
    val total = (passCount + failCount + absentCount).coerceAtLeast(1)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(16.dp),
        ) {
            Canvas(modifier = Modifier.size(92.dp)) {
                val stroke = Stroke(width = 18f, cap = StrokeCap.Butt)
                drawArc(trackColor, 0f, 360f, false, style = stroke)
                if (passCount + failCount + absentCount > 0) {
                    val passSweep = (passCount.toFloat() / total) * 360f
                    val failSweep = (failCount.toFloat() / total) * 360f
                    val absSweep = (absentCount.toFloat() / total) * 360f
                    var start = -90f
                    if (passSweep > 0f) { drawArc(EmeraldPositive, start, passSweep, false, style = stroke); start += passSweep }
                    if (failSweep > 0f) { drawArc(CrimsonAlert, start, failSweep, false, style = stroke); start += failSweep }
                    if (absSweep > 0f) { drawArc(Color(0xFFD97706), start, absSweep, false, style = stroke) }
                }
            }
            Spacer(Modifier.width(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                LegendLine("Pass", passCount, EmeraldPositive)
                LegendLine("Fail", failCount, CrimsonAlert)
                LegendLine("Absent", absentCount, Color(0xFFD97706))
                Spacer(Modifier.height(4.dp))
                val rate = if (passCount + failCount == 0) 0.0 else (passCount.toDouble() / (passCount + failCount)) * 100.0
                Text(
                    "Pass Rate: ${AnalyticsEngine.formatPct(rate)}",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                    color = NavyPrimary,
                )
            }
        }
    }
}

@Composable
private fun LegendLine(label: String, count: Int, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
        Canvas(modifier = Modifier.size(10.dp)) { drawCircle(color) }
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(count.toString(), style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono), color = MaterialTheme.colorScheme.onSurface)
    }
}
