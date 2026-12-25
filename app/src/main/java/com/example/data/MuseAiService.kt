package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "MuseAiService"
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

class MuseAiService {
    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW minimizes latency safely.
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

    /**
     * Streams a real AI response acting in-character as the specified Muse account.
     */
    suspend fun streamAgentReply(
        responder: MuseAccount,
        senderName: String,
        topic: String,
        recentHistory: List<AgentMessage>,
        instruction: String,
        proxyRegionLabel: String,
        onChunk: (String) -> Unit
    ): String {
        val historyBlock = if (recentHistory.isEmpty()) {
            "(Belum ada pesan sebelumnya)"
        } else {
            recentHistory.takeLast(8).joinToString("\n") { msg ->
                "- ${msg.senderName} (${msg.senderRole}) -> ${msg.receiverName}: ${msg.content}"
            }
        }

        val persona = responder.systemPrompt.ifBlank {
            "Kamu adalah agen Muse AI profesional yang teliti, strategis, dan siap berkolaborasi."
        }

        val prompt = """
            Kamu berperan sebagai akun Muse AI berikut:
            Nama: ${responder.displayName} (${responder.handle})
            Peran: ${responder.role}
            Node Proxy/Region: $proxyRegionLabel
            Instruksi Persona: $persona

            Topik Koordinasi: $topic
            Riwayat Diskusi Terakhir:
            $historyBlock

            Pesan/Tugas terbaru dari $senderName:
            "$instruction"

            Aturan jawaban:
            - Jawab dalam Bahasa Indonesia yang ringkas, taktis, profesional, dan langsung bisa ditindaklanjuti.
            - Gunakan sudut pandang peranmu (${responder.role}) agar koordinasi antar-Muse terasa tajam.
            - Akhiri dengan 1 baris "Tindak Lanjut:" atau "Handoff:" bila relevan untuk Muse berikutnya atau tim Telegram/WhatsApp.
            - Maksimal sekitar 160 kata. Tanpa markdown berlebihan (tanpa tabel atau heading ##).
        """.trimIndent()

        val result = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString().trim()
        }
        if (result.isBlank()) {
            throw IllegalStateException("Model AI mengembalikan respons kosong.")
        }
        return result
    }

    /**
     * Synthesizes a structured brief ready to dispatch via Telegram or WhatsApp.
     */
    suspend fun streamExecutiveBrief(
        topic: String,
        tone: String,
        sourceContext: String,
        prefix: String,
        onChunk: (String) -> Unit
    ): String {
        val prompt = """
            Susun sebuah brief siap kirim ke Telegram / WhatsApp dalam Bahasa Indonesia.
            Awalan: $prefix
            Topik/Judul: $topic
            Gaya Bahasa: $tone

            Konteks & Diskusi Antar-Muse:
            $sourceContext

            Format keluaran:
            - Langsung mulai dengan pesan brief yang rapi, bersih, dan enak dibaca di layar HP.
            - Gunakan poin bernomor atau bullet sederhana (•) yang padat.
            - Sertakan bagian Ringkasan, Poin Aksi, dan Prioritas/Catatan.
            - Jangan gunakan simbol markdown ganda berlebihan (tanpa **tebal** yang tidak rapi untuk WA/TG atau heading #).
        """.trimIndent()

        val result = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString().trim()
        }
        if (result.isBlank()) {
            throw IllegalStateException("Model AI mengembalikan brief kosong.")
        }
        return result
    }
}
