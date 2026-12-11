package com.dubfa.ai

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

/** Minimal RIFF/WAVE PCM16 reader; converts mono/stereo input to 16 kHz mono float samples. */
object WavPcmReader {
    fun read16kMono(input: InputStream): FloatArray {
        val bytes = input.use { it.readBytes() }
        require(bytes.size >= 44 && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
            String(bytes, 8, 4, Charsets.US_ASCII) == "WAVE") { "فقط فایل WAV استاندارد پشتیبانی می‌شود." }
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var offset = 12
        var sampleRate = 0
        var channels = 0
        var bits = 0
        var format = 0
        var dataOffset = -1
        var dataSize = 0
        while (offset + 8 <= bytes.size) {
            val id = String(bytes, offset, 4, Charsets.US_ASCII)
            val size = b.getInt(offset + 4).coerceAtLeast(0)
            val start = offset + 8
            if (start + size > bytes.size) break
            when (id) {
                "fmt " -> {
                    format = b.getShort(start).toInt() and 0xffff
                    channels = b.getShort(start + 2).toInt() and 0xffff
                    sampleRate = b.getInt(start + 4)
                    bits = b.getShort(start + 14).toInt() and 0xffff
                }
                "data" -> { dataOffset = start; dataSize = size; break }
            }
            offset = start + size + (size and 1)
        }
        require(format == 1 && bits == 16 && channels in 1..2 && sampleRate in 8000..96000 && dataOffset >= 0) {
            "فرمت WAV باید PCM شانزده‌بیتی، تک‌کاناله یا دوکاناله باشد."
        }
        val frameCount = dataSize / (2 * channels)
        require(frameCount > 0) { "داده صوتی خالی است." }
        require(frameCount.toLong() <= sampleRate.toLong() * 180L) { "برای آزمایش روی گوشی، فایل WAV باید حداکثر ۳ دقیقه باشد." }
        val mono = FloatArray(frameCount)
        var p = dataOffset
        for (i in 0 until frameCount) {
            var sum = 0f
            repeat(channels) {
                sum += (b.getShort(p).toInt() / 32768f)
                p += 2
            }
            mono[i] = sum / channels
        }
        if (sampleRate == 16000) return mono
        val outCount = max(1, (frameCount.toLong() * 16000L / sampleRate).toInt())
        val out = FloatArray(outCount)
        for (i in out.indices) {
            val src = i.toDouble() * sampleRate / 16000.0
            val left = min(frameCount - 1, src.toInt())
            val right = min(frameCount - 1, left + 1)
            val frac = (src - left).toFloat()
            out[i] = mono[left] * (1f - frac) + mono[right] * frac
        }
        return out
    }
}
