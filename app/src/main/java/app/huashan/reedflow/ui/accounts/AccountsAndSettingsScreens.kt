package app.huashan.reedflow.ui.accounts

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import android.content.ClipboardManager
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.huashan.reedflow.BuildConfig
import app.huashan.reedflow.model.AccountProvider
import app.huashan.reedflow.model.DiscoveredFeedCandidate
import app.huashan.reedflow.model.MinifluxAuthMode
import app.huashan.reedflow.model.ReaderPreferences
import app.huashan.reedflow.model.SwipeAction
import app.huashan.reedflow.model.SyncAccount
import app.huashan.reedflow.sync.GithubReleaseUpdate
import app.huashan.reedflow.sync.SelfUpdateStatus
import java.io.File
import app.huashan.reedflow.ui.RemoteBitmapLoader
import app.huashan.reedflow.ui.components.FeedFaviconBadge
import app.huashan.reedflow.ui.components.MonochromeChevronLeftGlyph
import app.huashan.reedflow.ui.components.MonochromeCloseGlyph
import app.huashan.reedflow.ui.components.MonochromeRefreshGlyph
import app.huashan.reedflow.ui.theme.AppearanceMode
import app.huashan.reedflow.ui.theme.LocalReedFlowPalette

@Composable
fun AddAndAccountsScreen(
    accounts: List<SyncAccount>,
    existingFolders: List<String>,
    localFeedCount: Int,
    isDiscovering: Boolean,
    discoveredCandidate: DiscoveredFeedCandidate?,
    isConnectingAccount: Boolean,
    bitmapLoader: RemoteBitmapLoader,
    onBack: () -> Unit,
    onDiscoverUrl: (String) -> Unit,
    onClearDiscovered: () -> Unit,
    onSubscribe: (DiscoveredFeedCandidate, String) -> Unit,
    onOpenConnectMiniflux: () -> Unit,
    onConnectFeedbin: (String, String, () -> Unit) -> Unit,
    onConnectInoreader: (String, () -> Unit) -> Unit,
    onImportOpmlText: (String) -> Unit,
    onProvideExportOpmlText: () -> String
) {
    BackHandler(onBack = onBack)
    val palette = LocalReedFlowPalette.current
    val context = LocalContext.current

    var urlInput by rememberSaveable { mutableStateOf("") }
    var selectedFolder by rememberSaveable {
        mutableStateOf(existingFolders.firstOrNull() ?: "中文资讯")
    }
    var showFolderDialog by remember { mutableStateOf(false) }
    var activeCloudDialog by remember { mutableStateOf<AccountProvider?>(null) }

    val importOpmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val xml = context.contentResolver.openInputStream(uri)?.use {
                    it.bufferedReader(Charsets.UTF_8).readText()
                }.orEmpty()
                if (xml.isNotBlank()) onImportOpmlText(xml)
            }
        }
    }

    val exportOpmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/x-opml")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val xml = onProvideExportOpmlText()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(xml.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    Scaffold(
        containerColor = palette.timelineBg,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.timelineBg)
                    .statusBarsPadding()
                    .height(48.dp)
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    MonochromeChevronLeftGlyph(tint = palette.primaryInk, size = 20.dp)
                }
                Text(
                    text = "Done",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = palette.primaryInk,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onBack)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
        ) {
            Text(
                text = "Add & Accounts",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.primaryInk
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "Local feeds, OPML, or cloud sync",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.mutedInk
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Smart RSS / URL Discovery Input
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.inputBg)
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = palette.primaryInk,
                        fontSize = 15.5.sp
                    ),
                    cursorBrush = SolidColor(palette.primaryInk),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Search
                    ),
                    keyboardActions = KeyboardActions(
                        onSearch = { onDiscoverUrl(urlInput) }
                    ),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (urlInput.isEmpty()) {
                            Text(
                                text = "https://sspai.com/feed or site URL",
                                fontSize = 15.5.sp,
                                color = palette.mutedInk
                            )
                        }
                        inner()
                    }
                )
                if (isDiscovering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 1.6.dp,
                        color = palette.primaryInk
                    )
                } else if (urlInput.isNotBlank()) {
                    Text(
                        text = "Discover",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.primaryInk,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { onDiscoverUrl(urlInput) }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clickable {
                                urlInput = ""
                                onClearDiscovered()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        MonochromeCloseGlyph(tint = palette.mutedInk, size = 15.dp)
                    }
                }
            }

            if (discoveredCandidate != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.selectedRowBg)
                        .padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FeedFaviconBadge(
                            title = discoveredCandidate.title,
                            iconUrl = discoveredCandidate.iconUrl,
                            loader = bitmapLoader,
                            size = 20.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = discoveredCandidate.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.primaryInk
                            )
                            Text(
                                text = "${discoveredCandidate.feedUrl} · ${discoveredCandidate.formatLabel}",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.mutedInk,
                                maxLines = 1
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Folder: $selectedFolder ›",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.secondaryInk,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { showFolderDialog = true }
                                .padding(vertical = 4.dp)
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.buttonBg)
                                .clickable { onSubscribe(discoveredCandidate, selectedFolder) }
                                .padding(horizontal = 16.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = "Subscribe",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.buttonFg
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(26.dp))
            Text(
                text = "CLOUD & LOCAL ACCOUNTS",
                style = MaterialTheme.typography.labelSmall,
                color = palette.mutedInk
            )
            Spacer(modifier = Modifier.height(10.dp))

            // 1. On-Device Local RSS
            AccountProviderRow(
                title = "On-Device Local RSS",
                subtitle = "Offline SQLite storage & direct RSS/Atom/JSON",
                badgeText = "Active · $localFeedCount feeds",
                onClick = {}
            )

            // 2. Miniflux (First-Class Self-Hosted Docker REST API v1)
            val minifluxAcct = accounts.firstOrNull { it.provider == AccountProvider.MINIFLUX }
            AccountProviderRow(
                title = "Miniflux",
                subtitle = minifluxAcct?.let { "${it.serverUrl} · Native REST API v1" }
                    ?: "Native REST API v1 · API Token or Password",
                badgeText = if (minifluxAcct != null) "Synced ›" else "Connect ›",
                onClick = onOpenConnectMiniflux
            )

            // 3. Feedbin
            val feedbinAcct = accounts.firstOrNull { it.provider == AccountProvider.FEEDBIN }
            AccountProviderRow(
                title = "Feedbin",
                subtitle = feedbinAcct?.username ?: "Sync subscriptions, unread & starred via Feedbin API",
                badgeText = if (feedbinAcct != null) "Connected ›" else "Connect ›",
                onClick = { activeCloudDialog = AccountProvider.FEEDBIN }
            )

            // 4. Inoreader
            val inoreaderAcct = accounts.firstOrNull { it.provider == AccountProvider.INOREADER }
            AccountProviderRow(
                title = "Inoreader",
                subtitle = inoreaderAcct?.username ?: "Sign in with Inoreader OAuth 2.0 Bearer Token",
                badgeText = if (inoreaderAcct != null) "Connected ›" else "Connect ›",
                onClick = { activeCloudDialog = AccountProvider.INOREADER }
            )

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "OPML MIGRATION",
                style = MaterialTheme.typography.labelSmall,
                color = palette.mutedInk
            )
            Spacer(modifier = Modifier.height(10.dp))

            AccountProviderRow(
                title = "Import OPML File",
                subtitle = "Import folders and feeds from local XML",
                badgeText = "↑",
                onClick = { importOpmlLauncher.launch(arrayOf("*/*")) }
            )
            AccountProviderRow(
                title = "Export OPML Backup",
                subtitle = "Export all subscriptions as portable OPML 2.0",
                badgeText = "↓",
                onClick = { exportOpmlLauncher.launch("reedflow-subscriptions.opml") }
            )

            Spacer(modifier = Modifier.height(32.dp))
        }
    }

    if (showFolderDialog) {
        var customFolder by remember { mutableStateOf(selectedFolder) }
        AlertDialog(
            onDismissRequest = { showFolderDialog = false },
            containerColor = palette.readerBg,
            title = { Text("Choose Folder", color = palette.primaryInk) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    existingFolders.distinct().take(6).forEach { folder ->
                        Text(
                            text = folder,
                            color = palette.primaryInk,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .clickable {
                                    selectedFolder = folder
                                    showFolderDialog = false
                                }
                                .padding(vertical = 6.dp, horizontal = 4.dp)
                        )
                    }
                    MonochromeInputBox(
                        value = customFolder,
                        placeholder = "Or enter new folder name",
                        onValueChange = { customFolder = it }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (customFolder.isNotBlank()) selectedFolder = customFolder.trim()
                    showFolderDialog = false
                }) {
                    Text("OK", color = palette.primaryInk)
                }
            }
        )
    }

    val dialogProvider = activeCloudDialog
    if (dialogProvider != null) {
        CloudAccountDialog(
            provider = dialogProvider,
            isConnecting = isConnectingAccount,
            onDismiss = { activeCloudDialog = null },
            onConnectFeedbin = { email, cred ->
                onConnectFeedbin(email, cred) { activeCloudDialog = null }
            },
            onConnectInoreader = { token ->
                onConnectInoreader(token) { activeCloudDialog = null }
            }
        )
    }
}

