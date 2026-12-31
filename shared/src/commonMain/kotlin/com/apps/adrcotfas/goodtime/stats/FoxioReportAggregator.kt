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

import com.apps.adrcotfas.goodtime.data.foxio.DailyAppUsageEntity
import com.apps.adrcotfas.goodtime.data.model.Label
import com.apps.adrcotfas.goodtime.data.model.Session
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt
import kotlin.time.Instant

enum class FoxioReportRange(
    val label: String,
    val days: Int,
) {
    TODAY("Today", 1),
    SEVEN_DAYS("7D", 7),
    THIRTY_DAYS("30D", 30),
}

data class SubjectStudySummary(
    val labelName: String,
    val focusedMinutes: Int,
    val sessionCount: Int,
    val percent: Int,
)

data class WastedAppSummary(
    val packageName: String,
    val appName: String,
    val wastedMinutes: Int,
    val blockedCount: Int,
)

data class DailyFocusWasteBar(
    val dayLabel: String,
    val focusedMinutes: Int,
    val wastedMinutes: Int,
    val dateIso: String = "",
    val fullDateLabel: String = dayLabel,
)

data class HeatmapDayCell(
    val dateIso: String,
    val focusedMinutes: Int,
    val level: Int,
    val isToday: Boolean,
)

data class FoxioReportSummary(
    val totalFocusedMinutes: Int,
    val totalWastedMinutes: Int,
    val totalBlockedCount: Int,
    val goalPercent: Int,
    val chartBars: List<DailyFocusWasteBar>,
    val subjectBreakdowns: List<SubjectStudySummary>,
    val wastedApps: List<WastedAppSummary>,
    val heatmapDays: List<HeatmapDayCell> = emptyList(),
    val averageDailyFocusMinutes: Int = 0,
    val estimatedReclaimedMinutes: Int = 0,
    val bestStreakDays: Int = 0,
)

object FoxioReportAggregator {
    private const val ESTIMATED_MINUTES_PER_BLOCK = 3
    private const val HEATMAP_DAYS = 28

    fun aggregate(
        range: FoxioReportRange,
        today: LocalDate,
        sessions: List<Session>,
        usages: List<DailyAppUsageEntity>,
        dailyGoalMinutes: Int,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): FoxioReportSummary {
        val startDate = today.minus(DatePeriod(days = range.days - 1))
        val validWorkSessions = sessions.filter { !it.isArchived && it.isWork && it.duration > 0L }
        val sessionsByDate =
            validWorkSessions.groupBy { session ->
                Instant.fromEpochMilliseconds(session.timestamp).toLocalDateTime(timeZone).date
            }
        val usageByDateIso = usages.groupBy { it.dateIso }

        val filteredSessions =
            sessionsByDate.entries
                .asSequence()
                .filter { (date, _) -> date >= startDate && date <= today }
                .flatMap { it.value.asSequence() }
                .toList()
        val filteredUsages =
            usages.filter { usage ->
                val date = runCatching { LocalDate.parse(usage.dateIso) }.getOrNull() ?: return@filter false
                date >= startDate && date <= today
            }

        val totalFocused = filteredSessions.sumOf { it.duration.toInt() }
        val totalWasted = filteredUsages.sumOf { it.wastedMinutes }
        val totalBlocked = filteredUsages.sumOf { it.blockedCount }
        val safeDailyGoal = dailyGoalMinutes.coerceAtLeast(1)
        val targetTotal = safeDailyGoal * range.days
        val goalPercent = ((totalFocused * 100f) / targetTotal).roundToInt().coerceIn(0, 100)

        val subjectBreakdowns = buildSubjectBreakdowns(filteredSessions, totalFocused)
        val wastedApps = buildWastedApps(filteredUsages)
        val chartBars = buildChartBars(range, today, sessionsByDate, usageByDateIso)
        val heatmapDays = buildHeatmapDays(today, sessionsByDate, safeDailyGoal)
        val bestStreak = computeBestStreakDays(sessionsByDate.keys)

        return FoxioReportSummary(
            totalFocusedMinutes = totalFocused,
            totalWastedMinutes = totalWasted,
            totalBlockedCount = totalBlocked,
            goalPercent = goalPercent,
            chartBars = chartBars,
            subjectBreakdowns = subjectBreakdowns,
            wastedApps = wastedApps,
            heatmapDays = heatmapDays,
            averageDailyFocusMinutes = (totalFocused.toFloat() / range.days.toFloat()).roundToInt(),
            estimatedReclaimedMinutes = totalBlocked * ESTIMATED_MINUTES_PER_BLOCK,
            bestStreakDays = bestStreak,
        )
    }

