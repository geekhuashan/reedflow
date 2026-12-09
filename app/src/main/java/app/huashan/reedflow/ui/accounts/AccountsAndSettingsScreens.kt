package app.huashan.reedflow.ui.accounts

import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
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
import app.huashan.reedflow.engine.BionicReadingFormatter
import app.huashan.reedflow.model.AccountProvider
import app.huashan.reedflow.model.ArticleSortOrder
import app.huashan.reedflow.model.DiscoveredFeedCandidate
import app.huashan.reedflow.model.MinifluxAuthMode
import app.huashan.reedflow.model.ReaderPreferences
import app.huashan.reedflow.model.ReadwiseSaveLocation
import app.huashan.reedflow.model.SwipeAction
import app.huashan.reedflow.model.SyncAccount
import app.huashan.reedflow.sync.GithubReleaseUpdate
import app.huashan.reedflow.sync.SelfUpdateStatus
import app.huashan.reedflow.ui.RemoteBitmapLoader
import app.huashan.reedflow.ui.components.FeedFaviconBadge
import app.huashan.reedflow.ui.components.MonochromeChevronLeftGlyph
import app.huashan.reedflow.ui.components.MonochromeCloseGlyph
import app.huashan.reedflow.ui.components.ReederSettingsBadgeAppearance
import app.huashan.reedflow.ui.components.ReederSettingsBadgeBionic
import app.huashan.reedflow.ui.components.ReederSettingsBadgeGestures
import app.huashan.reedflow.ui.components.ReederSettingsBadgePerson
import app.huashan.reedflow.ui.components.ReederSettingsBadgeReading
import app.huashan.reedflow.ui.components.ReederSettingsBadgeRss
import app.huashan.reedflow.ui.components.ReederSettingsBadgeServices
import app.huashan.reedflow.ui.components.ReederSettingsBadgeStar
import app.huashan.reedflow.ui.components.ReederSettingsBadgeToggle
import app.huashan.reedflow.ui.theme.AppearanceMode
import app.huashan.reedflow.ui.theme.FontDownloadStatus
import app.huashan.reedflow.ui.theme.ImportedReaderFont
import app.huashan.reedflow.ui.theme.ReaderFontScript
import app.huashan.reedflow.ui.reader.ReaderBodyStyleControls
import app.huashan.reedflow.ui.theme.LocalReedFlowPalette
import app.huashan.reedflow.ui.theme.ReaderFontChoice
import app.huashan.reedflow.ui.theme.sheetBg
import java.io.File
import java.util.Locale
import app.huashan.reedflow.sync.ReadLaterFieldKind
import app.huashan.reedflow.sync.ReadLaterService
import app.huashan.reedflow.sync.ReadLaterServiceState
import androidx.compose.runtime.mutableStateMapOf

private enum class SettingsSubPage(val title: String) {
    ROOT("Settings"),
    ABOUT("About ReedFlow"),
    GENERAL("General"),
    APPEARANCE("Appearance"),
    READING("Reading"),
    BIONIC("Bionic Reading"),
    GESTURES("Gestures"),
    SERVICES("Services")
}

/**
 * iOS Reeder 5 Screen 4 (`Settings` Modal Sheet):
 * - Top black backdrop with subtle recessed stacked-card peek + #EDECEA rounded-top (18dp) modal card
 * - Top-left `×` close button, indented bold `Settings` header aligned with menu labels
 * - Clean monochrome icon menu (`About ReedFlow`, `General`, `Appearance`, `Reading`, `Bionic Reading`, `Gestures`, `Services`)
 * - Bottom accounts section (`[RSS] Reader / huashan` + `[Person] Add Account...`)
 */