@Composable
fun ConnectMinifluxScreen(
    existingAccount: SyncAccount?,
    preferences: ReaderPreferences,
    isConnecting: Boolean,
    onCancel: () -> Unit,
    onUpdatePreference: ((ReaderPreferences) -> ReaderPreferences) -> Unit,
    onTestConnection: (String, MinifluxAuthMode, String, String) -> Unit,
    onVerifyAndSync: (String, MinifluxAuthMode, String, String) -> Unit
) {
    BackHandler(onBack = onCancel)
    val palette = LocalReedFlowPalette.current
    val context = LocalContext.current

    var authMode by rememberSaveable {
        mutableStateOf(existingAccount?.authMode ?: MinifluxAuthMode.API_TOKEN)
    }
    var serverUrl by rememberSaveable {
        mutableStateOf(existingAccount?.serverUrl ?: "")
    }
    var username by rememberSaveable {
        mutableStateOf(existingAccount?.username ?: "")
    }
    var secretInput by rememberSaveable { mutableStateOf("") }
    var secretVisible by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        containerColor = palette.timelineBg,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.timelineBg)
                    .statusBarsPadding()
                    .height(48.dp)
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "‹ Cancel",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.secondaryInk,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onCancel)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
                Text(
                    text = "Test",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = palette.primaryInk,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = !isConnecting) {
                            onTestConnection(serverUrl, authMode, username, secretInput)
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.timelineBg)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.buttonBg)
                        .clickable(enabled = !isConnecting) {
                            onVerifyAndSync(serverUrl, authMode, username, secretInput)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isConnecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = palette.buttonFg
                        )
                    } else {
                        Text(
                            text = "Verify & Start Sync",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.buttonFg
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Text(
                text = "Connect Miniflux",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.primaryInk
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "Native Miniflux REST API v1 (/v1/entries)",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.mutedInk
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Two-segment authentication mode switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.inputBg)
                    .padding(3.dp)
            ) {
                listOf(
                    MinifluxAuthMode.API_TOKEN to "API Token (Recommended)",
                    MinifluxAuthMode.BASIC_CREDENTIAL to "Username & Password"
                ).forEach { (mode, label) ->
                    val selected = authMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (selected) palette.readerBg else androidx.compose.ui.graphics.Color.Transparent)
                            .clickable { authMode = mode }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                            color = if (selected) palette.primaryInk else palette.secondaryInk
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text("SERVER URL", style = MaterialTheme.typography.labelSmall, color = palette.mutedInk)
            Spacer(modifier = Modifier.height(6.dp))
            MonochromeInputBox(
                value = serverUrl,
                placeholder = "https://rss.example.com",
                keyboardType = KeyboardType.Uri,
                onValueChange = { serverUrl = it }
            )

            if (authMode == MinifluxAuthMode.BASIC_CREDENTIAL) {
                Spacer(modifier = Modifier.height(16.dp))
                Text("USERNAME", style = MaterialTheme.typography.labelSmall, color = palette.mutedInk)
                Spacer(modifier = Modifier.height(6.dp))
                MonochromeInputBox(
                    value = username,
                    placeholder = "Miniflux username",
                    onValueChange = { username = it }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = if (authMode == MinifluxAuthMode.API_TOKEN) "API KEY (X-AUTH-TOKEN)" else "PASSWORD",
                style = MaterialTheme.typography.labelSmall,
                color = palette.mutedInk
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.inputBg)
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = secretInput,
                    onValueChange = { secretInput = it },
                    singleLine = true,
                    visualTransformation = if (secretVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    textStyle = TextStyle(color = palette.primaryInk, fontSize = 14.sp),
                    cursorBrush = SolidColor(palette.primaryInk),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (secretInput.isEmpty()) {
                            Text(
                                text = "••••••••••••••••••••••••",
                                fontSize = 14.sp,
                                color = palette.mutedInk
                            )
                        }
                        inner()
                    }
                )
                Text(
                    text = if (secretVisible) "Hide" else "Show",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.secondaryInk,
                    modifier = Modifier
                        .clickable { secretVisible = !secretVisible }
                        .padding(horizontal = 6.dp)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(palette.elevatedBg)
                        .clickable {
                            val sysClip = context.getSystemService(ClipboardManager::class.java)
                            val pasted = sysClip?.primaryClip?.getItemAt(0)
                                ?.coerceToText(context)?.toString()?.trim()
                            if (!pasted.isNullOrEmpty()) {
                                secretInput = pasted
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("Paste", fontSize = 11.5.sp, color = palette.primaryInk)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Generate an API key in Miniflux → Settings → API Keys. Credentials are encrypted on-device via Android Keystore.",
                style = MaterialTheme.typography.labelMedium,
                color = palette.mutedInk
            )

            Spacer(modifier = Modifier.height(22.dp))
            HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
            Spacer(modifier = Modifier.height(18.dp))

            Text("MINIFLUX SYNC OPTIONS", style = MaterialTheme.typography.labelSmall, color = palette.mutedInk)
            Spacer(modifier = Modifier.height(10.dp))

            MonochromeToggleRow(
                title = "Sync Server-Fetched Full Content (changed_at)",
                subtitle = "Updates local cache when Miniflux crawler enriches full text",
                checked = preferences.syncChangedContent,
                onCheckedChange = { enabled ->
                    onUpdatePreference { it.copy(syncChangedContent = enabled) }
                }
            )
            MonochromeToggleRow(
                title = "Use Miniflux Fetch-Content on ☰ Tap",
                subtitle = "Calls PUT /v1/entries/{id}/fetch-content before local parser",
                checked = preferences.useMinifluxFetchContent,
                onCheckedChange = { enabled ->
                    onUpdatePreference { it.copy(useMinifluxFetchContent = enabled) }
                }
            )
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
fun SettingsAndSyncScreen(
    accounts: List<SyncAccount>,
    preferences: ReaderPreferences,
    cacheSizeLabel: String,
    isSyncing: Boolean,
    selfUpdateEnabled: Boolean,
    hasGithubUpdateToken: Boolean,
    selfUpdateStatus: SelfUpdateStatus,
    onBack: () -> Unit,
    onRefreshNow: () -> Unit,
    onOpenAddAccounts: () -> Unit,
    onOpenConnectMiniflux: () -> Unit,
    onRemoveAccount: (SyncAccount) -> Unit,
    onUpdatePreference: ((ReaderPreferences) -> ReaderPreferences) -> Unit,
    onClearCaches: () -> Unit,
    onOpenPrivacyAndLicenses: () -> Unit,
    onSaveGithubToken: (String) -> Unit,
    onCheckSelfUpdate: () -> Unit,
    onDownloadUpdate: (GithubReleaseUpdate) -> Unit,
    onInstallDownloadedApk: (File) -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalReedFlowPalette.current
    val context = LocalContext.current
    var showTokenDialog by remember { mutableStateOf(false) }

    val primaryCloud = accounts.firstOrNull { it.provider != AccountProvider.LOCAL }
    val statusLine = if (isSyncing) {
        "Syncing feeds…"
    } else if (primaryCloud != null) {
        "${primaryCloud.title} · Synced"
    } else {
        "On-Device Local RSS · Ready"
    }

    Scaffold(
        containerColor = palette.timelineBg,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.timelineBg)
                    .statusBarsPadding()
                    .height(48.dp)
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    MonochromeChevronLeftGlyph(tint = palette.primaryInk, size = 20.dp)
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onRefreshNow),
                    contentAlignment = Alignment.Center
                ) {
                    MonochromeRefreshGlyph(tint = palette.primaryInk, size = 19.dp)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
        ) {
            Text(
                text = "Settings & Sync",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.primaryInk
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = statusLine,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.mutedInk
            )

            Spacer(modifier = Modifier.height(22.dp))
            Text("CONNECTED ACCOUNTS", style = MaterialTheme.typography.labelSmall, color = palette.mutedInk)
            Spacer(modifier = Modifier.height(8.dp))

            accounts.forEach { acct ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (acct.provider != AccountProvider.LOCAL) palette.selectedRowBg else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable {
                            if (acct.provider == AccountProvider.MINIFLUX) onOpenConnectMiniflux()
                            else onOpenAddAccounts()
                        }
                        .padding(horizontal = 10.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(acct.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = palette.primaryInk)
                        Text(
                            text = if (acct.serverUrl.isNotBlank()) acct.serverUrl else "Local storage · OPML portable",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.mutedInk
                        )
                    }
                    if (acct.provider != AccountProvider.LOCAL) {
                        Text(
                            text = "Remove",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.secondaryInk,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { onRemoveAccount(acct) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    } else {
                        Text("Ready", style = MaterialTheme.typography.labelMedium, color = palette.mutedInk)
                    }
                }
            }

            AccountProviderRow(
                title = "Add Miniflux / Feedbin / Inoreader",
                subtitle = "Connect self-hosted Docker or cloud sync",
                badgeText = "Add ›",
                onClick = onOpenAddAccounts
            )

            val intervals = listOf(15, 30, 60, 0)
            SettingValueRow(
                title = "Background Refresh",
                valueLabel = if (preferences.syncIntervalMinutes == 0) "Manual only ›"
                else "Every ${preferences.syncIntervalMinutes} minutes ›",
                onClick = {
                    val idx = intervals.indexOf(preferences.syncIntervalMinutes)
                    val next = intervals[(idx + 1) % intervals.size]
                    onUpdatePreference { it.copy(syncIntervalMinutes = next) }
                }
            )

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
            Spacer(modifier = Modifier.height(16.dp))

            Text("GESTURES & READER", style = MaterialTheme.typography.labelSmall, color = palette.mutedInk)
            Spacer(modifier = Modifier.height(8.dp))

            SettingValueRow(
                title = "Swipe Right on Article",
                valueLabel = "${preferences.swipeRightAction.label} ›",
                onClick = {
                    val all = SwipeAction.entries
                    val next = all[(all.indexOf(preferences.swipeRightAction) + 1) % all.size]
                    onUpdatePreference { it.copy(swipeRightAction = next) }
                }
            )
            SettingValueRow(
                title = "Swipe Left on Article",
                valueLabel = "${preferences.swipeLeftAction.label} ›",
                onClick = {
                    val all = SwipeAction.entries
                    val next = all[(all.indexOf(preferences.swipeLeftAction) + 1) % all.size]
                    onUpdatePreference { it.copy(swipeLeftAction = next) }
                }
            )

            MonochromeToggleRow(
                title = "Bionic Reading (BR) for English",
                subtitle = null,
                checked = preferences.bionicReadingEnabled,
                onCheckedChange = { v -> onUpdatePreference { it.copy(bionicReadingEnabled = v) } }
            )
            MonochromeToggleRow(
                title = "Auto Full-Text Readability (☰)",
                subtitle = null,
                checked = preferences.autoFullTextEnabled,
                onCheckedChange = { v -> onUpdatePreference { it.copy(autoFullTextEnabled = v) } }
            )
            MonochromeToggleRow(
                title = "Refresh Updated Entry Content (changed_at)",
                subtitle = null,
                checked = preferences.syncChangedContent,
                onCheckedChange = { v -> onUpdatePreference { it.copy(syncChangedContent = v) } }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Appearance", style = MaterialTheme.typography.bodyMedium, color = palette.primaryInk)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    AppearanceMode.entries.forEach { mode ->
                        val active = preferences.appearanceMode == mode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (active) palette.elevatedBg else androidx.compose.ui.graphics.Color.Transparent)
                                .clickable { onUpdatePreference { it.copy(appearanceMode = mode) } }
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = mode.label,
                                fontSize = 11.5.sp,
                                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                                color = if (active) palette.primaryInk else palette.mutedInk
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
            Spacer(modifier = Modifier.height(16.dp))

            if (selfUpdateEnabled) {
                Text("ONLINE UPDATE (GITHUB ARM64-V8A)", style = MaterialTheme.typography.labelSmall, color = palette.mutedInk)
                Spacer(modifier = Modifier.height(8.dp))

                SettingValueRow(
                    title = "GitHub Read-Only Token (Private Repo)",
                    valueLabel = if (hasGithubUpdateToken) "Configured (Keystore) ›" else "Set Token ›",
                    onClick = { showTokenDialog = true }
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.selectedRowBg)
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Current: v${BuildConfig.VERSION_NAME} (arm64-v8a)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = palette.primaryInk
                            )
                            val sub = when (val st = selfUpdateStatus) {
                                SelfUpdateStatus.Idle -> "Check ${BuildConfig.GITHUB_REPO} Releases"
                                SelfUpdateStatus.Checking -> "Checking GitHub Releases…"
                                is SelfUpdateStatus.UpToDate -> "Already on the latest release (v${st.currentVersion})"
                                is SelfUpdateStatus.UpdateAvailable -> "New release ${st.release.tagName} available (${String.format(java.util.Locale.US, "%.1f MB", st.release.apkSizeBytes / 1048576.0)})"
                                is SelfUpdateStatus.Downloading -> "Downloading ${st.release.tagName}… ${st.progressPercent}%"
                                is SelfUpdateStatus.ReadyToInstall -> "SHA-256 verified · Ready to cover-install ${st.release.tagName}"
                                is SelfUpdateStatus.Error -> st.message
                            }
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.mutedInk
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        when (val st = selfUpdateStatus) {
                            SelfUpdateStatus.Checking, is SelfUpdateStatus.Downloading -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 1.8.dp,
                                    color = palette.primaryInk
                                )
                            }
                            is SelfUpdateStatus.UpdateAvailable -> {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(palette.buttonBg)
                                        .clickable { onDownloadUpdate(st.release) }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text("Update", style = MaterialTheme.typography.labelMedium, color = palette.buttonFg)
                                }
                            }
                            is SelfUpdateStatus.ReadyToInstall -> {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(palette.buttonBg)
                                        .clickable { onInstallDownloadedApk(st.apkFile) }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text("Install", style = MaterialTheme.typography.labelMedium, color = palette.buttonFg)
                                }
                            }
                            else -> {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(palette.elevatedBg)
                                        .clickable(onClick = onCheckSelfUpdate)
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text("Check Now", style = MaterialTheme.typography.labelMedium, color = palette.primaryInk)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
                Spacer(modifier = Modifier.height(16.dp))
            }

            Text("DATA & PRIVACY", style = MaterialTheme.typography.labelSmall, color = palette.mutedInk)
            Spacer(modifier = Modifier.height(8.dp))

            SettingValueRow(
                title = "Offline Article, Font & Image Cache",
                valueLabel = "$cacheSizeLabel · Clear",
                onClick = onClearCaches
            )
            SettingValueRow(
                title = "Privacy Policy & Open Source Licenses",
                valueLabel = "›",
                onClick = onOpenPrivacyAndLicenses
            )

            Spacer(modifier = Modifier.height(22.dp))
            Text(
                text = "ReedFlow ${BuildConfig.VERSION_NAME} (app.huashan.reedflow)",
                style = MaterialTheme.typography.labelMedium,
                color = palette.mutedInk,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            Spacer(modifier = Modifier.height(30.dp))
        }
    }

    if (showTokenDialog) {
        var tokenInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTokenDialog = false },
            containerColor = palette.readerBg,
            title = { Text("GitHub Read-Only Token", color = palette.primaryInk) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "For private repo geekhuashan/reedflow: create a Fine-Grained Personal Access Token with Contents: Read-only permission. Stored encrypted via Android Keystore.",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.mutedInk
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.weight(1f)) {
                            MonochromeInputBox(
                                value = tokenInput,
                                placeholder = "Paste Fine-Grained Read Token",
                                onValueChange = { tokenInput = it }
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(palette.elevatedBg)
                                .clickable {
                                    val sysClip = context.getSystemService(ClipboardManager::class.java)
                                    val pasted = sysClip?.primaryClip?.getItemAt(0)
                                        ?.coerceToText(context)?.toString()?.trim()
                                    if (!pasted.isNullOrEmpty()) tokenInput = pasted
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            Text("Paste", fontSize = 12.sp, color = palette.primaryInk)
                        }
                    }
                }
            },
            dismissButton = {
                if (hasGithubUpdateToken) {
                    TextButton(onClick = {
                        onSaveGithubToken("")
                        showTokenDialog = false
                    }) {
                        Text("Clear", color = palette.mutedInk)
                    }
                } else {
                    TextButton(onClick = { showTokenDialog = false }) {
                        Text("Cancel", color = palette.secondaryInk)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (tokenInput.isNotBlank()) onSaveGithubToken(tokenInput)
                    showTokenDialog = false
                }) {
                    Text("Save", color = palette.primaryInk)
                }
            }
        )
    }
}

