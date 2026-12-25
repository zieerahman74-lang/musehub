package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

data class ProbeResult(
    val reachable: Boolean,
    val latencyMs: Long,
    val detail: String
)

object ProxyProbeService {
    private const val CONNECT_TIMEOUT_MS = 4500

    /**
     * Performs a real TCP socket handshake probe against the configured SSH/proxy endpoint
     * to measure actual reachability and round-trip connection latency.
     */
    suspend fun probeTcp(host: String, port: Int): ProbeResult = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        if (cleanHost.isEmpty()) {
            return@withContext ProbeResult(false, 0L, "Host server kosong.")
        }
        if (port !in 1..65535) {
            return@withContext ProbeResult(false, 0L, "Port harus antara 1–65535.")
        }
        val startNanos = System.nanoTime()
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(cleanHost, port), CONNECT_TIMEOUT_MS)
            }
            val elapsedMs = ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(1L)
            ProbeResult(
                reachable = true,
                latencyMs = elapsedMs,
                detail = "Handshake TCP berhasil ($elapsedMs ms)"
            )
        } catch (e: Exception) {
            val reason = e.localizedMessage?.take(120) ?: e.javaClass.simpleName
            ProbeResult(
                reachable = false,
                latencyMs = 0L,
                detail = "Gagal terhubung: $reason"
            )
        }
    }

    /**
     * Picks the lowest-latency reachable fallback node when auto-VPN failover is active.
     */
    fun selectFailoverNode(
        nodes: List<ProxyNode>,
        excludeNodeId: String
    ): ProxyNode? {
        return nodes
            .filter {
                it.id != excludeNodeId &&
                    it.enabled &&
                    it.autoFailover &&
                    it.lastStatus == ProxyReachability.REACHABLE.name
            }
            .minByOrNull { if (it.lastLatencyMs > 0L) it.lastLatencyMs else Long.MAX_VALUE }
    }

    /**
     * Generates a ready-to-run SSH dynamic SOCKS5 proxy command or endpoint string.
     */
    fun buildTunnelCommand(node: ProxyNode, localSocksPort: Int = 1080): String {
        val user = node.username.trim().ifBlank { "user" }
        return when (ProxyProtocol.fromRaw(node.protocol)) {
            ProxyProtocol.SSH_SOCKS5 ->
                "ssh -N -D $localSocksPort -p ${node.port} $user@${node.host}"
            ProxyProtocol.SSH_TLS ->
                "ssh -N -D $localSocksPort -o ServerAliveInterval=30 -p ${node.port} $user@${node.host}"
            ProxyProtocol.WIREGUARD ->
                "wg-quick up muse-${node.countryCode.lowercase()} # endpoint ${node.host}:${node.port}"
            ProxyProtocol.HTTP_PROXY ->
                "http://${if (node.username.isNotBlank()) "$user@" else ""}${node.host}:${node.port}"
        }
    }

    /**
     * Curated multi-region template presets so users can auto-fill SSH/VPN nodes in 1 tap
     * and swap in their real server host/IP anytime.
     */
    fun defaultGlobalPresets(): List<ProxyNode> = listOf(
        ProxyNode(
            label = "SG Edge-01 (Template)",
            countryCode = "SG",
            regionName = "Singapura",
            protocol = ProxyProtocol.SSH_SOCKS5.name,
            host = "sg1.proxy-anda.example",
            port = 22L,
            username = "muse-sg",
            authMode = ProxyAuthMode.KEY.name,
            enabled = true,
            autoFailover = true,
            lastStatus = ProxyReachability.UNTESTED.name
        ),
        ProxyNode(
            label = "JP Tokyo-01 (Template)",
            countryCode = "JP",
            regionName = "Jepang",
            protocol = ProxyProtocol.SSH_TLS.name,
            host = "jp1.proxy-anda.example",
            port = 443L,
            username = "muse-jp",
            authMode = ProxyAuthMode.KEY.name,
            enabled = true,
            autoFailover = true,
            lastStatus = ProxyReachability.UNTESTED.name
        ),
        ProxyNode(
            label = "US West-01 (Template)",
            countryCode = "US",
            regionName = "Amerika Serikat",
            protocol = ProxyProtocol.WIREGUARD.name,
            host = "us1.proxy-anda.example",
            port = 51820L,
            username = "muse-us",
            authMode = ProxyAuthMode.TOKEN.name,
            enabled = true,
            autoFailover = true,
            lastStatus = ProxyReachability.UNTESTED.name
        ),
        ProxyNode(
            label = "DE Frankfurt-01 (Template)",
            countryCode = "DE",
            regionName = "Jerman",
            protocol = ProxyProtocol.SSH_SOCKS5.name,
            host = "de1.proxy-anda.example",
            port = 22L,
            username = "muse-de",
            authMode = ProxyAuthMode.KEY.name,
            enabled = true,
            autoFailover = true,
            lastStatus = ProxyReachability.UNTESTED.name
        ),
        ProxyNode(
            label = "NL Amsterdam-01 (Template)",
            countryCode = "NL",
            regionName = "Belanda",
            protocol = ProxyProtocol.HTTP_PROXY.name,
            host = "nl1.proxy-anda.example",
            port = 8080L,
            username = "muse-nl",
            authMode = ProxyAuthMode.PASSWORD.name,
            enabled = true,
            autoFailover = true,
            lastStatus = ProxyReachability.UNTESTED.name
        ),
        ProxyNode(
            label = "GB London-01 (Template)",
            countryCode = "GB",
            regionName = "Inggris",
            protocol = ProxyProtocol.SSH_SOCKS5.name,
            host = "gb1.proxy-anda.example",
            port = 22L,
            username = "muse-gb",
            authMode = ProxyAuthMode.KEY.name,
            enabled = true,
            autoFailover = true,
            lastStatus = ProxyReachability.UNTESTED.name
        )
    )

    /**
     * Parses a pasted proxy/SSH URI line such as:
     * - ssh://user@sg1.domain.com:22#SG
     * - socks5://user@1.2.3.4:1080
     * - http://user@proxy.domain.com:8080
     * - wg://jp1.domain.com:51820
     * - user@host:port
     * - host:port
     */
    fun parseProxyUri(rawLine: String): ProxyNode? {
        var line = rawLine.trim()
        if (line.isEmpty() || line.startsWith("#")) return null

        var customLabel = ""
        val hashIdx = line.indexOf('#')
        if (hashIdx >= 0) {
            customLabel = line.substring(hashIdx + 1).trim()
            line = line.substring(0, hashIdx).trim()
        }

        var protocol = ProxyProtocol.SSH_SOCKS5
        val schemeIdx = line.indexOf("://")
        if (schemeIdx > 0) {
            val scheme = line.substring(0, schemeIdx).lowercase()
            line = line.substring(schemeIdx + 3)
            protocol = when {
                scheme.contains("wg") || scheme.contains("wireguard") -> ProxyProtocol.WIREGUARD
                scheme.contains("http") -> ProxyProtocol.HTTP_PROXY
                scheme.contains("tls") || scheme.contains("ssl") -> ProxyProtocol.SSH_TLS
                else -> ProxyProtocol.SSH_SOCKS5
            }
        }

        // Strip trailing path if any
        val slashIdx = line.indexOf('/')
        if (slashIdx >= 0) line = line.substring(0, slashIdx)

        var username = ""
        val atIdx = line.lastIndexOf('@')
        if (atIdx >= 0) {
            val authPart = line.substring(0, atIdx)
            username = authPart.substringBefore(':').trim()
            line = line.substring(atIdx + 1).trim()
        }

        val colonIdx = line.lastIndexOf(':')
        val host: String
        val port: Long
        if (colonIdx > 0) {
            host = line.substring(0, colonIdx).trim()
            port = line.substring(colonIdx + 1).trim().toLongOrNull()?.coerceIn(1L, 65535L) ?: defaultPortFor(protocol)
        } else {
            host = line.trim()
            port = defaultPortFor(protocol)
        }
        if (host.isEmpty()) return null

        val matchedCountry = guessCountry(customLabel.ifBlank { host })
        val label = customLabel.ifBlank { "${matchedCountry.code} ${host.substringBefore('.').uppercase()}" }.take(80)

        return ProxyNode(
            label = label,
            countryCode = matchedCountry.code,
            regionName = matchedCountry.name,
            protocol = protocol.name,
            host = host.take(255),
            port = port,
            username = username.take(80),
            authMode = if (protocol == ProxyProtocol.WIREGUARD) ProxyAuthMode.TOKEN.name else ProxyAuthMode.KEY.name,
            enabled = true,
            autoFailover = true,
            lastStatus = ProxyReachability.UNTESTED.name
        )
    }

    fun parseBulkProxyUris(rawText: String): List<ProxyNode> {
        return rawText.lines()
            .mapNotNull { parseProxyUri(it) }
            .take(20)
    }

    private fun defaultPortFor(protocol: ProxyProtocol): Long = when (protocol) {
        ProxyProtocol.SSH_SOCKS5 -> 22L
        ProxyProtocol.SSH_TLS -> 443L
        ProxyProtocol.WIREGUARD -> 51820L
        ProxyProtocol.HTTP_PROXY -> 8080L
    }

    private fun guessCountry(hint: String): CountryPreset {
        val h = hint.uppercase()
        return SUPPORTED_COUNTRY_PRESETS.firstOrNull { preset ->
            h.contains(preset.code) || h.contains(preset.name.uppercase())
        } ?: SUPPORTED_COUNTRY_PRESETS.first()
    }

    /**
     * Quick preset Muse AI team templates for 1-tap onboarding.
     */
    fun defaultMusePresets(): List<MuseAccount> = listOf(
        MuseAccount(
            displayName = "Muse Alpha",
            handle = "@muse_alpha",
            role = "Strategist",
            avatarAccent = AvatarAccent.CYAN.name,
            systemPrompt = "Fokus menyusun strategi utama, prioritas kerja, dan rencana eksekusi lintas negara.",
            routingMode = RoutingMode.PROXY_VPN.name,
            loginMethod = LoginMethod.DIRECT_MUSE.name
        ),
        MuseAccount(
            displayName = "Muse Beta",
            handle = "@muse_beta",
            role = "Copywriter",
            avatarAccent = AvatarAccent.VIOLET.name,
            systemPrompt = "Ubah ide strategis menjadi pesan singkat, tajam, dan siap kirim ke Telegram & WhatsApp.",
            routingMode = RoutingMode.PROXY_VPN.name,
            loginMethod = LoginMethod.DIRECT_MUSE.name
        ),
        MuseAccount(
            displayName = "Muse Gamma",
            handle = "@muse_gamma",
            role = "Analyst",
            avatarAccent = AvatarAccent.EMERALD.name,
            systemPrompt = "Evaluasi risiko, metrik performa, dan kualitas data sebelum brief dikirim.",
            routingMode = RoutingMode.DIRECT.name,
            loginMethod = LoginMethod.DIRECT_MUSE.name
        )
    )
}
