package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AgentMessage
import com.example.data.BriefChannel
import com.example.data.BriefLog
import com.example.data.ChannelConfig
import com.example.data.DeliveryStatus
import com.example.data.DispatchService
import com.example.data.MuseAccount
import com.example.data.MuseAiService
import com.example.data.MuseRepository
import com.example.data.MuseStatus
import com.example.data.ProxyNode
import com.example.data.ProxyProbeService
import com.example.data.ProxyReachability
import com.example.data.RoutingMode
import com.example.data.LoginMethod
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DataState<out T> {
    data object Loading : DataState<Nothing>
    data class Success<T>(val data: T) : DataState<T>
    data class Error(val message: String) : DataState<Nothing>
}

data class AiStreamState(
    val active: Boolean = false,
    val speakerName: String = "",
    val partialText: String = "",
    val error: String? = null
)

data class BriefDraftState(
    val title: String = "",
    val body: String = "",
    val tone: String = "Eksekutif",
    val sourceLabel: String = "Diskusi Antar-Muse",
    val channel: BriefChannel = BriefChannel.TELEGRAM,
    val generating: Boolean = false,
    val sending: Boolean = false
)

enum class AppTab(val route: String, val label: String) {
    ACCOUNTS("accounts", "Akun Muse"),
    PROXIES("proxies", "SSH & VPN"),
    BRIDGE("bridge", "Inter-Muse"),
    BRIEF("brief", "Brief Hub")
}