@Composable
fun PrivacyAndLicensesScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val palette = LocalReedFlowPalette.current
    val context = LocalContext.current

    val oflText = remember {
        runCatching {
            context.assets.open("licenses/OFL-LXGWWenKai.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault("SIL Open Font License 1.1")
    }

    Scaffold(
        containerColor = palette.readerBg,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.readerBg)
                    .statusBarsPadding()
                    .height(48.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "‹ Back",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.primaryInk,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onBack)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .navigationBarsPadding()
        ) {
            Text(
                text = "Privacy Policy & Licenses",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.primaryInk
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "1. Privacy & Data Safety\n" +
                    "ReedFlow is a local-first RSS reader. It collects zero analytics, zero advertising identifiers, and runs no developer tracking servers.\n\n" +
                    "• Local Subscriptions & Cache: Stored exclusively on your device in SQLite.\n" +
                    "• Optional Self-Hosted / Cloud Sync: When you connect a Miniflux, Feedbin, or Inoreader account, your credentials are encrypted locally using hardware-backed Android Keystore (AES-256-GCM) and transmitted solely over HTTPS directly to the server you configure.\n" +
                    "• Optional On-Demand Open-Source Fonts: Downloaded directly from official open-source font repositories only when explicitly tapped by you.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.bodyInk
            )

            Spacer(modifier = Modifier.height(20.dp))
            HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "2. Open-Source Typefaces & Libraries",
                style = MaterialTheme.typography.titleMedium,
                color = palette.primaryInk
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "• LXGW WenKai Lite / Screen (Built-in Default) — Copyright © LXGW, licensed under SIL Open Font License 1.1.\n" +
                    "• LXGW Neo XiHei (Optional On-Demand) — Copyright © LXGW, SIL Open Font License 1.1.\n" +
                    "• Noto Serif SC / Source Han Serif (Optional On-Demand) — Copyright © Adobe & Google, SIL Open Font License 1.1.\n" +
                    "• AndroidX Jetpack Compose, Lifecycle, WorkManager & OkHttp — Apache License 2.0.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.secondaryInk
            )

            Spacer(modifier = Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.timelineBg)
                    .padding(12.dp)
            ) {
                Text(
                    text = oflText,
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = palette.mutedInk
                    )
                )
            }
            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}

