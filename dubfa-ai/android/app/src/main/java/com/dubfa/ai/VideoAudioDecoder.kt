package com.dubfa.ai

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

/** Decodes the selected video's audio track locally and resamples it to 16 kHz mono. */
object VideoAudioDecoder {
    fun decode16kMono(context: Context, uri: Uri, maxSeconds: Int = 180): FloatArray {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var track = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) { track = i; format = f; break }
            }
            require(track >= 0 && format != null) { "در ویدئو مسیر صوتی پیدا نشد." }
            val sourceFormat = format!!
            val mime = sourceFormat.getString(MediaFormat.KEY_MIME)!!
            extractor.selectTrack(track)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(sourceFormat, null, null, 0)
            codec.start()

            val pcm = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var decodedBytes = 0L
            while (!outputDone) {
                if (!inputDone) {
                    val inputIndex = codec.dequeueInputBuffer(10000)
                    if (inputIndex >= 0) {
                        val input = codec.getInputBuffer(inputIndex)!!
                        input.clear()
                        val size = extractor.readSampleData(input, 0)
                        val pts = extractor.sampleTime
                        if (size < 0 || (pts >= 0 && pts > maxSeconds * 1_000_000L)) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, size, pts, extractor.sampleFlags)
                            extractor.advance()
                        }
                    }
                }
                val outputIndex = codec.dequeueOutputBuffer(info, 10000)
                if (outputIndex >= 0) {
                    if (info.size > 0) {
                        val output = codec.getOutputBuffer(outputIndex)!!
                        output.position(info.offset)
                        output.limit(info.offset + info.size)
                        val chunk = ByteArray(info.size)
                        output.get(chunk)
                        pcm.write(chunk)
                        decodedBytes += info.size
                    }
                    outputDone = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    codec.releaseOutputBuffer(outputIndex, false)
                    require(decodedBytes <= 64L * 1024L * 1024L) { "فایل صوتی برای آزمایش اولیه بیش از حد بزرگ است." }
                } else if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    // The decoder output format is queried after draining below.
                }
            }
            val outFormat = codec.outputFormat
            val sampleRate = outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val encoding = if (outFormat.containsKey(MediaFormat.KEY_PCM_ENCODING))
                outFormat.getInteger(MediaFormat.KEY_PCM_ENCODING) else android.media.AudioFormat.ENCODING_PCM_16BIT
            require(sampleRate in 8000..96000 && channels in 1..2) { "فرمت خروجی صوت پشتیبانی نمی‌شود." }
            val bytes = pcm.toByteArray()
            val frameBytes = when (encoding) {
                android.media.AudioFormat.ENCODING_PCM_FLOAT -> 4
                android.media.AudioFormat.ENCODING_PCM_16BIT -> 2
                else -> throw IllegalArgumentException("فقط PCM 16-bit/float پشتیبانی می‌شود.")
            }
            val frameCount = bytes.size / (frameBytes * channels)
            require(frameCount > 0) { "داده صوتی ویدئو خالی است." }
            val mono = FloatArray(frameCount)
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until frameCount) {
                var sum = 0f
                repeat(channels) {
                    sum += if (encoding == android.media.AudioFormat.ENCODING_PCM_FLOAT)
                        buffer.getFloat() else buffer.getShort() / 32768f
                }
                mono[i] = sum / channels
            }
            if (sampleRate == 16000) return mono
            val outCount = max(1, (frameCount.toLong() * 16000L / sampleRate).toInt())
            val result = FloatArray(outCount)
            for (i in result.indices) {
                val src = i.toDouble() * sampleRate / 16000.0
                val left = min(frameCount - 1, src.toInt())
                val right = min(frameCount - 1, left + 1)
                val frac = (src - left).toFloat()
                result[i] = mono[left] * (1f - frac) + mono[right] * frac
            }
            return result
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            extractor.release()
        }
    }
}