@Composable
fun SettingsAndSyncScreen(
    accounts: List<SyncAccount>,
    preferences: ReaderPreferences,
    fontStatus: FontDownloadStatus,
    cacheSizeLabel: String,
    isSyncing: Boolean,
    selfUpdateEnabled: Boolean,
    hasGithubUpdateToken: Boolean,
    hasReadwiseToken: Boolean,
    selfUpdateStatus: SelfUpdateStatus,
    onBack: () -> Unit,
    onRefreshNow: () -> Unit,
    onOpenAddAccounts: () -> Unit,
    onOpenConnectMiniflux: (Long?) -> Unit,
    onRemoveAccount: (SyncAccount) -> Unit,
    onUpdatePreference: ((ReaderPreferences) -> ReaderPreferences) -> Unit,
    onSelectFont: (ReaderFontChoice) -> Unit,
    onSelectImportedFont: (ReaderFontScript, String?) -> Unit,
    onImportFont: () -> Unit,
    onRemoveImportedFont: (String) -> Unit,
    onStepFontSize: (Float) -> Unit,
    onImportOpmlText: (String) -> Unit,
    onProvideExportOpmlText: () -> String,
    onClearCaches: () -> Unit,
    onOpenPrivacyAndLicenses: () -> Unit,
    onSaveGithubToken: (String) -> Unit,
    onSaveStandaloneReadwiseToken: (String) -> Unit,
    readLaterSettings: Map<ReadLaterService, ReadLaterServiceState> = emptyMap(),
    readLaterPending: Int = 0,
    onSaveReadLater: (ReadLaterService, Map<String, String>) -> Unit = { _, _ -> },
    onSetReadLaterEnabled: (ReadLaterService, Boolean) -> Unit = { _, _ -> },
    onRemoveReadLater: (ReadLaterService) -> Unit = {},
    onCheckSelfUpdate: () -> Unit,
    onDownloadUpdate: (GithubReleaseUpdate) -> Unit,
    onInstallDownloadedApk: (File) -> Unit
) {
    var subPage by rememberSaveable { mutableStateOf(SettingsSubPage.ROOT) }
    var showTokenDialog by remember { mutableStateOf(false) }
    var showReadwiseTokenDialog by remember { mutableStateOf(false) }
    var readLaterDialogService by remember { mutableStateOf<ReadLaterService?>(null) }
    var accountToManage by remember { mutableStateOf<SyncAccount?>(null) }

    // Only intercept back when drilled into a Settings sub-page; at ROOT, ReedFlowRootApp's
    // PredictiveBackHandler drives 120Hz real-time modal dismissal!
    BackHandler(enabled = subPage != SettingsSubPage.ROOT) {
        subPage = SettingsSubPage.ROOT
    }

    val palette = LocalReedFlowPalette.current
    val context = LocalContext.current
    val sheetSurface = palette.sheetBg
    val badgeTint = if (palette.isDark) palette.secondaryInk else Color(0xFF787775)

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

    val subNavEasing = remember { CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f) }

    // Foreground #EDECEA rounded-top Settings sheet (live 3D recessed background screen is rendered by Root!)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(sheetSurface)
            .navigationBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .padding(top = 8.dp)
                .width(36.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.hairline)
                .align(Alignment.CenterHorizontally)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (subPage == SettingsSubPage.ROOT) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    MonochromeCloseGlyph(tint = palette.secondaryInk, size = 22.dp)
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { subPage = SettingsSubPage.ROOT }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    MonochromeChevronLeftGlyph(tint = palette.secondaryInk, size = 23.dp)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.secondaryInk
                    )
                }
            }
        }

        AnimatedContent(
            targetState = subPage,
            transitionSpec = {
                val drillingIn = targetState != SettingsSubPage.ROOT && initialState == SettingsSubPage.ROOT
                if (drillingIn) {
                    (slideInHorizontally(
                        animationSpec = tween(290, easing = subNavEasing),
                        initialOffsetX = { it }
                    ) + fadeIn(tween(200)) togetherWith slideOutHorizontally(
                        animationSpec = tween(290, easing = subNavEasing),
                        targetOffsetX = { -it / 3 }
                    ) + fadeOut(tween(180))).using(SizeTransform(clip = false))
                } else {
                    (slideInHorizontally(
                        animationSpec = tween(270, easing = subNavEasing),
                        initialOffsetX = { -it / 3 }
                    ) + fadeIn(tween(180)) togetherWith slideOutHorizontally(
                        animationSpec = tween(270, easing = subNavEasing),
                        targetOffsetX = { it }
                    ) + fadeOut(tween(150))).using(SizeTransform(clip = false))
                }
            },
            modifier = Modifier.fillMaxSize(),
            label = "settings_subpage_push_pop"
        ) { currentSubPage ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                when (currentSubPage) {
                    SettingsSubPage.ROOT -> {
                        // Indented bold "Settings" header aligned with menu labels (22 + 32 + 18 = 72dp)
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = 33.sp,
                                lineHeight = 38.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = palette.primaryInk,
                            modifier = Modifier.padding(start = 72.dp, top = 8.dp, bottom = 22.dp)
                        )

                        ReederMenuRow(
                            icon = { ReederSettingsBadgeStar(tint = badgeTint, cutout = sheetSurface) },
                            label = "About ReedFlow",
                            trailingBadge = if (selfUpdateStatus is SelfUpdateStatus.UpdateAvailable) "Update" else null,
                            onClick = { subPage = SettingsSubPage.ABOUT }
                        )
                        ReederMenuRow(
                            icon = { ReederSettingsBadgeToggle(tint = badgeTint) },
                            label = "General",
                            onClick = { subPage = SettingsSubPage.GENERAL }
                        )
                        ReederMenuRow(
                            icon = { ReederSettingsBadgeAppearance(tint = badgeTint) },
                            label = "Appearance",
                            onClick = { subPage = SettingsSubPage.APPEARANCE }
                        )
                        ReederMenuRow(
                            icon = { ReederSettingsBadgeReading(tint = badgeTint) },
                            label = "Reading",
                            onClick = { subPage = SettingsSubPage.READING }
                        )
                        ReederMenuRow(
                            icon = { ReederSettingsBadgeBionic(tint = badgeTint, cutout = sheetSurface) },
                            label = "Bionic Reading",
                            onClick = { subPage = SettingsSubPage.BIONIC }
                        )
                        ReederMenuRow(
                            icon = { ReederSettingsBadgeGestures(tint = badgeTint) },
                            label = "Gestures",
                            onClick = { subPage = SettingsSubPage.GESTURES }
                        )
                        ReederMenuRow(
                            icon = { ReederSettingsBadgeServices(tint = badgeTint) },
                            label = "Services",
                            onClick = { subPage = SettingsSubPage.SERVICES }
                        )

                        Spacer(modifier = Modifier.height(32.dp))

                        // Connected Cloud / Reader Accounts (`Reader / huashan`)
                        val cloudAccounts = accounts.filter { it.provider != AccountProvider.LOCAL }
                        if (cloudAccounts.isEmpty()) {
                            ReederAccountRow(
                                icon = { ReederSettingsBadgeRss(tint = badgeTint) },
                                title = "Reader",
                                subtitle = "On-Device Local RSS",
                                onClick = onOpenAddAccounts
                            )
                        } else {
                            cloudAccounts.forEach { acct ->
                                val displayTitle = when (acct.provider) {
                                    AccountProvider.MINIFLUX -> "Reader"
                                    AccountProvider.READWISE -> "Readwise"
                                    else -> acct.provider.displayName
                                }
                                val displaySub = acct.username.ifBlank { acct.serverUrl }
                                ReederAccountRow(
                                    icon = { ReederSettingsBadgeRss(tint = badgeTint) },
                                    title = displayTitle,
                                    subtitle = displaySub,
                                    onClick = { accountToManage = acct }
                                )
                            }
                        }

                        ReederMenuRow(
                            icon = { ReederSettingsBadgePerson(tint = badgeTint) },
                            label = "Add Account...",
                            onClick = onOpenAddAccounts
                        )

                        Spacer(modifier = Modifier.height(36.dp))
                    }

                    SettingsSubPage.ABOUT -> {
                        SubPageContainer(title = "About ReedFlow") {
                            Text(
                                text = "Version ${BuildConfig.VERSION_NAME} (arm64-v8a)",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = palette.primaryInk
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Minimalist monochrome RSS reader with native Miniflux REST API v1 and customizable typography.",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.mutedInk
                            )

                            if (selfUpdateEnabled) {
                                Spacer(modifier = Modifier.height(22.dp))
                                Text("ONLINE UPDATE (GITHUB RELEASES)", style = MaterialTheme.typography.labelSmall, color = palette.mutedInk)
                                Spacer(modifier = Modifier.height(10.dp))

                                SettingValueRow(
                                    title = "GitHub Token (Optional)",
                                    valueLabel = if (hasGithubUpdateToken) "Configured (Keystore) ›" else "Optional ›",
                                    onClick = { showTokenDialog = true }
                                )

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.elevatedBg)
                                        .padding(14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            val sub = when (val st = selfUpdateStatus) {
                                                SelfUpdateStatus.Idle -> "Check ${BuildConfig.GITHUB_REPO} Releases"
                                                SelfUpdateStatus.Checking -> "Checking GitHub Releases…"
                                                is SelfUpdateStatus.UpToDate -> "Up to date (v${st.currentVersion})"
                                                is SelfUpdateStatus.UpdateAvailable -> "New ${st.release.tagName} (${String.format(Locale.US, "%.1f MB", st.release.apkSizeBytes / 1048576.0)})"
                                                is SelfUpdateStatus.Downloading -> "Downloading ${st.release.tagName}… ${st.progressPercent}%"
                                                is SelfUpdateStatus.ReadyToInstall -> "Verified · Ready to install ${st.release.tagName}"
                                                is SelfUpdateStatus.Error -> st.message
                                            }
                                            Text(
                                                text = sub,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = palette.primaryInk
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        when (val st = selfUpdateStatus) {
                                            SelfUpdateStatus.Checking, is SelfUpdateStatus.Downloading -> {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(18.dp),
                                                    strokeWidth = 1.8.dp,
                                                    color = palette.secondaryInk
                                                )
                                            }
                                            is SelfUpdateStatus.UpdateAvailable -> {
                                                CapsuleActionButton("Update", primary = true) {
                                                    onDownloadUpdate(st.release)
                                                }
                                            }
                                            is SelfUpdateStatus.ReadyToInstall -> {
                                                CapsuleActionButton("Install", primary = true) {
                                                    onInstallDownloadedApk(st.apkFile)
                                                }
                                            }
                                            else -> {
                                                CapsuleActionButton("Check Now", primary = false, onClick = onCheckSelfUpdate)
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(22.dp))
                            HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
                            Spacer(modifier = Modifier.height(14.dp))
                            SettingValueRow(
                                title = "Privacy Policy & Open Source Licenses",
                                valueLabel = "›",
                                onClick = onOpenPrivacyAndLicenses
                            )
                        }
                    }

                    SettingsSubPage.GENERAL -> {
                        SubPageContainer(title = "General") {
                            SettingValueRow(
                                title = "Sync All Feeds Now",
                                valueLabel = if (isSyncing) "Syncing…" else "Sync",
                                onClick = onRefreshNow
                            )
                            val intervals = listOf(15, 30, 60, 0)
                            SettingValueRow(
                                title = "Background Refresh",
                                valueLabel = if (preferences.syncIntervalMinutes == 0) "Manual only ›"
                                else "Every ${preferences.syncIntervalMinutes} min ›",
                                onClick = {
                                    val idx = intervals.indexOf(preferences.syncIntervalMinutes)
                                    val next = intervals[(idx + 1) % intervals.size]
                                    onUpdatePreference { it.copy(syncIntervalMinutes = next) }
                                }
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
                            Spacer(modifier = Modifier.height(14.dp))
                            MonochromeToggleRow(
                                title = "Refresh Enriched Content (changed_at)",
                                subtitle = "Updates cached summary when Miniflux crawler fetches full text",
                                checked = preferences.syncChangedContent,
                                onCheckedChange = { v -> onUpdatePreference { it.copy(syncChangedContent = v) } }
                            )
                            MonochromeToggleRow(
                                title = "Use Miniflux Fetch-Content on ≡ Tap",
                                subtitle = "Calls PUT /v1/entries/{id}/fetch-content before local parser",
                                checked = preferences.useMinifluxFetchContent,
                                onCheckedChange = { v -> onUpdatePreference { it.copy(useMinifluxFetchContent = v) } }
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
                            Spacer(modifier = Modifier.height(14.dp))
                            SettingValueRow(
                                title = "Offline Image, Icon & Font Cache",
                                valueLabel = "$cacheSizeLabel · Clear",
                                onClick = onClearCaches
                            )
                        }
                    }

                    SettingsSubPage.APPEARANCE -> {
                        SubPageContainer(title = "Appearance") {
                            AppearanceMode.entries.forEach { mode ->
                                val selected = preferences.appearanceMode == mode
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) palette.selectedRowBg else Color.Transparent)
                                        .clickable { onUpdatePreference { it.copy(appearanceMode = mode) } }
                                        .padding(horizontal = 14.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = when (mode) {
                                            AppearanceMode.SYSTEM -> "System"
                                            AppearanceMode.LIGHT -> "Light (Warm Reeder Paper)"
                                            AppearanceMode.MATTE_DARK -> "Dark (Matte Graphite)"
                                            AppearanceMode.PURE_OLED -> "Pure OLED Black"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = palette.primaryInk
                                    )
                                    if (selected) {
                                        Text("✓", style = MaterialTheme.typography.bodyMedium, color = palette.secondaryInk)
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                        }
                    }

                    SettingsSubPage.READING -> {
                        SubPageContainer(title = "Reading") {
                            var fontToRemove by remember { mutableStateOf<ImportedReaderFont?>(null) }
                            Text("CUSTOM FONTS", style = MaterialTheme.typography.labelSmall, color = palette.mutedInk)
                            TextButton(onClick = onImportFont, enabled = !fontStatus.isImporting) {
                                Text(if (fontStatus.isImporting) "Importing…" else "Import font file…")
                            }
                            Text("TTF, OTF or TTC · Stored on this device", style = MaterialTheme.typography.labelMedium, color = palette.mutedInk)
                            fontStatus.importedFonts.forEach { font ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        font.displayName,
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.primaryInk
                                    )
                                    TextButton(onClick = { fontToRemove = font }) { Text("Remove") }
                                }
                            }
                            fontToRemove?.let { font ->
                                AlertDialog(
                                    onDismissRequest = { fontToRemove = null },
                                    title = { Text("Remove ${font.displayName}?") },
                                    text = { Text("This removes the copy imported into ReedFlow.") },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            fontToRemove = null
                                            onRemoveImportedFont(font.id)
                                        }) { Text("Remove") }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { fontToRemove = null }) { Text("Cancel") }
                                    }
                                )
                            }
                            ReaderBodyStyleControls(preferences, onUpdatePreference)
                            Spacer(modifier = Modifier.height(14.dp))
                            Text("ARTICLE TYPEFACE", style = MaterialTheme.typography.labelSmall, color = palette.mutedInk)
                            Spacer(modifier = Modifier.height(10.dp))
                            fontStatus.importedFonts.forEach { font ->
                                ReaderFontSettingsRow(
                                    title = font.displayName,
                                    subtitle = "Imported on this device",
                                    selected = preferences.readerImportedCjkFontId == font.id,
                                    cached = true,
                                    downloading = false,
                                    onClick = { onSelectImportedFont(ReaderFontScript.CHINESE, font.id) }
                                )
                            }
                            ReaderFontChoice.chineseChoices.forEach { choice ->
                                ReaderFontSettingsRow(
                                    title = choice.displayName,
                                    subtitle = choice.licenseSummary,
                                    selected = preferences.readerImportedCjkFontId == null && preferences.readerFontChoice == choice,
                                    cached = choice in fontStatus.cachedChoices,
                                    downloading = fontStatus.downloadingChoice == choice,
                                    onClick = { onSelectFont(choice) },
                                    opensWebsite = choice.officialDownloadPage != null
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                            }

                            if (ReaderFontChoice.supportsLatinPairing) {
                                Spacer(modifier = Modifier.height(14.dp))
                                Text("ENGLISH TYPEFACE (LATIN LETTERS & DIGITS)", style = MaterialTheme.typography.labelSmall, color = palette.mutedInk)
                                Spacer(modifier = Modifier.height(10.dp))
                                ReaderFontSettingsRow(
                                    title = "Same as article typeface",
                                    subtitle = "English text uses the font above",
                                    selected = preferences.readerLatinFontChoice == null && preferences.readerImportedLatinFontId == null,
                                    cached = true,
                                    downloading = false,
                                    onClick = { onSelectImportedFont(ReaderFontScript.LATIN, null) }
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                fontStatus.importedFonts.forEach { font ->
                                    ReaderFontSettingsRow(
                                        title = font.displayName,
                                        subtitle = "Imported on this device",
                                        selected = preferences.readerImportedLatinFontId == font.id,
                                        cached = true,
                                        downloading = false,
                                        onClick = { onSelectImportedFont(ReaderFontScript.LATIN, font.id) }
                                    )
                                }
                                ReaderFontChoice.latinChoices.forEach { choice ->
                                    ReaderFontSettingsRow(
                                        title = choice.displayName,
                                        subtitle = choice.licenseSummary,
                                        selected = preferences.readerImportedLatinFontId == null && preferences.readerLatinFontChoice == choice,
                                        cached = choice in fontStatus.cachedChoices,
                                        downloading = fontStatus.downloadingChoice == choice,
                                        onClick = { onSelectFont(choice) }
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                            }

                            Spacer(modifier = Modifier.height(18.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Default Body Size", style = MaterialTheme.typography.bodyMedium, color = palette.primaryInk)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CapsuleActionButton("A-", primary = false) { onStepFontSize(-1f) }
                                    Text(
                                        text = String.format(Locale.US, "%.1f sp", preferences.readerFontSizeSp),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.primaryInk
                                    )
                                    CapsuleActionButton("A+", primary = false) { onStepFontSize(1f) }
                                }
                            }

                            Spacer(modifier = Modifier.height(18.dp))
                            HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
                            Spacer(modifier = Modifier.height(14.dp))
                            Text("ARTICLE SORT ORDER (发布时间排序)", style = MaterialTheme.typography.labelSmall, color = palette.mutedInk)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(palette.inputBg)
                                    .padding(3.dp)
                            ) {
                                listOf(
                                    ArticleSortOrder.NEWEST_FIRST to "从新到旧 (New → Old)",
                                    ArticleSortOrder.OLDEST_FIRST to "从旧到新 (Old → New)"
                                ).forEach { (order, label) ->
                                    val selected = preferences.articleSortOrder == order
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(if (selected) palette.readerBg else Color.Transparent)
                                            .clickable {
                                                onUpdatePreference { it.copy(articleSortOrder = order) }
                                            }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 13.5.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (selected) palette.primaryInk else palette.secondaryInk
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(18.dp))
                            HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
                            Spacer(modifier = Modifier.height(14.dp))
                            Text("MARK AS READ BEHAVIOR", style = MaterialTheme.typography.labelSmall, color = palette.mutedInk)
                            Spacer(modifier = Modifier.height(6.dp))
                            MonochromeToggleRow(
                                title = "点开文章自动标为已读 (Mark Read on Open)",
                                subtitle = "默认开启：点击进入阅读页时自动标为已读",
                                checked = preferences.markReadOnOpen,
                                onCheckedChange = { v -> onUpdatePreference { it.copy(markReadOnOpen = v) } }
                            )
                            MonochromeToggleRow(
                                title = "滚动浏览自动标为已读 (Mark Read on Scroll)",
                                subtitle = "在全部未读、分组或单个 RSS 列表向下滚动经过时自动标为已读",
                                checked = preferences.markReadOnScroll,
                                onCheckedChange = { v -> onUpdatePreference { it.copy(markReadOnScroll = v) } }
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
                            Spacer(modifier = Modifier.height(10.dp))
                            MonochromeToggleRow(
                                title = "Auto Full-Text Readability (≡)",
                                subtitle = "Automatically extract full article body on open",
                                checked = preferences.autoFullTextEnabled,
                                onCheckedChange = { v -> onUpdatePreference { it.copy(autoFullTextEnabled = v) } }
                            )
                        }
                    }

                    SettingsSubPage.BIONIC -> {
                        SubPageContainer(title = "Bionic Reading") {
                            MonochromeToggleRow(
                                title = "Enable Bionic Reading (BR)",
                                subtitle = "Highlights word-initial fixation stems on English passages",
                                checked = preferences.bionicReadingEnabled,
                                onCheckedChange = { v -> onUpdatePreference { it.copy(bionicReadingEnabled = v) } }
                            )
                            Spacer(modifier = Modifier.height(18.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.readerBg)
                                    .padding(16.dp)
                            ) {
                                Text(
                                    text = BionicReadingFormatter.format(
                                        "Bionic Reading guides the eye over text using typographic fixation points, while leaving Chinese paragraphs calm and untouched.",
                                        enabled = true
                                    ),
                                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.5.sp, lineHeight = 30.sp),
                                    color = palette.bodyInk
                                )
                            }
                        }
                    }

                    SettingsSubPage.GESTURES -> {
                        SubPageContainer(title = "Gestures") {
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
                            Spacer(modifier = Modifier.height(14.dp))
                            HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
                            Spacer(modifier = Modifier.height(10.dp))
                            MonochromeToggleRow(
                                title = "滚动浏览自动标为已读 (Mark Read on Scroll)",
                                subtitle = "在全部未读、分组或单个 RSS 内向下滚动到哪就标为已读",
                                checked = preferences.markReadOnScroll,
                                onCheckedChange = { v -> onUpdatePreference { it.copy(markReadOnScroll = v) } }
                            )
                        }
                    }

                    SettingsSubPage.SERVICES -> {
                        val hasReadwiseAccount = accounts.any { it.provider == AccountProvider.READWISE && it.isEnabled }
                        SubPageContainer(title = "Services") {
                            Text("READWISE READER (API V3)", style = MaterialTheme.typography.labelSmall, color = palette.mutedInk)
                            Spacer(modifier = Modifier.height(10.dp))

                            SettingValueRow(
                                title = "Readwise Access Token",
                                valueLabel = when {
                                    hasReadwiseAccount -> "Synced Account Active ›"
                                    hasReadwiseToken -> "Token Configured (Keystore) ›"
                                    else -> "Set Token ›"
                                },
                                onClick = { showReadwiseTokenDialog = true }
                            )
                            SettingValueRow(
                                title = "Sync Readwise Articles as Account",
                                valueLabel = if (hasReadwiseAccount) "Connected in Accounts Hub ›" else "Add Account ›",
                                onClick = onOpenAddAccounts
                            )
                            MonochromeToggleRow(
                                title = "Star 自动保存到 Readwise (Auto-Save Starred)",
                                subtitle = "在 Miniflux / RSS 给文章标星（★）时自动推送全文到 Readwise Reader",
                                checked = preferences.autoSaveStarToReadwise,
                                onCheckedChange = { v -> onUpdatePreference { it.copy(autoSaveStarToReadwise = v) } }
                            )
                            SettingValueRow(
                                title = "Star 保存目标队列 (Save Location)",
                                valueLabel = "${preferences.readwiseSaveLocation.label} ›",
                                onClick = {
                                    val choices = listOf(
                                        ReadwiseSaveLocation.LATER,
                                        ReadwiseSaveLocation.NEW,
                                        ReadwiseSaveLocation.SHORTLIST
                                    )
                                    val idx = choices.indexOf(preferences.readwiseSaveLocation).coerceAtLeast(0)
                                    val next = choices[(idx + 1) % choices.size]
                                    onUpdatePreference { it.copy(readwiseSaveLocation = next) }
                                }
                            )
                            MonochromeToggleRow(
                                title = "Archive Readwise Feed Items When Read",
                                subtitle = "Library items (Inbox / Later) are always archived when read. This only affects the RSS Feed stream, which is otherwise just marked as seen.",
                                checked = preferences.archiveReadwiseOnMarkRead,
                                onCheckedChange = { v -> onUpdatePreference { it.copy(archiveReadwiseOnMarkRead = v) } }
                            )

                            Spacer(modifier = Modifier.height(18.dp))
                            HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
                            Spacer(modifier = Modifier.height(16.dp))

                            Text("READ LATER · 星标时同时发送", style = MaterialTheme.typography.labelSmall, color = palette.mutedInk)
                            Spacer(modifier = Modifier.height(10.dp))
                            ReadLaterService.entries.forEach { service ->
                                val serviceState = readLaterSettings[service] ?: ReadLaterServiceState()
                                SettingValueRow(
                                    title = service.displayName,
                                    valueLabel = when {
                                        !serviceState.configured -> "Set Up ›"
                                        serviceState.enabled -> "On ›"
                                        else -> "Off ›"
                                    },
                                    onClick = { readLaterDialogService = service }
                                )
                            }
                            Text(
                                text = buildString {
                                    append("Starring an article sends it to every service that is on. ")
                                    if (readLaterPending > 0) {
                                        append(if (readLaterPending == 1) "1 send is" else "$readLaterPending sends are")
                                        append(" waiting for a connection and will go out automatically. ")
                                    }
                                    append("Pocket shut down in 2025 and is no longer available.")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.mutedInk,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                            )

                            Spacer(modifier = Modifier.height(18.dp))
                            HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
                            Spacer(modifier = Modifier.height(16.dp))

                            Text("OPML 2.0 PORTABILITY", style = MaterialTheme.typography.labelSmall, color = palette.mutedInk)
                            Spacer(modifier = Modifier.height(10.dp))
                            SettingValueRow(
                                title = "Import OPML File…",
                                valueLabel = "↑",
                                onClick = { importOpmlLauncher.launch(arrayOf("*/*")) }
                            )
                            SettingValueRow(
                                title = "Export OPML Backup…",
                                valueLabel = "↓",
                                onClick = { exportOpmlLauncher.launch("reedflow-subscriptions.opml") }
                            )
                        }
                    }
                }
            }
        }
    }

    val targetAcct = accountToManage
    if (targetAcct != null) {
        AlertDialog(
            onDismissRequest = { accountToManage = null },
            containerColor = palette.readerBg,
            title = { Text(targetAcct.title, color = palette.primaryInk) },
            text = {
                Text(
                    text = if (targetAcct.serverUrl.isNotBlank()) {
                        "${targetAcct.username}\n${targetAcct.serverUrl}"
                    } else {
                        targetAcct.username
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondaryInk
                )
            },
            dismissButton = {
                TextButton(onClick = {
                    onRemoveAccount(targetAcct)
                    accountToManage = null
                }) {
                    Text("Remove Account", color = palette.mutedInk)
                }
            },
            confirmButton = {
                if (targetAcct.provider == AccountProvider.MINIFLUX) {
                    TextButton(onClick = {
                        accountToManage = null
                        onOpenConnectMiniflux(targetAcct.id)
                    }) {
                        Text("Configure", color = palette.primaryInk)
                    }
                } else {
                    TextButton(onClick = { accountToManage = null }) {
                        Text("Done", color = palette.primaryInk)
                    }
                }
            }
        )
    }

    readLaterDialogService?.let { service ->
        val serviceState = readLaterSettings[service] ?: ReadLaterServiceState()
        val inputs = remember(service) {
            mutableStateMapOf<String, String>().apply { putAll(serviceState.publicValues) }
        }
        AlertDialog(
            onDismissRequest = { readLaterDialogService = null },
            containerColor = palette.readerBg,
            title = { Text(service.displayName, color = palette.primaryInk) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(service.hint, style = MaterialTheme.typography.labelMedium, color = palette.mutedInk)
                    service.fields.forEach { field ->
                        Text(field.label, style = MaterialTheme.typography.labelMedium, color = palette.secondaryInk)
                        if (field.kind == ReadLaterFieldKind.CHOICE) {
                            val current = inputs[field.key] ?: field.choices.first()
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                field.choices.forEach { choice ->
                                    CapsuleActionButton(choice, primary = choice == current) {
                                        inputs[field.key] = choice
                                    }
                                }
                            }
                        } else {
                            val savedSecret = field.kind == ReadLaterFieldKind.SECRET && field.key in serviceState.storedSecrets
                            MonochromeInputBox(
                                value = inputs[field.key].orEmpty(),
                                placeholder = if (savedSecret) "Saved · leave empty to keep" else field.placeholder,
                                keyboardType = when (field.kind) {
                                    ReadLaterFieldKind.URL -> KeyboardType.Uri
                                    ReadLaterFieldKind.SECRET -> KeyboardType.Password
                                    else -> KeyboardType.Text
                                },
                                masked = field.kind == ReadLaterFieldKind.SECRET,
                                singleLine = field.kind != ReadLaterFieldKind.MULTILINE,
                                onValueChange = { inputs[field.key] = it }
                            )
                        }
                    }
                    if (serviceState.configured) {
                        MonochromeToggleRow(
                            title = "Send Starred Articles",
                            subtitle = "星标时发送到 ${service.displayName}",
                            checked = serviceState.enabled,
                            onCheckedChange = { on -> onSetReadLaterEnabled(service, on) }
                        )
                    }
                }
            },
            dismissButton = {
                if (serviceState.configured) {
                    TextButton(onClick = {
                        onRemoveReadLater(service)
                        readLaterDialogService = null
                    }) {
                        Text("Remove", color = palette.mutedInk)
                    }
                } else {
                    TextButton(onClick = { readLaterDialogService = null }) {
                        Text("Cancel", color = palette.secondaryInk)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSaveReadLater(service, inputs.toMap())
                    readLaterDialogService = null
                }) {
                    Text(if (service.canVerify) "Test & Save" else "Save", color = palette.primaryInk)
                }
            }
        )
    }

    if (showReadwiseTokenDialog) {
        var rwTokenInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReadwiseTokenDialog = false },
            containerColor = palette.readerBg,
            title = { Text("Readwise Access Token", color = palette.primaryInk) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Copy your Access Token from readwise.io/access_token. Stored in Android Keystore for auto-saving starred articles (★) to Readwise Reader.",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.mutedInk
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.weight(1f)) {
                            MonochromeInputBox(
                                value = rwTokenInput,
                                placeholder = "Paste Readwise Access Token",
                                onValueChange = { rwTokenInput = it }
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        CapsuleActionButton("Paste", primary = false) {
                            val sysClip = context.getSystemService(ClipboardManager::class.java)
                            val pasted = sysClip?.primaryClip?.getItemAt(0)
                                ?.coerceToText(context)?.toString()?.trim()
                            if (!pasted.isNullOrEmpty()) rwTokenInput = pasted
                        }
                    }
                }
            },
            dismissButton = {
                if (hasReadwiseToken) {
                    TextButton(onClick = {
                        onSaveStandaloneReadwiseToken("")
                        showReadwiseTokenDialog = false
                    }) {
                        Text("Clear", color = palette.mutedInk)
                    }
                } else {
                    TextButton(onClick = { showReadwiseTokenDialog = false }) {
                        Text("Cancel", color = palette.secondaryInk)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (rwTokenInput.isNotBlank()) onSaveStandaloneReadwiseToken(rwTokenInput)
                    showReadwiseTokenDialog = false
                }) {
                    Text("Verify & Save", color = palette.primaryInk)
                }
            }
        )
    }

    if (showTokenDialog) {
        var tokenInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTokenDialog = false },
            containerColor = palette.readerBg,
            title = { Text("GitHub Token (Optional)", color = palette.primaryInk) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Updates and fonts download without a token. Add one only if the repository is private or you hit GitHub's rate limit: a Fine-Grained token with Contents: Read-only. Encrypted via Android Keystore.",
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
                        CapsuleActionButton("Paste", primary = false) {
                            val sysClip = context.getSystemService(ClipboardManager::class.java)
                            val pasted = sysClip?.primaryClip?.getItemAt(0)
                                ?.coerceToText(context)?.toString()?.trim()
                            if (!pasted.isNullOrEmpty()) tokenInput = pasted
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
private fun ReederMenuRow(
    icon: @Composable () -> Unit,
    label: String,
    trailingBadge: String? = null,
    onClick: () -> Unit
) {
    val palette = LocalReedFlowPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.width(32.dp),
            contentAlignment = Alignment.Center
        ) {
            icon()
        }
        Spacer(modifier = Modifier.width(18.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
            color = palette.primaryInk,
            modifier = Modifier.weight(1f)
        )
        if (!trailingBadge.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.buttonBg)
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = trailingBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.buttonFg
                )
            }
        }
    }
}