@Composable
private fun AccountProviderRow(
    title: String,
    subtitle: String,
    badgeText: String,
    onClick: () -> Unit
) {
    val palette = LocalReedFlowPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = palette.primaryInk
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = palette.mutedInk
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(palette.elevatedBg)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = badgeText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = palette.primaryInk
            )
        }
    }
}

@Composable
private fun SettingValueRow(
    title: String,
    valueLabel: String,
    onClick: () -> Unit
) {
    val palette = LocalReedFlowPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, color = palette.primaryInk)
        Text(valueLabel, style = MaterialTheme.typography.labelMedium, color = palette.mutedInk)
    }
}

@Composable
private fun MonochromeToggleRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalReedFlowPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = palette.primaryInk)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.labelMedium, color = palette.mutedInk)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.buttonFg,
                checkedTrackColor = palette.buttonBg,
                uncheckedThumbColor = palette.mutedInk,
                uncheckedTrackColor = palette.elevatedBg
            )
        )
    }
}

@Composable
private fun MonochromeInputBox(
    value: String,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    onValueChange: (String) -> Unit
) {
    val palette = LocalReedFlowPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(palette.inputBg)
            .padding(horizontal = 12.dp, vertical = 11.dp)
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            textStyle = TextStyle(color = palette.primaryInk, fontSize = 15.5.sp),
            cursorBrush = SolidColor(palette.primaryInk),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(placeholder, fontSize = 15.5.sp, color = palette.mutedInk)
                }
                inner()
            }
        )
    }
}

