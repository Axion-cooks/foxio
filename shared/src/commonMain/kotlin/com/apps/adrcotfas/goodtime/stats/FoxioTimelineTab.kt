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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apps.adrcotfas.goodtime.data.foxio.ShieldEventEntity
import com.apps.adrcotfas.goodtime.data.model.Label
import com.apps.adrcotfas.goodtime.data.model.Session
import com.apps.adrcotfas.goodtime.ui.LocalFoxioPalette
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

sealed interface TimelineRailItem {
    val timestampMs: Long

    data class SessionEntry(val session: Session) : TimelineRailItem {
        override val timestampMs: Long get() = session.timestamp
    }

    data class ShieldEntry(val event: ShieldEventEntity) : TimelineRailItem {
        override val timestampMs: Long get() = event.timestampMs
    }
}

@Composable
fun FoxioTimelineTab(
    sessions: List<Session>,
    shieldEvents: List<ShieldEventEntity>,
    today: LocalDate,
    modifier: Modifier = Modifier,
) {
    val palette = LocalFoxioPalette.current
    val tz = TimeZone.currentSystemDefault()

    val groupedByDay =
        (sessions.map { TimelineRailItem.SessionEntry(it) } + shieldEvents.map { TimelineRailItem.ShieldEntry(it) })
            .sortedByDescending { it.timestampMs }
            .groupBy { item -> Instant.fromEpochMilliseconds(item.timestampMs).toLocalDateTime(tz).date }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp),
    ) {
        if (groupedByDay.isEmpty()) {
            item(key = "timeline_empty") {
                Column(
                    modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.surface)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "No activity yet",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.foreground,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Completed focus sessions, breaks, and blocked distractions will appear here chronologically.",
                        fontSize = 13.sp,
                        color = palette.muted,
                    )
                }
            }
        }
        groupedByDay.entries.forEach { (date, items) ->
            val dayFocusedMin =
                items.filterIsInstance<TimelineRailItem.SessionEntry>()
                    .filter { it.session.isWork && !it.session.isArchived }
                    .sumOf { it.session.duration.toInt() }
            val dayBlockedCount = items.count { it is TimelineRailItem.ShieldEntry }

            item(key = "header_$date") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatRelativeDayLabel(date, today),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.foreground,
                    )
                    Text(
                        text = "${formatMinutesCompact(dayFocusedMin)} focused · $dayBlockedCount shielded",
                        fontSize = 11.5.sp,
                        color = palette.muted,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
            }

            itemsIndexed(
                items = items,
                key = { _, item ->
                    when (item) {
                        is TimelineRailItem.SessionEntry -> "s_${item.session.id}_${item.timestampMs}"
                        is TimelineRailItem.ShieldEntry -> "e_${item.event.id}_${item.timestampMs}"
                    }
                },
            ) { idx, entry ->
                val ldt = Instant.fromEpochMilliseconds(entry.timestampMs).toLocalDateTime(tz)
                val timeStr = "${ldt.hour.toString().padStart(2, '0')}:${ldt.minute.toString().padStart(2, '0')}"
                val isLast = idx == items.lastIndex

                val style =
                    when (entry) {
                        is TimelineRailItem.SessionEntry -> {
                            val s = entry.session
                            val lbl = if (s.label == Label.DEFAULT_LABEL_NAME) "Focus" else s.label
                            if (s.isWork) {
                                RailRowStyle(
                                    dotColor = palette.foreground,
                                    title = lbl,
                                    timeStr = timeStr,
                                    badge = "Focus",
                                    trailing = formatMinutesCompact(s.duration.toInt()),
                                    accent = palette.foreground,
                                    highlightPill = false,
                                )
                            } else {
                                RailRowStyle(
                                    dotColor = palette.accentBreak,
                                    title = "Break",
                                    timeStr = timeStr,
                                    badge = "Rest",
                                    trailing = formatMinutesCompact(s.duration.toInt()),
                                    accent = palette.accentBreak,
                                    highlightPill = true,
                                )
                            }
                        }

                        is TimelineRailItem.ShieldEntry -> {
                            val e = entry.event
                            RailRowStyle(
                                dotColor = palette.accentWasted,
                                title = e.detail.ifBlank { e.appName },
                                timeStr = timeStr,
                                badge = "Shielded",
                                trailing = e.appName,
                                accent = palette.accentWasted,
                                highlightPill = true,
                            )
                        }
                    }

                TimelineRailRow(style = style, showConnector = !isLast)
            }
        }
    }
}

private data class RailRowStyle(
    val dotColor: Color,
    val title: String,
    val timeStr: String,
    val badge: String,
    val trailing: String,
    val accent: Color,
    val highlightPill: Boolean,
)

@Composable
private fun TimelineRailRow(
    style: RailRowStyle,
    showConnector: Boolean,
) {
    val palette = LocalFoxioPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = Modifier.width(20.dp).padding(top = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(style.dotColor))
            if (showConnector) {
                Box(
                    modifier =
                    Modifier
                        .width(1.5.dp)
                        .height(44.dp)
                        .background(palette.hairline.copy(alpha = 0.85f)),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Row(
            modifier =
            Modifier
                .weight(1f)
                .padding(vertical = 4.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.surface)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = style.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    Text(
                        text = style.timeStr,
                        fontSize = 11.5.sp,
                        color = palette.muted,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                    if (style.highlightPill) {
                        Text(
                            text = style.badge,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = style.accent,
                            modifier =
                            Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(style.accent.copy(alpha = 0.14f))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
            }
            Text(
                text = style.trailing,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = style.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
    }
}
