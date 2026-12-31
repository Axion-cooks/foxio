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

enum class UsageEventKind {
    RESUME,
    PAUSE_OR_STOP,
    SESSION_BOUNDARY,
}

data class NormalizedUsageEvent(
    val packageName: String?,
    val timestampMs: Long,
    val kind: UsageEventKind,
)

/**
 * Computes accurate per-app foreground intervals and totals from UsageEvents.
 *
 * Enforces a single active foreground app at a time so missed PAUSED events never
 * double-count overlapping apps, and closes any active session on screen-off,
 * keyguard lock, or device shutdown boundaries.
 */
object UsageEventsAggregator {
    private const val MAX_UNCLOSED_TAIL_MS = 30L * 60L * 1000L

    fun computeForegroundTotalsMs(
        events: List<NormalizedUsageEvent>,
        windowStartMs: Long,
        windowEndMs: Long,
        ignoredPackage: String? = null,
    ): Map<String, Long> {
        if (windowEndMs <= windowStartMs) return emptyMap()
        val totals = HashMap<String, Long>()
        var activePkg: String? = null
        var activeStartMs = 0L

        fun closeActive(atMs: Long) {
            val pkg = activePkg ?: return
            val clampedEnd = atMs.coerceAtMost(windowEndMs)
            val clampedStart = activeStartMs.coerceAtLeast(windowStartMs)
            if (pkg != ignoredPackage && clampedEnd > clampedStart) {
                totals[pkg] = (totals[pkg] ?: 0L) + (clampedEnd - clampedStart)
            }
            activePkg = null
            activeStartMs = 0L
        }

        val sorted = events.sortedBy { it.timestampMs }
        for (ev in sorted) {
            if (ev.timestampMs > windowEndMs) break
            when (ev.kind) {
                UsageEventKind.SESSION_BOUNDARY -> closeActive(ev.timestampMs)

                UsageEventKind.RESUME -> {
                    val pkg = ev.packageName ?: continue
                    if (activePkg == pkg) continue
                    closeActive(ev.timestampMs)
                    activePkg = pkg
                    activeStartMs = ev.timestampMs.coerceAtLeast(windowStartMs)
                }

                UsageEventKind.PAUSE_OR_STOP -> {
                    val pkg = ev.packageName ?: continue
                    if (activePkg == pkg) {
                        closeActive(ev.timestampMs)
                    }
                }
            }
        }

        if (activePkg != null) {
            val cappedTailEnd = minOf(windowEndMs, activeStartMs + MAX_UNCLOSED_TAIL_MS)
            closeActive(cappedTailEnd)
        }
        return totals
    }

    fun computePackageIntervals(
        events: List<NormalizedUsageEvent>,
        targetPackage: String,
        windowStartMs: Long,
        windowEndMs: Long,
    ): List<TimeInterval> {
        if (windowEndMs <= windowStartMs) return emptyList()
        val intervals = ArrayList<TimeInterval>()
        var activePkg: String? = null
        var activeStartMs = 0L

        fun closeActive(atMs: Long) {
            val pkg = activePkg ?: return
            val clampedEnd = atMs.coerceAtMost(windowEndMs)
            val clampedStart = activeStartMs.coerceAtLeast(windowStartMs)
            if (pkg == targetPackage && clampedEnd > clampedStart) {
                intervals.add(TimeInterval(clampedStart, clampedEnd))
            }
            activePkg = null
            activeStartMs = 0L
        }

        val sorted = events.sortedBy { it.timestampMs }
        for (ev in sorted) {
            if (ev.timestampMs > windowEndMs) break
            when (ev.kind) {
                UsageEventKind.SESSION_BOUNDARY -> closeActive(ev.timestampMs)

                UsageEventKind.RESUME -> {
                    val pkg = ev.packageName ?: continue
                    if (activePkg == pkg) continue
                    closeActive(ev.timestampMs)
                    activePkg = pkg
                    activeStartMs = ev.timestampMs.coerceAtLeast(windowStartMs)
                }

                UsageEventKind.PAUSE_OR_STOP -> {
                    val pkg = ev.packageName ?: continue
                    if (activePkg == pkg) {
                        closeActive(ev.timestampMs)
                    }
                }
            }
        }

        if (activePkg != null) {
            val cappedTailEnd = minOf(windowEndMs, activeStartMs + MAX_UNCLOSED_TAIL_MS)
            closeActive(cappedTailEnd)
        }
        return intervals
    }
}
