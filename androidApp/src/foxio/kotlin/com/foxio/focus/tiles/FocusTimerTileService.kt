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
package com.foxio.focus.tiles

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.apps.adrcotfas.goodtime.bl.TimerManager
import com.apps.adrcotfas.goodtime.bl.TimerState
import com.apps.adrcotfas.goodtime.bl.TimerType
import com.apps.adrcotfas.goodtime.bl.isRunning
import com.apps.adrcotfas.goodtime.data.model.Label
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class FocusTimerTileService :
    TileService(),
    KoinComponent {
    private val timerManager: TimerManager by inject()

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val data = timerManager.timerData.value
        when (data.runtime.state) {
            TimerState.RUNNING, TimerState.PAUSED -> timerManager.toggle()
            TimerState.RESET, TimerState.FINISHED -> timerManager.start(TimerType.FOCUS)
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val data = timerManager.timerData.value
        val state = data.runtime.state
        val rawTag = data.getLabelName()
        val tag = if (rawTag == Label.DEFAULT_LABEL_NAME) "Focus" else rawTag
        when {
            state.isRunning -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = "Focusing · $tag"
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    tile.subtitle = "Tap to pause"
                }
            }

            state == TimerState.PAUSED -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = "Paused · $tag"
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    tile.subtitle = "Tap to resume"
                }
            }

            else -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = "Start Focus"
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    tile.subtitle = "Foxio"
                }
            }
        }
        tile.updateTile()
    }
}
