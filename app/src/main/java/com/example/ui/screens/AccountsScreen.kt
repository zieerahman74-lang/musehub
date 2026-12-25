package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PublicOff
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AvatarAccent
import com.example.data.LoginMethod
import com.example.data.MuseAccount
import com.example.data.MuseStatus
import com.example.data.ProxyNode
import com.example.data.ProxyReachability
import com.example.data.RoutingMode
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MuseAvatarBadge
import com.example.ui.components.MuseWebPortalDialog
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TelemetryStatCard
import com.example.ui.components.accentColor
import com.example.ui.components.formatTimestamp
import com.example.ui.components.reachabilityColors
import com.example.ui.components.statusColors
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    userEmail: String,
    accounts: List<MuseAccount>,
    nodes: List<ProxyNode>,
    messagesCount: Int,
    briefsCount: Int,
    probingNodeIds: Set<String>,
    onSaveAccount: (MuseAccount, () -> Unit) -> Unit,
    onDeleteAccount: (MuseAccount) -> Unit,
    onToggleRoutingMode: (MuseAccount) -> Unit,
    onQuickLogin: (MuseAccount) -> Unit,
    onQuickLogout: (MuseAccount) -> Unit,
    onQuickLoginAll: () -> Unit,
    onEnterMuseMode: (MuseAccount) -> Unit,
    onSeedPresets: () -> Unit,
    onAutoAssignProxies: () -> Unit,
    onProbeAccount: (MuseAccount) -> Unit,
    onOpenBridge: (MuseAccount) -> Unit,
    onOpenProxies: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showEditor by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<MuseAccount?>(null) }
    var loginSheetAccount by remember { mutableStateOf<MuseAccount?>(null) }
    var pendingDelete by remember { mutableStateOf<MuseAccount?>(null) }

    val onlineCount = remember(accounts) { accounts.count { it.status == MuseStatus.ONLINE.name } }
    val reachableNodesCount = remember(nodes) {
        nodes.count { it.lastStatus == ProxyReachability.REACHABLE.name }
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 920.dp)
    ) {
        // Hero command banner
        item {
            CommandHeroBanner(
                totalAccounts = accounts.size,
                onlineAccounts = onlineCount,
                onAddAccount = {
                    editingAccount = null
                    showEditor = true
                },
                onQuickLoginAll = onQuickLoginAll,
                onOpenProxies = onOpenProxies
            )
        }

        // Live telemetry metrics row
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                TelemetryStatCard(
                    label = "Muse Siap",
                    value = "$onlineCount/${accounts.size}",
                    icon = Icons.Rounded.Groups,
                    tint = CyanPrimary,
                    modifier = Modifier.weight(1f)
                )
                TelemetryStatCard(
                    label = "Node Aktif",
                    value = "$reachableNodesCount/${nodes.size}",
                    icon = Icons.Rounded.Router,
                    tint = EmeraldTertiary,
                    modifier = Modifier.weight(1f)
                )
                TelemetryStatCard(
                    label = "Pesan / Brief",
                    value = "$messagesCount/$briefsCount",
                    icon = Icons.Rounded.Send,
                    tint = VioletSecondary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Quick automation strip
        if (accounts.isNotEmpty()) {
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    OutlinedButton(
                        onClick = onQuickLoginAll,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, EmeraldTertiary.copy(alpha = 0.55f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldTertiary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("quick_login_all_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Masuk Semua (1-Tap)")
                    }
                    OutlinedButton(
                        onClick = onAutoAssignProxies,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.55f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanPrimary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("auto_assign_proxies_button")
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Bagi Node Otomatis")
                    }
                    OutlinedButton(
                        onClick = onSeedPresets,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, VioletSecondary.copy(alpha = 0.55f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = VioletSecondary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("seed_preset_muse_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
          nded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Template Tim")
                    }
                }
            }
        }

        // Section header
        item {
            SectionHeader(
                title = "Daftar Akun Muse",
                subtitle = "Bisa pakai SSH/VPN masing-masing atau Tanpa VPN (Langsung)",
                trailing = {
                    OutlinedButton(
                        onClick = {
                            editingAccount = null
                            showEditor = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.5f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("add_muse_account_inline_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tambah", style = MaterialTheme.typography.labelLarge)
                    }
                }
            )
        }

        if (accounts.isEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    EmptyStateCard(
                        icon = Icons.Rounded.Groups,
                        title = "Belum ada akun Muse terdaftar",
                        message = "Tambahkan akun Muse manual atau isi otomatis 3 akun tim Muse siap pakai. Setiap akun bisa memakai SSH/VPN sendiri atau jalan Tanpa VPN.",
                        actionLabel = "Tambah Akun Manual",
                        onAction = {
                            editingAccount = null
                            showEditor = true
                        }
                    )
                    OutlinedButton(
                        onClick = onSeedPresets,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, VioletSecondary.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = VioletContainer.copy(alpha = 0.4f),
                            contentColor = VioletSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("empty_seed_presets_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Isi Otomatis 3 Akun Tim Muse", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            items(accounts, key = { it.id }) { account ->
                val linkedNode = nodes.firstOrNull { it.id == account.proxyNodeId }
                val probing = linkedNode != null && linkedNode.id in probingNodeIds
                MuseAccountCard(
                    account = account,
                    linkedNode = linkedNode,
                    isProbing = probing,
                    onToggleRouting = { onToggleRoutingMode(account) },
                    onEnterMuseMode = { onEnterMuseMode(account) },
                    onOpenQuickLogin = { loginSheetAccount = account },
                    onProbe = { onProbeAccount(account) },
                    onBridge = { onOpenBridge(account) },
                    onEdit = {
                        editingAccount = account
                        showEditor = true
                    },
                    onDelete = { pendingDelete = account }
                )
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }

    if (showEditor) {
        AccountEditorSheet(
            initial = editingAccount,
            nodes = nodes,
            userEmail = userEmail,
            onDismiss = { showEditor = false },
            onSave = { updated ->
                onSaveAccount(updated) { showEditor = false }
            }
        )
    }

    loginSheetAccount?.let { selected ->
        val latest = accounts.firstOrNull { it.id == selected.id } ?: selected
        val linkedNode = nodes.firstOrNull { it.id == latest.proxyNodeId }
        QuickLoginSheet(
            account = latest,
            linkedNode = linkedNode,
            googleEmail = userEmail,
            onDismiss = { loginSheetAccount = null },
            onEnterMuseMode = {
                onEnterMuseMode(latest)
                loginSheetAccount = null
            },
            onDeactivateSession = {
                onQuickLogout(latest)
                loginSheetAccount = null
            },
            onOpenUrl = { url ->
                try {
                    val safeUrl = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                } catch (e: Exception) {
                    onNotify("Tidak bisa membuka tautan: ${e.localizedMessage ?: "URL tidak valid"}")
                }
            },
            onCopy = { label, value ->
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText(label, value))
                onNotify("$label disalin ke clipboard.")
            }
        )
    }

    pendingDelete?.let { target ->
        ConfirmDeleteDialog(
            title = "Hapus akun Muse?",
            message = "Akun \"${target.displayName}\" (${target.handle}) akan dihapus dari ruang kerja MuseHub Anda.",
            onConfirm = {
                onDeleteAccount(target)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
private fun CommandHeroBanner(
    totalAccounts: Int,
    onlineAccounts: Int,
    onAddAccount: () -> Unit,
    onQuickLoginAll: () -> Unit,
    onOpenProxies: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(SlateSurface)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_command_hero),
            contentDescription = "Banner pusat komando jaringan global MuseHub",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(178.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(178.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            ObsidianBg.copy(alpha = 0.96f),
                            ObsidianBg.copy(alpha = 0.72f),
                            Color.Transparent
                        )
                    )
                )
        )
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .height(178.dp)
                .padding(18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusPill(
                    label = if (onlineAccounts > 0) "$onlineAccounts AKTIF" else "SIAGA",
                    contentColor = if (onlineAccounts > 0) EmeraldTertiary else CyanPrimary,
                    containerColor = ObsidianBg.copy(alpha = 0.78f)
                )
                StatusPill(
                    label = "VPN / LANGSUNG",
                    contentColor = VioletSecondary,
                    containerColor = ObsidianBg.copy(alpha = 0.78f),
                    showDot = false
                )
            }
            Column {
                Text(
                    text = "Command Center Muse",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (totalAccounts == 0) "Isi otomatis tim Muse & SSH/VPN dalam satu ketukan"
                    else "$totalAccounts akun Muse terorkestrasi dengan login cepat",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                Button(
                    onClick = onAddAccount,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanPrimary,
                        contentColor = ObsidianBg
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("hero_add_account_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Akun Baru", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onOpenProxies,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SlateOutline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = ObsidianBg.copy(alpha = 0.65f),
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("hero_open_proxies_button")
                ) {
                    Icon(Icons.Rounded.VpnLock, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("SSH / VPN", style = MaterialTheme.typography.labelLarge)
                }
                if (totalAccounts > 0) {
                    OutlinedButton(
                        onClick = onQuickLoginAll,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, EmeraldTertiary.copy(alpha = 0.55f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = ObsidianBg.copy(alpha = 0.65f),
                            contentColor = EmeraldTertiary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Masuk Semua", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun MuseAccountCard(
    account: MuseAccount,
    linkedNode: ProxyNode?,
    isProbing: Boolean,
    onToggleRouting: () -> Unit,
    onEnterMuseMode: () -> Unit,
    onOpenQuickLogin: () -> Unit,
    onProbe: () -> Unit,
    onBridge: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val status = MuseStatus.fromRaw(account.status)
    val (statusFg, statusBg) = statusColors(status)
    val routingMode = RoutingMode.fromRaw(account.routingMode)
    val isDirect = routingMode == RoutingMode.DIRECT
    val loginMethod = LoginMethod.fromRaw(account.loginMethod)
    val nodeStatus = linkedNode?.let { ProxyReachability.fromRaw(it.lastStatus) }
    val nodeColors = nodeStatus?.let { reachabilityColors(it) }

    Surface(
        color = SlateSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, SlateOutline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("muse_account_card_${account.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MuseAvatarBadge(name = account.displayName, accentRaw = account.avatarAccent)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = account.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        StatusPill(label = status.label, contentColor = statusFg, containerColor = statusBg)
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${account.handle} · ${account.role}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Easy Login status strip (tap to configure session/link/token options)
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenQuickLogin)
            ) {
                StatusPill(
                    label = if (account.sessionActive) "SESI SIAP · ${loginMethod.label}" else loginMethod.label,
                    contentColor = if (account.sessionActive) EmeraldTertiary else CyanPrimary,
                    containerColor = if (account.sessionActive) EmeraldContainer else CyanContainer
                )
                Text(
                    text = account.accountIdentifier.ifBlank { "Opsi Sesi" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }

            Spacer(Modifier.height(10.dp))

            // 1-Tap Switchable Routing Strip: SSH/VPN vs Tanpa VPN (Direct)
            Surface(
                color = if (isDirect) VioletContainer.copy(alpha = 0.45f) else SlateSurfaceHigh,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    1.dp,
                    if (isDirect) VioletSecondary.copy(alpha = 0.45f) else SlateOutline.copy(alpha = 0.7f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onToggleRouting)
                    .testTag("toggle_routing_${account.id}")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isDirect) Icons.Rounded.PublicOff else Icons.Rounded.VpnLock,
                            contentDescription = null,
                            tint = if (isDirect) VioletSecondary else (nodeColors?.first ?: CyanPrimary),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = when {
                                    isDirect -> "Tanpa VPN (Koneksi Langsung)"
                                    linkedNode != null -> "${linkedNode.countryCode} · ${linkedNode.label}"
                                    else -> "SSH / VPN (ketuk untuk bagi node)"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    isDirect -> "Ketuk untuk beralih ke SSH/VPN"
                                    linkedNode != null -> "${linkedNode.host}:${linkedNode.port} · ketuk untuk Tanpa VPN"
                                    else -> "Ketuk untuk beralih ke Tanpa VPN"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!isDirect && account.autoRotateVpn) {
                            Icon(
                                imageVector = Icons.Rounded.AutoMode,
                                contentDescription = "Auto-failover VPN aktif",
                                tint = EmeraldTertiary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        if (!isDirect && account.lastLatencyMs > 0L) {
                            Text(
                                text = "${account.lastLatencyMs} ms",
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldTertiary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = "Ganti mode VPN atau Tanpa VPN",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Actions bar with full 48.dp touch targets
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onProbe, enabled = !isProbing && !isDirect) {
                        if (isProbing) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = CyanPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.NetworkCheck,
                                contentDescription = "Uji koneksi proxy akun",
                                tint = if (isDirect) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f) else CyanPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    IconButton(onClick = onEdit) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit akun Muse",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Hapus akun Muse",
                            tint = RoseError,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onBridge,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SlateOutline),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forum,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Tim", style = MaterialTheme.typography.labelLarge)
                    }

                    Button(
                        onClick = onEnterMuseMode,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanPrimary,
                            contentColor = ObsidianBg
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("quick_login_button_${account.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Masuk Muse",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickLoginSheet(
    account: MuseAccount,
    linkedNode: ProxyNode?,
    googleEmail: String,
    onDismiss: () -> Unit,
    onEnterMuseMode: () -> Unit,
    onDeactivateSession: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onCopy: (label: String, value: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val loginMethod = LoginMethod.fromRaw(account.loginMethod)
    val isDirect = RoutingMode.fromRaw(account.routingMode) == RoutingMode.DIRECT

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SlateSurfaceHigh
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MuseAvatarBadge(name = account.displayName, accentRaw = account.avatarAccent)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(account.displayName, style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${account.handle} · ${account.role}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                color = SlateSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, SlateOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Text(
                        "Metode Login: ${loginMethod.label}",
                        style = MaterialTheme.typography.titleSmall,
                        color = CyanPrimary
                    )
                    Text(
                        loginMethod.hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (isDirect) "Jalur: Tanpa VPN (Koneksi Langsung)"
                        else "Jalur: ${linkedNode?.let { "${it.countryCode} · ${it.label}" } ?: "Belum ditetapkan"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isDirect) VioletSecondary else EmeraldTertiary
                    )
                    if (account.lastLoginAt != null) {
                        Text(
                            text = "Aktif terakhir: ${formatTimestamp(account.lastLoginAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Only show Google fallback when user explicitly chose GOOGLE_SSO
            val emailToUse = if (loginMethod == LoginMethod.GOOGLE_SSO) {
                account.accountIdentifier.ifBlank { googleEmail }
            } else {
                account.accountIdentifier
            }
            if (emailToUse.isNotBlank()) {
                OutlinedButton(
                    onClick = { onCopy("Identitas Akun", emailToUse) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Salin Identitas: $emailToUse", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (account.loginUrl.isNotBlank()) {
                OutlinedButton(
                    onClick = { onOpenUrl(account.loginUrl) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Buka Halaman Login / Workspace", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Button(
                onClick = onEnterMuseMode,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanPrimary,
                    contentColor = ObsidianBg
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("confirm_quick_login_button")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "Masuk Langsung ke Mode Muse AI",
                    fontWeight = FontWeight.Bold
                )
            }

            if (account.sessionActive) {
                TextButton(
                    onClick = onDeactivateSession,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("Tandai Siaga / Keluar Sesi", color = RoseError)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountEditorSheet(
    initial: MuseAccount?,
    nodes: List<ProxyNode>,
    userEmail: String,
    onDismiss: () -> Unit,
    onSave: (MuseAccount) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var displayName by remember(initial) { mutableStateOf(initial?.displayName.orEmpty()) }
    var handle by remember(initial) { mutableStateOf(initial?.handle ?: "@muse_") }
    var role by remember(initial) { mutableStateOf(initial?.role ?: "Strategist") }
    var identifier by remember(initial) { mutableStateOf(initial?.accountIdentifier.orEmpty()) }
    var systemPrompt by remember(initial) { mutableStateOf(initial?.systemPrompt.orEmpty()) }
    var accent by remember(initial) { mutableStateOf(AvatarAccent.fromRaw(initial?.avatarAccent.orEmpty())) }
    var routingMode by remember(initial) { mutableStateOf(RoutingMode.fromRaw(initial?.routingMode.orEmpty())) }
    var loginMethod by remember(initial) { mutableStateOf(LoginMethod.fromRaw(initial?.loginMethod.orEmpty())) }
    var loginUrl by remember(initial) { mutableStateOf(initial?.loginUrl.orEmpty()) }
    var selectedNodeId by remember(initial) { mutableStateOf(initial?.proxyNodeId.orEmpty()) }
    var autoRotateVpn by remember(initial) { mutableStateOf(initial?.autoRotateVpn ?: true) }
    var nodeMenuExpanded by remember { mutableStateOf(false) }

    val rolePresets = listOf("Strategist", "Copywriter", "Analyst", "Researcher", "DevOps", "Coordinator")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SlateSurfaceHigh
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = if (initial == null) "Tambah Akun Muse" else "Edit Akun Muse",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(80) },
                label = { Text("Nama Akun Muse") },
                placeholder = { Text("Contoh: Muse Alpha — Riset") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("account_name_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = handle,
                    onValueChange = { handle = it.take(40) },
                    label = { Text("Handle") },
                    placeholder = { Text("@muse_alpha") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = role,
                    onValueChange = { role = it.take(50) },
                    label = { Text("Peran Agen") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                rolePresets.forEach { preset ->
                    FilterChip(
                        selected = role.equals(preset, ignoreCase = true),
                        onClick = { role = preset },
                        label = { Text(preset) }
                    )
                }
            }

            Text("Warna Identitas", style = MaterialTheme.typography.labelLarge)
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                AvatarAccent.entries.forEach { option ->
                    val color = accentColor(option.name)
                    val selected = accent == option
                    Surface(
                        color = if (selected) color.copy(alpha = 0.25f) else SlateSurface,
                        shape = CircleShape,
                        border = BorderStroke(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) color else SlateOutline
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { accent = option }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(color)
                            )
                        }
                    }
                }
            }

            // Easy Login section
            Text("Cara Login Mudah", style = MaterialTheme.typography.labelLarge)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                LoginMethod.entries.forEach { method ->
                    FilterChip(
                        selected = loginMethod == method,
                        onClick = { loginMethod = method },
                        label = { Text(method.label) }
                    )
                }
            }

            OutlinedTextField(
                value = identifier,
                onValueChange = { identifier = it.take(120) },
                label = { Text("Workspace ID / Email (Opsional)") },
                placeholder = { Text("Kosongkan untuk langsung Mode Muse AI") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = loginUrl,
                onValueChange = { loginUrl = it.trim().take(500) },
                label = { Text("Link Login / Workspace (Opsional)") },
                placeholder = { Text("https://workspace.muse.example") },
                leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Routing Mode section: SSH/VPN vs Tanpa VPN
            Text("Mode Koneksi Akun", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoutingMode.entries.forEach { mode ->
                    FilterChip(
                        selected = routingMode == mode,
                        onClick = { routingMode = mode },
                        leadingIcon = {
                            Icon(
                                if (mode == RoutingMode.DIRECT) Icons.Rounded.PublicOff else Icons.Rounded.VpnLock,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(mode.label) }
                    )
                }
            }

            if (routingMode == RoutingMode.PROXY_VPN) {
                val selectedNodeLabel = nodes.firstOrNull { it.id == selectedNodeId }
                    ?.let { "${it.countryCode} · ${it.label} (${it.host}:${it.port})" }
                    ?: "Pilih Otomatis / Tanpa Node"

                ExposedDropdownMenuBox(
                    expanded = nodeMenuExpanded,
                    onExpandedChange = { nodeMenuExpanded = !nodeMenuExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedNodeLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Node SSH / Proxy / VPN") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = nodeMenuExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = nodeMenuExpanded,
                        onDismissRequest = { nodeMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Tanpa Node Khusus") },
                            onClick = {
                                selectedNodeId = ""
                                nodeMenuExpanded = false
                            }
                        )
                        nodes.forEach { node ->
                            DropdownMenuItem(
                                text = { Text("${node.countryCode} · ${node.label} (${node.host}:${node.port})") },
                                onClick = {
                                    selectedNodeId = node.id
                                    nodeMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                Surface(
                    color = SlateSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SlateOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Failover VPN", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Pindah otomatis ke node aktif tercepat bila node utama gagal uji TCP.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = autoRotateVpn, onCheckedChange = { autoRotateVpn = it })
                    }
                }
            }

            OutlinedTextField(
                value = systemPrompt,
                onValueChange = { systemPrompt = it.take(1200) },
                label = { Text("Persona & Instruksi AI Muse") },
                placeholder = { Text("Contoh: Fokus analisis kompetitor dan buat poin singkat untuk brief Telegram.") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(onClick = onDismiss) { Text("Batal") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        onSave(
                            MuseAccount(
                                id = initial?.id.orEmpty(),
                                displayName = displayName,
                                handle = handle,
                                role = role,
                                avatarAccent = accent.name,
                                systemPrompt = systemPrompt,
                                accountIdentifier = identifier,
                                proxyNodeId = selectedNodeId,
                                autoRotateVpn = autoRotateVpn,
                                routingMode = routingMode.name,
                                loginMethod = loginMethod.name,
                                loginUrl = loginUrl,
                                sessionActive = initial?.sessionActive ?: false,
                                status = initial?.status ?: MuseStatus.IDLE.name,
                                lastLatencyMs = initial?.lastLatencyMs ?: 0L
                            )
                        )
                    },
                    enabled = displayName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanPrimary,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier.testTag("save_account_button")
                ) {
                    Text(if (initial == null) "Simpan Akun" else "Perbarui", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
 "Simpan Akun" else "Perbarui", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