@Composable
private fun CloudAccountDialog(
    provider: AccountProvider,
    isConnecting: Boolean,
    onDismiss: () -> Unit,
    onConnectFeedbin: (String, String) -> Unit,
    onConnectInoreader: (String) -> Unit
) {
    val palette = LocalReedFlowPalette.current
    var field1 by remember { mutableStateOf("") }
    var field2 by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.readerBg,
        title = {
            Text(
                text = if (provider == AccountProvider.FEEDBIN) "Connect Feedbin" else "Connect Inoreader",
                color = palette.primaryInk
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (provider == AccountProvider.FEEDBIN) {
                    MonochromeInputBox(
                        value = field1,
                        placeholder = "Feedbin Email",
                        keyboardType = KeyboardType.Email,
                        onValueChange = { field1 = it }
                    )
                    MonochromeInputBox(
                        value = field2,
                        placeholder = "Feedbin Password",
                        onValueChange = { field2 = it }
                    )
                } else {
                    Text(
                        text = "Enter your Inoreader OAuth 2.0 Personal Access / Bearer Token (encrypted via Android Keystore):",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.mutedInk
                    )
                    MonochromeInputBox(
                        value = field1,
                        placeholder = "Inoreader Access Token",
                        onValueChange = { field1 = it }
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = palette.secondaryInk)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isConnecting,
                onClick = {
                    if (provider == AccountProvider.FEEDBIN) {
                        onConnectFeedbin(field1, field2)
                    } else {
                        onConnectInoreader(field1)
                    }
                }
            ) {
                Text(if (isConnecting) "Verifying…" else "Connect", color = palette.primaryInk)
            }
        }
    )
}
