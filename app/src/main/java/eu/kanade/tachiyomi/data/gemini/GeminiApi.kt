package eu.kanade.tachiyomi.data.gemini

import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.CookieJar
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.core.common.util.lang.withIOContext
import kotlin.time.Duration.Companion.minutes

/** Asks Gemini a question that has a JSON answer, with the user's own key. */
@Inject
class GeminiApi(
    networkHelper: NetworkHelper,
    private val preferences: GeminiPreferences,
    private val json: Json,
) {

    // None of the interceptors that sources need: some of them would write the key to the log
    private val client: OkHttpClient by lazy {
        networkHelper.client.newBuilder()
            .apply {
                interceptors().clear()
                networkInterceptors().clear()
            }
            .cookieJar(CookieJar.NO_COOKIES)
            .cache(null)
            .readTimeout(3.minutes)
            .callTimeout(4.minutes)
            .build()
    }

    /**
     * @param schema the JSON schema that the answer has to follow.
     * @return the answer, which is JSON unless Gemini was cut off.
     */
    suspend fun ask(instructions: String, question: String, schema: JsonObject): String = withIOContext {
        val key = preferences.apiKey.get().trim()
        if (key.isEmpty()) throw GeminiException(GeminiException.Reason.BadKey)

        val firstChoice = preferences.model.get().ifEmpty { DEFAULT_MODEL }
        try {
            generate(key, firstChoice, instructions, question, schema)
        } catch (e: GeminiException) {
            val secondChoice = when (e.reason) {
                // Retired, or not offered to newer accounts
                GeminiException.Reason.NoSuchModel -> findModel(key)
                GeminiException.Reason.Busy -> BACKUP_MODEL
                // Every model has a daily allowance of its own on a free key, and the smaller one's is far larger
                GeminiException.Reason.OverLimit -> BACKUP_MODEL
                else -> null
            }
            if (secondChoice == null || secondChoice == firstChoice) throw e
            generate(key, secondChoice, instructions, question, schema).also {
                if (e.reason == GeminiException.Reason.NoSuchModel) preferences.model.set(secondChoice)
            }
        }
    }

    private suspend fun generate(
        key: String,
        model: String,
        instructions: String,
        question: String,
        schema: JsonObject,
    ): String {
        return try {
            generate(key, model, instructions, question) {
                putJsonObject("responseFormat") {
                    putJsonObject("text") {
                        put("mimeType", "application/json")
                        put("schema", schema)
                    }
                }
            }
        } catch (e: GeminiException) {
            // Models from before this field have the same thing under other names
            if (e.details?.contains("responseFormat", ignoreCase = true) != true) throw e
            generate(key, model, instructions, question) {
                put("responseMimeType", "application/json")
                put("responseJsonSchema", schema)
            }
        }
    }

    private suspend fun generate(
        key: String,
        model: String,
        instructions: String,
        question: String,
        putFormat: JsonObjectBuilder.() -> Unit,
    ): String {
        val body = buildJsonObject {
            putJsonObject("systemInstruction") { putText(instructions) }
            putJsonArray("contents") {
                addJsonObject {
                    put("role", "user")
                    putText(question)
                }
            }
            putJsonObject("generationConfig", putFormat)
        }
        val request = Request.Builder()
            .url("$BASE_URL/models/$model:generateContent")
            .header("x-goog-api-key", key)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        val answer = try {
            json.decodeFromString<Answer>(execute(request))
        } catch (e: SerializationException) {
            throw GeminiException(GeminiException.Reason.Unreadable, cause = e)
        }

        val candidate = answer.candidates.firstOrNull()
        val text = candidate?.content?.parts.orEmpty()
            .filterNot { it.thought }
            .mapNotNull { it.text }
            .joinToString("")
        if (text.isBlank()) {
            throw GeminiException(
                reason = GeminiException.Reason.NoAnswer,
                details = answer.promptFeedback?.blockReason ?: candidate?.finishReason,
            )
        }
        return text
    }

    private fun JsonObjectBuilder.putText(text: String) {
        putJsonArray("parts") {
            addJsonObject { put("text", text) }
        }
    }

    /** The newest of Google's quick, inexpensive models that this key can use. */
    private suspend fun findModel(key: String): String? {
        val request = Request.Builder()
            .url("$BASE_URL/models?pageSize=1000")
            .header("x-goog-api-key", key)
            .build()
        return newestFlashModel(json.decodeFromString<ModelList>(execute(request)).models)
    }

    private suspend fun execute(request: Request): String {
        return client.newCall(request).await().use { response ->
            val body = response.body.string()
            if (response.isSuccessful) return@use body
            val error = try {
                json.decodeFromString<ErrorAnswer>(body).error
            } catch (_: SerializationException) {
                null
            }
            throw GeminiException(
                reason = reasonFor(response.code, error?.message.orEmpty()),
                details = error?.message ?: "HTTP ${response.code}",
            )
        }
    }

    @Serializable
    private data class Answer(
        val candidates: List<Candidate> = emptyList(),
        val promptFeedback: PromptFeedback? = null,
    )

    @Serializable
    private data class Candidate(val content: Content? = null, val finishReason: String? = null)

    @Serializable
    private data class Content(val parts: List<Part> = emptyList())

    @Serializable
    private data class Part(val text: String? = null, val thought: Boolean = false)

    @Serializable
    private data class PromptFeedback(val blockReason: String? = null)

    @Serializable
    private data class ErrorAnswer(val error: Error? = null)

    @Serializable
    private data class Error(val message: String? = null)

    @Serializable
    private data class ModelList(val models: List<GeminiModel> = emptyList())

    private companion object {
        const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
        const val DEFAULT_MODEL = "gemini-3.8-flash"
        const val BACKUP_MODEL = "gemini-3.5-flash-lite"
    }
}

@Serializable
internal data class GeminiModel(
    val name: String,
    val supportedGenerationMethods: List<String> = emptyList(),
)

/** What went wrong, going by the status and what Google wrote with it. */
internal fun reasonFor(code: Int, message: String): GeminiException.Reason = when {
    // Has come with more than one status, and waiting doesn't help here the way it does with a limit
    code == 402 || message.contains("credits are depleted", ignoreCase = true) -> GeminiException.Reason.NoCredit
    code == 401 || code == 403 -> GeminiException.Reason.BadKey
    code == 400 && message.contains("API key", ignoreCase = true) -> GeminiException.Reason.BadKey
    code == 404 -> GeminiException.Reason.NoSuchModel
    code == 429 -> GeminiException.Reason.OverLimit
    code == 500 || code == 503 -> GeminiException.Reason.Busy
    else -> GeminiException.Reason.Other
}

private val flashModel = Regex("""models/(gemini-(\d+)(?:\.(\d+))?-flash)""")

internal fun newestFlashModel(models: List<GeminiModel>): String? {
    return models
        .filter { "generateContent" in it.supportedGenerationMethods }
        .mapNotNull { flashModel.matchEntire(it.name) }
        .maxWithOrNull(
            compareBy({ it.groupValues[2].toInt() }, { it.groupValues[3].toIntOrNull() ?: 0 }),
        )
        ?.groupValues
        ?.get(1)
}

class GeminiException(
    val reason: Reason,
    val details: String? = null,
    cause: Throwable? = null,
) : Exception(details ?: reason.name, cause) {

    enum class Reason { BadKey, NoCredit, OverLimit, Busy, NoSuchModel, NoAnswer, Unreadable, Other }
}
