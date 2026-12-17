package com.example.mishkat.data.ai

import android.util.Log
import com.example.mishkat.data.model.Hadith
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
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

private const val TAG = "WordMeaningAiRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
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

interface WordMeaningAiRepository {
    suspend fun explainWordInHadith(
        hadith: Hadith,
        collectionName: String,
        tappedToken: TappedWordToken
    ): WordMeaningExplanation
}

class FirebaseWordMeaningRepository : WordMeaningAiRepository {

    private val wordMeaningSchema = Schema.obj(
        properties = mapOf(
            "vocalizedWord" to Schema.string(description = "الكلمة المختارة مضبوطة بالشكل الصحيح"),
            "root" to Schema.string(description = "الجذر اللغوي الثلاثي أو الرباعي للكلمة أو 'لا ينطبق' للحروف"),
            "partOfSpeech" to Schema.string(description = "النوع الصرفي والنحوي بإيجاز، مثل: اسم، فعل ماضٍ، حرف معنى، مصدر"),
            "lexicalMeaning" to Schema.string(description = "المعنى المعجمي المختصر والدقيق بالعربية الفصحى"),
            "contextualMeaning" to Schema.string(description = "المعنى المقصود للكلمة في سياق هذا الحديث النبوي تحديداً"),
            "scholarlyNote" to Schema.string(description = "فائدة لغوية أو بلاغية أو تنبيه في غريب الحديث بإيجاز"),
            "relatedTerms" to Schema.array(
                items = Schema.string(),
                description = "قائمة قصيرة (٢ إلى ٤ كلمات) لمفردات أو مرادفات قريبة في المعنى"
            )
        ),
        optionalProperties = listOf("scholarlyNote", "relatedTerms")
    )

    private val lexicographerInstruction = content {
        text(
            "أنت عالم لغوي ومعجمي متخصص في غريب الحديث النبوي الشريف واللغة العربية الفصحى " +
                "على منهج معاجم أهل السنة المعتمدة (مثل النهاية في غريب الحديث لابن الأثير، ولسان العرب، والقاموس المحيط). " +
                "عند سؤالك عن كلمة داخل متن حديث نبوي: اشرح معناها اللغوي الدقيق أولاً، ثم بيّن المراد بها تحديداً في سياق الحديث المذكور، " +
                "واذكر جذرها ونوعها الصرفي وفائدة لغوية موجزة عند الاقتضاء. التزم الدقة العلمية، والإيجاز الواضح، والعربية السليمة، " +
                "ولا تخترع إسناداً أو أحكاماً فقهية خارجة عن شرح المفردة."
        )
    }

    private fun buildGenerationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = wordMeaningSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = buildGenerationConfig(level),
            systemInstruction = lexicographerInstruction
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW keeps latency fast.
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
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
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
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
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    override suspend fun explainWordInHadith(
        hadith: Hadith,
        collectionName: String,
        tappedToken: TappedWordToken
    ): WordMeaningExplanation {
        val matnText = hadith.resolvedMatn ?: hadith.fullText
        val prompt = buildString {
            appendLine("اشرح الكلمة التالية الواردة في الحديث النبوي:")
            appendLine("- الكلمة المطلوبة: ${tappedToken.surfaceWord}")
            appendLine("- المصنف: $collectionName")
            hadith.bookNameAr?.takeIf { it.isNotBlank() }?.let {
                appendLine("- الكتاب/الباب: $it")
            }
            appendLine("- نص المتن النبوي: $matnText")
        }

        val jsonString = runWithFallback { model ->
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
            throw IllegalStateException("لم يُرجع نموذج الذكاء الاصطناعي بيانات شرح للكلمة.")
        }

        val json = JSONObject(jsonString)
        val relatedArray = json.optJSONArray("relatedTerms")
        val relatedTerms = buildList {
            if (relatedArray != null) {
                for (i in 0 until relatedArray.length()) {
                    val item = relatedArray.optString(i).trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        }

        return WordMeaningExplanation(
            hadithUid = hadith.uniqueId,
            word = tappedToken.surfaceWord,
            normalizedWord = tappedToken.normalizedWord,
            vocalizedWord = json.optString("vocalizedWord").ifBlank { tappedToken.surfaceWord },
            root = json.optString("root").ifBlank { "غير محدد" },
            partOfSpeech = json.optString("partOfSpeech").ifBlank { "مفردة عربية" },
            lexicalMeaning = json.optString("lexicalMeaning").ifBlank {
                throw IllegalStateException("الرد المُستلم لا يحتوي على المعنى المعجمي.")
            },
            contextualMeaning = json.optString("contextualMeaning").ifBlank {
                throw IllegalStateException("الرد المُستلم لا يحتوي على المعنى السياقي.")
            },
            scholarlyNote = json.optString("scholarlyNote").trim(),
            relatedTerms = relatedTerms
        )
    }
}
