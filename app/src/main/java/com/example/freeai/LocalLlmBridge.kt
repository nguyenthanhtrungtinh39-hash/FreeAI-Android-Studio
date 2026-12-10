package com.example.freeai

import dev.ffmpegkit.llama.Llama
import dev.ffmpegkit.llama.LlamaConfig
import dev.ffmpegkit.llama.LlamaModel
import kotlinx.coroutines.runBlocking

/**
 * Single-session, on-device GGUF inference bridge.
 * All callers must invoke this from a worker thread, never the Android UI thread.
 */
object LocalLlmBridge {
    @Volatile private var loadedModel: LlamaModel? = null

    @JvmStatic
    fun isLoaded(): Boolean = loadedModel != null

    @JvmStatic
    @Synchronized
    fun loadModel(path: String): String {
        releaseInternal()
        val cores = Runtime.getRuntime().availableProcessors()
        val threads = cores.coerceIn(2, 2)
        val model = runBlocking {
            Llama.loadModel(
                modelPath = path,
                config = LlamaConfig(
                    contextSize = 1024,
                    threads = threads,
                    gpuLayers = 0
                )
            )
        }
        loadedModel = model
        return Llama.getSystemInfo()
    }

    @JvmStatic
    @Synchronized
    fun generate(prompt: String): String = generateWithSystemPrompt(
        "Bạn là PyzAgent, trợ lý AI lập trình chạy hoàn toàn trên thiết bị. Trả lời bằng tiếng Việt khi người dùng dùng tiếng Việt. Không bịa việc đã làm. Với yêu cầu code, nêu rõ file, thay đổi và cách kiểm thử.",
        prompt
    )

    @JvmStatic
    @Synchronized
    fun generateWithSystemPrompt(systemPrompt: String, prompt: String): String =
        generateWithSystemPrompt(systemPrompt, prompt, 96)

    @JvmStatic
    @Synchronized
    fun generateWithSystemPrompt(
        systemPrompt: String,
        prompt: String,
        maxTokens: Int
    ): String {
        require(maxTokens in 16..512) { "maxTokens must be between 16 and 512" }
        val model = loadedModel ?: throw IllegalStateException("Chưa nạp model GGUF")
        if (!model.isLoaded) throw IllegalStateException("Model đã được giải phóng")
        return runBlocking {
            val result = Llama.complete(
                model = model,
                prompt = prompt,
                systemPrompt = systemPrompt,
                maxTokens = maxTokens
            )
            result.text.trim()
        }
    }

    @JvmStatic
    @Synchronized
    fun unload() {
        releaseInternal()
    }

    private fun releaseInternal() {
        val current = loadedModel
        if (current != null) {
            Llama.releaseModel(current)
            loadedModel = null
        }
    }
}
