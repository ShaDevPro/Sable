package com.dualphone.app.core.callerid

import android.telephony.PhoneNumberUtils
import com.dualphone.app.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import org.json.JSONObject

data class CallerIdCodeRequest(
    val challenge: String,
    val pending: Boolean,
    val deliveryMethod: String,
)

class OnlineCallerIdClient {
    val isConfigured: Boolean
        get() = BuildConfig.CALLER_ID_API_BASE_URL.startsWith("https://")

    fun requestCode(phoneNumber: String, regionCode: String = Locale.getDefault().country): CallerIdCodeRequest {
        val normalized = normalizePhone(phoneNumber, regionCode)
        val response = request("/api/caller-id/login", JSONObject().put("phoneNumber", normalized))
        val challenge = response.optString("challenge").takeIf(String::isNotBlank)
            ?: throw IOException("INVALID_RESPONSE")
        val status = response.optInt("status", -1)
        if (status != 1 && status != 9) throw IOException("INVALID_RESPONSE")
        return CallerIdCodeRequest(
            challenge = challenge,
            pending = status == 9,
            deliveryMethod = response.optString("deliveryMethod").trim().lowercase(Locale.ROOT),
        )
    }

    fun verifyCode(challenge: String, code: String): String {
        val response = request(
            "/api/caller-id/verify",
            JSONObject().put("challenge", challenge).put("otp", code),
        )
        return response.optString("installationId").takeIf(String::isNotBlank)
            ?: throw IOException("INVALID_RESPONSE")
    }

    fun lookup(number: String, regionCode: String, installationId: String): String? {
        val normalized = normalizePhone(number, regionCode)
        val response = request(
            "/api/caller-id/lookup",
            JSONObject().put("number", normalized).put("countryCode", regionCode),
            installationId,
        )
        return response.optString("name").trim().takeIf { it.isNotBlank() && it != "null" }
    }

    private fun normalizePhone(value: String, regionCode: String): String {
        val raw = value.trim()
        val normalized = PhoneNumberUtils.formatNumberToE164(raw, regionCode.uppercase(Locale.ROOT))
            ?: raw.takeIf(E164::matches)
        return normalized?.takeIf(E164::matches) ?: throw IOException("INVALID_PHONE_NUMBER")
    }

    private fun request(path: String, body: JSONObject, bearer: String? = null): JSONObject {
        val baseUrl = BuildConfig.CALLER_ID_API_BASE_URL.trimEnd('/')
        if (!baseUrl.startsWith("https://")) throw IOException("SERVICE_NOT_CONFIGURED")
        val connection = URL("$baseUrl$path").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 10_000
            connection.readTimeout = 12_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            bearer?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val reason = try {
                    JSONObject(response).optString("reason")
                        .takeIf { it.matches(Regex("[a-z_]+")) }
                } catch (_: org.json.JSONException) {
                    null
                }
                throw IOException(reason?.let { "HTTP_${status}_$it" } ?: "HTTP_$status")
            }
            return JSONObject(response)
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        val E164 = Regex("^\\+[1-9]\\d{6,14}$")
    }
}
