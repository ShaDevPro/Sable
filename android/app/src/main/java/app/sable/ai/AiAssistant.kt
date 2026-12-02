package app.sable.ai

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.nio.charset.StandardCharsets

class AiAssistant {
    suspend fun listModels(
        provider: AiProvider,
        apiKey: String,
        customBaseUrl: String? = null,
    ): List<AiModel> = withContext(Dispatchers.IO) {
        if (provider.requiresApiKey) {
            require(apiKey.isNotBlank()) { "ai_key_required" }
        }
        val fetched = when (provider.protocol) {
            AiProtocol.GEMINI -> listGeminiModels(provider, apiKey, customBaseUrl)
            AiProtocol.ANTHROPIC -> listAnthropicModels(provider, apiKey, customBaseUrl)
            AiProtocol.OPENAI_COMPATIBLE -> parseCompatibleModels(
                request(provider, apiKey, "/models", customBaseUrl = customBaseUrl)
            )
        }

        fetched.distinctBy { it.id }
            .sortedWith(
                compareByDescending<AiModel> { it.isRecommended }
                    .thenBy { it.displayName.lowercase() }
            )
            .take(MAX_MODELS)
            .also { if (it.isEmpty()) throw AiProviderException("No text-generation models were returned by ${provider.displayName}.") }
    }

    suspend fun complete(
        provider: AiProvider,
        modelId: String,
        apiKey: String,
        prompt: AiPrompt,
        customBaseUrl: String? = null,
    ): String = withContext(Dispatchers.IO) {
        require(modelId.isNotBlank()) { "ai_model_required" }
        if (provider.requiresApiKey) {
            require(apiKey.isNotBlank()) { "ai_key_required" }
        }
        val response = when (provider.protocol) {
            AiProtocol.OPENAI_COMPATIBLE -> completeOpenAiCompatible(provider, modelId, apiKey, prompt, customBaseUrl)
            AiProtocol.GEMINI -> completeGemini(provider, modelId, apiKey, prompt, customBaseUrl)
            AiProtocol.ANTHROPIC -> completeAnthropic(provider, modelId, apiKey, prompt, customBaseUrl)
        }
        response.trim().takeIf(String::isNotBlank)
            ?: throw AiProviderException("The selected model returned an empty response.")
    }

    suspend fun completeStream(
        provider: AiProvider,
        modelId: String,
        apiKey: String,
        prompt: AiPrompt,
        customBaseUrl: String? = null,
        onChunk: (String) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        require(modelId.isNotBlank()) { "ai_model_required" }
        if (provider.requiresApiKey) {
            require(apiKey.isNotBlank()) { "ai_key_required" }
        }
        try {
            when (provider.protocol) {
                AiProtocol.OPENAI_COMPATIBLE -> streamOpenAiCompatible(provider, modelId, apiKey, prompt, customBaseUrl, onChunk)
                AiProtocol.GEMINI -> streamGemini(provider, modelId, apiKey, prompt, customBaseUrl, onChunk)
                AiProtocol.ANTHROPIC -> streamAnthropic(provider, modelId, apiKey, prompt, customBaseUrl, onChunk)
            }
        } catch (error: Exception) {
            // Fallback to non-streaming completion if streaming fails
            val fallback = complete(provider, modelId, apiKey, prompt, customBaseUrl)
            onChunk(fallback)
            fallback
        }
    }

    private fun listGeminiModels(provider: AiProvider, apiKey: String, customBaseUrl: String?): List<AiModel> {
        val models = mutableListOf<AiModel>()
        var pageToken: String? = null
        repeat(MAX_PAGES) {
            val path = buildString {
                append("/models?pageSize=100")
                pageToken?.let { append("&pageToken=").append(Uri.encode(it)) }
            }
            val response = request(provider, apiKey, path, customBaseUrl = customBaseUrl)
            val rows = response.optJSONArray("models") ?: JSONArray()
            for (index in 0 until rows.length()) {
                val model = rows.optJSONObject(index) ?: continue
                val methods = model.optJSONArray("supportedGenerationMethods") ?: JSONArray()
                if ((0 until methods.length()).none { methods.optString(it) == "generateContent" }) continue
                val id = model.optString("name").removePrefix("models/").takeIf(String::isNotBlank) ?: continue
                val displayName = model.optString("displayName").ifBlank { id }
                val isRec = id.contains("2.0-flash") || id.contains("1.5-flash")
                models += AiModel(id, displayName, isRecommended = isRec)
            }
            pageToken = response.optString("nextPageToken").takeIf(String::isNotBlank) ?: return models
        }
        return models
    }

