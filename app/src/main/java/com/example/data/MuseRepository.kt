package com.example.data

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class MuseRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val localOnly: Boolean = false
) {
    private val localAccounts = MutableStateFlow(
        listOf(
            MuseAccount(
                id = "muse-local-1",
                displayName = "Akun Muse 1",
                handle = "@muse1",
                role = "Asisten Utama",
                avatarAccent = AvatarAccent.CYAN.name,
                status = MuseStatus.ONLINE.name,
                sessionActive = true,
                loginUrl = "https://muse.ai"
            )
        )
    )
    private val localNodes = MutableStateFlow<List<ProxyNode>>(emptyList())
    private val localMessages = MutableStateFlow<List<AgentMessage>>(emptyList())
    private val localChannels = MutableStateFlow<List<ChannelConfig>>(emptyList())
    private val localBriefs = MutableStateFlow<List<BriefLog>>(emptyList())

    private fun requireUserId(): String {
        if (localOnly) return "local-muse-user"
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Silakan masuk dengan akun Google terlebih dahulu.")
        }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun <T> observeSubcollection(
        userId: String,
        collectionName: String,
        clazz: Class<T>,
        sorter: (List<T>) -> List<T>
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Sesi pengguna berubah." }
        val path = "users/$uid/$collectionName"
        emitAll(
            userDoc(uid).collection(collectionName)
                .snapshots()
                .map { snapshot ->
                    val items = snapshot.toObjects(
                        clazz,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    sorter(items)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAccounts(userId: String): Flow<List<MuseAccount>> =
        if (localOnly) localAccounts
        else observeSubcollection(userId, "muse_accounts", MuseAccount::class.java) { list ->
            list.sortedBy { it.createdAt ?: Timestamp(0, 0) }
        }

    fun observeProxyNodes(userId: String): Flow<List<ProxyNode>> =
        if (localOnly) localNodes
        else observeSubcollection(userId, "proxy_nodes", ProxyNode::class.java) { list ->
            list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    fun observeAgentMessages(userId: String): Flow<List<AgentMessage>> =
        if (localOnly) localMessages
        else observeSubcollection(userId, "agent_messages", AgentMessage::class.java) { list ->
            list.sortedBy { it.createdAt ?: Timestamp(0, 0) }
        }

    fun observeChannelConfigs(userId: String): Flow<List<ChannelConfig>> =
        if (localOnly) localChannels
        else observeSubcollection(userId, "channel_configs", ChannelConfig::class.java) { list ->
            list.sortedBy { it.channelType }
        }

    fun observeBriefLogs(userId: String): Flow<List<BriefLog>> =
        if (localOnly) localBriefs
        else observeSubcollection(userId, "brief_logs", BriefLog::class.java) { list ->
            list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    suspend fun saveAccount(account: MuseAccount): Result<String> {
        if (localOnly) {
            val cleanName = account.displayName.trim().take(80).ifBlank { "Akun Muse" }
            val newId = account.id.ifBlank { "muse-${System.currentTimeMillis()}" }
            val saved = account.copy(
                id = newId,
                displayName = cleanName,
                handle = account.handle.trim().ifBlank { "@muse" },
                role = account.role.trim().ifBlank { "Strategist" },
                loginUrl = account.loginUrl.trim().ifBlank { "https://muse.ai" }
            )
            localAccounts.value = if (localAccounts.value.any { it.id == newId }) {
                localAccounts.value.map { if (it.id == newId) saved else it }
            } else {
                localAccounts.value + saved
            }
            return Result.success(newId)
        }
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/muse_accounts"
        return try {
            val uid = requireUserId()
            val cleanName = account.displayName.trim().take(80)
            val cleanHandle = account.handle.trim().take(40).ifBlank { "@muse" }
            val cleanRole = account.role.trim().take(50).ifBlank { "Strategist" }
            require(cleanName.isNotEmpty()) { "Nama akun Muse wajib diisi." }
            val accent = AvatarAccent.fromRaw(account.avatarAccent).name
            val status = MuseStatus.fromRaw(account.status).name
            val latency = account.lastLatencyMs.coerceIn(0L, 60000L)

            val routingMode = RoutingMode.fromRaw(account.routingMode).name
            val loginMethod = LoginMethod.fromRaw(account.loginMethod).name
            val loginUrl = account.loginUrl.trim().take(500)

            val col = userDoc(uid).collection("muse_accounts")
            if (account.id.isBlank()) {
                val docRef = col.document()
                docPath = docRef.path
                val payload = mapOf(
                    "displayName" to cleanName,
                    "handle" to cleanHandle,
                    "role" to cleanRole,
                    "avatarAccent" to accent,
                    "systemPrompt" to account.systemPrompt.trim().take(1200),
                    "accountIdentifier" to account.accountIdentifier.trim().take(120),
                    "proxyNodeId" to account.proxyNodeId.trim().take(128),
                    "autoRotateVpn" to account.autoRotateVpn,
                    "routingMode" to routingMode,
                    "loginMethod" to loginMethod,
                    "loginUrl" to loginUrl,
                    "sessionActive" to account.sessionActive,
                    "status" to status,
                    "lastLatencyMs" to latency,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(docRef.id)
            } else {
                val docRef = col.document(account.id)
                docPath = docRef.path
                val payload = mapOf(
                    "displayName" to cleanName,
                    "handle" to cleanHandle,
                    "role" to cleanRole,
                    "avatarAccent" to accent,
                    "systemPrompt" to account.systemPrompt.trim().take(1200),
                    "accountIdentifier" to account.accountIdentifier.trim().take(120),
                    "proxyNodeId" to account.proxyNodeId.trim().take(128),
                    "autoRotateVpn" to account.autoRotateVpn,
                    "routingMode" to routingMode,
                    "loginMethod" to loginMethod,
                    "loginUrl" to loginUrl,
                    "sessionActive" to account.sessionActive,
                    "status" to status,
                    "lastLatencyMs" to latency,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(payload).await()
                Result.success(account.id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (account.id.isBlank()) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateAccountRouting(
        accountId: String,
        routingMode: RoutingMode,
        proxyNodeId: String? = null
    ): Result<Unit> {
        if (localOnly) {
            localAccounts.value = localAccounts.value.map {
                if (it.id == accountId) it.copy(routingMode = routingMode.name, proxyNodeId = proxyNodeId ?: it.proxyNodeId) else it
            }
            return Result.success(Unit)
        }
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/muse_accounts/$accountId"
        return try {
            val uid = requireUserId()
            require(accountId.isNotBlank()) { "ID akun tidak valid." }
            val docRef = userDoc(uid).collection("muse_accounts").document(accountId)
            docPath = docRef.path
            val payload = mutableMapOf<String, Any>(
                "routingMode" to routingMode.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (proxyNodeId != null) {
                payload["proxyNodeId"] = proxyNodeId.trim().take(128)
            }
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markAccountSession(
        accountId: String,
        sessionActive: Boolean,
        status: MuseStatus = if (sessionActive) MuseStatus.ONLINE else MuseStatus.IDLE,
        accountIdentifier: String? = null
    ): Result<Unit> {
        if (localOnly) {
            localAccounts.value = localAccounts.value.map {
                if (it.id == accountId) it.copy(sessionActive = sessionActive, status = status.name, accountIdentifier = accountIdentifier ?: it.accountIdentifier) else it
            }
            return Result.success(Unit)
        }
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/muse_accounts/$accountId"
        return try {
            val uid = requireUserId()
            require(accountId.isNotBlank()) { "ID akun tidak valid." }
            val docRef = userDoc(uid).collection("muse_accounts").document(accountId)
            docPath = docRef.path
            val payload = mutableMapOf<String, Any>(
                "sessionActive" to sessionActive,
                "status" to status.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (sessionActive) {
                payload["lastLoginAt"] = FieldValue.serverTimestamp()
            }
            if (accountIdentifier != null) {
                payload["accountIdentifier"] = accountIdentifier.trim().take(120)
            }
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateAccountStatus(
        accountId: String,
        status: MuseStatus,
        latencyMs: Long,
        proxyNodeId: String? = null
    ): Result<Unit> {
        if (localOnly) {
            localAccounts.value = localAccounts.value.map {
                if (it.id == accountId) it.copy(status = status.name, lastLatencyMs = latencyMs, proxyNodeId = proxyNodeId ?: it.proxyNodeId) else it
            }
            return Result.success(Unit)
        }
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/muse_accounts/$accountId"
        return try {
            val uid = requireUserId()
            require(accountId.isNotBlank()) { "ID akun tidak valid." }
            val docRef = userDoc(uid).collection("muse_accounts").document(accountId)
            docPath = docRef.path
            val payload = mutableMapOf<String, Any>(
                "status" to status.name,
                "lastLatencyMs" to latencyMs.coerceIn(0L, 60000L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (proxyNodeId != null) {
                payload["proxyNodeId"] = proxyNodeId.trim().take(128)
            }
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAccount(accountId: String): Result<Unit> {
        if (localOnly) {
            localAccounts.value = localAccounts.value.filterNot { it.id == accountId }
            return Result.success(Unit)
        }
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/muse_accounts/$accountId"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("muse_accounts").document(accountId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveProxyNode(node: ProxyNode): Result<String> {
        if (localOnly) {
            val newId = node.id.ifBlank { "node-${System.currentTimeMillis()}" }
            val saved = node.copy(id = newId)
            localNodes.value = if (localNodes.value.any { it.id == newId }) {
                localNodes.value.map { if (it.id == newId) saved else it }
            } else {
                listOf(saved) + localNodes.value
            }
            return Result.success(newId)
        }
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/proxy_nodes"
        return try {
            val uid = requireUserId()
            val cleanLabel = node.label.trim().take(80)
            val cleanHost = node.host.trim().take(255)
            val cleanCountry = node.countryCode.trim().uppercase().take(4).ifBlank { "SG" }
            val cleanRegion = node.regionName.trim().take(60).ifBlank { cleanCountry }
            val port = node.port.coerceIn(1L, 65535L)
            require(cleanLabel.isNotEmpty()) { "Label node proxy wajib diisi." }
            require(cleanHost.isNotEmpty()) { "Host/IP server wajib diisi." }

            val col = userDoc(uid).collection("proxy_nodes")
            if (node.id.isBlank()) {
                val docRef = col.document()
                docPath = docRef.path
                val payload = mapOf(
                    "label" to cleanLabel,
                    "countryCode" to cleanCountry,
                    "regionName" to cleanRegion,
                    "protocol" to ProxyProtocol.fromRaw(node.protocol).name,
                    "host" to cleanHost,
                    "port" to port,
                    "username" to node.username.trim().take(80),
                    "authMode" to ProxyAuthMode.fromRaw(node.authMode).name,
                    "enabled" to node.enabled,
                    "autoFailover" to node.autoFailover,
                    "lastStatus" to ProxyReachability.fromRaw(node.lastStatus).name,
                    "lastLatencyMs" to node.lastLatencyMs.coerceIn(0L, 60000L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(docRef.id)
            } else {
                val docRef = col.document(node.id)
                docPath = docRef.path
                val payload = mapOf(
                    "label" to cleanLabel,
                    "countryCode" to cleanCountry,
                    "regionName" to cleanRegion,
                    "protocol" to ProxyProtocol.fromRaw(node.protocol).name,
                    "host" to cleanHost,
                    "port" to port,
                    "username" to node.username.trim().take(80),
                    "authMode" to ProxyAuthMode.fromRaw(node.authMode).name,
                    "enabled" to node.enabled,
                    "autoFailover" to node.autoFailover,
                    "lastStatus" to ProxyReachability.fromRaw(node.lastStatus).name,
                    "lastLatencyMs" to node.lastLatencyMs.coerceIn(0L, 60000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(payload).await()
                Result.success(node.id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (node.id.isBlank()) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProxyProbeResult(
        nodeId: String,
        status: ProxyReachability,
        latencyMs: Long
    ): Result<Unit> {
        if (localOnly) {
            localNodes.value = localNodes.value.map { if (it.id == nodeId) it.copy(lastStatus = status.name, lastLatencyMs = latencyMs) else it }
            return Result.success(Unit)
        }
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/proxy_nodes/$nodeId"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("proxy_nodes").document(nodeId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "lastStatus" to status.name,
                    "lastLatencyMs" to latencyMs.coerceIn(0L, 60000L),
                    "lastCheckedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProxyNode(nodeId: String): Result<Unit> {
        if (localOnly) {
            localNodes.value = localNodes.value.filterNot { it.id == nodeId }
            return Result.success(Unit)
        }
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/proxy_nodes/$nodeId"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("proxy_nodes").document(nodeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addAgentMessage(
        senderAccountId: String,
        senderName: String,
        senderRole: String,
        receiverAccountId: String,
        receiverName: String,
        channelTopic: String,
        content: String,
        messageType: String,
        proxyLabel: String
    ): Result<String> {
        if (localOnly) {
            val id = "msg-${System.currentTimeMillis()}"
            localMessages.value = localMessages.value + AgentMessage(id = id, senderAccountId = senderAccountId, senderName = senderName, senderRole = senderRole, receiverAccountId = receiverAccountId, receiverName = receiverName, channelTopic = channelTopic, content = content, messageType = messageType, proxyLabel = proxyLabel)
            return Result.success(id)
        }
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/agent_messages"
        return try {
            val uid = requireUserId()
            val cleanContent = content.trim().take(4000)
            require(cleanContent.isNotEmpty()) { "Isi pesan tidak boleh kosong." }
            val safeType = when (messageType) {
                "USER_BRIEF", "AGENT_REPLY", "HANDOFF" -> messageType
                else -> "AGENT_REPLY"
            }
            val docRef = userDoc(uid).collection("agent_messages").document()
            docPath = docRef.path
            val payload = mapOf(
                "senderAccountId" to senderAccountId.trim().take(128),
                "senderName" to senderName.trim().take(80).ifBlank { "Muse" },
                "senderRole" to senderRole.trim().take(60),
                "receiverAccountId" to receiverAccountId.trim().take(128),
                "receiverName" to receiverName.trim().take(80).ifBlank { "Semua Muse" },
                "channelTopic" to channelTopic.trim().take(160).ifBlank { "Koordinasi Muse" },
                "content" to cleanContent,
                "messageType" to safeType,
                "proxyLabel" to proxyLabel.trim().take(80),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearAgentMessages(messageIds: List<String>): Result<Unit> {
        if (localOnly) {
            localMessages.value = emptyList()
            return Result.success(Unit)
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val batch = db.batch()
            messageIds.take(400).forEach { id ->
                if (id.isNotBlank()) {
                    batch.delete(userDoc(uid).collection("agent_messages").document(id))
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid/agent_messages")
            Result.failure(e)
        }
    }

    suspend fun saveChannelConfig(config: ChannelConfig, existsOnServer: Boolean): Result<Unit> {
        if (localOnly) {
            localChannels.value = localChannels.value.filterNot { it.channelType == config.channelType } + config
            return Result.success(Unit)
        }
        val docId = if (config.channelType.equals("WHATSAPP", ignoreCase = true)) "whatsapp" else "telegram"
        val channelType = docId.uppercase()
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/channel_configs/$docId"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("channel_configs").document(docId)
            docPath = docRef.path
            if (existsOnServer) {
                docRef.update(
                    mapOf(
                        "enabled" to config.enabled,
                        "botToken" to config.botToken.trim().take(256),
                        "chatId" to config.chatId.trim().take(128),
                        "whatsappPhone" to config.whatsappPhone.trim().take(32),
                        "webhookUrl" to config.webhookUrl.trim().take(500),
                        "defaultPrefix" to config.defaultPrefix.trim().take(160),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "channelType" to channelType,
                        "enabled" to config.enabled,
                        "botToken" to config.botToken.trim().take(256),
                        "chatId" to config.chatId.trim().take(128),
                        "whatsappPhone" to config.whatsappPhone.trim().take(32),
                        "webhookUrl" to config.webhookUrl.trim().take(500),
                        "defaultPrefix" to config.defaultPrefix.trim().take(160),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existsOnServer) OperationType.UPDATE else OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addBriefLog(
        title: String,
        body: String,
        channel: BriefChannel,
        target: String,
        sourceAccountName: String,
        tone: String,
        deliveryStatus: DeliveryStatus,
        statusNote: String
    ): Result<String> {
        if (localOnly) {
            val id = "brief-${System.currentTimeMillis()}"
            localBriefs.value = listOf(BriefLog(id = id, title = title, body = body, channel = channel.name, target = target, sourceAccountName = sourceAccountName, tone = tone, deliveryStatus = deliveryStatus.name, statusNote = statusNote)) + localBriefs.value
            return Result.success(id)
        }
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/brief_logs"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(140).ifBlank { "Brief MuseHub" }
            val cleanBody = body.trim().take(4000)
            require(cleanBody.isNotEmpty()) { "Isi brief wajib diisi." }
            val docRef = userDoc(uid).collection("brief_logs").document()
            docPath = docRef.path
            val payload = mapOf(
                "title" to cleanTitle,
                "body" to cleanBody,
                "channel" to channel.name,
                "target" to target.trim().take(200),
                "sourceAccountName" to sourceAccountName.trim().take(120),
                "tone" to tone.trim().take(40),
                "deliveryStatus" to deliveryStatus.name,
                "statusNote" to statusNote.trim().take(500),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBriefLog(briefId: String): Result<Unit> {
        if (localOnly) {
            localBriefs.value = localBriefs.value.filterNot { it.id == briefId }
            return Result.success(Unit)
        }
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/brief_logs/$briefId"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("brief_logs").document(briefId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
