package com.dualphone.app.agent

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Voix de l'assistant : écoute locale (SpeechRecognizer Android, fr/ar,
 * fonctionne hors ligne) + synthèse cloud Cartesia.
 *
 * Deux parcours de synthèse : clé serveur via le proxy SableBack
 * (sous quota par appareil) ou clé personnelle (l'app appelle Cartesia
 * directement, sans quota). L'arabe n'est pas lisible par le tokenizer
 * Cartesia : [isArabic] permet à la session d'afficher son popup i18n
 * et de rester en texte plutôt que de faire parler une voix ratée.
 */
object AgentVoice {

    /** Niveau micro courant (0f..1f) dérivé du RMS dB du SpeechRecognizer,
     *  consommé par la sphère 3D Halio (VoiceSphere). */
    val rmsLevel = MutableStateFlow(0f)

    /** Détecte un texte principalement arabe (plage Unicode arabe). */
    fun isArabic(text: String): Boolean {
        var arabic = 0
        var letters = 0
        for (char in text) {
            if (Character.isLetter(char)) {
                letters += 1
                if (char.code in 0x0600..0x06FF || char.code in 0x0750..0x077F || char.code in 0xFB50..0xFDFF) arabic += 1
            }
        }
        return letters > 0 && arabic * 2 > letters
    }

    /**
     * Synthétise un texte et renvoie le fichier WAV temporaire prêt à jouer.
     * @param language code ISO (fr, en...) — l'arabe doit être filtré en amont.
     */
    suspend fun synthesize(
        context: Context,
        text: String,
        language: String,
        prefs: AgentPrefs,
    ): File = withContext(Dispatchers.IO) {
        val audio: ByteArray = if (prefs.personalKey.isNotBlank()) {
            cartesiaDirect(
                key = prefs.personalKey,
                voice = prefs.voiceId.ifBlank { DEFAULT_VOICE_ID },
                text = text,
                language = language,
            )
        } else {
            viaServer(context, text, language)
        }
        val output = File(context.cacheDir, "assistant_speech.wav")
        output.writeBytes(audio)
        output
    }

    /** Lecture du WAV synthétisé ; bloque jusqu'à la fin. [onTick] donne l'écoulement (ms). */
    suspend fun play(context: Context, file: File, onTick: (Long) -> Unit = {}) = withContext(Dispatchers.IO) {
        val player = MediaPlayer()
        try {
            player.setDataSource(file.absolutePath)
            player.prepare()
            player.start()
            val startedAt = System.currentTimeMillis()
            while (player.isPlaying) {
                onTick(System.currentTimeMillis() - startedAt)
                Thread.sleep(100)
            }
            onTick(Long.MAX_VALUE)
        } finally {
            player.release()
        }
    }

    fun buildSpeechIntent(languageTag: String): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }

    /** Adaptateur minimal entre SpeechRecognizer et un callback Kotlin. */
    interface Listener {
        fun onPartial(text: String)
        fun onFinal(text: String)
        fun onError(code: Int)
    }

    fun createRecognizer(context: Context, listener: Listener): SpeechRecognizer {
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) {
                // dB typiques ≈ -2..10 en voix forte ; ramené sur 0..1.
                rmsLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            }
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) = listener.onError(error)

            override fun onResults(results: Bundle?) {
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (text.isNotBlank()) listener.onFinal(text) else listener.onError(SpeechRecognizer.ERROR_NO_MATCH)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (text.isNotBlank()) listener.onPartial(text)
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        return recognizer
    }

    /** Parcours clé serveur : proxy SableBack (quota par appareil). */
    private suspend fun viaServer(context: Context, text: String, language: String): ByteArray {
        val baseUrl = com.dualphone.app.BuildConfig.CALLER_ID_API_BASE_URL.trimEnd('/')
        if (!baseUrl.startsWith("https://")) throw VoiceException("tts_backend_not_configured")
        val deviceId = AgentPrefsStore(context).deviceId()
        val body = JSONObject()
            .put("deviceId", deviceId)
            .put("text", text)
            .put("language", language)
        val connection = (URL("$baseUrl/api/ai/voice/tts").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 50_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val bytes = stream?.readBytes() ?: ByteArray(0)
            if (status != 200) {
                val message = runCatching { JSONObject(String(bytes)).optString("error") }.getOrNull()
                throw VoiceException(message ?: "tts_error_$status")
            }
            if (bytes.isEmpty()) throw VoiceException("tts_empty")
            return bytes
        } finally {
            connection.disconnect()
        }
    }

    /** Parcours clé personnelle : appel direct de Cartesia depuis le téléphone. */
    private suspend fun cartesiaDirect(key: String, voice: String, text: String, language: String): ByteArray {
        val body = JSONObject()
            .put("model_id", "sonic-latest")
            .put("transcript", text)
            .put("voice", JSONObject().put("mode", "id").put("id", voice))
            .put("output_format", JSONObject().put("container", "wav").put("encoding", "pcm_s16le").put("sample_rate", 24_000))
            .put("language", language)
        val connection = (URL("https://api.cartesia.ai/tts/bytes").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 50_000
            doOutput = true
            setRequestProperty("X-API-Key", key)
            setRequestProperty("Cartesia-Version", "2025-04-16")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val bytes = (if (status in 200..299) connection.inputStream else connection.errorStream)?.readBytes() ?: ByteArray(0)
            if (status != 200 || bytes.isEmpty()) throw VoiceException("tts_error_$status")
            return bytes
        } finally {
            connection.disconnect()
        }
    }

    const val DEFAULT_VOICE_ID = "a0e99841-438c-4a64-b679-ae501e7d6091"

    class VoiceException(val code: String) : Exception(code)
}