    private fun listAnthropicModels(provider: AiProvider, apiKey: String, customBaseUrl: String?): List<AiModel> {
        val models = mutableListOf<AiModel>()
        var cursor: String? = null
        repeat(MAX_PAGES) {
            val path = buildString {
                append("/models?limit=1000")
                cursor?.let { append("&after_id=").append(Uri.encode(it)) }
            }
            val response = request(provider, apiKey, path, customBaseUrl = customBaseUrl)
            val rows = response.optJSONArray("data") ?: JSONArray()
            for (index in 0 until rows.length()) {
                val model = rows.optJSONObject(index) ?: continue
                val id = model.optString("id").takeIf(String::isNotBlank) ?: continue
                val isRec = id.contains("3-5-haiku") || id.contains("3-5-sonnet")
                models += AiModel(id, model.optString("display_name").ifBlank { id }, isRecommended = isRec)
            }
            if (!response.optBoolean("has_more")) return models
            cursor = response.optString("last_id").takeIf(String::isNotBlank) ?: return models
        }
        return models
    }

    private fun parseCompatibleModels(response: JSONObject): List<AiModel> {
        val rows = response.optJSONArray("data") ?: JSONArray()
        return buildList {
            for (index in 0 until rows.length()) {
                val model = rows.optJSONObject(index) ?: continue
                val id = model.optString("id").takeIf(String::isNotBlank) ?: continue
                if (isNonChatModel(id)) continue
                val modalities = model.optJSONObject("architecture")?.optJSONArray("output_modalities")
                if (modalities != null && (0 until modalities.length()).none { modalities.optString(it) == "text" }) continue
                val lower = id.lowercase()
                val isRec = lower.contains("4o-mini") || lower.contains("llama-3.3") || lower.contains("deepseek-chat") || lower.contains("flash")
                val displayName = model.optString("name").ifBlank { model.optString("display_name").ifBlank { id } }
                add(AiModel(id, displayName, isRecommended = isRec))
            }
        }
    }

    internal fun isNonChatModel(id: String): Boolean {
        val normalized = id.lowercase()
        return listOf(
            "embedding",
            "embed",
            "moderation",
            "rerank",
            "whisper",
            "text-to-speech",
            "transcription",
            "dall-e",
            "starcoder",
            "gliner",
            "detector",
            "nvclip",
            "calibration",
            "tts-",
            "tts_",
            "-audio",
            "audio-",
            "realtime",
            "davinci",
            "babbage",
            "curie",
            "-ada",
            "similarity",
            "guard",
            "reward",
            "search-",
        ).any(normalized::contains)
    }

    private fun completeOpenAiCompatible(
        provider: AiProvider,
        modelId: String,
        apiKey: String,
        prompt: AiPrompt,
        customBaseUrl: String?,
    ): String {
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", prompt.system))
            .put(JSONObject().put("role", "user").put("content", prompt.user))
        val body = JSONObject()
            .put("model", modelId)
            .put("messages", messages)
            .put("max_tokens", 600)
            .put("temperature", 0.5)
        val response = request(provider, apiKey, "/chat/completions", body = body, customBaseUrl = customBaseUrl)
        val choice = response.optJSONArray("choices")?.optJSONObject(0)
            ?: throw AiProviderException("The provider returned no completion choices.")
        return extractText(choice.optJSONObject("message")?.opt("content"))
    }

    private fun streamOpenAiCompatible(
        provider: AiProvider,
        modelId: String,
        apiKey: String,
        prompt: AiPrompt,
        customBaseUrl: String?,
        onChunk: (String) -> Unit,
    ): String {
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", prompt.system))
            .put(JSONObject().put("role", "user").put("content", prompt.user))
        val body = JSONObject()
            .put("model", modelId)
            .put("messages", messages)
            .put("max_tokens", 600)
            .put("temperature", 0.5)
            .put("stream", true)
        return streamSse(provider, apiKey, "/chat/completions", body, customBaseUrl) { data ->
            val json = JSONObject(data)
            val choices = json.optJSONArray("choices") ?: return@streamSse ""
            val first = choices.optJSONObject(0) ?: return@streamSse ""
            val delta = first.optJSONObject("delta")
            delta?.optString("content").orEmpty().ifBlank { first.optString("text") }
        }.also { if (it.isNotBlank()) onChunk(it) }
    }

