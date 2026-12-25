package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AgentMessage
import com.example.data.BriefChannel
import com.example.data.BriefLog
import com.example.data.ChannelConfig
import com.example.data.DeliveryStatus
import com.example.ui.BriefDraftState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.deliveryColors
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RoseError
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceHigh
import com.example.ui.theme.TelegramTint
import com.example.ui.theme.VioletContainer
import com.example.ui.theme.VioletSecondary
import com.example.ui.theme.WhatsAppTint

@Composable
fun BriefHubScreen(
    draft: BriefDraftState,
    messages: List<AgentMessage>,
    channelConfigs: List<ChannelConfig>,
    briefLogs: List<BriefLog>,
    onUpdateDraft: (title: String?, body: String?, tone: String?, channel: BriefChannel?) -> Unit,
    onSynthesizeBrief: (List<AgentMessage>, String) -> Unit,
    onSaveChannelConfig: (ChannelConfig, Boolean) -> Unit,
    onDispatch: (useIntentOnly: Boolean) -> Unit,
    onDeleteLog: (BriefLog) -> Unit,
    modifier: Modifier = Modifier
) {
    val telegramConfig = channelConfigs.firstOrNull { it.channelType == "TELEGRAM" }
    val whatsappConfig = channelConfigs.firstOrNull { it.channelType == "WHATSAPP" }

    var showConfigPanel by remember { mutableStateOf(false) }

    val tones = listOf("Eksekutif", "Poin Cepat", "Laporan Teknis", "Pesan Tim")

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 920.dp)
    ) {
        item {
            SectionHeader(
                title = "Brief Hub Telegram & WA",
                subtitle = "Susun ringkasan AI & kirim langsung ke kanal tim",
                trailing = {
                    OutlinedButton(
                        onClick = { showConfigPanel = !showConfigPanel },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SlateOutline),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("toggle_channel_config_button")
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Integrasi", style = MaterialTheme.typography.labelLarge)
                        Icon(
                            if (showConfigPanel) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            )
        }

        // Collapsible Telegram & WhatsApp config panel
        item {
            AnimatedVisibility(visible = showConfigPanel) {
                ChannelIntegrationCard(
                    telegramConfig = telegramConfig,
                    whatsappConfig = whatsappConfig,
                    onSave = onSaveChannelConfig
                )
            }
        }

        // Brief status summary badges
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val tgReady = !telegramConfig?.botToken.isNullOrBlank() && !telegramConfig?.chatId.isNullOrBlank()
                val waReady = !whatsappConfig?.whatsappPhone.isNullOrBlank() || !whatsappConfig?.webhookUrl.isNullOrBlank()
                Surface(
                    color = SlateSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, TelegramTint.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showConfigPanel = true }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Telegram Bot", style = MaterialTheme.typography.titleSmall, color = TelegramTint)
                        Text(
                            text = if (tgReady) "API Siap · ${telegramConfig?.chatId}" else "Mode Share / Belum diset",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    color = SlateSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, WhatsAppTint.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showConfigPanel = true }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("WhatsApp", style = MaterialTheme.typography.titleSmall, color = WhatsAppTint)
                        Text(
                            text = if (waReady) {
                                whatsappConfig?.whatsappPhone?.takeIf { it.isNotBlank() }?.let { "+$it" }
                                    ?: "Webhook Aktif"
                            } else "Mode Deep-link / Share",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Composer card
        item {
            Surface(
                color = SlateSurface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, SlateOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text("Kanal Tujuan", style = MaterialTheme.typography.labelLarge)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        BriefChannel.entries.forEach { channel ->
                            FilterChip(
                                selected = draft.channel == channel,
                                onClick = { onUpdateDraft(null, null, null, channel) },
                                label = { Text(channel.label) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = draft.title,
                        onValueChange = { onUpdateDraft(it.take(140), null, null, null) },
                        label = { Text("Judul Brief") },
                        placeholder = { Text("Contoh: Ringkasan Strategi Harian") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("brief_title_input")
                    )

                    Text("Gaya Brief AI", style = MaterialTheme.typography.labelLarge)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        tones.forEach { t ->
                            FilterChip(
                                selected = draft.tone == t,
                                onClick = { onUpdateDraft(null, null, t, null) },
                                label = { Text(t) }
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            onSynthesizeBrief(messages, telegramConfig?.defaultPrefix ?: "[MuseHub Brief]")
                        },
                        enabled = !draft.generating,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, VioletSecondary.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = VioletContainer.copy(alpha = 0.4f),
                            contentColor = VioletSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("generate_ai_brief_button")
                    ) {
                        if (draft.generating) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = VioletSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Menyusun brief dengan Muse AI...")
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (messages.isNotEmpty()) "Susun Brief dari ${messages.size} Pesan Antar-Muse"
                                else "Susun Brief dengan AI"
                            )
                        }
                    }

                    OutlinedTextField(
                        value = draft.body,
                        onValueChange = { onUpdateDraft(null, it.take(4000), null, null) },
                        label = { Text("Isi Brief") },
                        placeholder = { Text("Tulis manual atau klik Susun Brief dengan AI di atas...") },
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("brief_body_input")
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = { onDispatch(false) },
                            enabled = draft.body.isNotBlank() && !draft.sending && !draft.generating,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanPrimary,
                                contentColor = ObsidianBg
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("dispatch_brief_button")
                        ) {
                            if (draft.sending) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = ObsidianBg,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Kirim Brief", fontWeight = FontWeight.Bold)
                            }
                        }

                        OutlinedButton(
                            onClick = { onDispatch(true) },
                            enabled = draft.body.isNotBlank() && !draft.sending,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SlateOutline),
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("share_brief_intent_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Buka langsung di aplikasi", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Buka App")
                        }
                    }
                }
            }
        }

        // Delivery log history
        item {
            SectionHeader(
                title = "Riwayat Pengiriman Brief",
                subtitle = "${briefLogs.size} brief tercatat di cloud"
            )
        }

        if (briefLogs.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Chat,
                    title = "Belum ada brief terkirim",
                    message = "Susun brief dari diskusi antar-Muse atau tulis manual, lalu kirim ke Telegram atau WhatsApp untuk melihat status pengirimannya di sini."
                )
            }
        } else {
            items(briefLogs, key = { it.id }) { log ->
                BriefLogCard(log = log, onDelete = { onDeleteLog(log) })
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun ChannelIntegrationCard(
    telegramConfig: ChannelConfig?,
    whatsappConfig: ChannelConfig?,
    onSave: (ChannelConfig, Boolean) -> Unit
) {
    var tgEnabled by remember(telegramConfig) { mutableStateOf(telegramConfig?.enabled ?: true) }
    var tgToken by remember(telegramConfig) { mutableStateOf(telegramConfig?.botToken.orEmpty()) }
    var tgChatId by remember(telegramConfig) { mutableStateOf(telegramConfig?.chatId.orEmpty()) }
    var tgPrefix by remember(telegramConfig) { mutableStateOf(telegramConfig?.defaultPrefix ?: "[MuseHub Brief]") }
    var revealToken by remember { mutableStateOf(false) }

    var waEnabled by remember(whatsappConfig) { mutableStateOf(whatsappConfig?.enabled ?: true) }
    var waPhone by remember(whatsappConfig) { mutableStateOf(whatsappConfig?.whatsappPhone.orEmpty()) }
    var waWebhook by remember(whatsappConfig) { mutableStateOf(whatsappConfig?.webhookUrl.orEmpty()) }

    Surface(
        color = SlateSurfaceHigh,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Pengaturan Telegram Bot API", style = MaterialTheme.typography.titleMedium, color = TelegramTint)
                Switch(checked = tgEnabled, onCheckedChange = { tgEnabled = it })
            }

            OutlinedTextField(
                value = tgToken,
                onValueChange = { tgToken = it.trim().take(256) },
                label = { Text("Bot Token (@BotFather)") },
                singleLine = true,
                visualTransformation = if (revealToken) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { revealToken = !revealToken }) {
                        Icon(
                            if (revealToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Tampilkan atau sembunyikan bot token"
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = tgChatId,
                    onValueChange = { tgChatId = it.trim().take(128) },
                    label = { Text("Chat / Channel ID") },
                    placeholder = { Text("-100... atau @channel") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = tgPrefix,
                    onValueChange = { tgPrefix = it.take(160) },
                    label = { Text("Prefix") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Button(
                onClick = {
                    onSave(
                        ChannelConfig(
                            id = "telegram",
                            channelType = "TELEGRAM",
                            enabled = tgEnabled,
                            botToken = tgToken,
                            chatId = tgChatId,
                            defaultPrefix = tgPrefix
                        ),
                        telegramConfig != null
                    )
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TelegramTint,
                    contentColor = ObsidianBg
                )
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Simpan Telegram", fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(4.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Pengaturan WhatsApp", style = MaterialTheme.typography.titleMedium, color = WhatsAppTint)
                Switch(checked = waEnabled, onCheckedChange = { waEnabled = it })
            }

            OutlinedTextField(
                value = waPhone,
                onValueChange = { waPhone = it.filter { ch -> ch.isDigit() }.take(32) },
                label = { Text("Nomor Tujuan WhatsApp (kode negara)") },
                placeholder = { Text("6281234567890") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = waWebhook,
                onValueChange = { waWebhook = it.trim().take(500) },
                label = { Text("Webhook Gateway WA (Opsional)") },
                placeholder = { Text("https://wa-gateway.anda/send") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    onSave(
                        ChannelConfig(
                            id = "whatsapp",
                            channelType = "WHATSAPP",
                            enabled = waEnabled,
                            whatsappPhone = waPhone,
                            webhookUrl = waWebhook,
                            defaultPrefix = tgPrefix
                        ),
                        whatsappConfig != null
                    )
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WhatsAppTint,
                    contentColor = ObsidianBg
                )
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Simpan WhatsApp", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun BriefLogCard(
    log: BriefLog,
    onDelete: () -> Unit
) {
    val status = DeliveryStatus.fromRaw(log.deliveryStatus)
    val (fg, bg) = deliveryColors(status)

    Surface(
        color = SlateSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, SlateOutline),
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
                        text = log.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${log.channel} · ${log.target.ifBlank { "Share" }} · ${formatTimestamp(log.createdAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(label = status.label, contentColor = fg, containerColor = bg)
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Hapus log brief",
                        tint = RoseError,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = log.body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
            if (log.statusNote.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = log.statusNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = fg.copy(alpha = 0.9f)
                )
            }
        }
    }
}
