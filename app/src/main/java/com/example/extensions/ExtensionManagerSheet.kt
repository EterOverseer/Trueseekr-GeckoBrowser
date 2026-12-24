package com.example.extensions

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.util.Locale

/**
 * Full-screen Firefox WebExtensions Manager built on Mozilla GeckoView's
 * [org.mozilla.geckoview.WebExtensionController] and official AMO v5 API.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtensionManagerScreen(
    manager: GeckoExtensionManager,
    onBack: () -> Unit,
    onOpenUrlInBrowser: (String) -> Unit,
    showGlobalDialogs: Boolean = true,
) {
    val context = LocalContext.current
    val installed by manager.installedExtensions.collectAsState()
    val amoResults by manager.amoResults.collectAsState()
    val amoLoading by manager.amoLoading.collectAsState()
    val amoError by manager.amoError.collectAsState()
    val isBusy by manager.isBusy.collectAsState()
    val statusMessage by manager.statusMessage.collectAsState()
    val pendingPrompt by manager.pendingPrompt.collectAsState()
    val activePopup by manager.activePopup.collectAsState()

    var selectedTab by remember { mutableStateOf(ExtensionManagerTab.INSTALLED) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(AmoCategory.RECOMMENDED) }
    var androidOnlyFilter by remember { mutableStateOf(true) }
    var detailItem by remember { mutableStateOf<InstalledExtensionItem?>(null) }
    var pendingUninstall by remember { mutableStateOf<InstalledExtensionItem?>(null) }
    var xpiValidation by remember { mutableStateOf<Pair<Uri, XpiValidationResult>?>(null) }

    val xpiPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val result = manager.validateImportedXpi(uri)
            xpiValidation = uri to result
        }
    }

    LaunchedEffect(Unit) {
        manager.initializeDelegatesAndRefresh()
    }

    LaunchedEffect(selectedTab, selectedCategory, androidOnlyFilter) {
        if (selectedTab == ExtensionManagerTab.BROWSE_AMO && amoResults.isEmpty() && !amoLoading) {
            manager.searchAmo(searchQuery, selectedCategory, androidOnlyFilter)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Firefox Extensions",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = "Mozilla GeckoView • ${installed.size} installed",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("extensions_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { manager.checkAllUpdates() },
                        modifier = Modifier.testTag("extensions_check_updates"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Check all extension updates",
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            statusMessage?.let { msg ->
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { manager.clearStatusMessage() }) {
                            Text("OK")
                        }
                    }
                }
            }

            PrimaryTabRow(selectedTabIndex = selectedTab.ordinal) {
                Tab(
                    selected = selectedTab == ExtensionManagerTab.INSTALLED,
                    onClick = { selectedTab = ExtensionManagerTab.INSTALLED },
                    text = { Text("Installed (${installed.size})") },
                    modifier = Modifier.testTag("ext_tab_installed"),
                )
                Tab(
                    selected = selectedTab == ExtensionManagerTab.BROWSE_AMO,
                    onClick = { selectedTab = ExtensionManagerTab.BROWSE_AMO },
                    text = { Text("Browse AMO") },
                    modifier = Modifier.testTag("ext_tab_amo"),
                )
                Tab(
                    selected = selectedTab == ExtensionManagerTab.IMPORT_XPI,
                    onClick = { selectedTab = ExtensionManagerTab.IMPORT_XPI },
                    text = { Text("Import XPI") },
                    modifier = Modifier.testTag("ext_tab_import"),
                )
            }

            when (selectedTab) {
                ExtensionManagerTab.INSTALLED -> InstalledExtensionsList(
                    items = installed,
                    onToggle = { id, enabled -> manager.setExtensionEnabled(id, enabled) },
                    onDetails = { detailItem = it },
                    onOptions = { item ->
                        manager.openOptionsPage(item.id)
                    },
                    onUpdate = { manager.updateExtension(it.id) },
                    onUninstall = { pendingUninstall = it },
                    onTriggerPopup = { manager.triggerToolbarAction(it.id) },
                    onBrowseAmo = { selectedTab = ExtensionManagerTab.BROWSE_AMO },
                )

                ExtensionManagerTab.BROWSE_AMO -> BrowseAmoTab(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    selectedCategory = selectedCategory,
                    onCategorySelected = {
                        selectedCategory = it
                        manager.searchAmo(searchQuery, it, androidOnlyFilter)
                    },
                    androidOnly = androidOnlyFilter,
                    onAndroidOnlyChange = {
                        androidOnlyFilter = it
                        manager.searchAmo(searchQuery, selectedCategory, it)
                    },
                    results = amoResults,
                    installedIds = installed.map { it.id }.toSet(),
                    isLoading = amoLoading,
                    error = amoError,
                    onSearch = { manager.searchAmo(searchQuery, selectedCategory, androidOnlyFilter) },
                    onInstall = { manager.installFromAmo(it) },
                    onOpenReview = { url ->
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }.onFailure { onOpenUrlInBrowser(url) }
                    },
                )

                ExtensionManagerTab.IMPORT_XPI -> ImportXpiTab(
                    validation = xpiValidation,
                    onPickXpi = {
                        xpiPickerLauncher.launch(
                            arrayOf("application/x-xpinstall", "application/zip", "application/octet-stream", "*/*"),
                        )
                    },
                    onInstall = { uri, preview ->
                        manager.installFromSafXpi(uri, preview)
                        xpiValidation = null
                    },
                    onClear = { xpiValidation = null },
                )
            }
        }
    }

    detailItem?.let { item ->
        ExtensionDetailsDialog(
            item = item,
            onDismiss = { detailItem = null },
            onOpenHomepage = { url ->
                detailItem = null
                onOpenUrlInBrowser(url)
            },
            onUpdate = {
                detailItem = null
                manager.updateExtension(item.id)
            },
            onUninstall = {
                detailItem = null
                pendingUninstall = item
            },
        )
    }

    pendingUninstall?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingUninstall = null },
            title = { Text("Uninstall \"${item.name}\"?") },
            text = { Text("This removes the extension and its saved settings from GeckoView.") },
            confirmButton = {
                Button(
                    onClick = {
                        manager.uninstallExtension(item.id)
                        pendingUninstall = null
                    },
                    modifier = Modifier.testTag("extension_uninstall_confirm"),
                ) {
                    Text("Uninstall")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingUninstall = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showGlobalDialogs) {
        pendingPrompt?.let { prompt ->
            ExtensionPermissionPromptDialog(
                prompt = prompt,
                onApprove = { manager.resolvePermissionPrompt(true) },
                onDeny = { manager.resolvePermissionPrompt(false) },
            )
        }

        activePopup?.let { popup ->
            ExtensionPopupDialog(
                popup = popup,
                onDismiss = { manager.closePopup() },
            )
        }
    }
}

