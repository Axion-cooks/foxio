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
package com.apps.adrcotfas.goodtime.block

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apps.adrcotfas.goodtime.data.foxio.FoxioBlockerSettings
import com.apps.adrcotfas.goodtime.platform.InstalledAppInfo
import com.apps.adrcotfas.goodtime.ui.FoxioAppIcon
import com.apps.adrcotfas.goodtime.ui.LocalFoxioPalette
import kotlinx.coroutines.delay

@Composable
fun FrictionCooldownDialog(
    title: String,
    message: String,
    confirmLabel: String,
    cooldownSeconds: Int = 15,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val palette = LocalFoxioPalette.current
    var remaining by remember { mutableIntStateOf(cooldownSeconds) }
    LaunchedEffect(Unit) {
        while (remaining > 0) {
            delay(1_000L)
            remaining--
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        titleContentColor = palette.foreground,
        textContentColor = palette.foreground,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(message, fontSize = 13.5.sp, color = palette.muted)
                Text(
                    text = if (remaining > 0) "Pause for ${remaining}s before confirming..." else "Ready when you are.",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (remaining > 0) palette.accentWasted else palette.accentBreak,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = remaining == 0,
                colors =
                ButtonDefaults.buttonColors(
                    containerColor = palette.foreground,
                    contentColor = palette.background,
                ),
            ) {
                Text(if (remaining > 0) "${remaining}s" else confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Stay focused") }
        },
    )
}

@Composable
fun AppDailyBudgetDialog(
    apps: List<InstalledAppInfo>,
    budgets: Map<String, Int>,
    onSetBudget: (String, Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalFoxioPalette.current
    val options = listOf<Int?>(null, 15, 30, 45, 60, 90)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        titleContentColor = palette.foreground,
        textContentColor = palette.foreground,
        title = { Text("Daily App Budgets") },
        text = {
            Column {
                Text(
                    "Auto-lock apps once their daily time cap is reached (requires Usage Access).",
                    fontSize = 12.sp,
                    color = palette.muted,
                )
                Spacer(Modifier.height(10.dp))
                LazyColumn(modifier = Modifier.height(340.dp)) {
                    items(apps.size) { index ->
                        val app = apps[index]
                        val current = budgets[app.packageName]
                        val nextIdx = (options.indexOf(current) + 1) % options.size
                        Row(
                            modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable { onSetBudget(app.packageName, options[nextIdx]) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            FoxioAppIcon(
                                packageName = app.packageName,
                                contentDescription = app.appName,
                                modifier = Modifier.size(28.dp),
                            )
                            Text(
                                text = app.appName,
                                fontSize = 13.5.sp,
                                color = palette.foreground,
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = current?.let { "${it}m/day" } ?: "No limit",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (current != null) palette.accentWasted else palette.muted,
                                modifier =
                                Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.surface)
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}

@Composable
fun ScheduleWindowDialog(
    settings: FoxioBlockerSettings,
    onSave: (startMin: Int, endMin: Int, days: Set<Int>) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalFoxioPalette.current
    var startHour by remember { mutableIntStateOf(settings.scheduleStartMinuteOfDay / 60) }
    var endHour by remember { mutableIntStateOf(settings.scheduleEndMinuteOfDay / 60) }
    var days by remember { mutableStateOf(settings.scheduleDaysOfWeek) }
    val dayLabels = listOf(1 to "M", 2 to "T", 3 to "W", 4 to "T", 5 to "F", 6 to "S", 7 to "S")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        titleContentColor = palette.foreground,
        textContentColor = palette.foreground,
        title = { Text("Focus Schedule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    "Distracting apps & tamper guard stay locked automatically during this window.",
                    fontSize = 12.5.sp,
                    color = palette.muted,
                )
                HourStepperRow(
                    label = "Start time",
                    hour = startHour,
                    onDec = { startHour = (startHour + 23) % 24 },
                    onInc = { startHour = (startHour + 1) % 24 },
                )
                HourStepperRow(
                    label = "End time",
                    hour = endHour,
                    onDec = { endHour = (endHour + 23) % 24 },
                    onInc = { endHour = (endHour + 1) % 24 },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    dayLabels.forEach { (iso, label) ->
                        val selected = iso in days
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) palette.background else palette.muted,
                            modifier =
                            Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(if (selected) palette.foreground else palette.surface)
                                .clickable {
                                    days = if (selected) days - iso else days + iso
                                }
                                .padding(top = 7.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(startHour * 60, endHour * 60, days) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun HourStepperRow(
    label: String,
    hour: Int,
    onDec: () -> Unit,
    onInc: () -> Unit,
) {
    val palette = LocalFoxioPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 14.sp, color = palette.foreground)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "−",
                fontSize = 18.sp,
                color = palette.foreground,
                modifier =
                Modifier
                    .clip(CircleShape)
                    .background(palette.surface)
                    .clickable(onClick = onDec)
                    .padding(horizontal = 12.dp, vertical = 2.dp),
            )
            Text(
                text = "${hour.toString().padStart(2, '0')}:00",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.foreground,
            )
            Text(
                text = "+",
                fontSize = 18.sp,
                color = palette.foreground,
                modifier =
                Modifier
                    .clip(CircleShape)
                    .background(palette.surface)
                    .clickable(onClick = onInc)
                    .padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }
    }
}

fun formatScheduleSummary(
    startMin: Int,
    endMin: Int,
    daysCount: Int,
): String {
    val sh = (startMin / 60).toString().padStart(2, '0')
    val sm = (startMin % 60).toString().padStart(2, '0')
    val eh = (endMin / 60).toString().padStart(2, '0')
    val em = (endMin % 60).toString().padStart(2, '0')
    return "$sh:$sm–$eh:$em · $daysCount days/wk"
}
