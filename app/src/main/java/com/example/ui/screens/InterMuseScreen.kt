package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale
import com.example.data.AgentMessage
import com.example.data.MuseAccount
import com.example.data.ProxyNode
import com.example.ui.AiStreamState
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldTertiary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RoseError
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceHigh
import com.example.ui.theme.VioletContainer
import com.example.ui.theme.VioletSecondary

@Composable
fun InterMuseScreen(
    accounts: List<MuseAccount>,
    nodes: List<ProxyNode>,
    messages: List<AgentMessage>,
    selectedSenderId: String?,
    selectedReceiverId: String?,
    chainAll: Boolean,
    activeDirectMuseId: String?,
    aiStreamState: AiStreamState,
    onSelectSender: (String?) -> Unit,
    onSelectReceiver: (String?) -> Unit,
    onSetChainAll: (Boolean) -> Unit,
    onSend: (topic: String, instruction: String, sender: MuseAccount?, receiver: MuseAccount?, chainAll: Boolean) -> Unit,
    onHandoffToBrief: () -> Unit,
    onClearHistory: () -> Unit,
    onAddAccountShortcut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var topic by remember { mutableStateOf("Rencana Kampanye & Brief Harian") }
    var instruction by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    var voiceEnabled by remember { mutableStateOf(true) }
    var lastSpokenId by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val tts = remember(context) {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                instance?.language = Locale("id", "ID")
            }
        }
        instance
    }

    DisposableEffect(tts) {
        onDispose {
            tts.stop()
            tts.shutdown()
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                instruction = if (instruction.isBlank()) spoken else "$instruction $spoken"
            }
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, aiStreamState.partialText.length) {
        if (messages.isNotEmpty() || aiStreamState.active) {
            listState.animateScrollToItem(index = (messages.size + 1).coerceAtLeast(0))
        }
        val latest = messages.lastOrNull()
        if (voiceEnabled && latest != null && latest.messageType != "USER_BRIEF" && latest.id != lastSpokenId) {
            lastSpokenId = latest.id
            tts.speak(latest.content.take(900), TextToSpeech.QUEUE_FLUSH, null, latest.id)
        }
    }

    val sender = accounts.firstOrNull { it.id == selectedSenderId } ?: accounts.firstOrNull()
    val receiver = accounts.firstOrNull { it.id == selectedReceiverId }
        ?: accounts.firstOrNull { it.id != sender?.id }
        ?: accounts.firstOrNull()

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 920.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        val activeDirectMuse = accounts.firstOrNull { it.id == activeDirectMuseId }
        SectionHeader(
            title = if (activeDirectMuse != null && !chainAll) "Mode Muse AI · ${activeDirectMuse.displayName}"
            else "Komunikasi Antar-Muse",
            subtitle = if (activeDirectMuse != null && !chainAll) "Terhubung langsung ke ${activeDirectMuse.role} tanpa halaman Google"
            else "Hubungkan agen Muse AI untuk berdiskusi & handoff tugas",
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (messages.isNotEmpty()) {
                        IconButton(onClick = { confirmClear = true }) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = "Bersihkan riwayat diskusi",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onHandoffToBrief,
                        enabled = messages.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, EmeraldTertiary.copy(alpha = 0.5f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("handoff_to_brief_button")
                    ) {
                        Icon(
                            Icons.Rounded.Summarize,
                            contentDescription = null,
                            tint = EmeraldTertiary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Brief", color = EmeraldTertiary, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        )

        Spacer(Modifier.height(10.dp))

        if (accounts.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Rounded.Groups,
                title = "Tambahkan akun Muse terlebih dahulu",
                message = "Ruang komunikasi antar-Muse memerlukan minimal 1 akun Muse (idealnya 2 atau lebih agar bisa saling handoff tugas).",
                actionLabel = "Ke Tab Akun Muse",
                onAction = onAddAccountShortcut
            )
            return@Column
        }

        // Routing selector card
        Surface(
            color = SlateSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(
                1.dp,
                if (!chainAll && activeDirectMuse != null) CyanPrimary.copy(alpha = 0.55f) else SlateOutline
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(12.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    FilterChip(
                        selected = !chainAll,
                        onClick = { onSetChainAll(false) },
                        leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp)) },
                        label = { Text("Mode Muse AI (Langsung)") }
                    )
                    FilterChip(
                        selected = chainAll,
                        onClick = { onSetChainAll(true) },
                        leadingIcon = { Icon(Icons.Rounded.Hub, null, Modifier.size(16.dp)) },
                        label = { Text("Rantai Multi-Muse (${accounts.take(3).size})") }
                    )
                }

                if (!chainAll) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        Text("Muse Aktif:", style = MaterialTheme.typography.labelSmall, color = CyanPrimary)
                        accounts.forEach { acc ->
                            FilterChip(
                                selected = receiver?.id == acc.id,
                                onClick = { onSelectReceiver(acc.id) },
                                label = { Text(acc.displayName) }
                            )
                        }
                    }
                    val activeNode = nodes.firstOrNull { it.id == receiver?.proxyNodeId }
                    val routeText = if (receiver?.routingMode == "DIRECT") {
                        "Jalur: Tanpa VPN (Koneksi Langsung)"
                    } else if (activeNode != null) {
                        "Jalur: ${activeNode.countryCode} · ${activeNode.label} (${activeNode.host})"
                    } else {
                        "Jalur: Langsung (Belum ada node SSH/VPN)"
                    }
                    Text(
                        text = "${receiver?.role.orEmpty()} · $routeText",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it.take(160) },
                    label = { Text(if (!chainAll) "Topik Sesi Muse" else "Topik Channel") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Message stream list
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (messages.isEmpty() && !aiStreamState.active) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Mulai koordinasi antar-Muse",
                        message = "Kirim satu instruksi di bawah. Agen Muse yang dipilih akan membalas secara real-time sesuai persona & node region masing-masing, lalu bisa langsung diringkas ke Telegram/WhatsApp."
                    )
                }
            }

            items(messages, key = { it.id }) { msg ->
                AgentMessageBubble(message = msg)
            }

            if (aiStreamState.active) {
                item {
                    Surface(
                        color = VioletContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, VioletSecondary.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = VioletSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${aiStreamState.speakerName} sedang merespons...",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = VioletSecondary
                                )
                            }
                            if (aiStreamState.partialText.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = aiStreamState.partialText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = !aiStreamState.error.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
            ) {
                Text(
                    text = aiStreamState.error.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = RoseError,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Composer bar
        Surface(
            color = SlateSurfaceHigh,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, SlateOutline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                IconButton(
                    onClick = {
                        voiceEnabled = !voiceEnabled
                        if (!voiceEnabled) tts.stop()
                    },
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = if (voiceEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                        contentDescription = if (voiceEnabled) "Suara AI Aktif" else "Suara AI Mati",
                        tint = if (voiceEnabled) CyanPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = {
                        try {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(
                                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                )
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Bicara ke Muse...")
                            }
                            speechLauncher.launch(intent)
                        } catch (_: Exception) {
                            // Device has no speech recognizer
                        }
                    },
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "Voice Chat (Mic)",
                        tint = VioletSecondary
                    )
                }
                OutlinedTextField(
                    value = instruction,
                    onValueChange = { instruction = it.take(1500) },
                    placeholder = {
                        Text(
                            if (chainAll) "Instruksikan tim Muse untuk berdiskusi..."
                            else "Tulis atau bicara ke ${receiver?.displayName ?: "Muse"}..."
                        )
                    },
                    maxLines = 4,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bridge_message_input")
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        onSend(topic, instruction, sender, receiver, chainAll)
                        instruction = ""
                    },
                    enabled = instruction.isNotBlank() && !aiStreamState.active,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanPrimary,
                        contentColor = ObsidianBg
                    ),
                    contentPadding = PaddingValues(14.dp),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("bridge_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Kirim ke Muse")
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }

    if (confirmClear) {
        ConfirmDeleteDialog(
            title = "Bersihkan riwayat diskusi?",
            message = "Semua ${messages.size} pesan koordinasi antar-Muse akan dihapus permanen.",
            confirmLabel = "Bersihkan",
            onConfirm = {
                onClearHistory()
                confirmClear = false
            },
            onDismiss = { confirmClear = false }
        )
    }
}

@Composable
private fun AgentMessageBubble(message: AgentMessage) {
    val isUserBrief = message.messageType == "USER_BRIEF"
    val isHandoff = message.messageType == "HANDOFF"

    val borderColor = when {
        isUserBrief -> CyanPrimary.copy(alpha = 0.4f)
        isHandoff -> EmeraldTertiary.copy(alpha = 0.4f)
        else -> VioletSecondary.copy(alpha = 0.4f)
    }
    val badgeColors = when {
        isUserBrief -> CyanPrimary to CyanContainer
        isHandoff -> EmeraldTertiary to EmeraldContainer
        else -> VioletSecondary to VioletContainer
    }
    val typeLabel = when {
        isUserBrief -> "INSTRUKSI"
        isHandoff -> "HANDOFF"
        else -> "BALASAN AI"
    }

    Surface(
        color = SlateSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${message.senderName} → ${message.receiverName}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = listOfNotNull(
                            message.senderRole.takeIf { it.isNotBlank() },
                            message.proxyLabel.takeIf { it.isNotBlank() }
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(label = typeLabel, contentColor = badgeColors.first, containerColor = badgeColors.second)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = message.content,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = message.channelTopic,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatTimestamp(message.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
