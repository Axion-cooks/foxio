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
package com.foxio.focus.share

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import com.apps.adrcotfas.goodtime.data.foxio.FoxioAppearanceSettings
import com.apps.adrcotfas.goodtime.platform.StudySharePayload
import com.apps.adrcotfas.goodtime.stats.formatMinutesCompact
import com.apps.adrcotfas.goodtime.ui.FoxioThemeResolver
import java.io.File
import java.io.FileOutputStream

object StudyCardSharer {
    private const val WIDTH = 1080
    private const val HEIGHT = 1350

    fun share(
        context: Context,
        payload: StudySharePayload,
        appearance: FoxioAppearanceSettings,
    ) {
        val isSysDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val palette = FoxioThemeResolver.resolvePalette(appearance.background, isSysDark)
        val bitmap = renderCard(payload, palette)

        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "foxio-study-card.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val intent =
            Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Foxio (${payload.rangeLabel}): ${formatMinutesCompact(payload.focusedMinutes)} focused · ${payload.blockedCount} distractions shielded",
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        val chooser = Intent.createChooser(intent, "Share Study Card").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    private fun renderCard(
        payload: StudySharePayload,
        palette: com.apps.adrcotfas.goodtime.ui.FoxioPalette,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.background.toArgb() }
        val surfacePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.surface.toArgb() }
        val elevatedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.surfaceElevated.toArgb() }
        val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.foreground.toArgb() }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.muted.toArgb() }
        val wastedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accentWasted.toArgb() }
        val breakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accentBreak.toArgb() }

        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), bgPaint)

        val pad = 76f
        // Header
        fgPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        fgPaint.textSize = 54f
        canvas.drawText("Foxio", pad, 140f, fgPaint)

        mutedPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        mutedPaint.textSize = 34f
        mutedPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(payload.rangeLabel.uppercase(), WIDTH - pad, 134f, mutedPaint)
        mutedPaint.textAlign = Paint.Align.LEFT

        // Hero Card
        val heroRect = RectF(pad, 210f, WIDTH - pad, 620f)
        canvas.drawRoundRect(heroRect, 42f, 42f, surfacePaint)

        mutedPaint.textSize = 32f
        canvas.drawText("FOCUSED", pad + 56f, 300f, mutedPaint)
        fgPaint.textSize = 112f
        canvas.drawText(formatMinutesCompact(payload.focusedMinutes), pad + 56f, 422f, fgPaint)

        mutedPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("WASTED", WIDTH - pad - 56f, 300f, mutedPaint)
        wastedPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        wastedPaint.textSize = 68f
        wastedPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(formatMinutesCompact(payload.wastedMinutes), WIDTH - pad - 56f, 412f, wastedPaint)
        mutedPaint.textAlign = Paint.Align.LEFT
        wastedPaint.textAlign = Paint.Align.LEFT

        // Ratio bar
        val total = (payload.focusedMinutes + payload.wastedMinutes).coerceAtLeast(1)
        val focusRatio = (payload.focusedMinutes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        val barLeft = pad + 56f
        val barRight = WIDTH - pad - 56f
        val barW = barRight - barLeft
        val barRect = RectF(barLeft, 480f, barRight, 504f)
        canvas.drawRoundRect(barRect, 12f, 12f, elevatedPaint)
        if (payload.focusedMinutes + payload.wastedMinutes > 0) {
            if (focusRatio > 0f) {
                canvas.drawRoundRect(RectF(barLeft, 480f, barLeft + barW * focusRatio, 504f), 12f, 12f, fgPaint)
            }
            if (focusRatio < 1f) {
                canvas.drawRoundRect(RectF(barLeft + barW * focusRatio + 8f, 480f, barRight, 504f), 12f, 12f, wastedPaint)
            }
        }

        // Bottom metrics inside Hero
        breakPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        breakPaint.textSize = 32f
        canvas.drawText("${payload.goalPercent}% Goal  ·  ${payload.streakDays}d Streak  ·  ${payload.blockedCount} Shielded", pad + 56f, 570f, mutedPaint)

        // Subjects section
        val subjRect = RectF(pad, 670f, WIDTH - pad, 1140f)
        canvas.drawRoundRect(subjRect, 42f, 42f, surfacePaint)
        fgPaint.textSize = 40f
        canvas.drawText("Studied by Subject", pad + 56f, 754f, fgPaint)

        val subjectColors = intArrayOf(0xFF3B82F6.toInt(), 0xFF10B981.toInt(), 0xFFF59E0B.toInt(), 0xFF06B6D4.toInt())
        val topSubjects = payload.topSubjects.take(4)
        if (topSubjects.isEmpty()) {
            mutedPaint.textSize = 34f
            canvas.drawText("Start your first session in Foxio.", pad + 56f, 845f, mutedPaint)
        } else {
            val maxMin = topSubjects.maxOf { it.second }.coerceAtLeast(1)
            topSubjects.forEachIndexed { idx, (name, mins) ->
                val yBase = 838f + idx * 78f
                fgPaint.textSize = 34f
                fgPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                canvas.drawText(name.take(22), pad + 56f, yBase, fgPaint)
                mutedPaint.textAlign = Paint.Align.RIGHT
                mutedPaint.textSize = 32f
                canvas.drawText(formatMinutesCompact(mins), WIDTH - pad - 56f, yBase, mutedPaint)
                mutedPaint.textAlign = Paint.Align.LEFT

                val sBarW = WIDTH - 2 * (pad + 56f)
                val fillW = (mins.toFloat() / maxMin.toFloat()).coerceIn(0.04f, 1f) * sBarW
                canvas.drawRoundRect(RectF(pad + 56f, yBase + 16f, pad + 56f + sBarW, yBase + 30f), 7f, 7f, elevatedPaint)
                val colorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = subjectColors[idx % subjectColors.size] }
                canvas.drawRoundRect(RectF(pad + 56f, yBase + 16f, pad + 56f + fillW, yBase + 30f), 7f, 7f, colorPaint)
            }
        }

        // Footer
        mutedPaint.textSize = 28f
        mutedPaint.textAlign = Paint.Align.CENTER
        canvas.drawText("Focus deeper · Block distractions · 100% free & offline", WIDTH / 2f, 1255f, mutedPaint)
        return bmp
    }
}
