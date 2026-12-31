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

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.apps.adrcotfas.goodtime.bl.TimerManager
import com.apps.adrcotfas.goodtime.bl.TimerState
import com.apps.adrcotfas.goodtime.bl.TimerType
import com.apps.adrcotfas.goodtime.bl.isActive
import com.apps.adrcotfas.goodtime.blocker.BlockerPolicy
import com.apps.adrcotfas.goodtime.blocker.TimeInterval
import com.apps.adrcotfas.goodtime.data.foxio.FoxioRepository
import com.apps.adrcotfas.goodtime.data.local.LocalDataRepository
import com.apps.adrcotfas.goodtime.data.settings.SettingsRepository
import com.apps.adrcotfas.goodtime.platform.BlockerBridge
import com.apps.adrcotfas.goodtime.platform.BlockerPermissionStatus
import com.apps.adrcotfas.goodtime.platform.FocusNoiseMode
import com.apps.adrcotfas.goodtime.platform.InstalledAppInfo
import com.apps.adrcotfas.goodtime.platform.StudySharePayload
import com.foxio.focus.audio.FoxioNoiseEngine
import com.foxio.focus.overlay.FloatingTimerPillService
import com.foxio.focus.share.StudyCardSharer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

class AndroidFoxioBlockerBridge(
    private val context: Context,
    private val timerManager: TimerManager,
    private val settingsRepository: SettingsRepository,
    private val foxioRepository: FoxioRepository,
    private val localDataRepository: LocalDataRepository,
    private val ioScope: CoroutineScope,
) : BlockerBridge {
    private var observerStarted = false
    private val isAppForeground = MutableStateFlow(true)
    private val noiseEngine = FoxioNoiseEngine()

    override fun setAppForeground(inForeground: Boolean) {
        isAppForeground.value = inForeground
    }

    override fun syncMonitoringState() {
        if (!observerStarted) {
            observerStarted = true
            startRuntimeObserver()
        }
    }

    private fun startRuntimeObserver() {
        ioScope.launch {
            combine(
                timerManager.timerData,
                settingsRepository.settings,
                isAppForeground,
            ) { data, settings, inForeground -> Triple(data, settings, inForeground) }
                .distinctUntilChanged { (aData, aSet, aFg), (bData, bSet, bFg) ->
                    aFg == bFg &&
                        aData.runtime.state == bData.runtime.state &&
                        aData.runtime.type == bData.runtime.type &&
                        aSet.foxioBlocker == bSet.foxioBlocker &&
                        aSet.foxioAppearance.floatingPillEnabled == bSet.foxioAppearance.floatingPillEnabled
                }.collectLatest { (data, settings, inForeground) ->
                    val blockerSettings = settings.foxioBlocker

                    val cal = Calendar.getInstance()
                    val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
                    val isoDay = calendarDayToIso(cal.get(Calendar.DAY_OF_WEEK))
                    val shouldBlock =
                        BlockerPolicy.isFocusBlockingActive(
                            timerState = data.runtime.state,
                            timerType = data.runtime.type,
                            settings = blockerSettings,
                            currentMinuteOfDay = minuteOfDay,
                            isoDayOfWeek = isoDay,
                        ) || blockerSettings.dailyAppBudgetsMinutes.isNotEmpty() || blockerSettings.scheduleEnabled
                    if (shouldBlock && UsageStatsTracker.hasUsageAccess(context)) {
                        runCatching {
                            ContextCompat.startForegroundService(
                                context,
                                Intent(context, BlockerMonitorService::class.java),
                            )
                        }
                    } else if (!data.runtime.state.isActive || data.runtime.state == TimerState.FINISHED) {
                        context.stopService(Intent(context, BlockerMonitorService::class.java))
                    }

                    val showPill =
                        !inForeground &&
                            settings.foxioAppearance.floatingPillEnabled &&
                            Settings.canDrawOverlays(context) &&
                            data.runtime.state.isActive
                    if (showPill) {
                        runCatching {
                            ContextCompat.startForegroundService(
                                context,
                                Intent(context, FloatingTimerPillService::class.java),
                            )
                        }
                    } else {
                        context.stopService(Intent(context, FloatingTimerPillService::class.java))
                    }
                }
        }
    }

    override fun getPermissionStatus(): BlockerPermissionStatus {
        val usageGranted = UsageStatsTracker.hasUsageAccess(context)
        val accessibilityEnabled = isAccessibilityServiceEnabled()
        val overlayGranted = Settings.canDrawOverlays(context)
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val ignoringBattery =
            pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        return BlockerPermissionStatus(
            usageAccessGranted = usageGranted,
            accessibilityEnabled = accessibilityEnabled,
            overlayGranted = overlayGranted,
            ignoringBatteryOptimizations = ignoringBattery,
            oemBatteryHint = resolveOemBatteryHint(),
        )
    }

    override fun setNoiseMode(mode: FocusNoiseMode) {
        noiseEngine.setMode(mode)
    }

    override fun getNoiseMode(): FocusNoiseMode = noiseEngine.currentMode

    override fun shareStudyCard(payload: StudySharePayload) {
        ioScope.launch {
            val appearance = settingsRepository.settings.first().foxioAppearance
            withContext(Dispatchers.Main.immediate) {
                runCatching {
                    StudyCardSharer.share(context, payload, appearance)
                }
            }
        }
    }

    private fun resolveOemBatteryHint(): String? {
        val m = Build.MANUFACTURER.lowercase()
        return when {
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") ->
                "MIUI / HyperOS: Enable Autostart & set Battery Saver to No restrictions"

            m.contains("oppo") || m.contains("realme") || m.contains("oneplus") ->
                "ColorOS / OxygenOS: Enable Auto-launch & Allow background activity"

            m.contains("vivo") || m.contains("iqoo") ->
                "FuntouchOS: Allow High background power consumption & Autostart"

            m.contains("samsung") ->
                "One UI: Add Foxio to Never sleeping apps in Device Care"

            m.contains("huawei") || m.contains("honor") ->
                "EMUI / MagicOS: Set App Launch to Manage manually"

            else -> null
        }
    }

    private fun calendarDayToIso(calendarDay: Int): Int = when (calendarDay) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        Calendar.SUNDAY -> 7
        else -> 1
    }

    override suspend fun getInstalledUserApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(launcherIntent, 0)
        resolved
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val appInfo = info.activityInfo.applicationInfo
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                val commonDist =
                    pkg == "com.instagram.android" ||
                        pkg == "com.google.android.youtube" ||
                        pkg == "com.twitter.android" ||
                        pkg == "com.reddit.frontpage"
                if (isSystem && !commonDist) return@mapNotNull null
                InstalledAppInfo(
                    packageName = pkg,
                    appName = info.loadLabel(pm).toString(),
                )
            }.distinctBy { it.packageName }
            .sortedBy { it.appName.lowercase() }
    }

    override suspend fun syncTodayUsageStats() {
        val startOfDay =
            Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        val now = System.currentTimeMillis()
        val savedFocus =
            localDataRepository.selectSessionsAfter(startOfDay).first()
                .filter { it.isWork && it.duration > 0L }
                .map { s -> TimeInterval(startMs = s.timestamp - s.duration * 60_000L, endMs = s.timestamp) }
        val activeData = timerManager.timerData.value
        val activeFocus =
            if (activeData.runtime.state.isActive && activeData.runtime.type == TimerType.FOCUS && activeData.runtime.startTime > 0L) {
                val elapsedSinceStart = (android.os.SystemClock.elapsedRealtime() - activeData.runtime.startTime).coerceAtLeast(0L)
                listOf(TimeInterval(startMs = now - elapsedSinceStart, endMs = now))
            } else {
                emptyList()
            }
        UsageStatsTracker.syncTodayUsage(
            context = context,
            settingsRepository = settingsRepository,
            foxioRepository = foxioRepository,
            focusIntervals = savedFocus + activeFocus,
        )
    }

    override suspend fun getTodayScreenTime(): List<com.apps.adrcotfas.goodtime.platform.AppScreenTimeInfo> = UsageStatsTracker.queryTodayScreenTime(context)

    override suspend fun getScreenTimeForRange(
        startMs: Long,
        endMs: Long,
    ): List<com.apps.adrcotfas.goodtime.platform.AppScreenTimeInfo> = UsageStatsTracker.queryScreenTimeForRange(context, startMs, endMs)

    override fun openUsageAccessSettings() {
        launchSettings(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    }

    override fun openAccessibilitySettings() {
        launchSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    override fun openOverlaySettings() {
        launchSettings(
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            ),
        )
    }

    override fun openBatteryOptimizationSettings() {
        val intent =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:${context.packageName}"),
                )
            } else {
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            }
        launchSettings(intent)
    }

    override fun openAppInfoSettings() {
        launchSettings(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            ),
        )
    }

    private fun launchSettings(intent: Intent) {
        runCatching {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean = isAccessibilityServiceEnabled(context)

    companion object {
        fun isAccessibilityServiceEnabled(context: Context): Boolean {
            val expected = ComponentName(context, FoxioAccessibilityService::class.java).flattenToString()
            val enabled =
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                ).orEmpty()
            return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
        }
    }
}
