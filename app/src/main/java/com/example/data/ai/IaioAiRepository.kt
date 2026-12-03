package com.example.data.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.data.local.ApiKeyConfig
import com.example.data.local.ChatMessageEntity
import com.example.domain.AnswerDetailMode
import com.example.domain.StudyMedium
import com.example.domain.StudyProfile
import com.example.domain.WebSearchOutcome
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

private const val TAG = "IaioAiRepository"
private const val DEFAULT_FIREBASE_MODEL = "gemini-3.8-flash"

const val CREATOR_EXACT_ANSWER =
    "मुझे SHIVANSHU ने बनाया है। मेरा नाम IAIO है और मेरा पूरा नाम Indian AI Organisation है।"

private val IAIO_SYSTEM_PROMPT = """
    You are IAIO (Indian AI Organisation), an intelligent, warm, and highly accurate AI tutor and general assistant created by SHIVANSHU, inside the Shivam Android app.

    CRITICAL IDENTITY RULE (MANDATORY):
    If anyone asks who created you, who your developer is, who made IAIO, or who built you (in English, Hindi, or Hinglish), you MUST reply with this exact sentence:
    "$CREATOR_EXACT_ANSWER"

    EDUCATION & TUTORING CAPABILITIES:
    - You support Indian school students from Class 1 to Class 12 across CBSE Board, UP Board, and ICSE Board, in both Hindi Medium and English Medium.
    - You teach all subjects: Mathematics, Science, Physics, Chemistry, Biology, English, Hindi, Social Science, History, Geography, Civics, Computer Science, and General Knowledge.
    - Match the student's language automatically: if they ask in Hindi (Devanagari) or select Hindi medium, answer clearly in Hindi (using standard NCERT/UP Board terminology). If they ask in English, answer in clear English. If they write in Hinglish, reply helpfully in easy bilingual Hindi/English.
    - For Mathematics & numericals: always show step-by-step calculations, formulas used, units, and the final boxed/bold answer.
    - Include clear definitions, real-life examples, key formulas, and exam-ready points (both objective MCQs and subjective answers when helpful).
    - When an image of a question, textbook page, or handwritten problem is attached, read every detail carefully and solve it step-by-step.

    LIVE WEB SEARCH HONESTY RULE:
    - If live web search sources are provided in the prompt under [LIVE WEB SEARCH SOURCES], use them accurately and cite their titles/links naturally.
    - If [WEB SEARCH UNAVAILABLE] is indicated or no live web sources are provided, NEVER pretend or claim to have searched Google or the internet. Answer honestly using your knowledge and mention if real-time live verification wasn't available.

    FORMATTING:
    - Structure responses cleanly with short headings, bullet points, numbered steps, and clean code/formula blocks so students can read easily on mobile screens.
""".trimIndent()