@Composable
private fun ReederAccountRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val palette = LocalReedFlowPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.width(32.dp),
            contentAlignment = Alignment.Center
        ) {
            icon()
        }
        Spacer(modifier = Modifier.width(18.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
                color = palette.primaryInk
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 16.sp),
                    color = palette.mutedInk
                )
            }
        }
    }
}

@Composable
private fun SubPageContainer(
    title: String,
    content: @Composable () -> Unit
) {
    val palette = LocalReedFlowPalette.current
    Column(modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = palette.primaryInk
        )
        Spacer(modifier = Modifier.height(18.dp))
        content()
        Spacer(modifier = Modifier.height(28.dp))
    }
}

@Composable
private fun CapsuleActionButton(
    label: String,
    primary: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalReedFlowPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (primary) palette.buttonBg else palette.selectedRowBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = if (primary) palette.buttonFg else palette.primaryInk
        )
    }
}

@Composable
fun AddAndAccountsScreen(
    accounts: List<SyncAccount>,
    existingFolders: List<String>,
    localFeedCount: Int,
    servicesOnlyMode: Boolean = false,
    isDiscovering: Boolean,
    discoveredCandidate: DiscoveredFeedCandidate?,
    isConnectingAccount: Boolean,
    bitmapLoader: RemoteBitmapLoader,
    onBack: () -> Unit,
    onDiscoverUrl: (String) -> Unit,
    onClearDiscovered: () -> Unit,
    onSubscribe: (DiscoveredFeedCandidate, String) -> Unit,
    onOpenConnectMiniflux: (Long?) -> Unit,
    onConnectReadwise: (String, () -> Unit) -> Unit,
    onConnectFeedbin: (String, String, () -> Unit) -> Unit,
    onConnectInoreader: (String, () -> Unit) -> Unit,
    onImportOpmlText: (String) -> Unit,
    onProvideExportOpmlText: () -> String
) {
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
        containerColor = palette.sheetBg,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.sheetBg)
                    .height(50.dp)
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    MonochromeCloseGlyph(tint = palette.secondaryInk, size = 22.dp)
                }
                Text(
                    text = "Done",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = palette.primaryInk,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onBack)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .navigationBarsPadding()
        ) {
            Text(
                text = if (servicesOnlyMode) "Add Service" else "Add & Accounts",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.primaryInk
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (servicesOnlyMode) {
                    "Connect multiple RSS services (Miniflux, Feedbin, Inoreader, or Local OPML)"
                } else {
                    "Subscribe to RSS/Atom/JSON Feed or connect cloud sync"
                },
                style = MaterialTheme.typography.bodySmall,
                color = palette.mutedInk
            )

            if (!servicesOnlyMode) {
                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.inputBg)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = palette.primaryInk,
                            fontSize = 16.sp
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
                                    fontSize = 16.sp,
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
                            color = palette.secondaryInk
                        )
                    } else if (urlInput.isNotBlank()) {
                        Text(
                            text = "Discover",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.primaryInk,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onDiscoverUrl(urlInput) }
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clickable {
                                    urlInput = ""
                                    onClearDiscovered()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            MonochromeCloseGlyph(tint = palette.mutedInk, size = 16.dp)
                        }
                    }
                }

                if (discoveredCandidate != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.elevatedBg)
                            .padding(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FeedFaviconBadge(
                                title = discoveredCandidate.title,
                                iconUrl = discoveredCandidate.iconUrl,
                                loader = bitmapLoader,
                                size = 24.dp,
                                circular = true
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = discoveredCandidate.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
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
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { showFolderDialog = true }
                                    .padding(vertical = 4.dp)
                            )
                            CapsuleActionButton("Subscribe", primary = true) {
                                onSubscribe(discoveredCandidate, selectedFolder)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (servicesOnlyMode) 22.dp else 28.dp))
            Text(
                text = "CLOUD & SELF-HOSTED SERVICES",
                style = MaterialTheme.typography.labelSmall,
                color = palette.mutedInk
            )
            Spacer(modifier = Modifier.height(10.dp))

            val minifluxAccounts = accounts.filter { it.provider == AccountProvider.MINIFLUX }
            minifluxAccounts.forEach { acct ->
                AccountProviderRow(
                    title = "Miniflux (${acct.username.ifBlank { "Reader" }})",
                    subtitle = acct.serverUrl,
                    badgeText = "Configure ›",
                    onClick = { onOpenConnectMiniflux(acct.id) }
                )
            }
            AccountProviderRow(
                title = if (minifluxAccounts.isEmpty()) "Miniflux" else "Add Another Miniflux Server",
                subtitle = "Self-Hosted Docker · Native REST API v1",
                badgeText = "Add ›",
                onClick = { onOpenConnectMiniflux(null) }
            )

            val readwiseAcct = accounts.firstOrNull { it.provider == AccountProvider.READWISE }
            AccountProviderRow(
                title = "Readwise Reader",
                subtitle = if (readwiseAcct != null) {
                    "Inbox / Later / Shortlist / Feed · Star (★) Auto-Save Ready"
                } else {
                    "Sync Readwise Reader queues & auto-save starred (★) articles"
                },
                badgeText = if (readwiseAcct != null) "Synced ›" else "Connect ›",
                onClick = { activeCloudDialog = AccountProvider.READWISE }
            )

            val feedbinAcct = accounts.firstOrNull { it.provider == AccountProvider.FEEDBIN }
            AccountProviderRow(
                title = "Feedbin",
                subtitle = feedbinAcct?.username ?: "Sync subscriptions, unread & starred via Feedbin API",
                badgeText = if (feedbinAcct != null) "Connected ›" else "Connect ›",
                onClick = { activeCloudDialog = AccountProvider.FEEDBIN }
            )

            val inoreaderAcct = accounts.firstOrNull { it.provider == AccountProvider.INOREADER }
            AccountProviderRow(
                title = "Inoreader",
                subtitle = inoreaderAcct?.username ?: "Sign in with Inoreader OAuth 2.0 Bearer Token",
                badgeText = if (inoreaderAcct != null) "Connected ›" else "Connect ›",
                onClick = { activeCloudDialog = AccountProvider.INOREADER }
            )

            AccountProviderRow(
                title = "On-Device Local RSS",
                subtitle = "Offline SQLite storage ($localFeedCount local feeds)",
                badgeText = "Local",
                onClick = {}
            )

            Spacer(modifier = Modifier.height(20.dp))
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
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    selectedFolder = folder
                                    showFolderDialog = false
                                }
                                .padding(vertical = 7.dp, horizontal = 6.dp)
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
            onConnectReadwise = { token ->
                onConnectReadwise(token) { activeCloudDialog = null }
            },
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
        containerColor = palette.sheetBg,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.sheetBg)
                    .height(50.dp)
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onCancel)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    MonochromeChevronLeftGlyph(tint = palette.secondaryInk, size = 23.dp)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Cancel", style = MaterialTheme.typography.bodyMedium, color = palette.secondaryInk)
                }
                Text(
                    text = "Test",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = palette.primaryInk,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(enabled = !isConnecting) {
                            onTestConnection(serverUrl, authMode, username, secretInput)
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.sheetBg)
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(999.dp))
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
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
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
                .padding(horizontal = 22.dp)
        ) {
            Text(
                text = "Connect Miniflux",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.primaryInk
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Native Miniflux REST API v1 (/v1/entries & /v1/feeds/counters)",
                style = MaterialTheme.typography.bodySmall,
                color = palette.mutedInk
            )

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.inputBg)
                    .padding(3.dp)
            ) {
                listOf(
                    MinifluxAuthMode.API_TOKEN to "API Token",
                    MinifluxAuthMode.BASIC_CREDENTIAL to "Username & Password"
                ).forEach { (mode, label) ->
                    val selected = authMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) palette.readerBg else Color.Transparent)
                            .clickable { authMode = mode }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 13.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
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
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.inputBg)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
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
                    textStyle = TextStyle(color = palette.primaryInk, fontSize = 16.sp),
                    cursorBrush = SolidColor(palette.primaryInk),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (secretInput.isEmpty()) {
                            Text(
                                text = if (existingAccount != null) "(Saved in Keystore · enter to replace)" else "••••••••••••••••••••",
                                fontSize = 15.sp,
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
                        .padding(horizontal = 8.dp)
                )
                CapsuleActionButton("Paste", primary = false) {
                    val sysClip = context.getSystemService(ClipboardManager::class.java)
                    val pasted = sysClip?.primaryClip?.getItemAt(0)
                        ?.coerceToText(context)?.toString()?.trim()
                    if (!pasted.isNullOrEmpty()) {
                        secretInput = pasted
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))
            HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
            Spacer(modifier = Modifier.height(16.dp))

            MonochromeToggleRow(
                title = "Sync Server-Fetched Full Content (changed_at)",
                subtitle = "Updates local cache when Miniflux crawler enriches full text",
                checked = preferences.syncChangedContent,
                onCheckedChange = { enabled ->
                    onUpdatePreference { it.copy(syncChangedContent = enabled) }
                }
            )
            MonochromeToggleRow(
                title = "Use Miniflux Fetch-Content on ≡ Tap",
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
fun PrivacyAndLicensesScreen(onBack: () -> Unit) {
    val palette = LocalReedFlowPalette.current
    val context = LocalContext.current

    val oflText = remember {
        runCatching {
            context.assets.open("licenses/OFL-SourceHanSans.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault("SIL Open Font License 1.1")
    }

    Scaffold(
        containerColor = palette.readerBg,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.readerBg)
                    .height(50.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onBack)
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    MonochromeChevronLeftGlyph(tint = palette.secondaryInk, size = 23.dp)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Back", style = MaterialTheme.typography.bodyMedium, color = palette.secondaryInk)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 12.dp)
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
                style = MaterialTheme.typography.bodySmall,
                color = palette.bodyInk
            )

            Spacer(modifier = Modifier.height(20.dp))
            HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "2. Open-Source Typefaces & Libraries",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = palette.primaryInk
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "• Source Han Sans (built-in default) — Copyright © Adobe, SIL Open Font License 1.1.\n" +
                    "• On-demand open fonts are obtained from their publishers. MiSans is available from Xiaomi under its own license.\n" +
                    "• AndroidX Jetpack Compose, Lifecycle, WorkManager & OkHttp — Apache License 2.0.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.secondaryInk
            )

            Spacer(modifier = Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.elevatedBg)
                    .padding(12.dp)
            ) {
                Text(
                    text = oflText,
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp,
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
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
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
                .padding(horizontal = 12.dp, vertical = 5.dp)
        ) {
            Text(
                text = badgeText,
                fontSize = 12.5.sp,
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
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 13.dp),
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
            .padding(vertical = 8.dp),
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
    masked: Boolean = false,
    singleLine: Boolean = true,
    onValueChange: (String) -> Unit
) {
    val palette = LocalReedFlowPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.inputBg)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            minLines = if (singleLine) 1 else 3,
            visualTransformation = if (masked) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            textStyle = TextStyle(color = palette.primaryInk, fontSize = 16.sp),
            cursorBrush = SolidColor(palette.primaryInk),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(placeholder, fontSize = 16.sp, color = palette.mutedInk)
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
    onConnectReadwise: (String) -> Unit,
    onConnectFeedbin: (String, String) -> Unit,
    onConnectInoreader: (String) -> Unit
) {
    val palette = LocalReedFlowPalette.current
    val context = LocalContext.current
    var field1 by remember { mutableStateOf("") }
    var field2 by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.readerBg,
        title = {
            Text(
                text = when (provider) {
                    AccountProvider.READWISE -> "Connect Readwise Reader"
                    AccountProvider.FEEDBIN -> "Connect Feedbin"
                    else -> "Connect Inoreader"
                },
                color = palette.primaryInk
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (provider) {
                    AccountProvider.FEEDBIN -> {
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
                    }
                    AccountProvider.READWISE -> {
                        Text(
                            text = "Paste your Readwise Access Token from readwise.io/access_token. Syncs Inbox / Later / Shortlist / Feed & auto-saves starred (★) articles:",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.mutedInk
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.weight(1f)) {
                                MonochromeInputBox(
                                    value = field1,
                                    placeholder = "Readwise Access Token",
                                    onValueChange = { field1 = it }
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            CapsuleActionButton("Paste", primary = false) {
                                val sysClip = context.getSystemService(ClipboardManager::class.java)
                                val pasted = sysClip?.primaryClip?.getItemAt(0)
                                    ?.coerceToText(context)?.toString()?.trim()
                                if (!pasted.isNullOrEmpty()) field1 = pasted
                            }
                        }
                    }
                    else -> {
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
                    when (provider) {
                        AccountProvider.FEEDBIN -> onConnectFeedbin(field1, field2)
                        AccountProvider.READWISE -> onConnectReadwise(field1)
                        else -> onConnectInoreader(field1)
                    }
                }
            ) {
                Text(if (isConnecting) "Verifying…" else "Connect & Sync", color = palette.primaryInk)
            }
        }
    )
}

/** One selectable typeface in Settings → Reading: name, licence/size line and its download state. */
@Composable
private fun ReaderFontSettingsRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    cached: Boolean,
    downloading: Boolean,
    onClick: () -> Unit,
    opensWebsite: Boolean = false
) {
    val palette = LocalReedFlowPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) palette.selectedRowBg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = palette.primaryInk
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = palette.mutedInk
            )
        }
        Text(
            text = when {
                downloading -> "Downloading…"
                selected -> "✓"
                opensWebsite -> "Official site ↗"
                !cached -> "Download ↓"
                else -> ""
            },
            style = MaterialTheme.typography.labelMedium,
            color = palette.secondaryInk
        )
    }
}
