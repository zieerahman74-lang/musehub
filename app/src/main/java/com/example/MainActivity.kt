package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.VpnLock
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.configureAppCheck
import com.example.data.MuseAiService
import com.example.data.MuseRepository
import com.example.ui.AppTab
import com.example.ui.DataState
import com.example.ui.MuseHubViewModel
import com.example.ui.screens.AccountsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BriefHubScreen
import com.example.ui.screens.InterMuseScreen
import com.example.ui.screens.ProxyMatrixScreen
import com.example.ui.screens.signOutFromMuseHub
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.MuseHubTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceHigh
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // CRITICAL: Configure Firebase App Check with launch intent before setContent/ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            MuseHubTheme {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxSize()
                ) {
                    MuseHubAppRoot()
                }
            }
        }
    }
}

@Composable
private fun MuseHubAppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    val effectiveUid = user?.uid ?: "local-muse-user"
    val effectiveEmail = user?.email.orEmpty().ifBlank { "Mode Lokal (Tanpa Google)" }
    val isLocalOnly = user == null

    key(effectiveUid) {
        MuseHubWorkspace(
            currentUserId = effectiveUid,
            userEmail = effectiveEmail,
            localOnly = isLocalOnly
        )
    }
}

private data class NavDestination(
    val tab: AppTab,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val NAV_DESTINATIONS = listOf(
    NavDestination(AppTab.ACCOUNTS, Icons.Rounded.Groups, Icons.Outlined.Groups),
    NavDestination(AppTab.PROXIES, Icons.Rounded.VpnLock, Icons.Outlined.VpnLock),
    NavDestination(AppTab.BRIDGE, Icons.Rounded.Forum, Icons.Outlined.Forum),
    NavDestination(AppTab.BRIEF, Icons.Rounded.Send, Icons.Outlined.Send)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MuseHubWorkspace(
    currentUserId: String,
    userEmail: String,
    localOnly: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: MuseHubViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                MuseHubViewModel(
                    repository = MuseRepository(db, localOnly = localOnly),
                    aiService = MuseAiService(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val accountsState by viewModel.accountsState.collectAsStateWithLifecycle()
    val proxiesState by viewModel.proxiesState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val channelConfigsState by viewModel.channelConfigsState.collectAsStateWithLifecycle()
    val briefLogsState by viewModel.briefLogsState.collectAsStateWithLifecycle()
    val probingNodeIds by viewModel.probingNodeIds.collectAsStateWithLifecycle()
    val aiStreamState by viewModel.aiStreamState.collectAsStateWithLifecycle()
    val briefDraft by viewModel.briefDraft.collectAsStateWithLifecycle()
    val bridgeSenderId by viewModel.bridgeSelectedSenderId.collectAsStateWithLifecycle()
    val bridgeReceiverId by viewModel.bridgeSelectedReceiverId.collectAsStateWithLifecycle()
    val bridgeChainAll by viewModel.bridgeChainAll.collectAsStateWithLifecycle()
    val activeDirectMuseId by viewModel.activeDirectMuseId.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showSignOutDialog by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val accounts = (accountsState as? DataState.Success)?.data.orEmpty()
    val nodes = (proxiesState as? DataState.Success)?.data.orEmpty()
    val messages = (messagesState as? DataState.Success)?.data.orEmpty()
    val channelConfigs = (channelConfigsState as? DataState.Success)?.data.orEmpty()
    val briefLogs = (briefLogsState as? DataState.Success)?.data.orEmpty()
    val telegramConfig = channelConfigs.firstOrNull { it.channelType == "TELEGRAM" }
    val whatsappConfig = channelConfigs.firstOrNull { it.channelType == "WHATSAPP" }

    val isLoadingInitial = accountsState is DataState.Loading && proxiesState is DataState.Loading
    val fatalError = (accountsState as? DataState.Error)?.message
        ?: (proxiesState as? DataState.Error)?.message

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = ObsidianBg,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = CyanContainer,
                                shape = CircleShape,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.VpnLock,
                                        contentDescription = null,
                                        tint = CyanPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "MuseHub",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                )
                                if (userEmail.isNotBlank()) {
                                    Text(
                                        text = userEmail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showSignOutDialog = true },
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = "Keluar dari akun",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = SlateSurface,
                        tonalElevation = 0.dp
                    ) {
                        NAV_DESTINATIONS.forEach { dest ->
                            val selected = selectedTab == dest.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CyanPrimary,
                                    selectedTextColor = CyanPrimary,
                                    indicatorColor = CyanContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_${dest.tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = SlateSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(Modifier.height(12.dp))
                        NAV_DESTINATIONS.forEach { dest ->
                            val selected = selectedTab == dest.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.tab.label
                                    )
                                },
                                label = { Text(dest.tab.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("rail_${dest.tab.route}")
                            )
                        }
                    }
                }

                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    when {
                        isLoadingInitial -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(color = CyanPrimary)
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        "Menghubungkan ruang kerja MuseHub...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        fatalError != null && accounts.isEmpty() && nodes.isEmpty() -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp)
                            ) {
                                Text(
                                    text = "Gagal memuat data cloud: $fatalError",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        else -> {
                            when (selectedTab) {
                                AppTab.ACCOUNTS -> AccountsScreen(
                                    userEmail = userEmail,
                                    accounts = accounts,
                                    nodes = nodes,
                                    messagesCount = messages.size,
                                    briefsCount = briefLogs.size,
                                    probingNodeIds = probingNodeIds,
                                    onSaveAccount = { acc, done -> viewModel.saveAccount(acc, done) },
                                    onDeleteAccount = { viewModel.deleteAccount(it) },
                                    onToggleRoutingMode = { viewModel.toggleAccountRoutingMode(it, nodes) },
                                    onQuickLogin = { viewModel.quickLoginAccount(it, userEmail) },
                                    onQuickLogout = { viewModel.quickLogoutAccount(it) },
                                    onQuickLoginAll = { viewModel.quickLoginAllAccounts(accounts, userEmail) },
                                    onEnterMuseMode = { viewModel.enterDirectMuseMode(it) },
                                    onSeedPresets = { viewModel.seedPresetMuseAccounts(accounts, nodes) },
                                    onAutoAssignProxies = { viewModel.autoAssignProxiesToAccounts(accounts, nodes) },
                                    onProbeAccount = { viewModel.probeAccountProxy(it, nodes, accounts) },
                                    onOpenBridge = { viewModel.openBridgeForAccount(it.id) },
                                    onOpenProxies = { viewModel.selectTab(AppTab.PROXIES) },
                                    onNotify = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                )

                                AppTab.PROXIES -> ProxyMatrixScreen(
                                    nodes = nodes,
                                    accounts = accounts,
                                    probingNodeIds = probingNodeIds,
                                    onSaveNode = { node, done -> viewModel.saveProxyNode(node, done) },
                                    onDeleteNode = { viewModel.deleteProxyNode(it) },
                                    onSeedPresets = { viewModel.seedPresetProxyNodes(nodes) },
                                    onBulkImport = { raw, done -> viewModel.bulkImportProxyUris(raw, done) },
                                    onAutoAssignToAccounts = { viewModel.autoAssignProxiesToAccounts(accounts, nodes) },
                                    onProbeNode = { viewModel.probeProxyNode(it, accounts, nodes) },
                                    onProbeAll = { viewModel.probeAllNodes(nodes, accounts) },
                                    onToggleEnabled = { viewModel.toggleProxyEnabled(it) },
                                    onToggleFailover = { viewModel.toggleProxyFailover(it) },
                                    onNotify = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                )

                                AppTab.BRIDGE -> InterMuseScreen(
                                    accounts = accounts,
                                    nodes = nodes,
                                    messages = messages,
                                    selectedSenderId = bridgeSenderId,
                                    selectedReceiverId = bridgeReceiverId,
                                    chainAll = bridgeChainAll,
                                    activeDirectMuseId = activeDirectMuseId,
                                    aiStreamState = aiStreamState,
                                    onSelectSender = { viewModel.selectBridgeSender(it) },
                                    onSelectReceiver = { viewModel.selectBridgeReceiver(it) },
                                    onSetChainAll = { viewModel.setBridgeChainAll(it) },
                                    onSend = { topic, inst, sender, receiver, chainAll ->
                                        viewModel.sendInterMuseMessage(
                                            topic = topic,
                                            instruction = inst,
                                            sender = sender,
                                            receiver = receiver,
                                            chainAll = chainAll,
                                            accounts = accounts,
                                            nodes = nodes,
                                            history = messages
                                        )
                                    },
                                    onHandoffToBrief = {
                                        viewModel.handoffThreadToBrief(messages, telegramConfig)
                                    },
                                    onClearHistory = { viewModel.clearBridgeHistory(messages) },
                                    onAddAccountShortcut = { viewModel.selectTab(AppTab.ACCOUNTS) }
                                )

                                AppTab.BRIEF -> BriefHubScreen(
                                    draft = briefDraft,
                                    messages = messages,
                                    channelConfigs = channelConfigs,
                                    briefLogs = briefLogs,
                                    onUpdateDraft = { t, b, tone, ch ->
                                        viewModel.updateBriefDraft(title = t, body = b, tone = tone, channel = ch)
                                    },
                                    onSynthesizeBrief = { msgs, prefix ->
                                        viewModel.synthesizeBriefWithAi(msgs, prefix)
                                    },
                                    onSaveChannelConfig = { cfg, exists ->
                                        viewModel.saveChannelConfig(cfg, exists)
                                    },
                                    onDispatch = { intentOnly ->
                                        viewModel.dispatchBrief(context, telegramConfig, whatsappConfig, intentOnly)
                                    },
                                    onDeleteLog = { viewModel.deleteBriefLog(it) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            containerColor = SlateSurfaceHigh,
            title = { Text("Keluar dari MuseHub?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Sesi Google Anda akan ditutup. Semua akun Muse, node SSH/VPN, dan riwayat brief tetap tersimpan aman di cloud.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        signOutFromMuseHub(credentialManager, scope)
                    }
                ) {
                    Text("Keluar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) { Text("Batal") }
            }
        )
    }
}