    private fun buildSubjectBreakdowns(
        sessions: List<Session>,
        totalFocused: Int,
    ): List<SubjectStudySummary> = sessions
        .groupBy { if (it.label == Label.DEFAULT_LABEL_NAME) "Focus" else it.label }
        .map { (name, items) ->
            val mins = items.sumOf { it.duration.toInt() }
            val pct = if (totalFocused > 0) ((mins * 100f) / totalFocused).roundToInt() else 0
            SubjectStudySummary(
                labelName = name,
                focusedMinutes = mins,
                sessionCount = items.size,
                percent = pct,
            )
        }.sortedByDescending { it.focusedMinutes }

    private fun buildWastedApps(usages: List<DailyAppUsageEntity>): List<WastedAppSummary> = usages
        .groupBy { it.packageName }
        .map { (pkg, entries) ->
            WastedAppSummary(
                packageName = pkg,
                appName = entries.firstOrNull { it.appName.isNotBlank() }?.appName ?: pkg,
                wastedMinutes = entries.sumOf { it.wastedMinutes },
                blockedCount = entries.sumOf { it.blockedCount },
            )
        }.sortedByDescending { it.wastedMinutes }

    private fun buildChartBars(
        range: FoxioReportRange,
        today: LocalDate,
        sessionsByDate: Map<LocalDate, List<Session>>,
        usageByDateIso: Map<String, List<DailyAppUsageEntity>>,
    ): List<DailyFocusWasteBar> {
        val chartBarCount = if (range == FoxioReportRange.THIRTY_DAYS) 30 else 7
        return (chartBarCount - 1 downTo 0).map { offset ->
            val day = today.minus(DatePeriod(days = offset))
            val dayIso = day.toString()
            val dayFocus = sessionsByDate[day].orEmpty().sumOf { it.duration.toInt() }
            val dayWaste = usageByDateIso[dayIso].orEmpty().sumOf { it.wastedMinutes }
            val tickLabel =
                if (chartBarCount == 30) {
                    if (offset == 0 || offset % 6 == 0) "${day.dayOfMonth}" else ""
                } else {
                    day.dayOfWeek.name.first().toString()
                }
            DailyFocusWasteBar(
                dayLabel = tickLabel,
                focusedMinutes = dayFocus,
                wastedMinutes = dayWaste,
                dateIso = dayIso,
                fullDateLabel = formatRelativeDayLabel(day, today),
            )
        }
    }

    private fun buildHeatmapDays(
        today: LocalDate,
        sessionsByDate: Map<LocalDate, List<Session>>,
        dailyGoalMinutes: Int,
    ): List<HeatmapDayCell> = (HEATMAP_DAYS - 1 downTo 0).map { offset ->
        val day = today.minus(DatePeriod(days = offset))
        val mins = sessionsByDate[day].orEmpty().sumOf { it.duration.toInt() }
        val ratio = mins.toFloat() / dailyGoalMinutes.toFloat()
        val level =
            when {
                mins <= 0 -> 0
                ratio < 0.25f -> 1
                ratio < 0.55f -> 2
                ratio < 0.90f -> 3
                else -> 4
            }
        HeatmapDayCell(
            dateIso = day.toString(),
            focusedMinutes = mins,
            level = level,
            isToday = offset == 0,
        )
    }

    private fun computeBestStreakDays(studyDates: Set<LocalDate>): Int {
        if (studyDates.isEmpty()) return 0
        val sorted = studyDates.sorted()
        var best = 1
        var current = 1
        for (i in 1 until sorted.size) {
            if (sorted[i] == sorted[i - 1].plusDays(1)) {
                current++
                if (current > best) best = current
            } else {
                current = 1
            }
        }
        return best
    }

    private fun LocalDate.plusDays(days: Int): LocalDate = this.minus(DatePeriod(days = -days))

    fun screenTimeDayOptions(range: FoxioReportRange): List<Pair<Int?, String>> = buildList {
        if (range == FoxioReportRange.TODAY) {
            add(0 to "Today")
            return@buildList
        }
        add(null to "All ${range.label}")
        add(0 to "Today")
        add(1 to "Yesterday")
        for (d in 2..6) {
            add(d to "${d}d ago")
        }
    }
}

private val monthShortNames =
    listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

fun formatRelativeDayLabel(
    date: LocalDate,
    today: LocalDate,
): String = when (date) {
    today -> "Today"

    today.minus(DatePeriod(days = 1)) -> "Yesterday"

    else -> {
        val month = monthShortNames.getOrElse(date.monthNumber - 1) { "" }
        "$month ${date.dayOfMonth}"
    }
}

fun formatMinutesCompact(totalMinutes: Int): String {
    val safe = totalMinutes.coerceAtLeast(0)
    val h = safe / 60
    val m = safe % 60
    return if (h > 0) "${h}h ${m.toString().padStart(2, '0')}m" else "${m}m"
}
