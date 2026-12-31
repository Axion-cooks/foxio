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
import kotlin.test.Test
import kotlin.test.assertEquals

class BlockerPolicyTest {
    private val defaultSettings =
        FoxioBlockerSettings(
            distractingPackages = setOf("com.instagram.android", "com.twitter.android"),
            blockInstagramReels = true,
            blockYouTubeShorts = true,
            antiTamperSettingsGuard = true,
            keepLockedOnPause = true,
            unlockRegularAppsOnBreak = true,
        )

    @Test
    fun `running focus blocks distracting apps and protects settings`() {
        assertEquals(
            BlockDecision.BLOCK_APP,
            BlockerPolicy.evaluateApp(
                packageName = "com.instagram.android",
                timerState = TimerState.RUNNING,
                timerType = TimerType.FOCUS,
                unlockPassRemainingMs = 0L,
                settings = defaultSettings,
            ),
        )
        assertEquals(
            BlockDecision.ALLOWED,
            BlockerPolicy.evaluateApp(
                packageName = "org.wikipedia",
                timerState = TimerState.RUNNING,
                timerType = TimerType.FOCUS,
                unlockPassRemainingMs = 0L,
                settings = defaultSettings,
            ),
        )
    }

    @Test
    fun `paused focus keeps blocked apps locked and cannot be bypassed by pausing`() {
        assertEquals(
            BlockDecision.BLOCK_APP,
            BlockerPolicy.evaluateApp(
                packageName = "com.instagram.android",
                timerState = TimerState.PAUSED,
                timerType = TimerType.FOCUS,
                unlockPassRemainingMs = 0L,
                settings = defaultSettings,
            ),
        )
    }

    @Test
    fun `break unlocks regular blocked apps while keeping shorts shield controlled by toggle`() {
        assertEquals(
            BlockDecision.ALLOWED,
            BlockerPolicy.evaluateApp(
                packageName = "com.instagram.android",
                timerState = TimerState.RUNNING,
                timerType = TimerType.BREAK,
                unlockPassRemainingMs = 0L,
                settings = defaultSettings,
            ),
        )
        assertEquals(
            BlockDecision.ALLOWED,
            BlockerPolicy.evaluateShortFormSurface(
                packageName = "com.instagram.android",
                isShortFormUiVisible = true,
                timerState = TimerState.RUNNING,
                timerType = TimerType.BREAK,
                unlockPassRemainingMs = 0L,
                settings = defaultSettings.copy(alwaysBlockShortForm = false),
            ),
        )
        assertEquals(
            BlockDecision.BLOCK_SHORTS_REELS,
            BlockerPolicy.evaluateShortFormSurface(
                packageName = "com.instagram.android",
                isShortFormUiVisible = true,
                timerState = TimerState.RUNNING,
                timerType = TimerType.BREAK,
                unlockPassRemainingMs = 0L,
                settings = defaultSettings.copy(alwaysBlockShortForm = true),
            ),
        )
    }

    @Test
    fun `idle timer allows shorts unless alwaysBlockShortForm is enabled`() {
        assertEquals(
            BlockDecision.ALLOWED,
            BlockerPolicy.evaluateShortFormSurface(
                packageName = "com.google.android.youtube",
                isShortFormUiVisible = true,
                timerState = TimerState.RESET,
                timerType = TimerType.FOCUS,
                unlockPassRemainingMs = 0L,
                settings = defaultSettings.copy(alwaysBlockShortForm = false),
            ),
        )
        assertEquals(
            BlockDecision.BLOCK_SHORTS_REELS,
            BlockerPolicy.evaluateShortFormSurface(
                packageName = "com.google.android.youtube",
                isShortFormUiVisible = true,
                timerState = TimerState.RESET,
                timerType = TimerType.FOCUS,
                unlockPassRemainingMs = 0L,
                settings = defaultSettings.copy(alwaysBlockShortForm = true),
            ),
        )
        assertEquals(
            BlockDecision.ALLOWED,
            BlockerPolicy.evaluateShortFormSurface(
                packageName = "com.google.android.youtube",
                isShortFormUiVisible = true,
                timerState = TimerState.RESET,
                timerType = TimerType.FOCUS,
                unlockPassRemainingMs = 0L,
                settings = defaultSettings.copy(alwaysBlockShortForm = true, blockYouTubeShorts = false),
            ),
        )
    }

    @Test
    fun `active token pass unlocks both distracting apps and shorts reels`() {
        assertEquals(
            BlockDecision.ALLOWED,
            BlockerPolicy.evaluateApp(
                packageName = "com.instagram.android",
                timerState = TimerState.RUNNING,
                timerType = TimerType.FOCUS,
                unlockPassRemainingMs = 120_000L,
                settings = defaultSettings,
            ),
        )
        assertEquals(
            BlockDecision.ALLOWED,
            BlockerPolicy.evaluateShortFormSurface(
                packageName = "com.instagram.android",
                isShortFormUiVisible = true,
                timerState = TimerState.RUNNING,
                timerType = TimerType.FOCUS,
                unlockPassRemainingMs = 120_000L,
                settings = defaultSettings.copy(alwaysBlockShortForm = true),
            ),
        )
    }

