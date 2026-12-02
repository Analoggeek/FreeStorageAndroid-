package io.analoggeek.freestorage.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.analoggeek.freestorage.AppContainer
import io.analoggeek.freestorage.BuildConfig
import io.analoggeek.freestorage.model.AccentPreset
import io.analoggeek.freestorage.model.AppSettings
import io.analoggeek.freestorage.model.DriveConfig
import io.analoggeek.freestorage.model.Formatters
import io.analoggeek.freestorage.model.LogEntry
import io.analoggeek.freestorage.model.MountRuntimeSnapshot
import io.analoggeek.freestorage.model.MountState
import io.analoggeek.freestorage.model.ProviderCatalog
import io.analoggeek.freestorage.model.ThemeMode
import io.analoggeek.freestorage.model.UpdateUiState
import io.analoggeek.freestorage.saf.FileManagerLauncher
import io.analoggeek.freestorage.ui.components.AddDriveWizardDialog
import io.analoggeek.freestorage.ui.components.DriveCard
import io.analoggeek.freestorage.ui.components.DriveExplorerDialog
import io.analoggeek.freestorage.ui.components.SparklineCanvas
import io.analoggeek.freestorage.ui.components.UpdateSheet
import io.analoggeek.freestorage.ui.theme.LocalFreeStoragePalette
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

