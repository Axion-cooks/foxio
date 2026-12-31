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

import com.apps.adrcotfas.goodtime.bl.TimerState
import com.apps.adrcotfas.goodtime.bl.TimerType
import com.apps.adrcotfas.goodtime.data.foxio.FoxioBlockerSettings

enum class BlockDecision {
    ALLOWED,
    BLOCK_APP,
    BLOCK_SHORTS_REELS,
    BLOCK_SETTINGS_TAMPER,
}

object BlockerPolicy {
    private const val INSTAGRAM_PKG = "com.instagram.android"
    private const val YOUTUBE_PKG = "com.google.android.youtube"

    private val tamperMarkers =
        listOf(
            // English
            "force stop",
            "uninstall",
            "accessibility",
            "deactivate",
            "clear storage",
            "clear data",
            "clear all data",
            "use foxio",
            "stop service",
            "turn off",
            "restricted settings",
            // Hindi
            "जबरन बंद",
            "बंद करें",
            "हटाएं",
            "अनइंस्टॉल",
            "एक्सेसिबिलिटी",
            "डेटा साफ़ करें",
            // Spanish
            "forzar detención",
            "desinstalar",
            "accesibilidad",
            "desactivar",
            "borrar datos",
            // French / German / Portuguese common Settings labels
            "forcer l'arrêt",
            "désinstaller",
            "accessibilité",
            "stopp erzwingen",
            "deinstallieren",
            "bedienungshilfen",
            "forçar parada",
            "desinstalar",
            "acessibilidade",
        )

    fun evaluateApp(
        packageName: String,
        timerState: TimerState,
        timerType: TimerType,
        unlockPassRemainingMs: Long,
        settings: FoxioBlockerSettings,
    ): BlockDecision {
        if (unlockPassRemainingMs > 0L) return BlockDecision.ALLOWED
        if (!isFocusBlockingActive(timerState, timerType, settings)) return BlockDecision.ALLOWED
        return if (packageName in settings.distractingPackages) {
            BlockDecision.BLOCK_APP
        } else {
            BlockDecision.ALLOWED
        }
    }

    fun evaluateShortFormSurface(
        packageName: String,
        isShortFormUiVisible: Boolean,
        timerState: TimerState,
        timerType: TimerType,
        unlockPassRemainingMs: Long,
        settings: FoxioBlockerSettings,
    ): BlockDecision {
        if (unlockPassRemainingMs > 0L || !isShortFormUiVisible) return BlockDecision.ALLOWED
        val shouldBlock = settings.alwaysBlockShortForm || isFocusBlockingActive(timerState, timerType, settings)
        if (!shouldBlock) return BlockDecision.ALLOWED
        return when {
            packageName == INSTAGRAM_PKG && settings.blockInstagramReels -> BlockDecision.BLOCK_SHORTS_REELS
            packageName == YOUTUBE_PKG && settings.blockYouTubeShorts -> BlockDecision.BLOCK_SHORTS_REELS
            else -> BlockDecision.ALLOWED
        }
    }

    fun evaluateSettingsScreen(
        screenText: String?,
        timerState: TimerState,
        timerType: TimerType,
        @Suppress("UNUSED_PARAMETER") unlockPassRemainingMs: Long,
        settings: FoxioBlockerSettings,
    ): BlockDecision {
        if (!settings.antiTamperSettingsGuard) {
            return BlockDecision.ALLOWED
        }
        if (!isFocusBlockingActive(timerState, timerType, settings)) {
            return BlockDecision.ALLOWED
        }
        val normalized = screenText?.lowercase().orEmpty()
        if (!normalized.contains("foxio")) return BlockDecision.ALLOWED
        return if (tamperMarkers.any { normalized.contains(it) }) {
            BlockDecision.BLOCK_SETTINGS_TAMPER
        } else {
            BlockDecision.ALLOWED
        }
    }

    fun isFocusBlockingActive(
        timerState: TimerState,
        timerType: TimerType,
        settings: FoxioBlockerSettings,
        currentMinuteOfDay: Int? = null,
        isoDayOfWeek: Int? = null,
    ): Boolean {
        if (currentMinuteOfDay != null && isoDayOfWeek != null && isScheduledFocusActive(currentMinuteOfDay, isoDayOfWeek, settings)) {
            return true
        }
        if (timerType != TimerType.FOCUS) {
            return !settings.unlockRegularAppsOnBreak && timerState == TimerState.RUNNING
        }
        return when (timerState) {
            TimerState.RUNNING -> true
            TimerState.PAUSED -> settings.keepLockedOnPause
            TimerState.RESET, TimerState.FINISHED -> false
        }
    }

    /** Evaluates scheduled focus windows (handles both daytime and overnight ranges). */
    fun isScheduledFocusActive(
        minuteOfDay: Int,
        isoDayOfWeek: Int,
        settings: FoxioBlockerSettings,
    ): Boolean {
        if (!settings.scheduleEnabled) return false
        if (isoDayOfWeek !in settings.scheduleDaysOfWeek) return false
        val start = settings.scheduleStartMinuteOfDay
        val end = settings.scheduleEndMinuteOfDay
        if (start == end) return false
        return if (start < end) {
            minuteOfDay in start until end
        } else {
            minuteOfDay >= start || minuteOfDay < end
        }
    }

    /** Returns [BlockDecision.BLOCK_APP] when an app has reached its optional daily minute cap. */
    fun evaluateDailyBudget(
        packageName: String,
        usedMinutesToday: Int,
        unlockPassRemainingMs: Long,
        settings: FoxioBlockerSettings,
    ): BlockDecision {
        if (unlockPassRemainingMs > 0L) return BlockDecision.ALLOWED
        val budget = settings.dailyAppBudgetsMinutes[packageName] ?: return BlockDecision.ALLOWED
        return if (budget > 0 && usedMinutesToday >= budget) {
            BlockDecision.BLOCK_APP
        } else {
            BlockDecision.ALLOWED
        }
    }
}
