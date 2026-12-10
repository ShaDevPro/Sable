package com.dualphone.app.core.callerid

import com.dualphone.app.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import org.json.JSONException
import org.json.JSONObject

class TruecallerOAuthVerifier {
    val isConfigured: Boolean
        get() = BuildConfig.TRUECALLER_CLIENT_ID.isNotBlank()

    fun fetchVerifiedPhoneNumber(authorizationCode: String, codeVerifier: String): String {
        require(isConfigured) { "CLIENT_ID_MISSING" }
        require(authorizationCode.isNotBlank() && codeVerifier.isNotBlank()) {
            "AUTH_RESPONSE_INCOMPLETE"
        }

        val accessToken = fetchAccessToken(authorizationCode, codeVerifier)
        val profile = fetchProfile(accessToken)
        if (!profile.optBoolean("phone_number_verified", false)) {
            throw IOException("PHONE_NOT_VERIFIED")
        }
        return profile.getString("phone_number").takeIf(String::isNotBlank)
            ?: throw IOException("PHONE_NUMBER_MISSING")
    }

    private fun fetchAccessToken(authorizationCode: String, codeVerifier: String): String {
        val connection = URL(TOKEN_URL).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "POST"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            val body = listOf(
                "grant_type" to "authorization_code",
                "client_id" to BuildConfig.TRUECALLER_CLIENT_ID,
                "code" to authorizationCode,
                "code_verifier" to codeVerifier,
            ).joinToString("&") { (key, value) -> "${encode(key)}=${encode(value)}" }
            connection.outputStream.bufferedWriter(StandardCharsets.UTF_8).use { it.write(body) }
            readJson(connection, "TOKEN").getString("access_token")
                .takeIf(String::isNotBlank)
                ?: throw IOException("TOKEN_MISSING")
        } finally {
            connection.disconnect()
        }
    }

    private fun fetchProfile(accessToken: String): JSONObject {
        val connection = URL(USER_INFO_URL).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "GET"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Authorization", "Bearer $accessToken")
            readJson(connection, "PROFILE")
        } finally {
            connection.disconnect()
        }
    }

    private fun readJson(connection: HttpURLConnection, operation: String): JSONObject {
        val status = connection.responseCode
        if (status !in 200..299) throw IOException("${operation}_HTTP_$status")
        val body = connection.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        return try {
            JSONObject(body)
        } catch (error: JSONException) {
            throw IOException("${operation}_INVALID_RESPONSE", error)
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private companion object {
        const val TOKEN_URL = "https://oauth-account-noneu.truecaller.com/v1/token"
        const val USER_INFO_URL = "https://oauth-account-noneu.truecaller.com/v1/userinfo"
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 12_000
    }
}
