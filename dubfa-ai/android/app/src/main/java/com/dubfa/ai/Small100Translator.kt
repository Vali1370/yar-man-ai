package com.dubfa.ai

import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.FloatBuffer
import java.nio.LongBuffer

/**
 * SMaLL-100 int8 ONNX translator adapter.
 *
 * The four model files are intentionally not bundled in the base APK:
 * encoder_model.onnx, decoder_model_merged.onnx, tokenizer.json and
 * lang_tokens.json. Install/verify them separately before constructing this class.
 *
 * This adapter is an integration step, not yet handset-validated. Keep only one
 * large inference model loaded at a time on 6 GB devices.
 */
class Small100Translator(
    encoderFile: File,
    decoderFile: File,
    tokenizerFile: File,
    private val languageTokenIds: Map<String, Long>
) : Closeable {
    private val env = OrtEnvironment.getEnvironment()
    private val encoder: OrtSession
    private val decoder: OrtSession
    private val tokenizer: HuggingFaceTokenizer

    private val layers = 3
    private val heads = 16L
    private val headDim = 64L
    private val eos = 2L
    private val decoderStart = 2L
    private var closed = false

    init {
        require(encoderFile.isFile && decoderFile.isFile && tokenizerFile.isFile) {
            "فایل‌های مدل ترجمه نصب نشده‌اند."
        }
        encoder = env.createSession(encoderFile.absolutePath)
        decoder = env.createSession(decoderFile.absolutePath)
        tokenizer = HuggingFaceTokenizer.newInstance(FileInputStream(tokenizerFile), null)
    }

    @Synchronized
    fun translate(text: String, targetLanguage: String = "fa", maxTokens: Int = 128): String {
        check(!closed) { "موتور ترجمه بسته شده است." }
        require(text.isNotBlank()) { "متن ورودی خالی است." }
        require(maxTokens in 1..256) { "حداکثر طول خروجی نامعتبر است." }
        val targetId = languageTokenIds[targetLanguage]
            ?: error("زبان مقصد در مدل پشتیبانی نشده است: $targetLanguage")

        val encoded = tokenizer.encode(text).ids
        require(encoded.isNotEmpty()) { "توکنایزر متن ورودی را نخواند." }
        val inputIds = LongArray(encoded.size + 1)
        inputIds[0] = targetId
        encoded.copyInto(inputIds, destinationOffset = 1)
        val attentionMask = LongArray(inputIds.size) { 1L }

        var encoderResult: OrtSession.Result? = null
        var firstDecoderResult: OrtSession.Result? = null
        var previousDecoderResult: OrtSession.Result? = null
        val temporaryInputs = ArrayList<OnnxTensor>()
        try {
            val idsTensor = long2d(inputIds)
            val maskTensor = long2d(attentionMask)
            temporaryInputs += idsTensor
            temporaryInputs += maskTensor

            encoderResult = encoder.run(
                mapOf("input_ids" to idsTensor, "attention_mask" to maskTensor)
            )
            val encoderHidden = encoderResult!![0] as OnnxTensor

            var past = emptyPast()
            temporaryInputs += past.values
            val outputIds = ArrayList<Long>()
            var current = decoderStart
            var useCache = false

            for (step in 0 until maxTokens) {
                val feeds = HashMap<String, OnnxTensor>()
                feeds["encoder_attention_mask"] = maskTensor
                feeds["input_ids"] = long2d(longArrayOf(current)).also { temporaryInputs += it }
                feeds["encoder_hidden_states"] = encoderHidden
                feeds["use_cache_branch"] = OnnxTensor.createTensor(
                    env,
                    ByteBuffer.wrap(byteArrayOf(if (useCache) 1 else 0)),
                    longArrayOf(1),
                    ai.onnxruntime.OnnxJavaType.BOOL
                ).also { temporaryInputs += it }
                feeds.putAll(past)

                val result = decoder.run(feeds)
                // Keep the first result alive because its encoder KV cache is reused
                // unchanged. Only the decoder KV cache rolls forward each token.
                if (firstDecoderResult == null) firstDecoderResult = result
                previousDecoderResult?.let { old ->
                    if (old !== firstDecoderResult) old.close()
                }
                previousDecoderResult = result
                val logits = result[0] as OnnxTensor
                val next = argmaxLast(logits.floatBuffer, logits.info.shape)
                if (next == eos) break
                outputIds += next

                val nextPast = HashMap<String, OnnxTensor>()
                val outputNames = decoder.outputNames.toList()
                for (layer in 0 until layers) {
                    for (kv in listOf("key", "value")) {
                        val decoderName = "present.$layer.decoder.$kv"
                        val encoderName = "present.$layer.encoder.$kv"
                        nextPast["past_key_values.$layer.decoder.$kv"] =
                            result[outputNames.indexOf(decoderName)] as OnnxTensor
                        val encoderCache = firstDecoderResult
                            ?: throw IllegalStateException("حافظهٔ encoder مدل ساخته نشد.")
                        nextPast["past_key_values.$layer.encoder.$kv"] =
                            encoderCache[outputNames.indexOf(encoderName)] as OnnxTensor
                    }
                }
                past = nextPast
                current = next
                useCache = true
            }
            return tokenizer.decode(outputIds.toLongArray(), true).trim()
        } finally {
            runCatching { previousDecoderResult?.close() }
            if (firstDecoderResult !== previousDecoderResult) {
                runCatching { firstDecoderResult?.close() }
            }
            runCatching { encoderResult?.close() }
            temporaryInputs.asReversed().forEach { runCatching { it.close() } }
        }
    }

    private fun long2d(values: LongArray): OnnxTensor =
        OnnxTensor.createTensor(
            env,
            LongBuffer.wrap(values),
            longArrayOf(1, values.size.toLong())
        )

    private fun emptyPast(): Map<String, OnnxTensor> {
        val result = HashMap<String, OnnxTensor>()
        for (layer in 0 until layers) {
            for (kind in listOf("decoder", "encoder")) {
                for (kv in listOf("key", "value")) {
                    result["past_key_values.$layer.$kind.$kv"] = OnnxTensor.createTensor(
                        env,
                        FloatBuffer.allocate(0),
                        longArrayOf(1, heads, 0, headDim)
                    )
                }
            }
        }
        return result
    }

    private fun argmaxLast(buffer: FloatBuffer, shape: LongArray): Long {
        val vocab = shape.last().toInt()
        val start = (shape[shape.size - 2].toInt() - 1) * vocab
        var bestIndex = 0
        var bestValue = buffer.get(start)
        for (index in 1 until vocab) {
            val value = buffer.get(start + index)
            if (value > bestValue) {
                bestValue = value
                bestIndex = index
            }
        }
        return bestIndex.toLong()
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        runCatching { tokenizer.close() }
        runCatching { encoder.close() }
        runCatching { decoder.close() }
    }
}
