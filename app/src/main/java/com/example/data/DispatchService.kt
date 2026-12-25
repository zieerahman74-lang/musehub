package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class DispatchOutcome(
    val status: DeliveryStatus,
    val note: String
)

object DispatchService {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    /**
     * Dispatches a message directly via the official Telegram Bot API over HTTPS.
     */
    suspend fun sendViaTelegramBot(
        botToken: String,
        chatId: String,
        formattedText: String
    ): DispatchOutcome = withContext(Dispatchers.IO) {
        val token = botToken.trim()
        val targetChat = chatId.trim()
        if (token.isEmpty() || targetChat.isEmpty()) {
            return@withContext DispatchOutcome(
                DeliveryStatus.FAILED,
                "Bot Token dan Chat ID Telegram wajib diisi."
            )
        }

        val url = "https://api.telegram.org/bot$token/sendMessage"
        val bodyJson = JSONObject().apply {
            put("chat_id", targetChat)
            put("text", formattedText.take(4096))
            put("disable_web_page_preview", true)
        }
        val request = Request.Builder()
            .url(url)
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    DispatchOutcome(
                        DeliveryStatus.SENT,
                        "Terkirim via Telegram Bot API (HTTP ${response.code})"
                    )
                } else {
                    val desc = try {
                        JSONObject(rawBody).optString("description").ifBlank { rawBody.take(140) }
                    } catch (_: Exception) {
                        rawBody.take(140)
                    }
                    DispatchOutcome(
                        DeliveryStatus.FAILED,
                        "Telegram menolak (HTTP ${response.code}): $desc"
                    )
                }
            }
        } catch (e: Exception) {
            DispatchOutcome(
                DeliveryStatus.FAILED,
                "Koneksi Telegram gagal: ${e.localizedMessage ?: e.javaClass.simpleName}"
            )
        }
    }

    /**
     * Optional custom WhatsApp Gateway webhook dispatch (e.g., Waha / Evolution / Baileys).
     */
    suspend fun sendViaWhatsAppWebhook(
        webhookUrl: String,
        phone: String,
        formattedText: String
    ): DispatchOutcome = withContext(Dispatchers.IO) {
        val cleanUrl = webhookUrl.trim()
        if (!cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://")) {
            return@withContext DispatchOutcome(
                DeliveryStatus.FAILED,
                "URL webhook WhatsApp harus dimulai dengan https:// atau http://"
            )
        }
        val cleanPhone = phone.filter { it.isDigit() }
        val payload = JSONObject().apply {
            put("phone", cleanPhone)
            put("message", formattedText)
            put("source", "MuseHub")
        }
        val request = Request.Builder()
            .url(cleanUrl)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        try {
            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    DispatchOutcome(
                        DeliveryStatus.SENT,
                        "Terkirim ke webhook WhatsApp (HTTP ${response.code})"
                    )
                } else {
                    DispatchOutcome(
                        DeliveryStatus.FAILED,
                        "Webhook WhatsApp gagal (HTTP ${response.code})"
                    )
                }
            }
        } catch (e: Exception) {
            DispatchOutcome(
                DeliveryStatus.FAILED,
                "Webhook error: ${e.localizedMessage ?: e.javaClass.simpleName}"
            )
        }
    }

    /**
     * Opens WhatsApp directly (or share sheet fallback) with the pre-filled brief text.
     */
    fun openWhatsAppIntent(context: Context, phone: String, message: String): DispatchOutcome {
        return try {
            val digits = phone.filter { it.isDigit() }
            if (digits.isNotEmpty()) {
                val encoded = URLEncoder.encode(message, "UTF-8")
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits?text=$encoded"))
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                DispatchOutcome(DeliveryStatus.OPENED_INTENT, "Membuka WhatsApp ke +$digits")
            } else {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, message)
                    setPackage("com.whatsapp")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val pm = context.packageManager
                if (sendIntent.resolveActivity(pm) != null) {
                    context.startActivity(sendIntent)
                    DispatchOutcome(DeliveryStatus.OPENED_INTENT, "Membuka aplikasi WhatsApp")
                } else {
                    val chooser = Intent.createChooser(
                        Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, message)
                        },
                        "Bagikan brief ke WhatsApp"
                    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                    context.startActivity(chooser)
                    DispatchOutcome(DeliveryStatus.OPENED_INTENT, "Membuka menu berbagi sistem")
                }
            }
        } catch (e: Exception) {
            DispatchOutcome(
                DeliveryStatus.FAILED,
                "Tidak dapat membuka WhatsApp: ${e.localizedMessage ?: e.javaClass.simpleName}"
            )
        }
    }

    /**
     * Opens Telegram app or system share sheet with the pre-filled brief text.
     */
    fun openTelegramIntent(context: Context, message: String): DispatchOutcome {
        return try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
                setPackage("org.telegram.messenger")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (sendIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(sendIntent)
                DispatchOutcome(DeliveryStatus.OPENED_INTENT, "Membuka aplikasi Telegram")
            } else {
                val chooser = Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, message)
                    },
                    "Bagikan brief ke Telegram"
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(chooser)
                DispatchOutcome(DeliveryStatus.OPENED_INTENT, "Membuka menu berbagi sistem")
            }
        } catch (e: Exception) {
            DispatchOutcome(
                DeliveryStatus.FAILED,
                "Tidak dapat membuka Telegram: ${e.localizedMessage ?: e.javaClass.simpleName}"
            )
        }
    }
}