    @Test
    fun `settings tamper guard blocks disabling Foxio during active or paused focus`() {
        assertEquals(
            BlockDecision.BLOCK_SETTINGS_TAMPER,
            BlockerPolicy.evaluateSettingsScreen(
                screenText = "Foxio Force stop Uninstall Accessibility",
                timerState = TimerState.PAUSED,
                timerType = TimerType.FOCUS,
                unlockPassRemainingMs = 0L,
                settings = defaultSettings,
            ),
        )
        assertEquals(
            BlockDecision.BLOCK_SETTINGS_TAMPER,
            BlockerPolicy.evaluateSettingsScreen(
                screenText = "Foxio Use Foxio Stop service Clear data",
                timerState = TimerState.RUNNING,
                timerType = TimerType.FOCUS,
                unlockPassRemainingMs = 0L,
                settings = defaultSettings,
            ),
        )
        assertEquals(
            BlockDecision.BLOCK_SETTINGS_TAMPER,
            BlockerPolicy.evaluateSettingsScreen(
                screenText = "Foxio Force stop Accessibility",
                timerState = TimerState.RUNNING,
                timerType = TimerType.FOCUS,
                unlockPassRemainingMs = 300_000L,
                settings = defaultSettings,
            ),
        )
        assertEquals(
            BlockDecision.ALLOWED,
            BlockerPolicy.evaluateSettingsScreen(
                screenText = "Wi-Fi Network & internet",
                timerState = TimerState.RUNNING,
                timerType = TimerType.FOCUS,
                unlockPassRemainingMs = 0L,
                settings = defaultSettings,
            ),
        )
    }

    @Test
    fun `scheduled focus window handles daytime and overnight ranges`() {
        val daytime =
            defaultSettings.copy(
                scheduleEnabled = true,
                scheduleStartMinuteOfDay = 6 * 60,
                scheduleEndMinuteOfDay = 10 * 60,
                scheduleDaysOfWeek = setOf(1, 2, 3),
            )
        assertEquals(true, BlockerPolicy.isScheduledFocusActive(7 * 60, isoDayOfWeek = 1, settings = daytime))
        assertEquals(false, BlockerPolicy.isScheduledFocusActive(11 * 60, isoDayOfWeek = 1, settings = daytime))
        assertEquals(false, BlockerPolicy.isScheduledFocusActive(7 * 60, isoDayOfWeek = 7, settings = daytime))

        val overnight =
            defaultSettings.copy(
                scheduleEnabled = true,
                scheduleStartMinuteOfDay = 22 * 60,
                scheduleEndMinuteOfDay = 6 * 60,
                scheduleDaysOfWeek = setOf(1),
            )
        assertEquals(true, BlockerPolicy.isScheduledFocusActive(23 * 60, isoDayOfWeek = 1, settings = overnight))
        assertEquals(true, BlockerPolicy.isScheduledFocusActive(2 * 60, isoDayOfWeek = 1, settings = overnight))
        assertEquals(false, BlockerPolicy.isScheduledFocusActive(12 * 60, isoDayOfWeek = 1, settings = overnight))
    }

    @Test
    fun `daily budget blocks app when cap reached unless token pass active`() {
        val budgeted =
            defaultSettings.copy(
                dailyAppBudgetsMinutes = mapOf("com.instagram.android" to 20),
            )
        assertEquals(
            BlockDecision.ALLOWED,
            BlockerPolicy.evaluateDailyBudget("com.instagram.android", usedMinutesToday = 19, unlockPassRemainingMs = 0L, settings = budgeted),
        )
        assertEquals(
            BlockDecision.BLOCK_APP,
            BlockerPolicy.evaluateDailyBudget("com.instagram.android", usedMinutesToday = 20, unlockPassRemainingMs = 0L, settings = budgeted),
        )
        assertEquals(
            BlockDecision.ALLOWED,
            BlockerPolicy.evaluateDailyBudget("com.instagram.android", usedMinutesToday = 45, unlockPassRemainingMs = 60_000L, settings = budgeted),
        )
        assertEquals(
            BlockDecision.ALLOWED,
            BlockerPolicy.evaluateDailyBudget("org.wikipedia", usedMinutesToday = 90, unlockPassRemainingMs = 0L, settings = budgeted),
        )
    }

    @Test
    fun `localized tamper markers trigger protection`() {
        assertEquals(
            BlockDecision.BLOCK_SETTINGS_TAMPER,
            BlockerPolicy.evaluateSettingsScreen(
                screenText = "Foxio जबरन बंद करें",
                timerState = TimerState.RUNNING,
                timerType = TimerType.FOCUS,
                unlockPassRemainingMs = 0L,
                settings = defaultSettings,
            ),
        )
        assertEquals(
            BlockDecision.BLOCK_SETTINGS_TAMPER,
            BlockerPolicy.evaluateSettingsScreen(
                screenText = "Foxio Forzar detención",
                timerState = TimerState.RUNNING,
                timerType = TimerType.FOCUS,
                unlockPassRemainingMs = 0L,
                settings = defaultSettings,
            ),
        )
    }
}
