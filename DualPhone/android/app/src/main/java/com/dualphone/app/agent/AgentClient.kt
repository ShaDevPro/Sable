package com.dualphone.app.agent

import com.dualphone.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Un outil déclaré au cerveau et exécuté localement. */
data class AgentTool(
    val name: String,
    val description: String,
    val parameters: JSONObject,
)

/** Demande d'action émise par le cerveau. */
data class AgentToolCall(
    val id: String,
    val name: String,
    val argsJson: String,
)

/** Réponse d'un tour de cerveau : texte parlable et/ou actions. */
data class AgentTurn(
    val reply: String,
    val toolCalls: List<AgentToolCall>,
)

class AgentClientException(val code: String) : IOException(code)

/**
 * Client du cerveau `/api/ai/agent` (SableBack) — pont sans état : l'app
 * envoie l'historique local + les outils qu'elle sait exécuter, le serveur
 * renvoie un texte et/ou des appels d'outils. Rien n'est stocké côté serveur.
 */
class AgentClient {

    suspend fun turn(
        deviceId: String,
        system: String,
        messages: List<Pair<String, String>>, // role -> content
        tools: List<AgentTool>,
    ): AgentTurn = withContext(Dispatchers.IO) {
        val baseUrl = BuildConfig.CALLER_ID_API_BASE_URL.trimEnd('/')
        if (!baseUrl.startsWith("https://")) throw AgentClientException("ai_backend_not_configured")

        val messagesJson = JSONArray()
        for ((role, content) in messages) {
            messagesJson.put(JSONObject().put("role", role).put("content", content))
        }
        val toolsJson = JSONArray()
        for (tool in tools) {
            toolsJson.put(
                JSONObject()
                    .put("type", "function")
                    .put(
                        "function",
                        JSONObject()
                            .put("name", tool.name)
                            .put("description", tool.description)
                            .put("parameters", tool.parameters),
                    ),
            )
        }
        val body = JSONObject()
            .put("deviceId", deviceId)
            .put("system", system)
            .put("messages", messagesJson)
            .put("tools", toolsJson)

        val connection = (URL("$baseUrl/api/ai/agent").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }

        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val responseBody = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()
            val response = try {
                JSONObject(responseBody)
            } catch (error: Exception) {
                throw AgentClientException("ai_invalid_response")
            }
            if (status != 200) {
                throw AgentClientException(response.optString("error").takeIf(String::isNotBlank) ?: "ai_error_$status")
            }
            val calls = mutableListOf<AgentToolCall>()
            val callsJson = response.optJSONArray("toolCalls") ?: JSONArray()
            for (index in 0 until callsJson.length()) {
                val call = callsJson.optJSONObject(index) ?: continue
                calls += AgentToolCall(
                    id = call.optString("id").ifBlank { "call_$index" },
                    name = call.optString("name"),
                    argsJson = call.optString("argsJson").ifBlank { "{}" },
                )
            }
            AgentTurn(reply = response.optString("reply").orEmpty(), toolCalls = calls)
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 40_000
    }
}
