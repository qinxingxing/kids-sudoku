package com.example.kidssudoku.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * 纯本地合成的柔和儿童向音效（零外部音频文件、零第三方依赖）
 */
class SoundEffects {

    private val executor = Executors.newSingleThreadExecutor()
    private val sampleRate = 44100

    private val tapBuffer by lazy { synthesizeTone(freqStart = 660.0, freqEnd = 620.0, durationMs = 36, volume = 0.22) }
    private val inputBuffer by lazy { synthesizeTone(freqStart = 784.0, freqEnd = 988.0, durationMs = 58, volume = 0.28) }
    private val noteBuffer by lazy { synthesizeTone(freqStart = 1175.0, freqEnd = 1175.0, durationMs = 28, volume = 0.16) }
    private val eraseBuffer by lazy { synthesizeTone(freqStart = 523.0, freqEnd = 392.0, durationMs = 50, volume = 0.22) }
    private val hintBuffer by lazy { synthesizeArpeggio(listOf(523.25, 659.25, 783.99), noteMs = 65, volume = 0.26) }
    private val victoryBuffer by lazy { synthesizeArpeggio(listOf(523.25, 659.25, 783.99, 1046.50), noteMs = 90, volume = 0.30) }

    @Volatile
    var enabled: Boolean = true

    fun playTap() = play(tapBuffer)

    fun playInput() = play(inputBuffer)

    fun playNote() = play(noteBuffer)

    fun playErase() = play(eraseBuffer)

    fun playHint() = play(hintBuffer)

    fun playVictory() = play(victoryBuffer)

    private fun play(pcmData: ShortArray) {
        if (!enabled || executor.isShutdown) return
        executor.execute {
            var track: AudioTrack? = null
            try {
                val byteCount = pcmData.size * 2
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(byteCount)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(pcmData, 0, pcmData.size)
                track.play()
                val durationMs = (pcmData.size * 1000L) / sampleRate
                Thread.sleep(durationMs + 25L)
            } catch (_: Throwable) {
                // 音频设备异常时静默降级，绝不影响主流程
            } finally {
                try {
                    track?.stop()
                } catch (_: Throwable) {
                }
                try {
                    track?.release()
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun synthesizeTone(
        freqStart: Double,
        freqEnd: Double,
        durationMs: Int,
        volume: Double
    ): ShortArray {
        val count = (sampleRate * durationMs) / 1000
        val out = ShortArray(count)
        var phase = 0.0
        val fadeSamples = (sampleRate * 5) / 1000 // 5ms 平滑起音，避免爆音

        for (i in 0 until count) {
            val t = i.toDouble() / count
            val freq = freqStart + (freqEnd - freqStart) * t
            phase += 2.0 * PI * freq / sampleRate

            val attack = if (i < fadeSamples) i.toDouble() / fadeSamples else 1.0
            val decay = exp(-5.0 * t)
            val sample = (sin(phase) * 0.85 + sin(phase * 2.0) * 0.15) * attack * decay * volume
            out[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun synthesizeArpeggio(
        freqs: List<Double>,
        noteMs: Int,
        volume: Double
    ): ShortArray {
        val noteSamples = (sampleRate * noteMs) / 1000
        val total = noteSamples * freqs.size
        val out = ShortArray(total)
        val fadeSamples = (sampleRate * 5) / 1000

        freqs.forEachIndexed { noteIdx, freq ->
            val offset = noteIdx * noteSamples
            for (i in 0 until noteSamples) {
                val t = i.toDouble() / noteSamples
                val angle = 2.0 * PI * freq * i / sampleRate
                val attack = if (i < fadeSamples) i.toDouble() / fadeSamples else 1.0
                val decay = exp(-3.6 * t)
                val sample = (sin(angle) * 0.85 + sin(angle * 2.0) * 0.15) * attack * decay * volume
                out[offset + i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }
        return out
    }

    fun release() {
        executor.shutdownNow()
    }
}
