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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apps.adrcotfas.goodtime.platform.AppScreenTimeInfo
import com.apps.adrcotfas.goodtime.ui.FoxioAppIcon
import com.apps.adrcotfas.goodtime.ui.FoxioGroupedCard
import com.apps.adrcotfas.goodtime.ui.FoxioRow
import com.apps.adrcotfas.goodtime.ui.FoxioSegmentedControl
import com.apps.adrcotfas.goodtime.ui.LocalFoxioPalette
import kotlin.math.max
import kotlin.math.roundToInt

private val subjectPaletteColors =
    listOf(
        Color(0xFF3B82F6),
        Color(0xFF10B981),
        Color(0xFFF59E0B),
        Color(0xFF06B6D4),
        Color(0xFFEC4899),
        Color(0xFF84CC16),
    )

@Composable
fun FoxioReportTab(
    summary: FoxioReportSummary,
    range: FoxioReportRange,
    streakDays: Int,
    hasUsageAccess: Boolean,
    onSelectRange: (FoxioReportRange) -> Unit,
    onRequestUsageAccess: () -> Unit,
    modifier: Modifier = Modifier,
    screenTimeApps: List<AppScreenTimeInfo> = emptyList(),
    selectedScreenTimeDayOffset: Int? = 0,
    onSelectScreenTimeDay: (Int?) -> Unit = {},
    onShareReport: (() -> Unit)? = null,
) {
    val palette = LocalFoxioPalette.current
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "range_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FoxioSegmentedControl(
                    options = FoxioReportRange.entries.map { it to it.label },
                    selected = range,
                    onSelect = onSelectRange,
                )
                if (onShareReport != null) {
                    Text(
                        text = "Share card",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.foreground,
                        modifier =
                        Modifier
                            .clip(CircleShape)
                            .background(palette.surfaceElevated)
                            .clickable(onClick = onShareReport)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                } else {
                    Text(
                        text = "Goal ${summary.goalPercent}%",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.muted,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }

        item(key = "hero_overview") {
            FocusOverviewHeroCard(
                focusedMin = summary.totalFocusedMinutes,
                wastedMin = summary.totalWastedMinutes,
                goalPercent = summary.goalPercent,
                streakDays = streakDays,
                blockedCount = summary.totalBlockedCount,
                reclaimedMinutes = summary.estimatedReclaimedMinutes,
                avgDailyMinutes = summary.averageDailyFocusMinutes,
                range = range,
            )
        }

        item(key = "focus_waste_chart") {
            FocusWastedBarChartCard(
                title = if (range == FoxioReportRange.TODAY) "Last 7 days" else "Daily trend (${range.days}d)",
                bars = summary.chartBars,
            )
        }

        item(key = "screen_time") {
            ScreenTimeCard(
                apps = screenTimeApps,
                range = range,
                selectedDayOffset = selectedScreenTimeDayOffset,
                onSelectDayOffset = onSelectScreenTimeDay,
                hasUsageAccess = hasUsageAccess,
                onRequestUsageAccess = onRequestUsageAccess,
            )
        }

        if (summary.heatmapDays.isNotEmpty()) {
            item(key = "consistency_heatmap") {
                ConsistencyHeatmapCard(
                    days = summary.heatmapDays,
                    streakDays = streakDays,
                    bestStreakDays = summary.bestStreakDays,
                )
            }
        }

        item(key = "studied_by_subject") {
            StudiedBySubjectCard(summary = summary)
        }

        item(key = "wasted_by_app") {
            WastedByAppCard(
                wastedApps = summary.wastedApps,
                totalWastedMinutes = summary.totalWastedMinutes,
                hasUsageAccess = hasUsageAccess,
                onRequestUsageAccess = onRequestUsageAccess,
            )
        }
    }
}

