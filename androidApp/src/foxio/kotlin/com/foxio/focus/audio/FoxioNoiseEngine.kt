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
package com.foxio.focus.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.apps.adrcotfas.goodtime.platform.FocusNoiseMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zero-asset procedural focus soundscape synthesizer (Brown / Pink / White noise).
 * Streams 16-bit mono PCM directly via AudioTrack so the APK adds 0 KB of audio files.
 */
class FoxioNoiseEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playbackJob: Job? = null

    @Volatile
    var currentMode: FocusNoiseMode = FocusNoiseMode.OFF
        private set

    fun setMode(mode: FocusNoiseMode) {
        if (mode == currentMode && (mode == FocusNoiseMode.OFF || playbackJob?.isActive == true)) return
        stop()
        currentMode = mode
        if (mode == FocusNoiseMode.OFF) return
        playbackJob =
            scope.launch {
                streamNoise(mode)
            }
    }

    fun stop() {
        currentMode = FocusNoiseMode.OFF
        playbackJob?.cancel()
        playbackJob = null
    }

    private fun streamNoise(mode: FocusNoiseMode) {
        val sampleRate = 22_050
        val minBuf = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val bufferSamples = maxOf(minBuf / 2, 2048)
        val track =
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                ).setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                ).setBufferSizeInBytes(bufferSamples * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

        val buffer = ShortArray(bufferSamples)
        val rng = Random.Default
        var brownLast = 0.0
        var b0 = 0.0
        var b1 = 0.0
        var b2 = 0.0
        var b3 = 0.0
        var b4 = 0.0
        var b5 = 0.0
        var b6 = 0.0
        var fadeSamples = 0
        val fadeTotal = sampleRate / 2

        try {
            track.play()
            while (scope.isActive && currentMode == mode) {
                for (i in 0 until bufferSamples) {
                    val white = rng.nextDouble() * 2.0 - 1.0
                    val sample =
                        when (mode) {
                            FocusNoiseMode.BROWN -> {
                                brownLast = (brownLast + 0.02 * white) / 1.02
                                (brownLast * 2.4).coerceIn(-0.95, 0.95)
                            }

                            FocusNoiseMode.PINK -> {
                                b0 = 0.99886 * b0 + white * 0.0555179
                                b1 = 0.99332 * b1 + white * 0.0750759
                                b2 = 0.96900 * b2 + white * 0.1538520
                                b3 = 0.86650 * b3 + white * 0.3104856
                                b4 = 0.55000 * b4 + white * 0.5329522
                                b5 = -0.7616 * b5 - white * 0.0168980
                                val pink = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362) * 0.09
                                b6 = white * 0.115926
                                pink.coerceIn(-0.95, 0.95)
                            }

                            FocusNoiseMode.WHITE -> white * 0.22

                            FocusNoiseMode.OFF -> 0.0
                        }
                    val env =
                        if (fadeSamples < fadeTotal) {
                            fadeSamples++
                            sin((fadeSamples.toDouble() / fadeTotal.toDouble()) * (PI / 2.0))
                        } else {
                            1.0
                        }
                    buffer[i] = (sample * env * VOLUME_GAIN * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                track.write(buffer, 0, bufferSamples)
            }
        } finally {
            runCatching {
                track.pause()
                track.flush()
                track.release()
            }
        }
    }

    companion object {
        private const val VOLUME_GAIN = 0.55
    }
}
