package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.CelenaPersona
import com.example.data.ChatMessage
import com.example.data.MemoryItem
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "CelenaAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("""\b(?:429|503|504)\b""")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("""\b(?:400|401|403)\b""")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class MediaPayload(
    val bitmap: Bitmap? = null,
    val inlineBytes: ByteArray? = null,
    val mimeType: String = "application/octet-stream",
    val fileName: String = ""
)

data class AutopilotPlanStep(
    val title: String,
    val detail: String
)

class CelenaAiService {

    private fun buildSystemPrompt(
        persona: CelenaPersona,
        memories: List<MemoryItem>
    ): String {
        val memContext = if (memories.isEmpty()) {
            "Aucun souvenir enregistré."
        } else {
            memories.take(30).joinToString("\n") { "- [${it.category}] ${it.key} : ${it.value}" }
        }
        return buildString {
            appendLine("Tu es CELENA AI — BY HIGH SOCIETY, un assistant exécutif personnel d'élite.")
            appendLine("Langue : réponds en français (sauf si l'utilisateur écrit dans une autre langue).")
            appendLine("Style : ${persona.instruction}")
            appendLine("Mémoire persistante de l'utilisateur :")
            appendLine(memContext)
            append("Sois utile, clair et n'invente jamais d'informations sensibles.")
        }
    }

    private fun createChatModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(systemPrompt) }
    )

    private val autopilotSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "steps" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "title" to Schema.string(description = "Titre court et actionnable de l'étape"),
                            "detail" to Schema.string(description = "Livrable ou action concrète attendue en 1 phrase")
                        )
                    ),
                    description = "Liste ordonnée de 3 à 5 étapes concrètes nécessitant validation humaine"
                )
            )
        )
    }

    private fun autopilotConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = autopilotSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryAutopilotModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = autopilotConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackAutopilotModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = autopilotConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamReply(
        promptText: String,
        historyMessages: List<ChatMessage>,
        persona: CelenaPersona,
        memories: List<MemoryItem>,
        media: MediaPayload? = null,
        onChunk: (String) -> Unit
    ): String {
        val systemPrompt = buildSystemPrompt(persona, memories)
        val primary = createChatModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemPrompt)
        val fallback = createChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemPrompt)

        val history: List<Content> = historyMessages
            .filter { it.text.isNotBlank() }
            .takeLast(20)
            .map { msg ->
                val geminiRole = if (msg.role == "user") "user" else "model"
                content(geminiRole) { text(msg.text) }
            }

        val messageContent = content("user") {
            val effectiveText = promptText.ifBlank {
                if (media != null) "Analyse ce fichier (${media.fileName}) et résume les points essentiels." else ""
            }
            if (effectiveText.isNotBlank()) {
                text(effectiveText)
            }
            if (media?.bitmap != null) {
                image(media.bitmap)
            } else if (media?.inlineBytes != null) {
                inlineData(media.inlineBytes, media.mimeType)
            }
        }

        val reply = runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = history)
            val accumulated = StringBuilder()
            chat.sendMessageStream(messageContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString()
        }

        if (reply.isBlank()) {
            throw IllegalStateException("Le modèle Gemini a retourné une réponse vide.")
        }
        return reply
    }

    suspend fun generateAutopilotPlan(
        goal: String,
        persona: CelenaPersona,
        memories: List<MemoryItem>
    ): List<AutopilotPlanStep> {
        val memContext = if (memories.isEmpty()) "" else {
            "\nContexte utilisateur :\n" + memories.take(15).joinToString("\n") { "- ${it.key}: ${it.value}" }
        }
        val prompt = """
            Tu es CELENA AUTOPILOT — BY HIGH SOCIETY (${persona.label}).
            Décompose l'objectif suivant en 3 à 5 étapes concrètes, ordonnées et actionnables en français.
            Chaque étape sera soumise à une validation humaine avant exécution.
            Objectif : $goal$memContext
        """.trimIndent()

        val jsonString = runWithFallback(primaryAutopilotModel, fallbackAutopilotModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Aucun plan Autopilot retourné par Gemini.")
        }

        val root = JSONObject(jsonString)
        val arr = root.getJSONArray("steps")
        val steps = mutableListOf<AutopilotPlanStep>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val title = obj.optString("title").trim()
            val detail = obj.optString("detail").trim()
            if (title.isNotEmpty()) {
                steps.add(AutopilotPlanStep(title = title.take(200), detail = detail.take(500)))
            }
        }
        if (steps.isEmpty()) {
            throw IllegalStateException("Le plan généré est vide.")
        }
        return steps
    }
}
