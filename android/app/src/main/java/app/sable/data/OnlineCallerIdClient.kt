package app.sable.data

import android.content.Context
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import app.sable.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONObject

fun callerIdRegionCode(context: Context): String {
    val simCountry = try {
        context.getSystemService(TelephonyManager::class.java)?.simCountryIso.orEmpty()
    } catch (_: SecurityException) {
        ""
    }
    return simCountry.takeIf { it.length == 2 }?.uppercase(Locale.ROOT)
        ?: Locale.getDefault().country.uppercase(Locale.ROOT)
}

data class CallerIdCodeRequest(
    val challenge: String,
    val pending: Boolean,
    val deliveryMethod: String,
)

class OnlineCallerIdClient {
    private data class CachedName(val name: String?, val expiresAt: Long)

    private val cache = ConcurrentHashMap<String, CachedName>()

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
        val cacheKey = "$normalized:${installationId.hashCode()}"
        cache[cacheKey]?.let { cached ->
            if (cached.expiresAt > System.currentTimeMillis()) return cached.name
            cache.remove(cacheKey, cached)
        }
        val response = request(
            "/api/caller-id/lookup",
            JSONObject().put("number", normalized).put("countryCode", regionCode),
            installationId,
        )
        val name = response.optString("name").trim().takeIf { it.isNotBlank() && it != "null" }
        val ttl = if (name == null) 6 * 60 * 60_000L else 30 * 24 * 60 * 60_000L
        cache[cacheKey] = CachedName(name, System.currentTimeMillis() + ttl)
        return name
    }

    private fun normalizePhone(value: String, regionCode: String): String {
        val raw = value.trim()
        val normalized = PhoneNumberUtils.formatNumberToE164(raw, regionCode.uppercase(Locale.ROOT))
            ?: raw.takeIf { E164.matches(it) }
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