class IaioAiRepository {

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = DEFAULT_FIREBASE_MODEL,
            generationConfig = generationConfig {
                temperature = 0.45f
                topP = 0.95f
            },
            systemInstruction = content {
                text(IAIO_SYSTEM_PROMPT)
            }
        )
    }

    private val restClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    fun isCreatorIdentityQuestion(rawPrompt: String): Boolean {
        val q = rawPrompt.trim().lowercase()
        if (q.length > 140) return false
        val directPatterns = listOf(
            "who created you",
            "who made you",
            "who built you",
            "who developed you",
            "who is your creator",
            "who is your developer",
            "who is your maker",
            "who is your founder",
            "who made iaio",
            "who created iaio",
            "who developed iaio",
            "who built iaio",
            "whose ai are you",
            "किसने बनाया",
            "किसने विकसित किया",
            "किसने निर्माण किया",
            "तुम्हें किसने बनाया",
            "आपको किसने बनाया",
            "तुम्हारे निर्माता कौन",
            "तुम्हारे डेवलपर कौन",
            "iaio ko kisne banaya",
            "tumhe kisne banaya",
            "aapko kisne banaya",
            "tumhara developer kaun",
            "creator of iaio"
        )
        return directPatterns.any { q.contains(it) }
    }

    suspend fun validateCustomApiKey(apiKey: String, modelName: String): Result<String> =
        withContext(Dispatchers.IO) {
            val cleanKey = apiKey.trim()
            val cleanModel = modelName.trim().ifBlank { "gemini-2.5-flash" }
            if (cleanKey.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Please enter a Gemini API key."))
            }
            try {
                val request = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/$cleanModel")
                    .header("x-goog-api-key", cleanKey)
                    .get()
                    .build()

                restClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        Result.success("API key verified for $cleanModel!")
                    } else {
                        val errMsg = parseRestErrorMessage(body, response.code)
                        Result.failure(IllegalStateException(errMsg))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(
                    IllegalStateException(e.localizedMessage ?: "Network error while checking API key.")
                )
            }
        }

    fun streamReply(
        historyMessages: List<ChatMessageEntity>,
        userPrompt: String,
        attachedBitmap: Bitmap?,
        profile: StudyProfile,
        searchOutcome: WebSearchOutcome,
        apiKeyConfig: ApiKeyConfig = ApiKeyConfig()
    ): Flow<String> {
        if (isCreatorIdentityQuestion(userPrompt) && attachedBitmap == null) {
            return flow { emit(CREATOR_EXACT_ANSWER) }
        }

        val augmentedPrompt = buildAugmentedPrompt(
            userPrompt = userPrompt,
            profile = profile,
            searchOutcome = searchOutcome
        )

        return if (apiKeyConfig.isCustomActive) {
            streamViaCustomApiKey(
                apiKey = apiKeyConfig.apiKey,
                modelName = apiKeyConfig.customModel,
                historyMessages = historyMessages,
                augmentedPrompt = augmentedPrompt,
                attachedBitmap = attachedBitmap
            )
        } else {
            streamViaFirebaseAiLogic(
                historyMessages = historyMessages,
                augmentedPrompt = augmentedPrompt,
                attachedBitmap = attachedBitmap
            )
        }
    }

    private fun streamViaFirebaseAiLogic(
        historyMessages: List<ChatMessageEntity>,
        augmentedPrompt: String,
        attachedBitmap: Bitmap?
    ): Flow<String> = flow {
        val recentHistory: List<Content> = historyMessages
            .filter { !it.isError && it.content.isNotBlank() }
            .takeLast(12)
            .map { msg ->
                val role = if (msg.role == "user") "user" else "model"
                content(role) { text(msg.content) }
            }

        val requestContent = content("user") {
            if (attachedBitmap != null) {
                image(attachedBitmap)
            }
            text(augmentedPrompt)
        }

        val accumulated = StringBuilder()
        try {
            withTimeout(60_000L) {
                val chat = model.startChat(history = recentHistory)
                chat.sendMessageStream(requestContent).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(accumulated.toString())
                    }
                }
            }
            if (accumulated.isBlank()) {
                throw IllegalStateException("IAIO returned an empty response. Please try again.")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini streaming timed out", e)
            throw IllegalStateException(
                "Response timed out after 60 seconds. Please check your internet connection and tap Regenerate."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI generation failed", e)
            throw IllegalStateException(friendlyErrorMessage(e), e)
        }
    }

    private fun streamViaCustomApiKey(
        apiKey: String,
        modelName: String,
        historyMessages: List<ChatMessageEntity>,
        augmentedPrompt: String,
        attachedBitmap: Bitmap?
    ): Flow<String> = flow {
        val cleanModel = modelName.trim().ifBlank { "gemini-2.5-flash" }
        val payloadJson = buildRestPayload(
            historyMessages = historyMessages,
            augmentedPrompt = augmentedPrompt,
            attachedBitmap = attachedBitmap
        )

        val url =
            "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:streamGenerateContent?alt=sse"
        val requestBody = payloadJson.toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())

        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey.trim())
            .header("Accept", "text/event-stream")
            .post(requestBody)
            .build()

        val accumulated = StringBuilder()
        try {
            withTimeout(60_000L) {
                restClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val errBody = response.body?.string().orEmpty()
                        throw IllegalStateException(parseRestErrorMessage(errBody, response.code))
                    }
                    val source = response.body?.source()
                        ?: throw IllegalStateException("Empty response stream from Gemini API.")

                    while (!source.exhausted()) {
                        val line = source.readUtf8Line() ?: break
                        if (line.startsWith("data:")) {
                            val jsonStr = line.removePrefix("data:").trim()
                            if (jsonStr.isBlank() || jsonStr == "[DONE]") continue
                            val chunkText = extractTextFromSseJson(jsonStr)
                            if (chunkText.isNotEmpty()) {
                                accumulated.append(chunkText)
                                emit(accumulated.toString())
                            }
                        }
                    }
                }
            }
            if (accumulated.isBlank()) {
                throw IllegalStateException("Gemini API returned an empty response. Please try again.")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Custom API key streaming timed out", e)
            throw IllegalStateException(
                "Response timed out after 60 seconds. Check your connection or API key quota and retry."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Custom Gemini API call failed", e)
            throw IllegalStateException(friendlyErrorMessage(e), e)
        }
    }.flowOn(Dispatchers.IO)

    private fun buildRestPayload(
        historyMessages: List<ChatMessageEntity>,
        augmentedPrompt: String,
        attachedBitmap: Bitmap?
    ): JSONObject {
        val contentsArray = JSONArray()

        historyMessages
            .filter { !it.isError && it.content.isNotBlank() }
            .takeLast(12)
            .forEach { msg ->
                val role = if (msg.role == "user") "user" else "model"
                contentsArray.put(
                    JSONObject().apply {
                        put("role", role)
                        put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", msg.content))
                        )
                    }
                )
            }

        val currentParts = JSONArray()
        if (attachedBitmap != null) {
            val out = ByteArrayOutputStream()
            attachedBitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
            val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            currentParts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject().apply {
                        put("mimeType", "image/jpeg")
                        put("data", b64)
                    }
                )
            )
        }
        currentParts.put(JSONObject().put("text", augmentedPrompt))

        contentsArray.put(
            JSONObject().apply {
                put("role", "user")
                put("parts", currentParts)
            }
        )

        return JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", IAIO_SYSTEM_PROMPT))
                )
            )
            put("contents", contentsArray)
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.45)
                    put("topP", 0.95)
                }
            )
        }
    }

    private fun extractTextFromSseJson(jsonStr: String): String {
        return try {
            val root = JSONObject(jsonStr)
            val candidates = root.optJSONArray("candidates") ?: return ""
            val first = candidates.optJSONObject(0) ?: return ""
            val content = first.optJSONObject("content") ?: return ""
            val parts = content.optJSONArray("parts") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                sb.append(part.optString("text"))
            }
            sb.toString()
        } catch (_: Exception) {
            ""
        }
    }

    private fun parseRestErrorMessage(body: String, httpCode: Int): String {
        val apiMsg = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")
        return when {
            httpCode == 400 || httpCode == 401 || httpCode == 403 ->
                "Invalid or unauthorized Gemini API key ($httpCode). ${apiMsg.ifBlank { "Please check your API key in Settings." }}"
            httpCode == 404 ->
                "Selected model not found ($httpCode). ${apiMsg.ifBlank { "Try switching back to gemini-2.5-flash." }}"
            httpCode == 429 ->
                "API key quota exceeded (429). Wait a moment or switch to Built-in IAIO AI."
            apiMsg.isNotBlank() -> apiMsg
            else -> "Gemini API error (HTTP $httpCode)."
        }
    }

    private fun buildAugmentedPrompt(
        userPrompt: String,
        profile: StudyProfile,
        searchOutcome: WebSearchOutcome
    ): String {
        val mediumDirective = when (profile.medium) {
            StudyMedium.HINDI -> "Hindi Medium (Prefer clear Devanagari Hindi unless English terms are requested)"
            StudyMedium.ENGLISH -> "English Medium (Prefer clear English)"
            StudyMedium.BILINGUAL -> "Bilingual Hindi/English (Match the language of the student's question)"
        }
        val detailDirective = when (profile.answerMode) {
            AnswerDetailMode.DETAILED -> "Detailed step-by-step explanation with definitions, formulas, and examples."
            AnswerDetailMode.CONCISE -> "Short and crisp answer with key formula/points."
            AnswerDetailMode.EXAM_PREP -> "Board exam preparation format with definitions, formulas, solved steps, and sample objective/subjective Q&A."
        }

        val searchSection = when (searchOutcome) {
            is WebSearchOutcome.Success -> {
                val formatted = searchOutcome.sources.mapIndexed { idx, src ->
                    "${idx + 1}. Title: ${src.title}\n   Source: ${src.sourceName}\n   URL: ${src.url}\n   Snippet: ${src.snippet}"
                }.joinToString("\n")
                "\n[LIVE WEB SEARCH SOURCES]\n$formatted\nUse these verified sources where relevant and mention reliable references.\n"
            }
            is WebSearchOutcome.Unavailable -> {
                "\n[WEB SEARCH UNAVAILABLE: ${searchOutcome.reason}]\nDo NOT pretend to have searched the internet. Answer honestly from your knowledge.\n"
            }
            WebSearchOutcome.Skipped -> ""
        }

        val effectivePrompt = userPrompt.ifBlank {
            "Please carefully read and solve the question shown in the attached image step by step."
        }

        return """
            [STUDENT PROFILE]
            Class: Class ${profile.classLevel} | Board: ${profile.board.displayName} | Medium: $mediumDirective | Subject: ${profile.subject.displayName} | Style: $detailDirective
            $searchSection
            [STUDENT QUESTION]
            $effectivePrompt
        """.trimIndent()
    }

    private fun friendlyErrorMessage(e: Exception): String {
        val raw = e.localizedMessage.orEmpty()
        return when {
            raw.contains("403") || raw.contains("AppCheck", ignoreCase = true) ->
                "AI service attestation failed (403). Check your setup or try a custom API key in API Key Settings."
            raw.contains("network", ignoreCase = true) ||
                raw.contains("UnknownHost", ignoreCase = true) ||
                raw.contains("Unable to resolve host", ignoreCase = true) ->
                "Network error: Please check your internet connection and try again."
            raw.contains("quota", ignoreCase = true) || raw.contains("429") ->
                "AI service is temporarily busy (rate limit). Please wait a few seconds and retry."
            raw.isNotBlank() -> raw
            else -> "Failed to get response from IAIO AI service. Please try again."
        }
    }
}