@Composable
private fun ScreenTimeCard(
    apps: List<AppScreenTimeInfo>,
    range: FoxioReportRange,
    selectedDayOffset: Int?,
    onSelectDayOffset: (Int?) -> Unit,
    hasUsageAccess: Boolean,
    onRequestUsageAccess: () -> Unit,
) {
    val palette = LocalFoxioPalette.current
    var expanded by remember(range, selectedDayOffset) { mutableStateOf(false) }
    val totalMinutes = apps.sumOf { it.minutes }
    val topMinutes = max(1, apps.maxOfOrNull { it.minutes } ?: 1)
    val visibleApps = if (expanded) apps else apps.take(5)
    val dayOptions = remember(range) { FoxioReportAggregator.screenTimeDayOptions(range) }

    FoxioGroupedCard {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("Screen Time", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = palette.foreground)
                Text(
                    text = if (hasUsageAccess) "${formatMinutesCompact(totalMinutes)} across ${apps.size} apps" else "Permission needed",
                    fontSize = 12.sp,
                    color = palette.muted,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
            if (hasUsageAccess && apps.size > 5) {
                Text(
                    text = if (expanded) "Show less" else "Show all (${apps.size})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.foreground,
                    modifier =
                    Modifier
                        .clip(CircleShape)
                        .background(palette.surfaceElevated)
                        .clickable { expanded = !expanded }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
        if (hasUsageAccess && dayOptions.size > 1) {
            Row(
                modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                dayOptions.forEach { (offset, label) ->
                    val isSelected = selectedDayOffset == offset
                    Text(
                        text = label,
                        fontSize = 11.5.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) palette.background else palette.muted,
                        modifier =
                        Modifier
                            .clip(CircleShape)
                            .background(if (isSelected) palette.foreground else palette.surfaceElevated)
                            .clickable { onSelectDayOffset(offset) }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
        if (!hasUsageAccess) {
            FoxioRow(
                title = "Enable Usage Access",
                subtitle = "See per-app screen time with app icons",
                valueText = "Grant ›",
                valueColor = palette.accentBreak,
                showDivider = false,
                onClick = onRequestUsageAccess,
            )
        } else if (apps.isEmpty()) {
            FoxioRow(
                title = "No app screen time recorded",
                subtitle = "Try another day or check Usage Access",
                showDivider = false,
            )
        } else {
            Column(modifier = Modifier.padding(bottom = 8.dp)) {
                visibleApps.forEach { app ->
                    val sharePct = if (totalMinutes > 0) ((app.minutes * 100f) / totalMinutes).roundToInt() else 0
                    val barFraction = (app.minutes.toFloat() / topMinutes.toFloat()).coerceIn(0.03f, 1f)
                    AppUsageBarRow(
                        packageName = app.packageName,
                        appName = app.appName,
                        minutes = app.minutes,
                        metaText = "$sharePct%",
                        barFraction = barFraction,
                        barColor = palette.foreground.copy(alpha = 0.80f),
                    )
                }
            }
        }
    }
}

@Composable
private fun StudiedBySubjectCard(summary: FoxioReportSummary) {
    val palette = LocalFoxioPalette.current
    FoxioGroupedCard {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Studied by subject", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = palette.foreground)
            Text(
                "${summary.subjectBreakdowns.size} ${if (summary.subjectBreakdowns.size == 1) "subject" else "subjects"}",
                fontSize = 12.sp,
                color = palette.muted,
            )
        }
        if (summary.subjectBreakdowns.isEmpty()) {
            FoxioRow(
                title = "No study sessions yet",
                subtitle = "Complete a focus timer to see time per tag",
                showDivider = false,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SubjectDonutChart(
                    items = summary.subjectBreakdowns.take(6),
                    totalMinutes = summary.totalFocusedMinutes,
                    colors = subjectPaletteColors,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    summary.subjectBreakdowns.take(4).forEachIndexed { idx, item ->
                        val color = subjectPaletteColors[idx % subjectPaletteColors.size]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
                                Text(
                                    text = item.labelName,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.foreground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "${item.percent}%",
                                fontSize = 12.sp,
                                color = palette.muted,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                        }
                    }
                }
            }
            Column(modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)) {
                summary.subjectBreakdowns.forEachIndexed { idx, item ->
                    val color = subjectPaletteColors[idx % subjectPaletteColors.size]
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.labelName, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = palette.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${item.sessionCount} ${if (item.sessionCount == 1) "session" else "sessions"}",
                                    fontSize = 11.5.sp,
                                    color = palette.muted,
                                )
                            }
                            Text(
                                text = formatMinutesCompact(item.focusedMinutes),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.foreground,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                        }
                        Spacer(Modifier.height(5.dp))
                        Box(
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(palette.surfaceElevated),
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth((item.percent / 100f).coerceIn(0.03f, 1f)).height(4.dp).clip(CircleShape).background(color),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WastedByAppCard(
    wastedApps: List<WastedAppSummary>,
    totalWastedMinutes: Int,
    hasUsageAccess: Boolean,
    onRequestUsageAccess: () -> Unit,
) {
    val palette = LocalFoxioPalette.current
    val topWasted = max(1, wastedApps.maxOfOrNull { it.wastedMinutes } ?: 1)

    FoxioGroupedCard {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Wasted by app", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = palette.foreground)
            Text(
                text = "${formatMinutesCompact(totalWastedMinutes)} total",
                fontSize = 12.sp,
                color = palette.muted,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        if (!hasUsageAccess) {
            FoxioRow(
                title = "Enable Usage Access",
                subtitle = "Track full-day wasted time excluding Focus lectures",
                valueText = "Grant ›",
                valueColor = palette.accentBreak,
                showDivider = wastedApps.isNotEmpty(),
                onClick = onRequestUsageAccess,
            )
        }
        if (wastedApps.isEmpty()) {
            FoxioRow(
                title = "Zero distractions recorded",
                subtitle = "Distracting app time appears here",
                showDivider = false,
            )
        } else {
            Column(modifier = Modifier.padding(bottom = 8.dp)) {
                wastedApps.forEach { app ->
                    val meta = if (app.blockedCount > 0) "${app.blockedCount} blocked" else "Tracked"
                    val barFraction = (app.wastedMinutes.toFloat() / topWasted.toFloat()).coerceIn(0.03f, 1f)
                    AppUsageBarRow(
                        packageName = app.packageName,
                        appName = app.appName,
                        minutes = app.wastedMinutes,
                        metaText = meta,
                        barFraction = barFraction,
                        barColor = palette.accentWasted.copy(alpha = 0.85f),
                        metaPill = app.blockedCount > 0,
                    )
                }
            }
        }
    }
}

@Composable
private fun AppUsageBarRow(
    packageName: String,
    appName: String,
    minutes: Int,
    metaText: String,
    barFraction: Float,
    barColor: Color,
    metaPill: Boolean = false,
) {
    val palette = LocalFoxioPalette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FoxioAppIcon(
            packageName = packageName,
            contentDescription = appName,
            modifier = Modifier.size(32.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = appName,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (metaPill) {
                        Text(
                            text = metaText,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.accentWasted,
                            modifier =
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.accentWasted.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    } else {
                        Text(
                            text = metaText,
                            fontSize = 11.5.sp,
                            color = palette.muted,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                    Text(
                        text = formatMinutesCompact(minutes),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.foreground,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
            }
            Spacer(Modifier.height(5.dp))
            Box(
                modifier = Modifier.fillMaxWidth().height(3.5.dp).clip(CircleShape).background(palette.surfaceElevated),
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(barFraction).height(3.5.dp).clip(CircleShape).background(barColor),
                )
            }
        }
    }
}