@Composable
internal fun InstalledExtensionsList(
    items: List<InstalledExtensionItem>,
    onToggle: (String, Boolean) -> Unit,
    onDetails: (InstalledExtensionItem) -> Unit,
    onOptions: (InstalledExtensionItem) -> Unit,
    onUpdate: (InstalledExtensionItem) -> Unit,
    onUninstall: (InstalledExtensionItem) -> Unit,
    onTriggerPopup: (InstalledExtensionItem) -> Unit,
    onBrowseAmo: () -> Unit,
) {
    if (items.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.Extension,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "No Extensions Installed",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Browse Mozilla Add-ons (AMO) for Firefox for Android-compatible extensions, or import a Mozilla-signed .xpi file.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onBrowseAmo,
                modifier = Modifier.testTag("ext_empty_browse_amo"),
            ) {
                Text("Browse Firefox Add-ons")
            }
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(items, key = { it.id }) { ext ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ext_card_${ext.id}"),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val decodedIcon = ext.iconBitmap
                        if (decodedIcon != null) {
                            Image(
                                bitmap = decodedIcon.asImageBitmap(),
                                contentDescription = ext.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(44.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Extension,
                                        contentDescription = ext.name,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ext.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "v${ext.version} • ${ext.developer}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Switch(
                            checked = ext.enabled,
                            onCheckedChange = { onToggle(ext.id, it) },
                            modifier = Modifier.testTag("ext_toggle_${ext.id}"),
                        )
                    }

                    if (ext.description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = ext.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusBadge(enabled = ext.enabled)
                        CompatibilityBadge(ext.compatibility)
                        Text(
                            text = ext.source.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            IconButton(
                                onClick = { onDetails(ext) },
                                modifier = Modifier.testTag("ext_details_${ext.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = "Extension details and permissions",
                                )
                            }
                            when (val primary = ExtensionActionPolicy.resolvePrimaryAction(ext)) {
                                is ExtensionPrimaryAction.OpenAction -> {
                                    TextButton(
                                        onClick = { onTriggerPopup(ext) },
                                        enabled = primary.enabled,
                                        modifier = Modifier.testTag("ext_primary_action_${ext.id}"),
                                    ) {
                                        Text(primary.label)
                                    }
                                }
                                is ExtensionPrimaryAction.OpenSettings -> {
                                    TextButton(
                                        onClick = { onOptions(ext) },
                                        enabled = primary.enabled,
                                        modifier = Modifier.testTag("ext_primary_action_${ext.id}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Settings,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(primary.label)
                                    }
                                }
                                is ExtensionPrimaryAction.Unavailable -> {
                                    Text(
                                        text = primary.message,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(horizontal = 6.dp)
                                            .testTag("ext_primary_unavailable_${ext.id}"),
                                    )
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onUpdate(ext) },
                                modifier = Modifier.testTag("ext_update_${ext.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Check extension update",
                                )
                            }
                            IconButton(
                                onClick = { onUninstall(ext) },
                                modifier = Modifier.testTag("ext_uninstall_${ext.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Uninstall extension",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowseAmoTab(
    query: String,
    onQueryChange: (String) -> Unit,
    selectedCategory: AmoCategory,
    onCategorySelected: (AmoCategory) -> Unit,
    androidOnly: Boolean,
    onAndroidOnlyChange: (Boolean) -> Unit,
    results: List<AmoAddonItem>,
    installedIds: Set<String>,
    isLoading: Boolean,
    error: String?,
    onSearch: () -> Unit,
    onInstall: (AmoAddonItem) -> Unit,
    onOpenReview: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search Mozilla Add-ons...") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("amo_search_input"),
            )
            Button(
                onClick = onSearch,
                modifier = Modifier.testTag("amo_search_button"),
            ) {
                Icon(Icons.Rounded.Search, contentDescription = "Search")
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                FilterChip(
                    selected = androidOnly,
                    onClick = { onAndroidOnlyChange(!androidOnly) },
                    label = { Text("Android Compatible") },
                )
            }
            items(AmoCategory.entries) { cat ->
                FilterChip(
                    selected = selectedCategory == cat && query.isBlank(),
                    onClick = { onCategorySelected(cat) },
                    label = { Text(cat.label) },
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        when {
            isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            error != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = onSearch) {
                        Text("Retry")
                    }
                }
            }
            results.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No matching extensions found on AMO.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(results, key = { it.guid }) { addon ->
                        val isInstalled = addon.guid in installedIds
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    if (!addon.iconUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = addon.iconUrl,
                                            contentDescription = addon.name,
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(10.dp)),
                                        )
                                    } else {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.size(44.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Extension,
                                                    contentDescription = addon.name,
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                )
                                            }
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = addon.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${addon.developer} • v${addon.version}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (addon.summary.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = addon.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (addon.ratingAverage > 0.0) {
                                            Icon(
                                                imageVector = Icons.Rounded.Star,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = String.format(Locale.US, "%.1f (%d)", addon.ratingAverage, addon.ratingCount),
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        }
                                        AssistChip(
                                            onClick = { onOpenReview(addon.reviewUrl) },
                                            label = { Text(if (addon.isAndroidCompatible) "Android" else "Desktop") },
                                        )
                                    }
                                    Button(
                                        onClick = { onInstall(addon) },
                                        enabled = !isInstalled && addon.xpiDownloadUrl != null,
                                    ) {
                                        Icon(
                                            imageVector = if (isInstalled) Icons.Rounded.CheckCircle else Icons.Rounded.CloudDownload,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isInstalled) "Installed" else "Install")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportXpiTab(
    validation: Pair<Uri, XpiValidationResult>?,
    onPickXpi: () -> Unit,
    onInstall: (Uri, XpiManifestPreview) -> Unit,
    onClear: () -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Import Local .xpi Extension",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Select a Mozilla-signed .xpi file from Android storage using the Storage Access Framework. " +
                            "GeckoView enforces Mozilla signature validation — unsigned XPIs will be clearly flagged and rejected by the engine.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = onPickXpi,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ext_pick_xpi_button"),
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Choose .xpi File")
                    }
                }
            }
        }

        if (validation != null) {
            val (uri, result) = validation
            item {
                when (result) {
                    is XpiValidationResult.Invalid -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "Invalid XPI Archive",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = result.reason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(onClick = onClear) {
                                    Text("Dismiss")
                                }
                            }
                        }
                    }

                    is XpiValidationResult.Unsigned -> {
                        XpiPreviewCard(
                            preview = result.preview,
                            warning = result.reason,
                            canInstall = false,
                            onInstall = {},
                            onClear = onClear,
                        )
                    }

                    is XpiValidationResult.Valid -> {
                        XpiPreviewCard(
                            preview = result.preview,
                            warning = null,
                            canInstall = true,
                            onInstall = { onInstall(uri, result.preview) },
                            onClear = onClear,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun XpiPreviewCard(
    preview: XpiManifestPreview,
    warning: String?,
    canInstall: Boolean,
    onInstall: () -> Unit,
    onClear: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = preview.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "v${preview.version} • MV${preview.manifestVersion} • ${preview.developer}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            CompatibilityBadge(preview.compatibility)
            if (preview.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = preview.description, style = MaterialTheme.typography.bodySmall)
            }
            if (warning != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = warning,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
            if (preview.permissions.isNotEmpty() || preview.hostPermissions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Requested Permissions (${preview.permissions.size + preview.hostPermissions.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                (preview.hostPermissions + preview.permissions).take(8).forEach { p ->
                    val info = ExtensionPermissionExplainer.explainPermission(p)
                    Text(
                        text = "• ${info.title}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(onClick = onClear, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = onInstall,
                    enabled = canInstall,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (canInstall) "Install Signed XPI" else "Unsigned Blocked")
                }
            }
        }
    }
}

@Composable
private fun ExtensionDetailsDialog(
    item: InstalledExtensionItem,
    onDismiss: () -> Unit,
    onOpenHomepage: (String) -> Unit,
    onUpdate: () -> Unit,
    onUninstall: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Version: ${item.version}\nDeveloper: ${item.developer}\nSource: ${item.source.label}")
                CompatibilityBadge(item.compatibility)
                if (item.compatibilityNote.isNotBlank()) {
                    Text(
                        text = item.compatibilityNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (item.permissions.isNotEmpty() || item.origins.isNotEmpty()) {
                    Text(
                        text = "Approved Permissions:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    (item.origins + item.permissions).forEach { raw ->
                        val info = ExtensionPermissionExplainer.explainPermission(raw)
                        Text("• ${info.title}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                item.homepageUrl?.takeIf { it.startsWith("http") }?.let { home ->
                    TextButton(onClick = { onOpenHomepage(home) }) {
                        Text("Open Homepage")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onUpdate) {
                Text("Check Update")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onUninstall) {
                    Text("Uninstall", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        },
    )
}

@Composable
private fun StatusBadge(enabled: Boolean) {
    val bg = if (enabled) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val fg = if (enabled) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
    ) {
        Text(
            text = if (enabled) "Enabled" else "Disabled",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun CompatibilityBadge(status: ExtensionCompatibilityStatus) {
    val (bg, fg) = when (status) {
        ExtensionCompatibilityStatus.COMPATIBLE ->
            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        ExtensionCompatibilityStatus.PARTIALLY_SUPPORTED,
        ExtensionCompatibilityStatus.NEEDS_UPDATE ->
            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        ExtensionCompatibilityStatus.UNSUPPORTED_API,
        ExtensionCompatibilityStatus.INSTALL_FAILED ->
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        ExtensionCompatibilityStatus.DISABLED ->
            MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