    private fun completeGemini(
        provider: AiProvider,
        modelId: String,
        apiKey: String,
        prompt: AiPrompt,
        customBaseUrl: String?,
    ): String {
        val cleanModel = modelId.removePrefix("models/")
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt.system))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", prompt.user)))))
            .put("generationConfig", JSONObject().put("maxOutputTokens", 600).put("temperature", 0.4))
        val response = request(
            provider,
            apiKey,
            "/models/${Uri.encode(cleanModel)}:generateContent",
            body = body,
            customBaseUrl = customBaseUrl,
        )
        val parts = response.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?: throw AiProviderException("The provider returned no completion text.")
        return extractParts(parts)
    }

    private fun streamGemini(
        provider: AiProvider,
        modelId: String,
        apiKey: String,
        prompt: AiPrompt,
        customBaseUrl: String?,
        onChunk: (String) -> Unit,
    ): String {
        val cleanModel = modelId.removePrefix("models/")
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt.system))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", prompt.user)))))
            .put("generationConfig", JSONObject().put("maxOutputTokens", 600).put("temperature", 0.4))
        return streamSse(
            provider,
            apiKey,
            "/models/${Uri.encode(cleanModel)}:streamGenerateContent?alt=sse",
            body,
            customBaseUrl,
        ) { data ->
            val json = JSONObject(data)
            val candidates = json.optJSONArray("candidates") ?: return@streamSse ""
            val content = candidates.optJSONObject(0)?.optJSONObject("content")
            val parts = content?.optJSONArray("parts") ?: return@streamSse ""
            extractParts(parts)
        }.also { if (it.isNotBlank()) onChunk(it) }
    }

    private fun completeAnthropic(
        provider: AiProvider,
        modelId: String,
        apiKey: String,
        prompt: AiPrompt,
        customBaseUrl: String?,
    ): String {
        val body = JSONObject()
            .put("model", modelId)
            .put("max_tokens", 600)
            .put("system", prompt.system)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt.user)))
        val response = request(provider, apiKey, "/messages", body = body, customBaseUrl = customBaseUrl)
        return extractParts(response.optJSONArray("content") ?: JSONArray())
    }

    private fun streamAnthropic(
        provider: AiProvider,
        modelId: String,
        apiKey: String,
        prompt: AiPrompt,
        customBaseUrl: String?,
        onChunk: (String) -> Unit,
    ): String {
        val body = JSONObject()
            .put("model", modelId)
            .put("max_tokens", 600)
            .put("system", prompt.system)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt.user)))
            .put("stream", true)
        return streamSse(provider, apiKey, "/messages", body, customBaseUrl) { data ->
            val json = JSONObject(data)
            if (json.optString("type") == "content_block_delta") {
                json.optJSONObject("delta")?.optString("text").orEmpty()
            } else ""
        }.also { if (it.isNotBlank()) onChunk(it) }
    }

    private fun effectiveUrl(provider: AiProvider, path: String, customBaseUrl: String?): String {
        val base = customBaseUrl?.trim()?.removeSuffix("/").takeIf { !it.isNullOrBlank() } ?: provider.baseUrl
        if (base.isBlank()) {
            throw AiProviderException("Veuillez configurer l'URL de l'endpoint dans les réglages IA.")
        }
        return base + path
    }

    private fun request(
        provider: AiProvider,
        apiKey: String,
        path: String,
        body: JSONObject? = null,
        customBaseUrl: String? = null,
    ): JSONObject {
        val targetUrl = effectiveUrl(provider, path, customBaseUrl)
        val connection = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = if (body == null) "GET" else "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = if (body == null) MODEL_READ_TIMEOUT_MS else COMPLETION_READ_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            if (apiKey.isNotBlank()) {
                when (provider.protocol) {
                    AiProtocol.OPENAI_COMPATIBLE -> setRequestProperty("Authorization", "Bearer $apiKey")
                    AiProtocol.GEMINI -> setRequestProperty("x-goog-api-key", apiKey)
                    AiProtocol.ANTHROPIC -> {
                        setRequestProperty("x-api-key", apiKey)
                        setRequestProperty("anthropic-version", ANTHROPIC_VERSION)
                    }
                }
            }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        }
        try {
            if (body != null) {
                connection.outputStream.use { stream ->
                    stream.write(body.toString().toByteArray(StandardCharsets.UTF_8))
                }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseBody = stream?.use(::readBounded).orEmpty()
            if (status !in 200..299) {
                throw AiProviderException(formatProviderError(status, extractProviderErrorDetail(responseBody)))
            }
            return try {
                JSONObject(responseBody)
            } catch (error: Exception) {
                throw AiProviderException("The provider returned an invalid response.", error)
            }
        } catch (error: SocketTimeoutException) {
            throw AiTimeoutException(error)
        } finally {
            connection.disconnect()
        }
    }

    private fun streamSse(
        provider: AiProvider,
        apiKey: String,
        path: String,
        body: JSONObject,
        customBaseUrl: String?,
        parser: (String) -> String,
    ): String {
        val targetUrl = effectiveUrl(provider, path, customBaseUrl)
        val connection = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = COMPLETION_READ_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("Accept", "text/event-stream, application/json")
            if (apiKey.isNotBlank()) {
                when (provider.protocol) {
                    AiProtocol.OPENAI_COMPATIBLE -> setRequestProperty("Authorization", "Bearer $apiKey")
                    AiProtocol.GEMINI -> setRequestProperty("x-goog-api-key", apiKey)
                    AiProtocol.ANTHROPIC -> {
                        setRequestProperty("x-api-key", apiKey)
                        setRequestProperty("anthropic-version", ANTHROPIC_VERSION)
                    }
                }
            }
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
        try {
            connection.outputStream.use { stream ->
                stream.write(body.toString().toByteArray(StandardCharsets.UTF_8))
            }
            val status = connection.responseCode
            if (status !in 200..299) {
                val errBody = connection.errorStream?.use(::readBounded).orEmpty()
                throw AiProviderException(formatProviderError(status, extractProviderErrorDetail(errBody)))
            }
            val reader = connection.inputStream.bufferedReader(StandardCharsets.UTF_8)
            val fullResult = StringBuilder()
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                val current = line?.trim().orEmpty()
                if (current.startsWith("data:")) {
                    val payload = current.removePrefix("data:").trim()
                    if (payload == "[DONE]") break
                    if (payload.isBlank()) continue
                    val textChunk = runCatching { parser(payload) }.getOrDefault("")
                    if (textChunk.isNotEmpty()) {
                        fullResult.append(textChunk)
                    }
                }
            }
            return fullResult.toString().trim()
        } catch (error: SocketTimeoutException) {
            throw AiTimeoutException(error)
        } finally {
            connection.disconnect()
        }
    }

    private fun readBounded(input: java.io.InputStream): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8_192)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > MAX_RESPONSE_BYTES) throw IOException("The provider response was too large.")
            output.write(buffer, 0, count)
        }
        return output.toString(StandardCharsets.UTF_8.name())
    }

    private fun extractText(value: Any?): String = when (value) {
        is String -> value
        is JSONArray -> extractParts(value)
        else -> ""
    }

    private fun extractParts(parts: JSONArray): String = buildString {
        for (index in 0 until parts.length()) {
            val text = parts.optJSONObject(index)?.optString("text").orEmpty()
            if (text.isNotBlank()) {
                if (isNotEmpty()) append('\n')
                append(text)
            }
        }
    }

    companion object {
        private const val ANTHROPIC_VERSION = "2023-06-01"
        private const val CONNECT_TIMEOUT_MS = 30_000
        private const val MODEL_READ_TIMEOUT_MS = 90_000
        private const val COMPLETION_READ_TIMEOUT_MS = 120_000
        private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
        private const val MAX_MODELS = 500
        private const val MAX_PAGES = 10
    }
}

private fun extractProviderErrorDetail(body: String): String? = runCatching {
    val response = JSONObject(body)
    val error = response.opt("error")
    val errorMessage = when (error) {
        null -> ""
        is JSONObject -> error.optString("message")
        is String -> error
        else -> ""
    }
    errorMessage.ifBlank {
        response.optString("message")
            .ifBlank { response.optString("detail") }
            .ifBlank { response.optString("title") }
    }
}.getOrNull()

internal fun formatProviderError(status: Int, detail: String?): String {
    val safeDetail = detail.orEmpty().take(240)
    return if (safeDetail.isBlank()) {
        "Provider request failed (HTTP $status)."
    } else {
        "Provider request failed (HTTP $status): $safeDetail"
    }
}

class AiProviderException(message: String, cause: Throwable? = null) : IOException(message, cause)

class AiTimeoutException(cause: Throwable) : IOException(cause)