class MuseHubViewModel(
    private val repository: MuseRepository,
    private val aiService: MuseAiService,
    private val currentUserId: String
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(AppTab.ACCOUNTS)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    private val _probingNodeIds = MutableStateFlow<Set<String>>(emptySet())
    val probingNodeIds: StateFlow<Set<String>> = _probingNodeIds.asStateFlow()

    private val _aiStreamState = MutableStateFlow(AiStreamState())
    val aiStreamState: StateFlow<AiStreamState> = _aiStreamState.asStateFlow()

    private val _briefDraft = MutableStateFlow(BriefDraftState())
    val briefDraft: StateFlow<BriefDraftState> = _briefDraft.asStateFlow()

    private val _bridgeSelectedSenderId = MutableStateFlow<String?>(null)
    val bridgeSelectedSenderId: StateFlow<String?> = _bridgeSelectedSenderId.asStateFlow()

    private val _bridgeSelectedReceiverId = MutableStateFlow<String?>(null)
    val bridgeSelectedReceiverId: StateFlow<String?> = _bridgeSelectedReceiverId.asStateFlow()

    private val _bridgeChainAll = MutableStateFlow(true)
    val bridgeChainAll: StateFlow<Boolean> = _bridgeChainAll.asStateFlow()

    private val _activeDirectMuseId = MutableStateFlow<String?>(null)
    val activeDirectMuseId: StateFlow<String?> = _activeDirectMuseId.asStateFlow()

    val accountsState: StateFlow<DataState<List<MuseAccount>>> =
        wrapFlow(repository.observeAccounts(currentUserId), "gagal memuat akun Muse")

    val proxiesState: StateFlow<DataState<List<ProxyNode>>> =
        wrapFlow(repository.observeProxyNodes(currentUserId), "gagal memuat node SSH/VPN")

    val messagesState: StateFlow<DataState<List<AgentMessage>>> =
        wrapFlow(repository.observeAgentMessages(currentUserId), "gagal memuat pesan antar-Muse")

    val channelConfigsState: StateFlow<DataState<List<ChannelConfig>>> =
        wrapFlow(repository.observeChannelConfigs(currentUserId), "gagal memuat konfigurasi kanal")

    val briefLogsState: StateFlow<DataState<List<BriefLog>>> =
        wrapFlow(repository.observeBriefLogs(currentUserId), "gagal memuat riwayat brief")

    private fun <T> wrapFlow(
        source: kotlinx.coroutines.flow.Flow<List<T>>,
        fallbackError: String
    ): StateFlow<DataState<List<T>>> = source
        .map<List<T>, DataState<List<T>>> { DataState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Stream error: $fallbackError", rootError)
            emit(DataState.Error(rootError.message ?: fallbackError))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = DataState.Loading
        )

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun selectBridgeSender(accountId: String?) {
        _bridgeSelectedSenderId.value = accountId
    }

    fun selectBridgeReceiver(accountId: String?) {
        _bridgeSelectedReceiverId.value = accountId
        if (_activeDirectMuseId.value != null && accountId != null) {
            _activeDirectMuseId.value = accountId
        }
    }

    fun setBridgeChainAll(chainAll: Boolean) {
        _bridgeChainAll.value = chainAll
        if (chainAll) {
            _activeDirectMuseId.value = null
        }
    }

    fun openBridgeForAccount(accountId: String) {
        _bridgeSelectedSenderId.value = accountId
        _bridgeChainAll.value = true
        _activeDirectMuseId.value = null
        _selectedTab.value = AppTab.BRIDGE
    }

    fun enterDirectMuseMode(account: MuseAccount) {
        _bridgeSelectedReceiverId.value = account.id
        _bridgeSelectedSenderId.value = null
        _bridgeChainAll.value = false
        _activeDirectMuseId.value = account.id
        _selectedTab.value = AppTab.BRIDGE

        viewModelScope.launch {
            repository.markAccountSession(
                accountId = account.id,
                sessionActive = true,
                status = MuseStatus.ONLINE,
                accountIdentifier = null
            ).onSuccess {
                _events.tryEmit("Masuk langsung ke Mode Muse AI: ${account.displayName}.")
            }.onFailure { err ->
                _events.tryEmit(err.message ?: "Gagal mengaktifkan sesi ${account.displayName}.")
            }
        }
    }

    fun updateBriefDraft(
        title: String? = null,
        body: String? = null,
        tone: String? = null,
        channel: BriefChannel? = null,
        sourceLabel: String? = null
    ) {
        val current = _briefDraft.value
        _briefDraft.value = current.copy(
            title = title ?: current.title,
            body = body ?: current.body,
            tone = tone ?: current.tone,
            channel = channel ?: current.channel,
            sourceLabel = sourceLabel ?: current.sourceLabel
        )
    }

    fun saveAccount(account: MuseAccount, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.saveAccount(account)
            result.onSuccess {
                _events.tryEmit(
                    if (account.id.isBlank()) "Akun Muse \"${account.displayName}\" ditambahkan."
                    else "Akun Muse \"${account.displayName}\" diperbarui."
                )
                onSuccess()
            }.onFailure { err ->
                _events.tryEmit(err.message ?: "Gagal menyimpan akun Muse.")
            }
        }
    }

    fun toggleAccountStatus(account: MuseAccount) {
        viewModelScope.launch {
            val nextStatus = if (account.status == MuseStatus.ONLINE.name) {
                MuseStatus.IDLE
            } else {
                MuseStatus.ONLINE
            }
            repository.updateAccountStatus(account.id, nextStatus, account.lastLatencyMs)
                .onSuccess {
                    _events.tryEmit("${account.displayName} → ${nextStatus.label}")
                }
                .onFailure { err ->
                    _events.tryEmit(err.message ?: "Gagal mengubah status akun.")
                }
        }
    }

    fun deleteAccount(account: MuseAccount) {
        viewModelScope.launch {
            repository.deleteAccount(account.id)
                .onSuccess { _events.tryEmit("Akun \"${account.displayName}\" dihapus.") }
                .onFailure { err -> _events.tryEmit(err.message ?: "Gagal menghapus akun.") }
        }
    }

    fun saveProxyNode(node: ProxyNode, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repository.saveProxyNode(node)
                .onSuccess {
                    _events.tryEmit(
                        if (node.id.isBlank()) "Node ${node.countryCode} \"${node.label}\" disimpan."
                        else "Node \"${node.label}\" diperbarui."
                    )
                    onSuccess()
                }
                .onFailure { err ->
                    _events.tryEmit(err.message ?: "Gagal menyimpan node proxy.")
                }
        }
    }

    fun deleteProxyNode(node: ProxyNode) {
        viewModelScope.launch {
            repository.deleteProxyNode(node.id)
                .onSuccess { _events.tryEmit("Node \"${node.label}\" dihapus.") }
                .onFailure { err -> _events.tryEmit(err.message ?: "Gagal menghapus node.") }
        }
    }

    fun toggleProxyEnabled(node: ProxyNode) {
        saveProxyNode(node.copy(enabled = !node.enabled))
    }

    fun toggleProxyFailover(node: ProxyNode) {
        saveProxyNode(node.copy(autoFailover = !node.autoFailover))
    }

    fun probeProxyNode(node: ProxyNode, accounts: List<MuseAccount>, allNodes: List<ProxyNode>) {
        if (node.id in _probingNodeIds.value) return
        viewModelScope.launch {
            _probingNodeIds.value = _probingNodeIds.value + node.id
            try {
                val probe = ProxyProbeService.probeTcp(node.host, node.port.toInt())
                val status = if (probe.reachable) ProxyReachability.REACHABLE else ProxyReachability.UNREACHABLE
                repository.updateProxyProbeResult(node.id, status, probe.latencyMs)

                // Update linked accounts' latency and execute auto-failover if unreachable
                val linkedAccounts = accounts.filter { it.proxyNodeId == node.id }
                if (probe.reachable) {
                    linkedAccounts.forEach { acc ->
                        repository.updateAccountStatus(acc.id, MuseStatus.ONLINE, probe.latencyMs)
                    }
                    _events.tryEmit("${node.label}: ${probe.detail}")
                } else {
                    val failover = ProxyProbeService.selectFailoverNode(allNodes, node.id)
                    var rotated = 0
                    linkedAccounts.forEach { acc ->
                        if (acc.autoRotateVpn && failover != null) {
                            repository.updateAccountStatus(
                                acc.id,
                                MuseStatus.ONLINE,
                                failover.lastLatencyMs,
                                proxyNodeId = failover.id
                            )
                            rotated++
                        } else {
                            repository.updateAccountStatus(acc.id, MuseStatus.ERROR, 0L)
                        }
                    }
                    val note = if (rotated > 0 && failover != null) {
                        " Auto-failover memindahkan $rotated akun ke ${failover.label} (${failover.countryCode})."
                    } else ""
                    _events.tryEmit("${node.label}: ${probe.detail}$note")
                }
            } finally {
                _probingNodeIds.value = _probingNodeIds.value - node.id
            }
        }
    }

    fun probeAllNodes(nodes: List<ProxyNode>, accounts: List<MuseAccount>) {
        if (nodes.isEmpty()) {
            _events.tryEmit("Tambahkan node SSH/VPN terlebih dahulu.")
            return
        }
        nodes.filter { it.enabled }.forEach { node ->
            probeProxyNode(node, accounts, nodes)
        }
    }

    fun toggleAccountRoutingMode(account: MuseAccount, nodes: List<ProxyNode>) {
        viewModelScope.launch {
            val currentMode = RoutingMode.fromRaw(account.routingMode)
            val nextMode = if (currentMode == RoutingMode.DIRECT) RoutingMode.PROXY_VPN else RoutingMode.DIRECT
            val nextNodeId = if (nextMode == RoutingMode.PROXY_VPN && account.proxyNodeId.isBlank()) {
                val enabled = nodes.filter { it.enabled }
                val best = enabled.minByOrNull {
                    when {
                        it.lastStatus == ProxyReachability.REACHABLE.name && it.lastLatencyMs > 0L -> it.lastLatencyMs
                        it.lastStatus == ProxyReachability.REACHABLE.name -> 5000L
                        else -> 50000L
                    }
                }
                best?.id.orEmpty()
            } else {
                account.proxyNodeId
            }

            repository.updateAccountRouting(account.id, nextMode, nextNodeId)
                .onSuccess {
                    val label = if (nextMode == RoutingMode.DIRECT) {
                        "${account.displayName} sekarang berjalan Tanpa VPN (Langsung)."
                    } else {
                        val nodeName = nodes.firstOrNull { it.id == nextNodeId }?.label ?: "belum dipilih"
                        "${account.displayName} beralih ke SSH/VPN ($nodeName)."
                    }
                    _events.tryEmit(label)
                }
                .onFailure { err -> _events.tryEmit(err.message ?: "Gagal mengubah mode koneksi.") }
        }
    }

    fun quickLoginAccount(account: MuseAccount, googleEmail: String?, openMuseMode: Boolean = true) {
        if (openMuseMode) {
            enterDirectMuseMode(account)
            return
        }
        viewModelScope.launch {
            val identifier = if (LoginMethod.fromRaw(account.loginMethod) == LoginMethod.GOOGLE_SSO &&
                account.accountIdentifier.isBlank() &&
                !googleEmail.isNullOrBlank()
            ) {
                googleEmail
            } else {
                null
            }
            repository.markAccountSession(account.id, sessionActive = true, status = MuseStatus.ONLINE, accountIdentifier = identifier)
                .onSuccess {
                    _events.tryEmit("Sesi ${account.displayName} aktif (${LoginMethod.fromRaw(account.loginMethod).label}).")
                }
                .onFailure { err -> _events.tryEmit(err.message ?: "Gagal mengaktifkan sesi Muse.") }
        }
    }

    fun quickLogoutAccount(account: MuseAccount) {
        viewModelScope.launch {
            repository.markAccountSession(account.id, sessionActive = false, status = MuseStatus.IDLE)
                .onSuccess { _events.tryEmit("Sesi ${account.displayName} ditandai siaga.") }
                .onFailure { err -> _events.tryEmit(err.message ?: "Gagal memperbarui sesi.") }
        }
    }

    fun quickLoginAllAccounts(accounts: List<MuseAccount>, googleEmail: String?) {
        if (accounts.isEmpty()) {
            _events.tryEmit("Belum ada akun Muse untuk diaktifkan.")
            return
        }
        viewModelScope.launch {
            var activated = 0
            accounts.forEach { acc ->
                val identifier = if (LoginMethod.fromRaw(acc.loginMethod) == LoginMethod.GOOGLE_SSO &&
                    acc.accountIdentifier.isBlank() &&
                    !googleEmail.isNullOrBlank()
                ) googleEmail else null
                repository.markAccountSession(acc.id, sessionActive = true, status = MuseStatus.ONLINE, accountIdentifier = identifier)
                    .onSuccess { activated++ }
            }
            _events.tryEmit("$activated akun Muse siap digunakan (1-Tap Login selesai).")
        }
    }

    fun seedPresetMuseAccounts(existingAccounts: List<MuseAccount>, nodes: List<ProxyNode>) {
        viewModelScope.launch {
            val existingHandles = existingAccounts.map { it.handle.lowercase() }.toSet()
            val toAdd = ProxyProbeService.defaultMusePresets()
                .filter { it.handle.lowercase() !in existingHandles }
            if (toAdd.isEmpty()) {
                _events.tryEmit("Semua template akun Muse sudah ada.")
                return@launch
            }
            val enabledNodes = nodes.filter { it.enabled }
            var created = 0
            toAdd.forEachIndexed { idx, preset ->
                val assignedNodeId = if (preset.routingMode == RoutingMode.PROXY_VPN.name && enabledNodes.isNotEmpty()) {
                    enabledNodes[idx % enabledNodes.size].id
                } else ""
                repository.saveAccount(preset.copy(proxyNodeId = assignedNodeId)).onSuccess { created++ }
            }
            _events.tryEmit("$created template akun Muse ditambahkan.")
        }
    }

    fun seedPresetProxyNodes(existingNodes: List<ProxyNode>) {
        viewModelScope.launch {
            val existingLabels = existingNodes.map { it.label.lowercase() }.toSet()
            val toAdd = ProxyProbeService.defaultGlobalPresets()
                .filter { it.label.lowercase() !in existingLabels }
            if (toAdd.isEmpty()) {
                _events.tryEmit("Semua template node global (SG, JP, US, DE, NL, GB) sudah terisi.")
                return@launch
            }
            var created = 0
            toAdd.forEach { node ->
                repository.saveProxyNode(node).onSuccess { created++ }
            }
            _events.tryEmit("$created node template global otomatis terisi. Ganti host dengan server Anda lalu uji TCP.")
        }
    }

    fun bulkImportProxyUris(rawText: String, onSuccess: () -> Unit = {}) {
        val parsed = ProxyProbeService.parseBulkProxyUris(rawText)
        if (parsed.isEmpty()) {
            _events.tryEmit("Format belum dikenali. Gunakan mis. ssh://user@host:22 atau socks5://host:1080")
            return
        }
        viewModelScope.launch {
            var added = 0
            parsed.forEach { node ->
                repository.saveProxyNode(node).onSuccess { added++ }
            }
            _events.tryEmit("$added node SSH/VPN otomatis diimpor.")
            onSuccess()
        }
    }

    fun autoAssignProxiesToAccounts(accounts: List<MuseAccount>, nodes: List<ProxyNode>) {
        val enabledNodes = nodes.filter { it.enabled }
            .sortedBy {
                when {
                    it.lastStatus == ProxyReachability.REACHABLE.name && it.lastLatencyMs > 0L -> it.lastLatencyMs
                    it.lastStatus == ProxyReachability.REACHABLE.name -> 5000L
                    else -> 50000L
                }
            }
        if (accounts.isEmpty()) {
            _events.tryEmit("Belum ada akun Muse.")
            return
        }
        if (enabledNodes.isEmpty()) {
            _events.tryEmit("Isi atau aktifkan node SSH/VPN terlebih dahulu.")
            return
        }
        viewModelScope.launch {
            val proxyAccounts = accounts.filter { RoutingMode.fromRaw(it.routingMode) == RoutingMode.PROXY_VPN }
            if (proxyAccounts.isEmpty()) {
                _events.tryEmit("Semua akun Muse sedang dalam mode Tanpa VPN (Langsung).")
                return@launch
            }
            var assigned = 0
            proxyAccounts.forEachIndexed { idx, acc ->
                val node = enabledNodes[idx % enabledNodes.size]
                repository.updateAccountRouting(acc.id, RoutingMode.PROXY_VPN, node.id)
                    .onSuccess { assigned++ }
            }
            _events.tryEmit("$assigned akun Muse otomatis dibagi node SSH/VPN masing-masing.")
        }
    }

    fun probeAccountProxy(account: MuseAccount, nodes: List<ProxyNode>, allAccounts: List<MuseAccount>) {
        if (RoutingMode.fromRaw(account.routingMode) == RoutingMode.DIRECT) {
            _events.tryEmit("${account.displayName} berjalan dalam mode Tanpa VPN (Langsung).")
            return
        }
        val node = nodes.firstOrNull { it.id == account.proxyNodeId }
        if (node == null) {
            _events.tryEmit("${account.displayName} belum ditautkan ke node SSH/VPN.")
            return
        }
        probeProxyNode(node, allAccounts, nodes)
    }

    fun sendInterMuseMessage(
        topic: String,
        instruction: String,
        sender: MuseAccount?,
        receiver: MuseAccount?,
        chainAll: Boolean,
        accounts: List<MuseAccount>,
        nodes: List<ProxyNode>,
        history: List<AgentMessage>
    ) {
        val cleanInstruction = instruction.trim()
        if (cleanInstruction.isEmpty()) {
            _events.tryEmit("Tulis instruksi atau pesan terlebih dahulu.")
            return
        }
        if (accounts.isEmpty()) {
            _events.tryEmit("Tambahkan minimal 1 akun Muse terlebih dahulu.")
            return
        }
        if (_aiStreamState.value.active) return

        val effectiveTopic = topic.trim().ifBlank { "Koordinasi Tim Muse" }
        val targets = if (chainAll) {
            accounts.take(3)
        } else {
            listOfNotNull(receiver ?: accounts.firstOrNull())
        }
        val senderName = sender?.displayName ?: "Operator"
        val senderId = sender?.id ?: "operator"
        val senderRole = sender?.role ?: "Owner"

        viewModelScope.launch {
            _aiStreamState.value = AiStreamState(active = true, speakerName = targets.first().displayName)
            try {
                // Save initial user/sender instruction
                val senderProxy = if (sender != null && RoutingMode.fromRaw(sender.routingMode) == RoutingMode.DIRECT) {
                    "Tanpa VPN (Langsung)"
                } else {
                    nodes.firstOrNull { it.id == sender?.proxyNodeId }
                        ?.let { "${it.countryCode} · ${it.label}" } ?: "Langsung"
                }
                repository.addAgentMessage(
                    senderAccountId = senderId,
                    senderName = senderName,
                    senderRole = senderRole,
                    receiverAccountId = if (chainAll) "all" else targets.first().id,
                    receiverName = if (chainAll) "Semua Muse" else targets.first().displayName,
                    channelTopic = effectiveTopic,
                    content = cleanInstruction,
                    messageType = "USER_BRIEF",
                    proxyLabel = senderProxy
                )

                var rollingHistory = history
                var previousSpeaker = senderName
                var previousInstruction = cleanInstruction

                targets.forEachIndexed { index, target ->
                    val nodeLabel = if (RoutingMode.fromRaw(target.routingMode) == RoutingMode.DIRECT) {
                        "Tanpa VPN (Langsung)"
                    } else {
                        nodes.firstOrNull { it.id == target.proxyNodeId }
                            ?.let { "${it.countryCode} · ${it.label} (${it.protocol})" } ?: "Tanpa Node Khusus"
                    }
                    _aiStreamState.value = AiStreamState(
                        active = true,
                        speakerName = "${target.displayName} (${target.role})",
                        partialText = ""
                    )

                    val reply = aiService.streamAgentReply(
                        responder = target,
                        senderName = previousSpeaker,
                        topic = effectiveTopic,
                        recentHistory = rollingHistory,
                        instruction = previousInstruction,
                        proxyRegionLabel = nodeLabel,
                        onChunk = { partial ->
                            _aiStreamState.value = _aiStreamState.value.copy(partialText = partial)
                        }
                    )

                    val msgType = if (index < targets.lastIndex) "HANDOFF" else "AGENT_REPLY"
                    val nextReceiver = targets.getOrNull(index + 1)
                    repository.addAgentMessage(
                        senderAccountId = target.id,
                        senderName = target.displayName,
                        senderRole = target.role,
                        receiverAccountId = nextReceiver?.id ?: senderId,
                        receiverName = nextReceiver?.displayName ?: senderName,
                        channelTopic = effectiveTopic,
                        content = reply,
                        messageType = msgType,
                        proxyLabel = nodeLabel
                    )

                    val synthetic = AgentMessage(
                        senderAccountId = target.id,
                        senderName = target.displayName,
                        senderRole = target.role,
                        receiverAccountId = nextReceiver?.id ?: senderId,
                        receiverName = nextReceiver?.displayName ?: senderName,
                        channelTopic = effectiveTopic,
                        content = reply,
                        messageType = msgType,
                        proxyLabel = nodeLabel
                    )
                    rollingHistory = rollingHistory + synthetic
                    previousSpeaker = target.displayName
                    previousInstruction = reply
                }

                _aiStreamState.value = AiStreamState(active = false)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI inter-Muse timeout", e)
                _aiStreamState.value = AiStreamState(error = "Respons AI habis waktu. Coba lagi.")
                _events.tryEmit("Respons AI habis waktu. Coba lagi.")
            } catch (e: CancellationException) {
                _aiStreamState.value = AiStreamState(active = false)
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI inter-Muse error", e)
                val msg = e.localizedMessage ?: "Gagal menghasilkan balasan Muse AI."
                _aiStreamState.value = AiStreamState(error = msg)
                _events.tryEmit(msg)
            }
        }
    }

    fun clearBridgeHistory(messages: List<AgentMessage>) {
        if (messages.isEmpty()) return
        viewModelScope.launch {
            repository.clearAgentMessages(messages.map { it.id })
                .onSuccess { _events.tryEmit("Riwayat diskusi antar-Muse dibersihkan.") }
                .onFailure { err -> _events.tryEmit(err.message ?: "Gagal membersihkan riwayat.") }
        }
    }

    fun handoffThreadToBrief(messages: List<AgentMessage>, telegramConfig: ChannelConfig?) {
        val lastTopic = messages.lastOrNull()?.channelTopic ?: "Ringkasan Tim Muse"
        _briefDraft.value = _briefDraft.value.copy(
            title = lastTopic,
            sourceLabel = "Diskusi (${messages.size} pesan)"
        )
        _selectedTab.value = AppTab.BRIEF
        if (messages.isNotEmpty()) {
            synthesizeBriefWithAi(messages, telegramConfig?.defaultPrefix ?: "[MuseHub Brief]")
        }
    }

    fun synthesizeBriefWithAi(messages: List<AgentMessage>, prefix: String) {
        val draft = _briefDraft.value
        if (draft.generating) return
        val topic = draft.title.trim().ifBlank {
            messages.lastOrNull()?.channelTopic ?: "Update Harian MuseHub"
        }
        val contextText = if (messages.isNotEmpty()) {
            messages.takeLast(12).joinToString("\n") {
                "${it.senderName} (${it.senderRole}) → ${it.receiverName}: ${it.content}"
            }
        } else {
            draft.body.trim().ifBlank { "Buat brief eksekutif singkat tentang status operasional multi-akun Muse AI hari ini." }
        }

        viewModelScope.launch {
            _briefDraft.value = draft.copy(title = topic, generating = true)
            try {
                val result = aiService.streamExecutiveBrief(
                    topic = topic,
                    tone = draft.tone,
                    sourceContext = contextText,
                    prefix = prefix.ifBlank { "[MuseHub Brief]" },
                    onChunk = { partial ->
                        _briefDraft.value = _briefDraft.value.copy(body = partial)
                    }
                )
                _briefDraft.value = _briefDraft.value.copy(body = result, generating = false)
                _events.tryEmit("Brief siap dikirim ke Telegram / WhatsApp.")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Brief synthesis timeout", e)
                _briefDraft.value = _briefDraft.value.copy(generating = false)
                _events.tryEmit("Penyusunan brief habis waktu. Coba lagi.")
            } catch (e: CancellationException) {
                _briefDraft.value = _briefDraft.value.copy(generating = false)
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Brief synthesis failed", e)
                _briefDraft.value = _briefDraft.value.copy(generating = false)
                _events.tryEmit(e.localizedMessage ?: "Gagal menyusun brief AI.")
            }
        }
    }

    fun saveChannelConfig(config: ChannelConfig, existsOnServer: Boolean) {
        viewModelScope.launch {
            repository.saveChannelConfig(config, existsOnServer)
                .onSuccess {
                    val label = if (config.channelType == "WHATSAPP") "WhatsApp" else "Telegram"
                    _events.tryEmit("Konfigurasi $label disimpan.")
                }
                .onFailure { err ->
                    _events.tryEmit(err.message ?: "Gagal menyimpan konfigurasi kanal.")
                }
        }
    }

    fun dispatchBrief(
        context: Context,
        telegramConfig: ChannelConfig?,
        whatsappConfig: ChannelConfig?,
        useIntentOnly: Boolean = false
    ) {
        val draft = _briefDraft.value
        val cleanBody = draft.body.trim()
        val cleanTitle = draft.title.trim().ifBlank { "Brief MuseHub" }
        if (cleanBody.isEmpty()) {
            _events.tryEmit("Isi brief masih kosong. Tulis atau susun dengan AI dulu.")
            return
        }
        if (draft.sending) return

        val tgPrefix = telegramConfig?.defaultPrefix?.trim().orEmpty()
        val fullText = buildString {
            if (tgPrefix.isNotEmpty() && !cleanBody.startsWith(tgPrefix)) {
                append(tgPrefix).append('\n')
            }
            append(cleanTitle).append("\n\n").append(cleanBody)
        }.take(4000)

        viewModelScope.launch {
            _briefDraft.value = _briefDraft.value.copy(sending = true)
            try {
                when (draft.channel) {
                    BriefChannel.TELEGRAM -> {
                        val outcome = if (!useIntentOnly &&
                            !telegramConfig?.botToken.isNullOrBlank() &&
                            !telegramConfig?.chatId.isNullOrBlank()
                        ) {
                            DispatchService.sendViaTelegramBot(
                                telegramConfig!!.botToken,
                                telegramConfig.chatId,
                                fullText
                            )
                        } else {
                            DispatchService.openTelegramIntent(context, fullText)
                        }
                        val target = telegramConfig?.chatId?.ifBlank { "Aplikasi Telegram" } ?: "Aplikasi Telegram"
                        repository.addBriefLog(
                            title = cleanTitle,
                            body = cleanBody,
                            channel = BriefChannel.TELEGRAM,
                            target = target,
                            sourceAccountName = draft.sourceLabel,
                            tone = draft.tone,
                            deliveryStatus = outcome.status,
                            statusNote = outcome.note
                        )
                        _events.tryEmit(outcome.note)
                    }

                    BriefChannel.WHATSAPP -> {
                        val outcome = if (!useIntentOnly && !whatsappConfig?.webhookUrl.isNullOrBlank()) {
                            DispatchService.sendViaWhatsAppWebhook(
                                whatsappConfig!!.webhookUrl,
                                whatsappConfig.whatsappPhone,
                                fullText
                            )
                        } else {
                            DispatchService.openWhatsAppIntent(
                                context,
                                whatsappConfig?.whatsappPhone.orEmpty(),
                                fullText
                            )
                        }
                        val target = whatsappConfig?.whatsappPhone?.ifBlank { "Aplikasi WhatsApp" } ?: "Aplikasi WhatsApp"
                        repository.addBriefLog(
                            title = cleanTitle,
                            body = cleanBody,
                            channel = BriefChannel.WHATSAPP,
                            target = target,
                            sourceAccountName = draft.sourceLabel,
                            tone = draft.tone,
                            deliveryStatus = outcome.status,
                            statusNote = outcome.note
                        )
                        _events.tryEmit(outcome.note)
                    }

                    BriefChannel.BOTH -> {
                        val tgOutcome = if (!useIntentOnly &&
                            !telegramConfig?.botToken.isNullOrBlank() &&
                            !telegramConfig?.chatId.isNullOrBlank()
                        ) {
                            DispatchService.sendViaTelegramBot(
                                telegramConfig!!.botToken,
                                telegramConfig.chatId,
                                fullText
                            )
                        } else {
                            DispatchService.openTelegramIntent(context, fullText)
                        }
                        val waOutcome = if (!useIntentOnly && !whatsappConfig?.webhookUrl.isNullOrBlank()) {
                            DispatchService.sendViaWhatsAppWebhook(
                                whatsappConfig!!.webhookUrl,
                                whatsappConfig.whatsappPhone,
                                fullText
                            )
                        } else {
                            DispatchService.openWhatsAppIntent(
                                context,
                                whatsappConfig?.whatsappPhone.orEmpty(),
                                fullText
                            )
                        }
                        val combinedStatus = if (tgOutcome.status == DeliveryStatus.SENT || waOutcome.status == DeliveryStatus.SENT) {
                            DeliveryStatus.SENT
                        } else if (tgOutcome.status == DeliveryStatus.OPENED_INTENT || waOutcome.status == DeliveryStatus.OPENED_INTENT) {
                            DeliveryStatus.OPENED_INTENT
                        } else {
                            DeliveryStatus.FAILED
                        }
                        val note = "TG: ${tgOutcome.note} | WA: ${waOutcome.note}"
                        repository.addBriefLog(
                            title = cleanTitle,
                            body = cleanBody,
                            channel = BriefChannel.BOTH,
                            target = "${telegramConfig?.chatId.orEmpty()} / ${whatsappConfig?.whatsappPhone.orEmpty()}".trim(' ', '/'),
                            sourceAccountName = draft.sourceLabel,
                            tone = draft.tone,
                            deliveryStatus = combinedStatus,
                            statusNote = note.take(500)
                        )
                        _events.tryEmit(note)
                    }
                }
            } finally {
                _briefDraft.value = _briefDraft.value.copy(sending = false)
            }
        }
    }

    fun deleteBriefLog(log: BriefLog) {
        viewModelScope.launch {
            repository.deleteBriefLog(log.id)
                .onSuccess { _events.tryEmit("Log brief dihapus.") }
                .onFailure { err -> _events.tryEmit(err.message ?: "Gagal menghapus log brief.") }
        }
    }

    private companion object {
        const val TAG = "MuseHubVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
