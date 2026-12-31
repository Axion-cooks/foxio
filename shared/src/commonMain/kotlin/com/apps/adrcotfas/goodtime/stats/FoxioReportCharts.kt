/**
 *     Goodtime Productivity
 *     Copyright (C) Adrian Cotfas
 *
 *     This program is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     This program is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.apps.adrcotfas.goodtime.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apps.adrcotfas.goodtime.ui.LocalFoxioPalette
import kotlin.math.max

@Composable
fun FocusOverviewHeroCard(
    focusedMin: Int,
    wastedMin: Int,
    goalPercent: Int,
    streakDays: Int,
    blockedCount: Int,
    reclaimedMinutes: Int,
    avgDailyMinutes: Int,
    range: FoxioReportRange,
    modifier: Modifier = Modifier,
) {
    val palette = LocalFoxioPalette.current
    val total = focusedMin + wastedMin
    val focusFraction = if (total > 0) (focusedMin.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    val ringProgress = (goalPercent / 100f).coerceIn(0f, 1f)

    Column(
        modifier =
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.surface)
            .padding(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(modifier = Modifier.size(74.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.size(74.dp)) {
                    val strokeWidth = 6.5.dp.toPx()
                    val inset = strokeWidth / 2f
                    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                    drawArc(
                        color = palette.surfaceElevated,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )
                    if (ringProgress > 0f) {
                        drawArc(
                            color = palette.foreground,
                            startAngle = -90f,
                            sweepAngle = 360f * ringProgress,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$goalPercent%",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.foreground,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                    Text(text = "goal", fontSize = 10.sp, color = palette.muted)
                }
            }

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("Focused", fontSize = 12.5.sp, color = palette.muted, fontWeight = FontWeight.Medium)
                    Text(
                        text = formatMinutesCompact(focusedMin),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.foreground,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Wasted", fontSize = 12.5.sp, color = palette.muted, fontWeight = FontWeight.Medium)
                    Text(
                        text = formatMinutesCompact(wastedMin),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (wastedMin > 0) palette.accentWasted else palette.muted,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        FocusBalanceBar(total = total, focusFraction = focusFraction)
        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MetricPill(
                label = "Streak",
                value = "${streakDays}d",
                modifier = Modifier.weight(1f),
            )
            MetricPill(
                label = "Shielded",
                value = "$blockedCount",
                hint = if (reclaimedMinutes > 0) "~${formatMinutesCompact(reclaimedMinutes)}" else null,
                modifier = Modifier.weight(1f),
            )
            MetricPill(
                label = if (range == FoxioReportRange.TODAY) "Ratio" else "Avg/day",
                value =
                if (range == FoxioReportRange.TODAY) {
                    if (total > 0) "${(focusFraction * 100f).toInt()}%" else "—"
                } else {
                    formatMinutesCompact(avgDailyMinutes)
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun FocusBalanceBar(
    total: Int,
    focusFraction: Float,
) {
    val palette = LocalFoxioPalette.current
    if (total <= 0) {
        Box(
            modifier =
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(palette.surfaceElevated),
        )
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (focusFraction > 0f) {
            Box(
                modifier =
                Modifier
                    .weight(max(0.04f, focusFraction))
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(palette.foreground),
            )
        }
        val wasteFraction = 1f - focusFraction
        if (wasteFraction > 0f) {
            Box(
                modifier =
                Modifier
                    .weight(max(0.04f, wasteFraction))
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(palette.accentWasted.copy(alpha = 0.88f)),
            )
        }
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
) {
    val palette = LocalFoxioPalette.current
    Column(
        modifier =
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceElevated)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(label, fontSize = 10.5.sp, color = palette.muted, maxLines = 1)
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = value,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.foreground,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
            if (!hint.isNullOrBlank()) {
                Text(
                    text = hint,
                    fontSize = 10.sp,
                    color = palette.muted,
                    maxLines = 1,
                    modifier = Modifier.padding(bottom = 1.dp),
                )
            }
        }
    }
}

@Composable
fun FocusWastedBarChartCard(
    title: String,
    bars: List<DailyFocusWasteBar>,
    modifier: Modifier = Modifier,
) {
    val palette = LocalFoxioPalette.current
    var selectedIdx by remember(bars) { mutableStateOf<Int?>(null) }
    val activeBar = selectedIdx?.let { bars.getOrNull(it) }
    val maxVal = max(1, bars.maxOfOrNull { max(it.focusedMinutes, it.wastedMinutes) } ?: 1)
    val midVal = maxVal / 2
    val yAxisWidth = 42.dp

    Column(
        modifier =
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.surface)
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = palette.foreground)
                Text(
                    text =
                    if (activeBar != null) {
                        "${activeBar.fullDateLabel} · ${formatMinutesCompact(activeBar.focusedMinutes)} focus · ${formatMinutesCompact(activeBar.wastedMinutes)} wasted"
                    } else {
                        "Tap a day to inspect"
                    },
                    fontSize = 11.5.sp,
                    color = palette.muted,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
            ChartLegendRow()
        }
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth().height(152.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.width(yAxisWidth).height(152.dp).padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text(formatMinutesCompact(maxVal), fontSize = 10.sp, color = palette.muted, style = TextStyle(fontFeatureSettings = "tnum"))
                Text(formatMinutesCompact(midVal), fontSize = 10.sp, color = palette.muted, style = TextStyle(fontFeatureSettings = "tnum"))
                Text("0m", fontSize = 10.sp, color = palette.muted, style = TextStyle(fontFeatureSettings = "tnum"))
            }
            Canvas(
                modifier =
                Modifier
                    .weight(1f)
                    .height(152.dp)
                    .pointerInput(bars) {
                        detectTapGestures { offset ->
                            if (bars.isEmpty()) return@detectTapGestures
                            val idx = ((offset.x / size.width) * bars.size).toInt().coerceIn(0, bars.lastIndex)
                            selectedIdx = if (selectedIdx == idx) null else idx
                        }
                    },
            ) {
                val guideColor = palette.hairline.copy(alpha = 0.7f)
                listOf(0f, 0.5f, 1f).forEach { ratio ->
                    val y = size.height * ratio
                    drawLine(
                        color = guideColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 0.75.dp.toPx(),
                    )
                }
                val colWidth = size.width / bars.size.coerceAtLeast(1)
                val barWidth = (colWidth * 0.30f).coerceIn(2.2.dp.toPx(), 12.dp.toPx())
                val gap = (barWidth * 0.30f).coerceIn(0.8.dp.toPx(), 3.dp.toPx())
                val radius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                bars.forEachIndexed { idx, bar ->
                    if (selectedIdx == idx) {
                        drawRoundRect(
                            color = palette.surfaceElevated.copy(alpha = 0.85f),
                            topLeft = Offset(colWidth * idx, 0f),
                            size = Size(colWidth, size.height),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                        )
                    }
                    val center = colWidth * idx + colWidth / 2f
                    val focusH = (bar.focusedMinutes.toFloat() / maxVal.toFloat()) * size.height
                    val wasteH = (bar.wastedMinutes.toFloat() / maxVal.toFloat()) * size.height
                    if (focusH > 0f) {
                        drawRoundRect(
                            color = palette.foreground,
                            topLeft = Offset(center - barWidth - gap / 2f, size.height - focusH),
                            size = Size(barWidth, max(focusH, 2.dp.toPx())),
                            cornerRadius = radius,
                        )
                    }
                    if (wasteH > 0f) {
                        drawRoundRect(
                            color = palette.accentWasted.copy(alpha = 0.85f),
                            topLeft = Offset(center + gap / 2f, size.height - wasteH),
                            size = Size(barWidth, max(wasteH, 2.dp.toPx())),
                            cornerRadius = radius,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth().padding(start = yAxisWidth)) {
            bars.forEachIndexed { idx, bar ->
                Text(
                    text = bar.dayLabel,
                    fontSize = 10.5.sp,
                    fontWeight = if (selectedIdx == idx) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selectedIdx == idx) palette.foreground else palette.muted,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ChartLegendRow() {
    val palette = LocalFoxioPalette.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(palette.foreground))
            Text("Focus", fontSize = 11.sp, color = palette.muted)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(palette.accentWasted.copy(alpha = 0.85f)))
            Text("Wasted", fontSize = 11.sp, color = palette.muted)
        }
    }
}

@Composable
fun ConsistencyHeatmapCard(
    days: List<HeatmapDayCell>,
    streakDays: Int,
    bestStreakDays: Int,
    modifier: Modifier = Modifier,
) {
    val palette = LocalFoxioPalette.current
    val activeCount = days.count { it.focusedMinutes > 0 }
    val weeks = days.chunked(7)

    fun colorForLevel(level: Int): Color = when (level) {
        1 -> palette.foreground.copy(alpha = 0.22f)
        2 -> palette.foreground.copy(alpha = 0.44f)
        3 -> palette.foreground.copy(alpha = 0.70f)
        4 -> palette.foreground
        else -> palette.surfaceElevated
    }

    Column(
        modifier =
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.surface)
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("Consistency", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = palette.foreground)
                Text(
                    text = "$activeCount/${days.size} active days · Best ${bestStreakDays}d · Now ${streakDays}d",
                    fontSize = 11.5.sp,
                    color = palette.muted,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Less", fontSize = 10.sp, color = palette.muted)
                for (lvl in 0..4) {
                    Box(
                        modifier =
                        Modifier
                            .size(9.dp)
                            .clip(RoundedCornerShape(2.5.dp))
                            .background(colorForLevel(lvl)),
                    )
                }
                Text("More", fontSize = 10.sp, color = palette.muted)
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            weeks.forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    week.forEach { cell ->
                        Box(
                            modifier =
                            Modifier
                                .weight(1f)
                                .aspectRatio(2.2f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(colorForLevel(cell.level))
                                .then(
                                    if (cell.isToday) {
                                        Modifier.border(1.2.dp, palette.accentBreak, RoundedCornerShape(6.dp))
                                    } else {
                                        Modifier
                                    },
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SubjectDonutChart(
    items: List<SubjectStudySummary>,
    totalMinutes: Int,
    colors: List<Color>,
    modifier: Modifier = Modifier,
) {
    val palette = LocalFoxioPalette.current
    val sum = max(1, items.sumOf { it.focusedMinutes })
    Box(modifier = modifier.size(104.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(104.dp)) {
            val stroke = 13.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            if (items.isEmpty() || totalMinutes <= 0) {
                drawArc(
                    color = palette.surfaceElevated,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke),
                )
                return@Canvas
            }
            var startAngle = -90f
            val gap = if (items.size > 1) 3f else 0f
            items.forEachIndexed { idx, item ->
                val rawSweep = (item.focusedMinutes.toFloat() / sum.toFloat()) * 360f
                val sweep = (rawSweep - gap).coerceAtLeast(1.5f)
                drawArc(
                    color = colors[idx % colors.size],
                    startAngle = startAngle + gap / 2f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Butt),
                )
                startAngle += rawSweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = formatMinutesCompact(totalMinutes),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.foreground,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            Text("total", fontSize = 10.sp, color = palette.muted)
        }
    }
}
