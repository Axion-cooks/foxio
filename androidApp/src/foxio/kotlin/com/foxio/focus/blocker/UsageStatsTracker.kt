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
package com.foxio.focus.blocker

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import com.apps.adrcotfas.goodtime.blocker.NormalizedUsageEvent
import com.apps.adrcotfas.goodtime.blocker.TimeInterval
import com.apps.adrcotfas.goodtime.blocker.UsageEventKind
import com.apps.adrcotfas.goodtime.blocker.UsageEventsAggregator
import com.apps.adrcotfas.goodtime.blocker.UsageOverlapCalculator
import com.apps.adrcotfas.goodtime.data.foxio.DailyAppUsageEntity
import com.apps.adrcotfas.goodtime.data.foxio.FoxioRepository
import com.apps.adrcotfas.goodtime.data.settings.SettingsRepository
import com.apps.adrcotfas.goodtime.platform.AppScreenTimeInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object UsageStatsTracker {
    private const val YOUTUBE_PKG = "com.google.android.youtube"
    private const val USAGE_EVENTS_RELIABLE_MS = 6L * 24L * 3600L * 1000L
    private const val EVENT_SCREEN_NON_INTERACTIVE = 16
    private const val EVENT_KEYGUARD_SHOWN = 18
    private const val EVENT_DEVICE_SHUTDOWN = 26

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName,
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName,
                )
            }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun queryForegroundPackage(
        context: Context,
        lookbackMs: Long = 120_000L,
    ): String? {
        if (!hasUsageAccess(context)) return null
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - lookbackMs, now) ?: return null
        val event = UsageEvents.Event()
        var latestPkg: String? = null
        var latestTs = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val isResume =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
                } else {
                    @Suppress("DEPRECATION")
                    event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
                }
            if (isResume && event.timeStamp >= latestTs) {
                latestTs = event.timeStamp
                latestPkg = event.packageName
            }
        }
        return latestPkg
    }

    suspend fun syncTodayUsage(
        context: Context,
        settingsRepository: SettingsRepository,
        foxioRepository: FoxioRepository,
        focusIntervals: List<TimeInterval> = emptyList(),
    ) = withContext(Dispatchers.IO) {
        if (!hasUsageAccess(context)) return@withContext
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return@withContext
        val startOfDay = startOfTodayMs()
        val now = System.currentTimeMillis()
        val normalizedEvents = readNormalizedEvents(usm, startOfDay, now)
        val totalsByPkg =
            UsageEventsAggregator.computeForegroundTotalsMs(
                events = normalizedEvents,
                windowStartMs = startOfDay,
                windowEndMs = now,
                ignoredPackage = context.packageName,
            )
        val settings = settingsRepository.settings.first().foxioBlocker
        val youtubeIntervals =
            if (settings.youtubeStudyFilterEnabled && focusIntervals.isNotEmpty()) {
                UsageEventsAggregator.computePackageIntervals(
                    events = normalizedEvents,
                    targetPackage = YOUTUBE_PKG,
                    windowStartMs = startOfDay,
                    windowEndMs = now,
                )
            } else {
                emptyList()
            }
        val dateIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))
        val existingByPkg =
            foxioRepository.observeUsageSince(dateIso).first()
                .filter { it.dateIso == dateIso }
                .associateBy { it.packageName }
        val pm = context.packageManager

        settings.distractingPackages.forEach { pkg ->
            val rawFgMs = totalsByPkg[pkg] ?: 0L
            val adjustedFgMs =
                if (pkg == YOUTUBE_PKG) {
                    UsageOverlapCalculator.wastedMsExcludingFocus(
                        appForegroundMsFromStats = rawFgMs,
                        appIntervals = youtubeIntervals,
                        focusIntervals = focusIntervals,
                        excludeFocusOverlap = settings.youtubeStudyFilterEnabled,
                    )
                } else {
                    rawFgMs
                }
            val minutes = (adjustedFgMs / 60_000L).toInt()
            val prevBlocked = existingByPkg[pkg]?.blockedCount ?: 0
            if (minutes <= 0 && prevBlocked == 0) return@forEach
            val label = resolveAppLabel(pm, pkg)
            foxioRepository.upsertDailyUsage(
                DailyAppUsageEntity(
                    dateIso = dateIso,
                    packageName = pkg,
                    appName = label,
                    wastedMinutes = minutes,
                    blockedCount = prevBlocked,
                ),
            )
        }
    }

    suspend fun queryTodayScreenTime(context: Context): List<AppScreenTimeInfo> = queryScreenTimeForRange(context, startOfTodayMs(), System.currentTimeMillis())

    suspend fun queryScreenTimeForRange(
        context: Context,
        startMs: Long,
        endMs: Long,
    ): List<AppScreenTimeInfo> = withContext(Dispatchers.IO) {
        if (!hasUsageAccess(context) || endMs <= startMs) return@withContext emptyList()
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return@withContext emptyList()
        val now = minOf(endMs, System.currentTimeMillis())
        val totalsMs = HashMap<String, Long>()

        val eventsCutoff = maxOf(startMs, now - USAGE_EVENTS_RELIABLE_MS)
        if (eventsCutoff > startMs) {
            // UsageEvents are often pruned after ~7 days on Android; merge INTERVAL_DAILY for older days.
            val olderStats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startMs, eventsCutoff).orEmpty()
            olderStats.forEach { stat ->
                val pkg = stat.packageName ?: return@forEach
                if (pkg == context.packageName || stat.totalTimeInForeground <= 0L) return@forEach
                if (stat.lastTimeUsed < startMs || stat.firstTimeStamp >= eventsCutoff) return@forEach
                totalsMs[pkg] = (totalsMs[pkg] ?: 0L) + stat.totalTimeInForeground
            }
        }

        val recentEvents = readNormalizedEvents(usm, eventsCutoff, now)
        val recentTotals =
            UsageEventsAggregator.computeForegroundTotalsMs(
                events = recentEvents,
                windowStartMs = eventsCutoff,
                windowEndMs = now,
                ignoredPackage = context.packageName,
            )
        recentTotals.forEach { (pkg, ms) ->
            totalsMs[pkg] = (totalsMs[pkg] ?: 0L) + ms
        }

        val pm = context.packageManager
        totalsMs.entries
            .asSequence()
            .mapNotNull { (pkg, fgMs) ->
                val minutes = (fgMs / 60_000L).toInt()
                if (minutes <= 0) return@mapNotNull null
                val hasLauncher = pm.getLaunchIntentForPackage(pkg) != null
                if (!hasLauncher && pkg !in fallbackPackages) return@mapNotNull null
                AppScreenTimeInfo(
                    packageName = pkg,
                    appName = resolveAppLabel(pm, pkg),
                    minutes = minutes,
                )
            }.sortedByDescending { it.minutes }
            .toList()
    }

    @Suppress("DEPRECATION")
    private fun readNormalizedEvents(
        usm: UsageStatsManager,
        startMs: Long,
        endMs: Long,
    ): List<NormalizedUsageEvent> {
        val events = usm.queryEvents(startMs, endMs) ?: return emptyList()
        val event = UsageEvents.Event()
        val result = ArrayList<NormalizedUsageEvent>()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val kind =
                when (event.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED,
                    UsageEvents.Event.MOVE_TO_FOREGROUND,
                    -> UsageEventKind.RESUME

                    UsageEvents.Event.ACTIVITY_PAUSED,
                    UsageEvents.Event.ACTIVITY_STOPPED,
                    UsageEvents.Event.MOVE_TO_BACKGROUND,
                    -> UsageEventKind.PAUSE_OR_STOP

                    EVENT_SCREEN_NON_INTERACTIVE,
                    EVENT_KEYGUARD_SHOWN,
                    EVENT_DEVICE_SHUTDOWN,
                    -> UsageEventKind.SESSION_BOUNDARY

                    else -> null
                } ?: continue
            result.add(
                NormalizedUsageEvent(
                    packageName = event.packageName,
                    timestampMs = event.timeStamp,
                    kind = kind,
                ),
            )
        }
        return result
    }

    private fun startOfTodayMs(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun resolveAppLabel(
        pm: android.content.pm.PackageManager,
        pkg: String,
    ): String = runCatching {
        val appInfo = pm.getApplicationInfo(pkg, 0)
        pm.getApplicationLabel(appInfo).toString()
    }.getOrElse { pkg }

    private val fallbackPackages =
        setOf(
            "com.google.android.youtube",
            "com.instagram.android",
            "com.twitter.android",
            "com.reddit.frontpage",
            "com.whatsapp",
            "com.android.chrome",
        )
}
