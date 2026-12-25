package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AvatarAccent(val label: String) {
    CYAN("Cyan"),
    VIOLET("Violet"),
    EMERALD("Emerald"),
    AMBER("Amber"),
    ROSE("Rose"),
    SKY("Sky");

    companion object {
        fun fromRaw(raw: String): AvatarAccent =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CYAN
    }
}

enum class MuseStatus(val label: String) {
    ONLINE("Online"),
    IDLE("Siaga"),
    CONNECTING("Menghubungkan"),
    ERROR("Gangguan");

    companion object {
        fun fromRaw(raw: String): MuseStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: IDLE
    }
}

enum class ProxyProtocol(val label: String) {
    SSH_SOCKS5("SSH SOCKS5"),
    SSH_TLS("SSH TLS"),
    WIREGUARD("WireGuard"),
    HTTP_PROXY("HTTP Proxy");

    companion object {
        fun fromRaw(raw: String): ProxyProtocol =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SSH_SOCKS5
    }
}

enum class ProxyAuthMode(val label: String) {
    KEY("SSH Key"),
    PASSWORD("Password"),
    TOKEN("Token");

    companion object {
        fun fromRaw(raw: String): ProxyAuthMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: KEY
    }
}

enum class ProxyReachability(val label: String) {
    REACHABLE("Terjangkau"),
    UNREACHABLE("Tidak Terjangkau"),
    UNTESTED("Belum Diuji");

    companion object {
        fun fromRaw(raw: String): ProxyReachability =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNTESTED
    }
}

enum class BriefChannel(val label: String) {
    TELEGRAM("Telegram"),
    WHATSAPP("WhatsApp"),
    BOTH("Telegram & WA");

    companion object {
        fun fromRaw(raw: String): BriefChannel =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TELEGRAM
    }
}

enum class DeliveryStatus(val label: String) {
    SENT("Terkirim"),
    OPENED_INTENT("Dibuka di Aplikasi"),
    FAILED("Gagal"),
    DRAFT("Draf");

    companion object {
        fun fromRaw(raw: String): DeliveryStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DRAFT
    }
}

enum class RoutingMode(val label: String) {
    PROXY_VPN("SSH / VPN"),
    DIRECT("Tanpa VPN");

    companion object {
        fun fromRaw(raw: String): RoutingMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PROXY_VPN
    }
}

enum class LoginMethod(val label: String, val hint: String) {
    DIRECT_MUSE("Langsung Muse AI", "Masuk langsung ke ruang chat & mode Muse AI tanpa halaman Google"),
    SESSION_LINK("Link / Web", "Buka tautan workspace Muse lalu masuk ke mode AI"),
    API_TOKEN("Token / Key", "Salin referensi kunci/workspace untuk autentikasi instan"),
    OTP_EMAIL("Email / OTP", "Salin email akun untuk login OTP sekali ketuk"),
    GOOGLE_SSO("Google 1-Tap", "Opsional: memakai identitas Google perangkat");

    companion object {
        fun fromRaw(raw: String): LoginMethod =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DIRECT_MUSE
    }
}

@Keep
@IgnoreExtraProperties
data class MuseAccount(
    @DocumentId val id: String = "",
    val displayName: String = "",
    val handle: String = "",
    val role: String = "",
    val avatarAccent: String = AvatarAccent.CYAN.name,
    val systemPrompt: String = "",
    val accountIdentifier: String = "",
    val proxyNodeId: String = "",
    val autoRotateVpn: Boolean = true,
    val routingMode: String = RoutingMode.PROXY_VPN.name,
    val loginMethod: String = LoginMethod.DIRECT_MUSE.name,
    val loginUrl: String = "",
    val sessionActive: Boolean = false,
    val lastLoginAt: Timestamp? = null,
    val status: String = MuseStatus.IDLE.name,
    val lastLatencyMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProxyNode(
    @DocumentId val id: String = "",
    val label: String = "",
    val countryCode: String = "SG",
    val regionName: String = "Singapura",
    val protocol: String = ProxyProtocol.SSH_SOCKS5.name,
    val host: String = "",
    val port: Long = 22L,
    val username: String = "",
    val authMode: String = ProxyAuthMode.KEY.name,
    val enabled: Boolean = true,
    val autoFailover: Boolean = true,
    val lastStatus: String = ProxyReachability.UNTESTED.name,
    val lastLatencyMs: Long = 0L,
    val lastCheckedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AgentMessage(
    @DocumentId val id: String = "",
    val senderAccountId: String = "",
    val senderName: String = "",
    val senderRole: String = "",
    val receiverAccountId: String = "",
    val receiverName: String = "",
    val channelTopic: String = "",
    val content: String = "",
    val messageType: String = "USER_BRIEF",
    val proxyLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChannelConfig(
    @DocumentId val id: String = "",
    val channelType: String = "TELEGRAM",
    val enabled: Boolean = false,
    val botToken: String = "",
    val chatId: String = "",
    val whatsappPhone: String = "",
    val webhookUrl: String = "",
    val defaultPrefix: String = "[MuseHub Brief]",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BriefLog(
    @DocumentId val id: String = "",
    val title: String = "",
    val body: String = "",
    val channel: String = BriefChannel.TELEGRAM.name,
    val target: String = "",
    val sourceAccountName: String = "",
    val tone: String = "Eksekutif",
    val deliveryStatus: String = DeliveryStatus.DRAFT.name,
    val statusNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class CountryPreset(
    val code: String,
    val name: String,
    val flag: String
)

val SUPPORTED_COUNTRY_PRESETS = listOf(
    CountryPreset("SG", "Singapura", "SG"),
    CountryPreset("JP", "Jepang", "JP"),
    CountryPreset("US", "Amerika Serikat", "US"),
    CountryPreset("DE", "Jerman", "DE"),
    CountryPreset("NL", "Belanda", "NL"),
    CountryPreset("GB", "Inggris", "GB"),
    CountryPreset("KR", "Korea Selatan", "KR"),
    CountryPreset("AU", "Australia", "AU"),
    CountryPreset("CH", "Swiss", "CH"),
    CountryPreset("FR", "Prancis", "FR")
)
