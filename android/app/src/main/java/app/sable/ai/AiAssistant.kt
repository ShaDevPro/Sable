package app.sable.ai

import app.sable.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

class AiAssistant {
    suspend fun complete(prompt: AiPrompt): String = withContext(Dispatchers.IO) {
        val baseUrl = BuildConfig.CALLER_ID_API_BASE_URL.trimEnd('/')
        if (!baseUrl.startsWith("https://")) {
            throw AiProviderException("ai_backend_not_configured")
        }

        val connection = (URL("$baseUrl/api/ai/chat").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }

        try {
            val requestBody = JSONObject()
                .put("system", prompt.system)
                .put("user", prompt.user)
                .toString()
            connection.outputStream.use { it.write(requestBody.toByteArray(Charsets.UTF_8)) }

            val status = connection.responseCode
            val responseBody = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()
            val response = try {
                JSONObject(responseBody)
            } catch (error: Exception) {
                throw AiProviderException("ai_invalid_response", error)
            }

            if (status !in 200..299) {
                val code = response.optString("error").takeIf(String::isNotBlank)
                throw AiProviderException(
                    when {
                        status == 429 -> "ai_rate_limited"
                        code == "ai_not_configured" -> "ai_backend_not_configured"
                        status >= 500 -> "ai_unavailable"
                        else -> code ?: "ai_request_failed"
                    },
                )
            }

            response.optString("text")
                .trim()
                .takeIf(String::isNotBlank)
                ?: throw AiProviderException("ai_empty_response")
        } catch (error: SocketTimeoutException) {
            throw AiTimeoutException(error)
        } catch (error: IOException) {
            throw AiProviderException("ai_network_error", error)
        } finally {
            connection.disconnect()
        }
    }

    suspend fun completeStream(
        prompt: AiPrompt,
        onChunk: (String) -> Unit,
    ): String {
        val result = complete(prompt)
        onChunk(result)
        return result
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 70_000
    }
}

class AiProviderException(message: String, cause: Throwable? = null) : IOException(message, cause)

class AiTimeoutException(cause: Throwable) : IOException(cause)
