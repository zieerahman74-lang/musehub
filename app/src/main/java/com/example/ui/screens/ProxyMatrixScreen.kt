package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MuseAccount
import com.example.data.ProxyAuthMode
import com.example.data.ProxyNode
import com.example.data.ProxyProbeService
import com.example.data.ProxyProtocol
import com.example.data.ProxyReachability
import com.example.data.SUPPORTED_COUNTRY_PRESETS
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.formatTimestamp
import com.example.ui.components.reachabilityColors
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
fun ProxyMatrixScreen(
    nodes: List<ProxyNode>,
    accounts: List<MuseAccount>,
    probingNodeIds: Set<String>,
    onSaveNode: (ProxyNode, () -> Unit) -> Unit,
    onDeleteNode: (ProxyNode) -> Unit,
    onSeedPresets: () -> Unit,
    onBulkImport: (String, () -> Unit) -> Unit,
    onAutoAssignToAccounts: () -> Unit,
    onProbeNode: (ProxyNode) -> Unit,
    onProbeAll: () -> Unit,
    onToggleEnabled: (ProxyNode) -> Unit,
    onToggleFailover: (ProxyNode) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showEditor by remember { mutableStateOf(false) }
    var showBulkImport by remember { mutableStateOf(false) }
    var editingNode by remember { mutableStateOf<ProxyNode?>(null) }
    var pendingDelete by remember { mutableStateOf<ProxyNode?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 920.dp)
    ) {
        item {
            SectionHeader(
                title = "Matriks SSH Proxy & Auto-VPN",
                subtitle = "Isi otomatis, import URI massal, & bagi node ke tiap Muse",
                trailing = {
                    Button(
                        onClick = {
                            editingNode = null
                            showEditor = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanPrimary,
                            contentColor = ObsidianBg
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("add_proxy_node_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Node", style = MaterialTheme.typography.labelLarge)
                    }
                }
            )
        }

        // Auto-fill action bar
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                Button(
                    onClick = onSeedPresets,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = VioletContainer,
                        contentColor = VioletSecondary
                    ),
                    border = BorderStroke(1.dp, VioletSecondary.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("seed_proxy_presets_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Isi Otomatis (6 Negara)")
                }

                OutlinedButton(
                    onClick = { showBulkImport = true },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanPrimary),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("bulk_import_proxy_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import URI")
                }

                OutlinedButton(
                    onClick = onAutoAssignToAccounts,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, EmeraldTertiary.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldTertiary),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("auto_assign_from_proxy_button")
                ) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Bagi ke Muse")
                }
            }
        }

        // Info banner
        item {
            Surface(
                color = CyanContainer.copy(alpha = 0.45f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.padding(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = CyanPrimary,
                        modifier = Modifier
                            .size(20.dp)
                            .padding(top = 2.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Isi Otomatis Template & Import Server Nyata",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Gunakan \"Isi Otomatis (6 Negara)\" untuk membuat template SG/JP/US/DE/NL/GB, atau \"Import URI\" untuk menempel daftar server ssh:// / socks5:// / http:// milik Anda. Akun Muse yang tidak butuh VPN bisa langsung diaktifkan mode Tanpa VPN di tab Akun Muse.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (nodes.isNotEmpty()) {
            item {
                OutlinedButton(
                    onClick = onProbeAll,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, EmeraldTertiary.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldTertiary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("probe_all_nodes_button")
                ) {
                    Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Uji TCP Semua Node Aktif")
                }
            }
        }

        if (nodes.isEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    EmptyStateCard(
                        icon = Icons.Rounded.VpnLock,
                        title = "Belum ada node SSH/VPN luar",
                        message = "Klik \"Isi Otomatis (6 Negara)\" untuk mengisi node SG, JP, US, DE, NL, GB secara instan, atau import daftar URI server SSH/SOCKS5 milik Anda.",
                        actionLabel = "Isi Otomatis 6 Negara",
                        onAction = onSeedPresets
                    )
                }
            }
        } else {
            items(nodes, key = { it.id }) { node ->
                val assignedCount = accounts.count { it.proxyNodeId == node.id }
                val isProbing = node.id in probingNodeIds
                ProxyNodeCard(
                    node = node,
                    assignedCount = assignedCount,
                    isProbing = isProbing,
                    onProbe = { onProbeNode(node) },
                    onToggleEnabled = { onToggleEnabled(node) },
                    onToggleFailover = { onToggleFailover(node) },
                    onCopyCommand = {
                        val cmd = ProxyProbeService.buildTunnelCommand(node)
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("SSH Tunnel", cmd))
                        onNotify("Perintah disalin: $cmd")
                    },
                    onEdit = {
                        editingNode = node
                        showEditor = true
                    },
                    onDelete = { pendingDelete = node }
                )
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }

    if (showEditor) {
        ProxyNodeEditorSheet(
            initial = editingNode,
            onDismiss = { showEditor = false },
            onSave = { node ->
                onSaveNode(node) { showEditor = false }
            },
            onNotify = onNotify
        )
    }

    if (showBulkImport) {
        BulkImportProxySheet(
            onDismiss = { showBulkImport = false },
            onImport = { raw ->
                onBulkImport(raw) { showBulkImport = false }
            }
        )
    }

    pendingDelete?.let { target ->
        ConfirmDeleteDialog(
            title = "Hapus node proxy?",
            message = "Node \"${target.label}\" (${target.host}:${target.port}) akan dihapus.",
            onConfirm = {
                onDeleteNode(target)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
private fun ProxyNodeCard(
    node: ProxyNode,
    assignedCount: Int,
    isProbing: Boolean,
    onProbe: () -> Unit,
    onToggleEnabled: () -> Unit,
    onToggleFailover: () -> Unit,
    onCopyCommand: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val reach = ProxyReachability.fromRaw(node.lastStatus)
    val (reachFg, reachBg) = reachabilityColors(reach)
    val protocol = ProxyProtocol.fromRaw(node.protocol)
    val tunnelCmd = remember(node) { ProxyProbeService.buildTunnelCommand(node) }

    Surface(
        color = SlateSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(
            1.dp,
            if (node.enabled) SlateOutline else SlateOutline.copy(alpha = 0.4f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("proxy_node_card_${node.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = CyanContainer,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.4f)),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = node.countryCode.uppercase().take(2),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = CyanPrimary
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = node.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        StatusPill(label = reach.label, contentColor = reachFg, containerColor = reachBg)
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${node.regionName} · ${protocol.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = node.enabled, onCheckedChange = { onToggleEnabled() })
            }

            Spacer(Modifier.height(12.dp))

            Surface(
                color = SlateSurfaceHigh,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, SlateOutline.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${if (node.username.isNotBlank()) "${node.username}@" else ""}${node.host}:${node.port}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (node.lastLatencyMs > 0L) "${node.lastLatencyMs} ms" else "— ms",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (node.lastLatencyMs > 0L) EmeraldTertiary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = tunnelCmd,
                        style = MaterialTheme.typography.labelSmall,
                        color = VioletSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Dipakai $assignedCount akun Muse",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Uji: ${formatTimestamp(node.lastCheckedAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = node.autoFailover,
                        onClick = onToggleFailover,
                        leadingIcon = {
                            Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Failover") }
                    )
                    Spacer(Modifier.width(4.dp))
                    IconButton(onClick = onCopyCommand) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Salin perintah SSH tunnel",
                            tint = CyanPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onEdit) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit node proxy",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Hapus node proxy",
                            tint = RoseError,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Button(
                    onClick = onProbe,
                    enabled = !isProbing,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldContainer,
                        contentColor = EmeraldTertiary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    if (isProbing) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = EmeraldTertiary,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Uji TCP", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BulkImportProxySheet(
    onDismiss: () -> Unit,
    onImport: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var rawText by remember { mutableStateOf("") }
    val previewCount = remember(rawText) { ProxyProbeService.parseBulkProxyUris(rawText).size }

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
            Text("Import Massal SSH / VPN / Proxy", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Tempel satu server per baris. Format yang didukung:\n• ssh://user@sg1.server.com:22#SG Edge\n• socks5://user@jp1.server.com:1080\n• http://user@nl1.server.com:8080\n• wg://us1.server.com:51820\n• host:port",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = rawText,
                onValueChange = { rawText = it.take(4000) },
                label = { Text("Daftar URI Server") },
                placeholder = { Text("ssh://muse@sg1.example.com:22#SG Fast\nsocks5://jp1.example.com:1080#JP LowPing") },
                minLines = 5,
                maxLines = 8,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bulk_proxy_uri_input")
            )

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (previewCount > 0) "$previewCount node terdeteksi siap diimpor" else "Belum ada URI valid",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (previewCount > 0) EmeraldTertiary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row {
                    TextButton(onClick = onDismiss) { Text("Batal") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onImport(rawText) },
                        enabled = previewCount > 0,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanPrimary,
                            contentColor = ObsidianBg
                        ),
                        modifier = Modifier.testTag("confirm_bulk_import_button")
                    ) {
                        Text("Import ($previewCount)", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProxyNodeEditorSheet(
    initial: ProxyNode?,
    onDismiss: () -> Unit,
    onSave: (ProxyNode) -> Unit,
    onNotify: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var uriAutoFill by remember { mutableStateOf("") }
    var label by remember(initial) { mutableStateOf(initial?.label.orEmpty()) }
    var countryCode by remember(initial) { mutableStateOf(initial?.countryCode ?: "SG") }
    var regionName by remember(initial) { mutableStateOf(initial?.regionName ?: "Singapura") }
    var protocol by remember(initial) { mutableStateOf(ProxyProtocol.fromRaw(initial?.protocol.orEmpty())) }
    var host by remember(initial) { mutableStateOf(initial?.host.orEmpty()) }
    var portText by remember(initial) { mutableStateOf((initial?.port ?: 22L).toString()) }
    var username by remember(initial) { mutableStateOf(initial?.username.orEmpty()) }
    var authMode by remember(initial) { mutableStateOf(ProxyAuthMode.fromRaw(initial?.authMode.orEmpty())) }
    var autoFailover by remember(initial) { mutableStateOf(initial?.autoFailover ?: true) }

    val parsedPort = portText.toLongOrNull()?.takeIf { it in 1L..65535L }
    val valid = label.isNotBlank() && host.isNotBlank() && parsedPort != null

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
                text = if (initial == null) "Tambah Node SSH / VPN" else "Edit Node SSH / VPN",
                style = MaterialTheme.typography.headlineSmall
            )

            // Smart URI Auto-Fill row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = uriAutoFill,
                    onValueChange = { uriAutoFill = it.take(300) },
                    label = { Text("Isi Otomatis dari URI") },
                    placeholder = { Text("ssh://user@host:22#SG") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val parsed = ProxyProbeService.parseProxyUri(uriAutoFill)
                        if (parsed != null) {
                            label = parsed.label
                            countryCode = parsed.countryCode
                            regionName = parsed.regionName
                            protocol = ProxyProtocol.fromRaw(parsed.protocol)
                            host = parsed.host
                            portText = parsed.port.toString()
                            username = parsed.username
                            authMode = ProxyAuthMode.fromRaw(parsed.authMode)
                            onNotify("Kolom terisi otomatis dari URI.")
                        } else {
                            onNotify("Format URI tidak valid.")
                        }
                    },
                    enabled = uriAutoFill.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(52.dp)
                ) {
                    Text("Isi")
                }
            }

            OutlinedTextField(
                value = label,
                onValueChange = { label = it.take(80) },
                label = { Text("Nama Node") },
                placeholder = { Text("Contoh: SG Edge-01") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("proxy_label_input")
            )

            Text("Pilih Region Negara", style = MaterialTheme.typography.labelLarge)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                SUPPORTED_COUNTRY_PRESETS.forEach { preset ->
                    FilterChip(
                        selected = countryCode.equals(preset.code, ignoreCase = true),
                        onClick = {
                            countryCode = preset.code
                            regionName = preset.name
                        },
                        label = { Text("${preset.code} · ${preset.name}") }
                    )
                }
            }

            Text("Protokol", style = MaterialTheme.typography.labelLarge)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                ProxyProtocol.entries.forEach { p ->
                    FilterChip(
                        selected = protocol == p,
                        onClick = { protocol = p },
                        label = { Text(p.label) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it.trim().take(255) },
                    label = { Text("Host / IP Server") },
                    placeholder = { Text("sg1.domain.com") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1.8f)
                        .testTag("proxy_host_input")
                )
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter { ch -> ch.isDigit() }.take(5) },
                    label = { Text("Port") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = portText.isNotEmpty() && parsedPort == null,
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("proxy_port_input")
                )
            }

            OutlinedTextField(
                value = username,
                onValueChange = { username = it.take(80) },
                label = { Text("Username SSH (Opsional)") },
                placeholder = { Text("muse-ops") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text("Mode Autentikasi Server", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProxyAuthMode.entries.forEach { mode ->
                    FilterChip(
                        selected = authMode == mode,
                        onClick = { authMode = mode },
                        label = { Text(mode.label) }
                    )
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
                        Text("Jadikan Cadangan Auto-Failover", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Dipilih otomatis jika node lain tidak terjangkau.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = autoFailover, onCheckedChange = { autoFailover = it })
                }
            }

            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(onClick = onDismiss) { Text("Batal") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        onSave(
                            ProxyNode(
                                id = initial?.id.orEmpty(),
                                label = label,
                                countryCode = countryCode,
                                regionName = regionName,
                                protocol = protocol.name,
                                host = host,
                                port = parsedPort ?: 22L,
                                username = username,
                                authMode = authMode.name,
                                enabled = initial?.enabled ?: true,
                                autoFailover = autoFailover,
                                lastStatus = initial?.lastStatus ?: ProxyReachability.UNTESTED.name,
                                lastLatencyMs = initial?.lastLatencyMs ?: 0L
                            )
                        )
                    },
                    enabled = valid,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanPrimary,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier.testTag("save_proxy_button")
                ) {
                    Text(if (initial == null) "Simpan Node" else "Perbarui", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