@Composable
fun FreeStorageScreen(container: AppContainer) {
    val palette = LocalFreeStoragePalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val drives by container.store.drives.collectAsState()
    val snapshots by container.mounts.snapshots.collectAsState()
    val settings by container.store.settings.collectAsState()
    val logs by container.store.logs.collectAsState()
    val updateState by container.updater.state.collectAsState()

    var currentTab by rememberSaveable { mutableIntStateOf(0) }
    var driveFilter by rememberSaveable { mutableStateOf("all") }
    var showAddWizard by rememberSaveable { mutableStateOf(false) }
    var showUpdateSheet by rememberSaveable { mutableStateOf(false) }
    var explorerDriveId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmUnmountDriveId by remember { mutableStateOf<String?>(null) }
    var engineVersion by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        engineVersion = container.engine.version()
    }

    val isUpdateAvailable = updateState is UpdateUiState.Available

    if (showAddWizard) {
        AddDriveWizardDialog(
            container = container,
            existingDrives = drives,
            defaultCacheGb = settings.defaultCacheSizeGb,
            onDismiss = { showAddWizard = false },
            onDriveCreated = { created ->
                showAddWizard = false
                Toast.makeText(
                    context,
                    "'${created.name}' ready in Android File Manager!",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    if (showUpdateSheet) {
        UpdateSheet(
            state = updateState,
            onCheckNow = { container.updater.checkForUpdates(silentIfUpToDate = false) },
            onDownloadAndInstall = { info -> container.updater.downloadAndInstall(info) },
            onInstallReadyApk = { path -> container.updater.installDownloadedApk(path) },
            onCancelDownload = { container.updater.cancelDownload() },
            onDismiss = { showUpdateSheet = false }
        )
    }

    explorerDriveId?.let { targetId ->
        val drive = drives.firstOrNull { it.id == targetId }
        if (drive != null) {
            DriveExplorerDialog(
                container = container,
                drive = drive,
                onDismiss = { explorerDriveId = null }
            )
        } else {
            explorerDriveId = null
        }
    }

    confirmUnmountDriveId?.let { pendingId ->
        val d = drives.firstOrNull { it.id == pendingId }
        AlertDialog(
            onDismissRequest = { confirmUnmountDriveId = null },
            title = { Text("Unmount ${d?.name ?: "drive"}?") },
            text = {
                Text("Apps currently reading files from this drive in Android File Manager will be disconnected after pending uploads flush.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmUnmountDriveId = null
                        scope.launch { container.mounts.unmount(pendingId) }
                    }
                ) { Text("Unmount", color = palette.danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmUnmountDriveId = null }) { Text("Cancel") }
            }
        )
    }

    fun toggleMount(drive: DriveConfig) {
        val snap = snapshots[drive.id]
        if (snap?.state == MountState.MOUNTED) {
            if (settings.confirmBeforeUnmount) {
                confirmUnmountDriveId = drive.id
            } else {
                scope.launch { container.mounts.unmount(drive.id) }
            }
        } else {
            scope.launch {
                val res = container.mounts.mount(drive.id)
                res.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Mount failed", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun createQuickLocalVault() {
        scope.launch {
            try {
                val usedTags = drives.map { it.mountTag.uppercase() }.toSet()
                val tag = ProviderCatalog.suggestMountTag(usedTags)
                val id = "d${System.currentTimeMillis().toString(36).takeLast(6)}"
                val remoteName = "fs_$id"
                val vaultFolder = File(container.store.vaultsDir, "CloudVault-$tag").apply { mkdirs() }
                File(vaultFolder, "Welcome-to-FreeStorage.txt").apply {
                    if (!exists()) {
                        writeText(
                            "FreeStorage mounted this drive directly into your Android File Manager via SAF!\n" +
                                "Create folders, copy movies, or connect Google Drive, TeraBox, OneDrive & S3.\n"
                        )
                    }
                }
                container.engine.createRemote(
                    remoteName = remoteName,
                    rcloneType = "local",
                    params = mapOf("_local_root" to vaultFolder.absolutePath)
                )
                val drive = DriveConfig(
                    id = id,
                    name = "Local Cloud Vault",
                    providerId = "local",
                    rcloneType = "local",
                    remoteName = remoteName,
                    mountTag = tag,
                    cacheSizeGb = settings.defaultCacheSizeGb
                )
                container.store.addDrive(drive)
                container.mounts.mount(drive.id)
                Toast.makeText(
                    context,
                    "Vault mounted! Tap 'File Manager' to see it live.",
                    Toast.LENGTH_LONG
                ).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Vault error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    Scaffold(
        containerColor = palette.bg,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.bgElevated)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Brand Emblem (F:)
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF2D1464), Color(0xFF0E1730))
                            )
                        )
                        .border(1.dp, palette.primary.copy(alpha = 0.55f), RoundedCornerShape(11.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "F",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp
                        )
                        Text(
                            text = ":",
                            color = palette.secondary,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Free",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "Storage",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            color = palette.secondary
                        )
                    }
                    Text(
                        text = "Direct SAF Cloud Mounts · v${BuildConfig.VERSION_NAME}",
                        fontSize = 11.sp,
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Direct Update Button in Top App Bar
                OutlinedButton(
                    onClick = {
                        showUpdateSheet = true
                        if (updateState is UpdateUiState.Idle || updateState is UpdateUiState.Error) {
                            container.updater.checkForUpdates(silentIfUpToDate = false)
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 7.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isUpdateAvailable) palette.success else palette.borderStrong
                    )
                ) {
                    BadgedBox(
                        badge = {
                            if (isUpdateAvailable) {
                                Badge(containerColor = palette.success)
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdateAlt,
                            contentDescription = "Direct Update",
                            tint = if (isUpdateAvailable) palette.success else palette.secondary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isUpdateAvailable) "Update!" else "Update",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isUpdateAvailable) palette.success else palette.textPrimary
                    )
                }

                Button(
                    onClick = { showAddWizard = true },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primary,
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = palette.bgElevated,
                tonalElevation = 0.dp
            ) {
                NavigationBarItem(
                    selected = currentTab == 0,
                    onClick = { currentTab = 0 },
                    icon = { Icon(Icons.Rounded.Dashboard, null) },
                    label = { Text("Dashboard") }
                )
                NavigationBarItem(
                    selected = currentTab == 1,
                    onClick = { currentTab = 1 },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (drives.isNotEmpty()) {
                                    Badge(containerColor = palette.primary) {
                                        Text("${drives.size}", color = Color.White)
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Storage, null)
                        }
                    },
                    label = { Text("Drives") }
                )
                NavigationBarItem(
                    selected = currentTab == 2,
                    onClick = { currentTab = 2 },
                    icon = { Icon(Icons.Rounded.Timeline, null) },
                    label = { Text("Activity") }
                )
                NavigationBarItem(
                    selected = currentTab == 3,
                    onClick = { currentTab = 3 },
                    icon = { Icon(Icons.Rounded.Settings, null) },
                    label = { Text("Settings") }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                0 -> DashboardTabContent(
                    context = context,
                    container = container,
                    drives = drives,
                    snapshots = snapshots,
                    updateState = updateState,
                    filter = driveFilter,
                    onFilterChange = { driveFilter = it },
                    onOpenUpdateSheet = { showUpdateSheet = true },
                    onOpenAddWizard = { showAddWizard = true },
                    onCreateQuickVault = ::createQuickLocalVault,
                    onToggleMount = ::toggleMount,
                    onBrowseDrive = { explorerDriveId = it.id }
                )

                1 -> DrivesTabContent(
                    context = context,
                    container = container,
                    drives = drives,
                    snapshots = snapshots,
                    onToggleMount = ::toggleMount,
                    onBrowseDrive = { explorerDriveId = it.id },
                    onOpenAddWizard = { showAddWizard = true }
                )

                2 -> ActivityTabContent(
                    context = context,
                    container = container,
                    drives = drives,
                    snapshots = snapshots,
                    logs = logs,
                    engineVersion = engineVersion
                )

                3 -> SettingsTabContent(
                    context = context,
                    container = container,
                    settings = settings,
                    engineVersion = engineVersion,
                    updateState = updateState,
                    onOpenUpdateSheet = {
                        showUpdateSheet = true
                        container.updater.checkForUpdates(silentIfUpToDate = false)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DashboardTabContent(
    context: Context,
    container: AppContainer,
    drives: List<DriveConfig>,
    snapshots: Map<String, MountRuntimeSnapshot>,
    updateState: UpdateUiState,
    filter: String,
    onFilterChange: (String) -> Unit,
    onOpenUpdateSheet: () -> Unit,
    onOpenAddWizard: () -> Unit,
    onCreateQuickVault: () -> Unit,
    onToggleMount: (DriveConfig) -> Unit,
    onBrowseDrive: (DriveConfig) -> Unit
) {
    val palette = LocalFreeStoragePalette.current
    val scope = rememberCoroutineScope()

    val mountedSnapshots = snapshots.values.filter { it.state == MountState.MOUNTED }
    val mountedCount = mountedSnapshots.size
    val totalSpeed = mountedSnapshots.sumOf { it.stats.speedBps }
    val totalSessionBytes = snapshots.values.sumOf { it.sessionBytes }
    val activeTransfersCount = mountedSnapshots.sumOf { it.stats.transferring.size }
    val totalCacheBytes = mountedSnapshots.sumOf { it.cache?.bytesUsed ?: 0L }

    val filteredDrives = remember(drives, snapshots, filter) {
        drives.filter { d ->
            val st = snapshots[d.id]?.state ?: MountState.IDLE
            when (filter) {
                "mounted" -> st == MountState.MOUNTED
                "offline" -> st != MountState.MOUNTED
                else -> true
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Update banner if available
        if (updateState is UpdateUiState.Available) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.success.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, palette.success.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.SystemUpdateAlt, null, tint = palette.success)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "New Release v${updateState.info.latestVersion} Ready",
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                                fontSize = 14.sp
                            )
                            Text(
                                "Tap to download & install directly inside the app.",
                                fontSize = 12.sp,
                                color = palette.textSecondary
                            )
                        }
                        Button(
                            onClick = onOpenUpdateSheet,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.success,
                                contentColor = Color(0xFF04140D)
                            )
                        ) {
                            Text("Update", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        }
                    }
                }
            }
        }

        // SAF System File Manager Mount Hero Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.card,
                border = BorderStroke(1.dp, palette.borderStrong)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderSpecial,
                            contentDescription = null,
                            tint = palette.secondary,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Direct Android File Manager Mount (SAF)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp,
                                color = palette.textPrimary
                            )
                            Text(
                                text = if (mountedCount > 0) {
                                    "$mountedCount cloud drive${if (mountedCount == 1) "" else "s"} live in your phone's Files app sidebar (☰)"
                                } else {
                                    "Mounted drives appear directly as real volumes inside Android's Files app"
                                },
                                fontSize = 12.sp,
                                color = palette.textSecondary
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val firstMountedId = mountedSnapshots.firstOrNull()?.driveId
                                FileManagerLauncher.openMountedDriveInFileManager(context, firstMountedId)
                            },
                            shape = RoundedCornerShape(11.dp)
                        ) {
                            Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open System File Manager", fontSize = 12.5.sp)
                        }

                        if (drives.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val n = container.mounts.mountAll()
                                        Toast.makeText(context, "Mounted $n drive(s)", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                shape = RoundedCornerShape(11.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Mount All", fontSize = 12.5.sp)
                            }

                            if (mountedCount > 0) {
                                OutlinedButton(
                                    onClick = { scope.launch { container.mounts.unmountAll() } },
                                    shape = RoundedCornerShape(11.dp)
                                ) {
                                    Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Unmount All", fontSize = 12.5.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2x2 Telemetry Stat Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile(
                        label = "Mounted Now",
                        value = "$mountedCount / ${drives.size}",
                        sub = "Direct SAF volumes",
                        accentColor = palette.success,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "Live Throughput",
                        value = Formatters.speed(totalSpeed),
                        sub = "Moved: ${Formatters.bytes(totalSessionBytes)}",
                        accentColor = palette.secondary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile(
                        label = "Active Transfers",
                        value = "$activeTransfersCount files",
                        sub = if (activeTransfersCount == 0) "Idle & ready" else "Streaming via VFS",
                        accentColor = palette.primary,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "Local VFS Cache",
                        value = Formatters.bytes(totalCacheBytes),
                        sub = "32 MB chunked read-ahead",
                        accentColor = palette.warning,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Filter Chips
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Your Cloud Drives",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("all" to "All", "mounted" to "Mounted", "offline" to "Offline").forEach { (key, label) ->
                        FilterChip(
                            selected = filter == key,
                            onClick = { onFilterChange(key) },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }
            }
        }

        if (drives.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = palette.card,
                    border = BorderStroke(1.dp, palette.border)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudQueue,
                            contentDescription = null,
                            tint = palette.primary,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "No Cloud Drives Connected Yet",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "Connect Google Drive, TeraBox (1 TB), OneDrive, Dropbox, MEGA, S3, WebDAV or SMB — unlimited accounts at once, mounted straight into Android's File Manager.",
                            fontSize = 13.sp,
                            color = palette.textSecondary
                        )
                        Button(
                            onClick = onOpenAddWizard,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(13.dp)
                        ) {
                            Icon(Icons.Rounded.Add, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Add Cloud Account (33 Providers)", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onCreateQuickVault,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(13.dp)
                        ) {
                            Icon(Icons.Rounded.Bolt, null, tint = palette.secondary)
                            Spacer(Modifier.width(8.dp))
                            Text("1-Tap Test: Mount Local Cloud Vault in File Manager")
                        }
                    }
                }
            }
        } else {
            items(filteredDrives, key = { it.id }) { drive ->
                val runtime = snapshots[drive.id] ?: MountRuntimeSnapshot(driveId = drive.id)
                DriveCard(
                    drive = drive,
                    runtime = runtime,
                    onMountToggle = { onToggleMount(drive) },
                    onOpenInFileManager = {
                        FileManagerLauncher.openMountedDriveInFileManager(context, drive.id)
                    },
                    onBrowseInApp = { onBrowseDrive(drive) },
                    onTestConnection = {
                        scope.launch {
                            val probe = container.engine.probe(drive.remoteName)
                            val msg = if (probe.ok) {
                                "Connected (${probe.latencyMs} ms · ${probe.entriesCount} root items)"
                            } else {
                                "Test failed: ${probe.error}"
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    },
                    onRefreshInfo = {
                        scope.launch {
                            container.mounts.refreshUserInfo(drive.id)
                            container.mounts.refreshQuota(drive.id)
                            Toast.makeText(context, "Refreshed account & quota", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onClearCache = {
                        scope.launch {
                            container.mounts.clearCache(drive.id)
                                .onSuccess { freed ->
                                    Toast.makeText(
                                        context,
                                        "Freed ${Formatters.bytes(freed)} of cache",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                                .onFailure { err ->
                                    Toast.makeText(context, err.message, Toast.LENGTH_LONG).show()
                                }
                        }
                    },
                    onMoveUp = { container.store.moveDrive(drive.id, -1) },
                    onMoveDown = { container.store.moveDrive(drive.id, +1) },
                    onDelete = {
                        scope.launch {
                            container.mounts.unmount(drive.id, quiet = true)
                            container.engine.deleteRemote(drive.remoteName)
                            container.store.removeDrive(drive.id)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    sub: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalFreeStoragePalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = palette.card,
        border = BorderStroke(1.dp, palette.border)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(label, fontSize = 11.5.sp, color = palette.textMuted)
            Text(
                text = value,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                fontSize = 11.sp,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DrivesTabContent(
    context: Context,
    container: AppContainer,
    drives: List<DriveConfig>,
    snapshots: Map<String, MountRuntimeSnapshot>,
    onToggleMount: (DriveConfig) -> Unit,
    onBrowseDrive: (DriveConfig) -> Unit,
    onOpenAddWizard: () -> Unit
) {
    val palette = LocalFreeStoragePalette.current
    val scope = rememberCoroutineScope()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Configured Drives", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "${drives.size} unlimited cloud slot(s)",
                        fontSize = 12.5.sp,
                        color = palette.textSecondary
                    )
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            drives.forEach { container.mounts.refreshUserInfo(it.id) }
                            Toast.makeText(context, "Refreshed all account identities", Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(11.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Refresh Accounts", fontSize = 12.sp)
                }
            }
        }

        if (drives.isEmpty()) {
            item {
                Button(
                    onClick = onOpenAddWizard,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add Your First Cloud Drive")
                }
            }
        }

        items(drives, key = { it.id }) { drive ->
            val snap = snapshots[drive.id] ?: MountRuntimeSnapshot(driveId = drive.id)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.card,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(15.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${drive.name} (${drive.mountTag}:)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.5.sp
                            )
                            Text(
                                text = drive.user?.displayLabel ?: "Account identity not reported by provider",
                                fontSize = 12.sp,
                                color = palette.secondary
                            )
                        }
                        Button(
                            onClick = { onToggleMount(drive) },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(if (snap.state == MountState.MOUNTED) "Unmount" else "Mount")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Mount at app launch / boot", fontSize = 13.sp, color = palette.textSecondary)
                        Switch(
                            checked = drive.mountOnLaunch,
                            onCheckedChange = { checked ->
                                container.store.updateDrive(drive.id) { it.copy(mountOnLaunch = checked) }
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Read-only mode", fontSize = 13.sp, color = palette.textSecondary)
                        Switch(
                            checked = drive.readOnly,
                            onCheckedChange = { checked ->
                                container.store.updateDrive(drive.id) { it.copy(readOnly = checked) }
                            }
                        )
                    }

                    if (snap.state == MountState.MOUNTED) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { FileManagerLauncher.openMountedDriveInFileManager(context, drive.id) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("System Files", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { onBrowseDrive(drive) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("In-App Browser", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityTabContent(
    context: Context,
    container: AppContainer,
    drives: List<DriveConfig>,
    snapshots: Map<String, MountRuntimeSnapshot>,
    logs: List<LogEntry>,
    engineVersion: String?
) {
    val palette = LocalFreeStoragePalette.current
    val allTransfers = snapshots.values.flatMap { it.stats.transferring }
    val sessionMoved = snapshots.values.sumOf { it.sessionBytes }
    val peakSpeed = snapshots.values.maxOfOrNull { it.peakSpeedBps } ?: 0L
    val idleDrives = snapshots.values.count { it.state == MountState.MOUNTED && it.idleForMs > 60_000L }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Session Analytics Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.card,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Session Analytics", fontWeight = FontWeight.Bold, fontSize = 16.5.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Moved", fontSize = 11.5.sp, color = palette.textMuted)
                            Text(Formatters.bytes(sessionMoved), fontWeight = FontWeight.Bold, color = palette.secondary)
                        }
                        Column {
                            Text("Peak Speed", fontSize = 11.5.sp, color = palette.textMuted)
                            Text(Formatters.speed(peakSpeed), fontWeight = FontWeight.Bold, color = palette.success)
                        }
                        Column {
                            Text("Idle Mounts", fontSize = 11.5.sp, color = palette.textMuted)
                            Text("$idleDrives", fontWeight = FontWeight.Bold, color = palette.textPrimary)
                        }
                    }

                    drives.forEach { d ->
                        val snap = snapshots[d.id]
                        if (snap != null && snap.state == MountState.MOUNTED) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${d.name} (${d.mountTag}:)", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${Formatters.bytes(snap.sessionBytes)} · ${Formatters.speed(snap.stats.speedBps)}",
                                        fontSize = 12.sp,
                                        color = palette.secondary
                                    )
                                }
                                SparklineCanvas(
                                    samples = snap.history,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(24.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live Transfers
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.card,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Live File Transfers (${allTransfers.size})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    if (allTransfers.isEmpty()) {
                        Text(
                            "No active transfers right now. Open any file in Android File Manager to see live streaming.",
                            fontSize = 12.5.sp,
                            color = palette.textMuted
                        )
                    } else {
                        allTransfers.forEach { t ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${t.driveName}: ${t.name}",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${t.percentage}% · ${Formatters.speed(t.speed)}",
                                        fontSize = 12.sp,
                                        color = palette.secondary
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (t.percentage / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = palette.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Redacted Event Log
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.card,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Redacted Event Log", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val diag = container.store.exportDiagnosticsText(engineVersion)
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("FreeStorage Diagnostics", diag))
                                    Toast.makeText(context, "Diagnostics copied to clipboard", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(9.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Copy", fontSize = 11.5.sp)
                            }
                            OutlinedButton(
                                onClick = { container.store.clearLogs() },
                                shape = RoundedCornerShape(9.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(Icons.Rounded.DeleteSweep, null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Clear", fontSize = 11.5.sp)
                            }
                        }
                    }

                    if (logs.isEmpty()) {
                        Text("Log is empty.", fontSize = 12.sp, color = palette.textMuted)
                    } else {
                        logs.asReversed().take(50).forEach { entry ->
                            Text(
                                text = "${entry.timestampIso.substring(11, 19)} [${entry.scope}] ${entry.message}",
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace,
                                color = palette.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsTabContent(
    context: Context,
    container: AppContainer,
    settings: AppSettings,
    engineVersion: String?,
    updateState: UpdateUiState,
    onOpenUpdateSheet: () -> Unit
) {
    val palette = LocalFreeStoragePalette.current
    val scope = rememberCoroutineScope()
    var bwInput by remember(settings.bandwidthLimit) { mutableStateOf(settings.bandwidthLimit) }
    var flagsInput by remember(settings.defaultExtraFlags) { mutableStateOf(settings.defaultExtraFlags) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Direct In-App Self-Updater Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.card,
                border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.SystemUpdateAlt, null, tint = palette.secondary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("App Update (Direct OTA)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text(
                                text = when (updateState) {
                                    is UpdateUiState.Available -> "v${updateState.info.latestVersion} available on GitHub Releases!"
                                    is UpdateUiState.UpToDate -> "Installed v${BuildConfig.VERSION_NAME} is the latest release"
                                    else -> "Installed: v${BuildConfig.VERSION_NAME} (Code ${BuildConfig.VERSION_CODE})"
                                },
                                fontSize = 12.sp,
                                color = palette.textSecondary
                            )
                        }
                    }

                    Button(
                        onClick = onOpenUpdateSheet,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(13.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primary,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Rounded.SystemUpdateAlt, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (updateState is UpdateUiState.Available) {
                                "Download & Direct Update to v${updateState.info.latestVersion}"
                            } else {
                                "Check & Direct Update Now"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 2. Appearance (Theme + 4 Accents)
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.card,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Appearance", fontWeight = FontWeight.Bold, fontSize = 16.sp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.theme == mode,
                                onClick = { container.store.updateSettings { it.copy(theme = mode) } },
                                label = { Text(mode.wire.replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }

                    Text("Accent Palette", fontSize = 13.sp, color = palette.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val swatchColors = mapOf(
                            AccentPreset.AURORA to Color(0xFF8B5CF6),
                            AccentPreset.EMERALD to Color(0xFF10B981),
                            AccentPreset.SUNSET to Color(0xFFF43F5E),
                            AccentPreset.MONO to Color(0xFF94A3B8)
                        )
                        AccentPreset.entries.forEach { preset ->
                            val selected = settings.accent == preset
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable {
                                    container.store.updateSettings { it.copy(accent = preset) }
                                }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(swatchColors[preset] ?: palette.primary)
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) Color.White else palette.borderStrong,
                                            shape = CircleShape
                                        )
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(preset.label, fontSize = 11.sp, color = palette.textSecondary)
                            }
                        }
                    }
                }
            }
        }

        // 3. Startup & Background Automation
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.card,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Automation & System Tray", fontWeight = FontWeight.Bold, fontSize = 16.sp)

                    SettingToggleRow(
                        title = "Mount drives on app launch",
                        subtitle = "Reconnects drives marked 'mount on launch'",
                        checked = settings.mountOnLaunch,
                        onChecked = { v -> container.store.updateSettings { it.copy(mountOnLaunch = v) } }
                    )

                    SettingToggleRow(
                        title = "Auto-mount on Android boot",
                        subtitle = "Restores mounted cloud drives after restarting your phone",
                        checked = settings.autoMountOnBoot,
                        onChecked = { v -> container.store.updateSettings { it.copy(autoMountOnBoot = v) } }
                    )

                    SettingToggleRow(
                        title = "Persistent mount notification",
                        subtitle = "Shows live throughput & quick Unmount All in notification shade",
                        checked = settings.showForegroundNotification,
                        onChecked = { v -> container.store.updateSettings { it.copy(showForegroundNotification = v) } }
                    )

                    SettingToggleRow(
                        title = "Confirm before unmounting",
                        subtitle = "Ask before disconnecting a mounted SAF volume",
                        checked = settings.confirmBeforeUnmount,
                        onChecked = { v -> container.store.updateSettings { it.copy(confirmBeforeUnmount = v) } }
                    )
                }
            }
        }

        // 4. VFS Cache & Power Rules
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.card,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("VFS Cache & Power", fontWeight = FontWeight.Bold, fontSize = 16.sp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Default Cache Ceiling", fontSize = 13.5.sp)
                        Text("${settings.defaultCacheSizeGb} GB", fontWeight = FontWeight.Bold, color = palette.secondary)
                    }
                    Slider(
                        value = settings.defaultCacheSizeGb.toFloat(),
                        onValueChange = { v ->
                            container.store.updateSettings { it.copy(defaultCacheSizeGb = v.roundToInt()) }
                        },
                        valueRange = 1f..64f
                    )

                    Text("Evict cached files after", fontSize = 13.sp, color = palette.textSecondary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("1h" to "1h", "24h" to "24h", "72h" to "3d", "168h" to "7d", "off" to "Never").forEach { (v, l) ->
                            FilterChip(
                                selected = settings.cacheMaxAge == v,
                                onClick = { container.store.updateSettings { it.copy(cacheMaxAge = v) } },
                                label = { Text(l) }
                            )
                        }
                    }

                    Text("Auto-unmount idle drives", fontSize = 13.sp, color = palette.textSecondary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(0 to "Never", 15 to "15m", 30 to "30m", 60 to "1h").forEach { (m, l) ->
                            FilterChip(
                                selected = settings.idleUnmountMinutes == m,
                                onClick = { container.store.updateSettings { it.copy(idleUnmountMinutes = m) } },
                                label = { Text(l) }
                            )
                        }
                    }

                    SettingToggleRow(
                        title = "Low-bandwidth mode (3 MB/s cap)",
                        subtitle = "Saves mobile data & battery on 4G/5G links",
                        checked = settings.lowBandwidthMode,
                        onChecked = { v -> container.store.updateSettings { it.copy(lowBandwidthMode = v) } }
                    )

                    OutlinedTextField(
                        value = bwInput,
                        onValueChange = {
                            bwInput = it
                            container.store.updateSettings { s -> s.copy(bandwidthLimit = it.trim()) }
                        },
                        label = { Text("Explicit bandwidth limit (e.g. 8M or off)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = flagsInput,
                        onValueChange = {
                            flagsInput = it
                            container.store.updateSettings { s -> s.copy(defaultExtraFlags = it.trim()) }
                        },
                        label = { Text("Global extra engine flags") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val count = container.mounts.restartAllMounted()
                                Toast.makeText(
                                    context,
                                    "Applied flags to $count running drive(s)",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Apply to Running Drives")
                    }
                }
            }
        }

        // 5. Bundled Engine & Open Source About Card
        item {
            val present = container.engine.isEnginePresent()
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.card,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            null,
                            tint = if (present) palette.success else palette.warning
                        )
                        Text(
                            text = "Bundled Engine · ${engineVersion ?: BuildConfig.ENGINE_FLAVOR}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                    Text(
                        text = "Includes all 33 one-click providers + Extra Engines pack (TeraBox, PikPak, SMB, iCloud Drive, Filen, 1fichier, Internxt, Zoho — 74+ backends) natively inside librclone.so.",
                        fontSize = 12.5.sp,
                        color = palette.textSecondary
                    )
                    OutlinedButton(
                        onClick = {
                            FileManagerLauncher.openUrlInCustomTab(
                                context,
                                "https://github.com/${BuildConfig.GITHUB_REPO}"
                            )
                        },
                        shape = RoundedCornerShape(11.dp)
                    ) {
                        Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("GitHub · MIT Open Source", fontSize = 12.5.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit
) {
    val palette = LocalFreeStoragePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChecked(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = palette.textPrimary)
            Text(subtitle, fontSize = 12.sp, color = palette.textMuted)
        }
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}
