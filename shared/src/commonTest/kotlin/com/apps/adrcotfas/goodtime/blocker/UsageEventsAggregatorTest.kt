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
package com.apps.adrcotfas.goodtime.blocker

import kotlin.test.Test
import kotlin.test.assertEquals

class UsageEventsAggregatorTest {
    @Test
    fun `switching apps closes previous app even without pause event`() {
        val events =
            listOf(
                NormalizedUsageEvent("com.instagram.android", 10_000L, UsageEventKind.RESUME),
                // Missing PAUSE for Instagram; YouTube resumes 5 minutes later
                NormalizedUsageEvent("com.google.android.youtube", 310_000L, UsageEventKind.RESUME),
                NormalizedUsageEvent("com.google.android.youtube", 610_000L, UsageEventKind.PAUSE_OR_STOP),
            )
        val totals =
            UsageEventsAggregator.computeForegroundTotalsMs(
                events = events,
                windowStartMs = 0L,
                windowEndMs = 900_000L,
            )
        assertEquals(300_000L, totals["com.instagram.android"])
        assertEquals(300_000L, totals["com.google.android.youtube"])
    }

    @Test
    fun `screen off boundary closes active session and caps orphaned tail`() {
        val events =
            listOf(
                NormalizedUsageEvent("com.instagram.android", 60_000L, UsageEventKind.RESUME),
                NormalizedUsageEvent(null, 240_000L, UsageEventKind.SESSION_BOUNDARY),
                // Orphaned resume without pause or screen-off spanning 4 hours
                NormalizedUsageEvent("com.twitter.android", 300_000L, UsageEventKind.RESUME),
            )
        val totals =
            UsageEventsAggregator.computeForegroundTotalsMs(
                events = events,
                windowStartMs = 0L,
                windowEndMs = 4L * 3600_000L,
            )
        assertEquals(180_000L, totals["com.instagram.android"])
        // Unclosed tail capped at 30 minutes instead of 4 hours
        assertEquals(30L * 60_000L, totals["com.twitter.android"])
    }

    @Test
    fun `ignores self package and duplicate resume events`() {
        val events =
            listOf(
                NormalizedUsageEvent("com.foxio.focus", 0L, UsageEventKind.RESUME),
                NormalizedUsageEvent("com.foxio.focus", 120_000L, UsageEventKind.PAUSE_OR_STOP),
                NormalizedUsageEvent("com.reddit.frontpage", 120_000L, UsageEventKind.RESUME),
                NormalizedUsageEvent("com.reddit.frontpage", 180_000L, UsageEventKind.RESUME),
                NormalizedUsageEvent("com.reddit.frontpage", 300_000L, UsageEventKind.PAUSE_OR_STOP),
            )
        val totals =
            UsageEventsAggregator.computeForegroundTotalsMs(
                events = events,
                windowStartMs = 0L,
                windowEndMs = 600_000L,
                ignoredPackage = "com.foxio.focus",
            )
        assertEquals(null, totals["com.foxio.focus"])
        assertEquals(180_000L, totals["com.reddit.frontpage"])
    }

    @Test
    fun `computePackageIntervals splits cleanly around app switches and boundaries`() {
        val events =
            listOf(
                NormalizedUsageEvent("com.google.android.youtube", 10_000L, UsageEventKind.RESUME),
                NormalizedUsageEvent("com.instagram.android", 70_000L, UsageEventKind.RESUME),
                NormalizedUsageEvent("com.google.android.youtube", 130_000L, UsageEventKind.RESUME),
                NormalizedUsageEvent(null, 250_000L, UsageEventKind.SESSION_BOUNDARY),
            )
        val intervals =
            UsageEventsAggregator.computePackageIntervals(
                events = events,
                targetPackage = "com.google.android.youtube",
                windowStartMs = 0L,
                windowEndMs = 300_000L,
            )
        assertEquals(
            listOf(TimeInterval(10_000L, 70_000L), TimeInterval(130_000L, 250_000L)),
            intervals,
        )
    }
}
