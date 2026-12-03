package io.analoggeek.freestorage.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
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
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.analoggeek.freestorage.AppContainer
import io.analoggeek.freestorage.BuildConfig
import io.analoggeek.freestorage.R
import io.analoggeek.freestorage.engine.InternalStorageMountBridge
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
import io.analoggeek.freestorage.saf.FreeStorageDocumentsProvider
import io.analoggeek.freestorage.ui.components.AddDriveWizardDialog
import io.analoggeek.freestorage.ui.components.DriveCard
import io.analoggeek.freestorage.ui.components.DriveExplorerDialog
import io.analoggeek.freestorage.ui.components.ProviderBrandIcon
import io.analoggeek.freestorage.ui.components.SparklineCanvas
import io.analoggeek.freestorage.ui.components.UpdateSheet
import io.analoggeek.freestorage.ui.theme.LocalFreeStoragePalette
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

private val QUICK_DOCK_PROVIDER_IDS = listOf(
    "gdrive",
    "terabox",
    "onedrive",
    "dropbox",
    "mega",
    "pcloud",
    "protondrive",
    "s3",
    "smb",
    "webdav"
)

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
    var wizardInitialProviderId by rememberSaveable { mutableStateOf<String?>(null) }
    var showUpdateSheet by rememberSaveable { mutableStateOf(false) }
    var explorerDriveId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmUnmountDriveId by remember { mutableStateOf<String?>(null) }
    var ftpDialogInfo by remember { mutableStateOf<Pair<DriveConfig, Int>?>(null) }
    var engineVersion by remember { mutableStateOf<String?>(null) }
    var hasStorageAccess by remember { mutableStateOf(InternalStorageMountBridge.hasAllFilesAccess(context)) }

    LaunchedEffect(Unit) {
        engineVersion = container.engine.version()
        while (true) {
            val nowGranted = InternalStorageMountBridge.hasAllFilesAccess(context)
            if (nowGranted && !hasStorageAccess) {
                container.mounts.rebindInternalStorageBridges()
            }
            hasStorageAccess = nowGranted
            delay(1_000L)
        }
    }

    val isUpdateAvailable = updateState is UpdateUiState.Available

    fun openAddWizardFor(providerId: String? = null) {
        wizardInitialProviderId = providerId
        showAddWizard = true
    }

    fun activateOemFtpBridge(drive: DriveConfig) {
        scope.launch {
            Toast.makeText(context, "Starting local FTP bridge for ${drive.name}…", Toast.LENGTH_SHORT).show()
            container.mounts.enableLocalFtpBridge(drive.id)
                .onSuccess { port ->
                    ftpDialogInfo = drive to port
                }
                .onFailure { err ->
                    Toast.makeText(
                        context,
                        err.message ?: "Could not start OEM FTP bridge",
                        Toast.LENGTH_LONG
                    ).show()
                }
        }
    }

    if (showAddWizard) {
        AddDriveWizardDialog(
            container = container,
            existingDrives = drives,
            defaultCacheGb = settings.defaultCacheSizeGb,
            initialProviderId = wizardInitialProviderId,
            onDismiss = {
                showAddWizard = false
                wizardInitialProviderId = null
            },
            onDriveCreated = { created ->
                showAddWizard = false
                wizardInitialProviderId = null
                Toast.makeText(
                    context,
                    "'${created.name}' mounted in Main File Manager!",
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

    ftpDialogInfo?.let { (drive, port) ->
        OemFtpBridgeDialog(
            context = context,
            drive = drive,
            port = port,
            onDismiss = { ftpDialogInfo = null }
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
                Text("Apps currently streaming files from this drive in Main File Manager will disconnect after pending uploads finish.")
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
            if (settings.mirrorToInternalStorage && !InternalStorageMountBridge.hasAllFilesAccess(context)) {
                Toast.makeText(
                    context,
                    "Allow 'All files access' so '${drive.name}' mounts inside your Main File Manager!",
                    Toast.LENGTH_LONG
                ).show()
                InternalStorageMountBridge.requestAllFilesAccess(context)
            }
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
                val drive = DriveConfig(
                    id = id,
                    name = "Local Turbo Vault",
                    providerId = "local",
                    rcloneType = "local",
                    remoteName = remoteName,
                    mountTag = tag,
                    cacheSizeGb = settings.defaultCacheSizeGb
                )
                val vaultFolder = if (InternalStorageMountBridge.hasAllFilesAccess(context)) {
                    InternalStorageMountBridge.driveMountDir(drive).apply { mkdirs() }
                } else {
                    File(container.store.vaultsDir, "CloudVault-$tag").apply { mkdirs() }
                }
                File(vaultFolder, "Welcome-to-FreeStorage.txt").apply {
                    if (!exists()) {
                        writeText(
                            "FreeStorage Android v${BuildConfig.VERSION_NAME} mounted this drive directly into your phone's Main File Manager!\n" +
                                "Path: ${vaultFolder.absolutePath}\n"
                        )
                    }
                }
                container.engine.createRemote(
                    remoteName = remoteName,
                    rcloneType = "local",
                    params = mapOf("_local_root" to vaultFolder.absolutePath)
                )
                container.store.addDrive(drive)
                FreeStorageDocumentsProvider.notifyRootsChanged(context)
                container.mounts.mount(drive.id)
                Toast.makeText(
                    context,
                    "Vault mounted! Opening Main File Manager…",
                    Toast.LENGTH_SHORT
                ).show()
                FileManagerLauncher.openMountedDriveInFileManager(context, drive.id)
            } catch (e: Exception) {
                Toast.makeText(context, "Vault error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    Scaffold(
        containerColor = palette.bg,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.bgElevated)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    // User's Custom Neon Android Cloud Logo!
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(Color(0xFF030805))
                            .border(
                                width = 1.2.dp,
                                brush = Brush.linearGradient(
                                    listOf(palette.primary, palette.secondary.copy(alpha = 0.7f))
                                ),
                                shape = RoundedCornerShape(13.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.app_logo),
                            contentDescription = "Free Storage Android Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(41.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Free",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.5.sp,
                                color = palette.textPrimary
                            )
                            Text(
                                text = "Storage",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.5.sp,
                                color = palette.primary
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = palette.primary.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "TURBO",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = palette.primary,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "STORE MORE • WORRY LESS · v${BuildConfig.VERSION_NAME}",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Direct OTA Update Button
                    OutlinedButton(
                        onClick = {
                            showUpdateSheet = true
                            if (updateState is UpdateUiState.Idle || updateState is UpdateUiState.Error) {
                                container.updater.checkForUpdates(silentIfUpToDate = false)
                            }
                        },
                        shape = RoundedCornerShape(13.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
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
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (isUpdateAvailable) "Update!" else "Update",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isUpdateAvailable) palette.success else palette.textPrimary
                        )
                    }

                    Button(
                        onClick = { openAddWizardFor(null) },
                        shape = RoundedCornerShape(13.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primary,
                            contentColor = Color(0xFF031408)
                        )
                    ) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Connect", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.Transparent,
                                    palette.primary.copy(alpha = 0.4f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }
        },
        bottomBar = {
            FloatingNeonBottomDock(
                currentTab = currentTab,
                drivesCount = drives.size,
                onSelectTab = { currentTab = it }
            )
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
                    hasStorageAccess = hasStorageAccess,
                    filter = driveFilter,
                    onFilterChange = { driveFilter = it },
                    onOpenUpdateSheet = { showUpdateSheet = true },
                    onOpenAddWizard = { providerId -> openAddWizardFor(providerId) },
                    onCreateQuickVault = ::createQuickLocalVault,
                    onToggleMount = ::toggleMount,
                    onBrowseDrive = { explorerDriveId = it.id },
                    onActivateFtpBridge = ::activateOemFtpBridge
                )

                1 -> DrivesTabContent(
                    context = context,
                    container = container,
                    drives = drives,
                    snapshots = snapshots,
                    onToggleMount = ::toggleMount,
                    onBrowseDrive = { explorerDriveId = it.id },
                    onActivateFtpBridge = ::activateOemFtpBridge,
                    onOpenAddWizard = { openAddWizardFor(null) }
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

@Composable
private fun FloatingNeonBottomDock(
    currentTab: Int,
    drivesCount: Int,
    onSelectTab: (Int) -> Unit
) {
    val palette = LocalFreeStoragePalette.current
    val items = listOf(
        Triple(0, "Cloud Hub", Icons.Rounded.Dashboard),
        Triple(1, "Drives", Icons.Rounded.Storage),
        Triple(2, "Live Speed", Icons.Rounded.Timeline),
        Triple(3, "Settings", Icons.Rounded.Settings)
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            color = palette.bgElevated.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, palette.borderStrong)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { (idx, title, icon) ->
                    val active = currentTab == idx
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (active) palette.primary.copy(alpha = 0.18f)
                                else Color.Transparent
                            )
                            .clickable { onSelectTab(idx) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BadgedBox(
                            badge = {
                                if (idx == 1 && drivesCount > 0) {
                                    Badge(containerColor = palette.primary) {
                                        Text(
                                            text = "$drivesCount",
                                            color = Color(0xFF031408),
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = title,
                                tint = if (active) palette.primary else palette.textMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (active) {
                            Text(
                                text = title,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = palette.primary
                            )
                        }
                    }
                }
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
    hasStorageAccess: Boolean,
    filter: String,
    onFilterChange: (String) -> Unit,
    onOpenUpdateSheet: () -> Unit,
    onOpenAddWizard: (String?) -> Unit,
    onCreateQuickVault: () -> Unit,
    onToggleMount: (DriveConfig) -> Unit,
    onBrowseDrive: (DriveConfig) -> Unit,
    onActivateFtpBridge: (DriveConfig) -> Unit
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
        verticalArrangement = Arrangement.spacedBy(15.dp)
    ) {
        // Update banner if available
        if (updateState is UpdateUiState.Available) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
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
                                "Tap to download & install directly inside FreeStorage.",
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
                            Text("Update", fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp)
                        }
                    }
                }
            }
        }

        // Prominent 1-Tap Main File Manager Permission Banner (Required on Android 11+ for /Internal Storage/FreeStorage)
        if (!hasStorageAccess) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = palette.warning.copy(alpha = 0.14f),
                    border = BorderStroke(1.5.dp, palette.warning.copy(alpha = 0.65f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "⚡ Enable Main File Manager Mount (1-Time Setup)",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            color = palette.warning
                        )
                        Text(
                            text = "Allow 'All files access' once so FreeStorage creates real mounted folders inside Phone Internal Storage → FreeStorage (works in Xiaomi, Samsung, Realme, Oppo, Vivo & Google File Managers!).",
                            fontSize = 12.5.sp,
                            color = palette.textPrimary,
                            lineHeight = 18.sp
                        )
                        Button(
                            onClick = { InternalStorageMountBridge.requestAllFilesAccess(context) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.warning,
                                contentColor = Color(0xFF1A1000)
                            )
                        ) {
                            Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(7.dp))
                            Text("Allow Main File Manager Access Now", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }

        // 1. Creative Neon Hero Card — Direct Phone Main File Manager Integration
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = palette.card,
                border = BorderStroke(1.2.dp, palette.borderStrong)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    palette.primary.copy(alpha = 0.16f),
                                    palette.card,
                                    palette.secondary.copy(alpha = 0.08f)
                                )
                            )
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(13.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color(0xFF030805))
                                    .border(
                                        1.4.dp,
                                        palette.primary.copy(alpha = 0.65f),
                                        RoundedCornerShape(18.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.app_logo),
                                    contentDescription = "FreeStorage Neon Android Cloud",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(54.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (drives.isNotEmpty()) palette.success else palette.primary)
                                    )
                                    Text(
                                        text = "MAIN FILE MANAGER MOUNT ENGINE",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = palette.primary
                                    )
                                }
                                Text(
                                    text = if (drives.isEmpty()) {
                                        "Mount Unlimited Cloud Storage in Your Phone's Files App"
                                    } else {
                                        "${drives.size} Cloud Volume${if (drives.size == 1) "" else "s"} Registered in Phone File Manager"
                                    },
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.5.sp,
                                    color = palette.textPrimary
                                )
                                Text(
                                    text = if (hasStorageAccess) {
                                        "Live at: Internal Storage › FreeStorage › <DriveName> (works in Xiaomi, Samsung, Realme, Vivo & Google Files!)."
                                    } else {
                                        "Tap 'Allow Main File Manager Access' above so drives mount straight into Internal Storage › FreeStorage!"
                                    },
                                    fontSize = 11.8.sp,
                                    color = palette.textSecondary,
                                    lineHeight = 16.sp
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val targetId = mountedSnapshots.firstOrNull()?.driveId ?: drives.firstOrNull()?.id
                                    FileManagerLauncher.openMountedDriveInFileManager(context, targetId)
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.primary,
                                    contentColor = Color(0xFF031408)
                                )
                            ) {
                                Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Open Main File Manager", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
                            }

                            if (drives.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            val n = container.mounts.mountAll()
                                            Toast.makeText(context, "Turbo-mounted $n drive(s)", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, palette.borderStrong)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp), tint = palette.primary)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Mount All", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }

                                OutlinedButton(
                                    onClick = { onActivateFtpBridge(drives.first()) },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, palette.borderStrong)
                                ) {
                                    Icon(Icons.Rounded.Lan, null, modifier = Modifier.size(16.dp), tint = palette.secondary)
                                    Spacer(Modifier.width(5.dp))
                                    Text("OEM FTP Bridge", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }

                                if (mountedCount > 0) {
                                    OutlinedButton(
                                        onClick = { scope.launch { container.mounts.unmountAll() } },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, palette.border)
                                    ) {
                                        Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(16.dp), tint = palette.danger)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Unmount All", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Quick-Connect Cloud Connector Strip (Original Vector Icons!)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Quick-Connect Cloud Connectors",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "See all 33 →",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.primary,
                        modifier = Modifier.clickable { onOpenAddWizard(null) }
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QUICK_DOCK_PROVIDER_IDS.forEach { pid ->
                        val spec = ProviderCatalog.find(pid) ?: return@forEach
                        Surface(
                            modifier = Modifier
                                .width(84.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { onOpenAddWizard(spec.id) },
                            shape = RoundedCornerShape(18.dp),
                            color = palette.card,
                            border = BorderStroke(1.dp, palette.border)
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 11.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                ProviderBrandIcon(providerId = spec.id, size = 42.dp)
                                Text(
                                    text = spec.name.substringBefore(" ("),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // All 33+ Tile
                    Surface(
                        modifier = Modifier
                            .width(84.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onOpenAddWizard(null) },
                        shape = RoundedCornerShape(18.dp),
                        color = palette.cardHighlight,
                        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 11.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.primary.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Add, null, tint = palette.primary)
                            }
                            Text(
                                text = "All 33+",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = palette.primary
                            )
                        }
                    }
                }
            }
        }

        // 3. Creative 2x2 Bento Telemetry Stat Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile(
                        label = "SAF Roots Ready",
                        value = "${drives.size} (${mountedCount} live)",
                        sub = "Instant wake on open",
                        icon = Icons.Rounded.Storage,
                        accentColor = palette.primary,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "Turbo Throughput",
                        value = Formatters.speed(totalSpeed),
                        sub = "Moved: ${Formatters.bytes(totalSessionBytes)}",
                        icon = Icons.Rounded.Speed,
                        accentColor = palette.secondary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile(
                        label = "Parallel Streams",
                        value = "$activeTransfersCount active",
                        sub = "4x chunk multi-stream",
                        icon = Icons.Rounded.Bolt,
                        accentColor = palette.success,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "RAM + Disk VFS",
                        value = Formatters.bytes(totalCacheBytes),
                        sub = "<1ms cached folder hits",
                        icon = Icons.Rounded.Timeline,
                        accentColor = palette.warning,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 4. Filter Chips
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Mounted Cloud Drives",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = palette.textPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("all" to "All", "mounted" to "Live", "offline" to "Standby").forEach { (key, label) ->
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
                    shape = RoundedCornerShape(24.dp),
                    color = palette.card,
                    border = BorderStroke(1.dp, palette.borderStrong)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(13.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.app_logo),
                            contentDescription = "FreeStorage Android",
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(22.dp))
                        )
                        Text(
                            text = "Connect Your First Cloud Volume",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "Mount Google Drive, TeraBox (1 TB), OneDrive, Dropbox, MEGA, S3, SMB or WebDAV directly inside your phone's Main File Manager with instant <1ms VFS folder caching.",
                            fontSize = 13.sp,
                            color = palette.textSecondary,
                            lineHeight = 19.sp
                        )
                        Button(
                            onClick = { onOpenAddWizard(null) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.primary,
                                contentColor = Color(0xFF031408)
                            )
                        ) {
                            Icon(Icons.Rounded.Add, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Connect Cloud Storage (33 Connectors)", fontWeight = FontWeight.ExtraBold)
                        }
                        OutlinedButton(
                            onClick = onCreateQuickVault,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, palette.borderStrong)
                        ) {
                            Icon(Icons.Rounded.Bolt, null, tint = palette.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Instant Demo: Mount Local Vault in Main File Manager")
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
                    onOpenSafVirtual = {
                        FileManagerLauncher.openSafVirtualVolume(context, drive.id)
                    },
                    onBrowseInApp = { onBrowseDrive(drive) },
                    onPinShortcut = {
                        FileManagerLauncher.pinDriveToHomeScreen(context, drive)
                    },
                    onOpenFtpBridge = {
                        onActivateFtpBridge(drive)
                    },
                    onTestConnection = {
                        scope.launch {
                            val probe = container.engine.probe(drive.remoteName)
                            val msg = if (probe.ok) {
                                "Fast link OK (${probe.latencyMs} ms · ${probe.entriesCount} root items)"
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
                                        "Freed ${Formatters.bytes(freed)} of VFS cache",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                                .onFailure { err ->
                                    Toast.makeText(context, err.message, Toast.LENGTH_LONG).show()
                                }
                        }
                    },
                    onMoveUp = {
                        container.store.moveDrive(drive.id, -1)
                        FreeStorageDocumentsProvider.notifyRootsChanged(context)
                    },
                    onMoveDown = {
                        container.store.moveDrive(drive.id, +1)
                        FreeStorageDocumentsProvider.notifyRootsChanged(context)
                    },
                    onDelete = {
                        scope.launch {
                            container.mounts.unmount(drive.id, quiet = true)
                            container.engine.deleteRemote(drive.remoteName)
                            container.store.removeDrive(drive.id)
                            FreeStorageDocumentsProvider.notifyRootsChanged(context)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun OemFtpBridgeDialog(
    context: Context,
    drive: DriveConfig,
    port: Int,
    onDismiss: () -> Unit
) {
    val palette = LocalFreeStoragePalette.current
    val fullUrl = "ftp://127.0.0.1:$port"

    fun copyText(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "$label copied: $text", Toast.LENGTH_SHORT).show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgElevated,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ProviderBrandIcon(providerId = drive.providerId, size = 36.dp)
                Column {
                    Text("OEM File Manager Bridge", fontWeight = FontWeight.ExtraBold, fontSize = 16.5.sp)
                    Text("${drive.name} (${drive.mountTag}:)", fontSize = 12.sp, color = palette.primary)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "For Xiaomi Mi File Manager, Samsung My Files, Realme/Oppo/Vivo Files, Solid Explorer, or CX File Explorer: add a Remote / Network Storage (FTP) with these local loopback details (0 internet overhead):",
                    fontSize = 12.5.sp,
                    color = palette.textSecondary,
                    lineHeight = 17.5.sp
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.card,
                    border = BorderStroke(1.dp, palette.borderStrong)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("URL: $fullUrl", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = palette.primary, fontSize = 13.sp)
                        Text("Host / Server: 127.0.0.1", fontFamily = FontFamily.Monospace, fontSize = 12.5.sp, color = palette.textPrimary)
                        Text("Port: $port", fontFamily = FontFamily.Monospace, fontSize = 12.5.sp, color = palette.textPrimary)
                        Text("Mode: Anonymous (No password)", fontSize = 12.sp, color = palette.secondary)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { copyText("FTP URL", fullUrl) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy URL", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { copyText("Port", port.toString()) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy Port", fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.primary,
                    contentColor = Color(0xFF031408)
                )
            ) {
                Text("Done", fontWeight = FontWeight.ExtraBold)
            }
        }
    )
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    sub: String,
    icon: ImageVector,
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
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, fontSize = 11.5.sp, color = palette.textMuted, fontWeight = FontWeight.Medium)
                Icon(icon, null, tint = accentColor, modifier = Modifier.size(15.dp))
            }
            Text(
                text = value,
                fontSize = 17.5.sp,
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
    onActivateFtpBridge: (DriveConfig) -> Unit,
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
                    Text("Configured Volumes", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "${drives.size} unlimited cloud slot(s) in Main File Manager",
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
                    Text("Sync Info", fontSize = 12.sp)
                }
            }
        }

        if (drives.isEmpty()) {
            item {
                Button(
                    onClick = onOpenAddWizard,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primary,
                        contentColor = Color(0xFF031408)
                    )
                ) {
                    Icon(Icons.Rounded.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Connect Your First Cloud Drive", fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        items(drives, key = { it.id }) { drive ->
            val snap = snapshots[drive.id] ?: MountRuntimeSnapshot(driveId = drive.id)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.card,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(15.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProviderBrandIcon(providerId = drive.providerId, size = 44.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${drive.name} (${drive.mountTag}:)",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.5.sp
                            )
                            Text(
                                text = drive.user?.displayLabel ?: "Ready in Main File Manager",
                                fontSize = 12.sp,
                                color = palette.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = { onToggleMount(drive) },
                            shape = RoundedCornerShape(11.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (snap.state == MountState.MOUNTED) palette.cardHighlight else palette.primary,
                                contentColor = if (snap.state == MountState.MOUNTED) palette.textPrimary else Color(0xFF031408)
                            )
                        ) {
                            Text(
                                text = if (snap.state == MountState.MOUNTED) "Unmount" else "Mount",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto-mount on launch & boot", fontSize = 13.sp, color = palette.textSecondary)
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
                        Text("Read-only protection", fontSize = 13.sp, color = palette.textSecondary)
                        Switch(
                            checked = drive.readOnly,
                            onCheckedChange = { checked ->
                                container.store.updateDrive(drive.id) { it.copy(readOnly = checked) }
                            }
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { FileManagerLauncher.openMountedDriveInFileManager(context, drive.id) },
                            modifier = Modifier.weight(1.3f),
                            shape = RoundedCornerShape(11.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.primary,
                                contentColor = Color(0xFF031408)
                            )
                        ) {
                            Text("Main File Manager", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { FileManagerLauncher.pinDriveToHomeScreen(context, drive) },
                            shape = RoundedCornerShape(11.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Icon(Icons.Rounded.PushPin, null, modifier = Modifier.size(15.dp))
                        }
                        OutlinedButton(
                            onClick = { onActivateFtpBridge(drive) },
                            shape = RoundedCornerShape(11.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Icon(Icons.Rounded.Lan, null, modifier = Modifier.size(15.dp))
                        }
                        OutlinedButton(
                            onClick = { onBrowseDrive(drive) },
                            shape = RoundedCornerShape(11.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Text("Preview", fontSize = 11.5.sp)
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
                    Text("Turbo VFS Session Telemetry", fontWeight = FontWeight.ExtraBold, fontSize = 16.5.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Data Streamed", fontSize = 11.5.sp, color = palette.textMuted)
                            Text(Formatters.bytes(sessionMoved), fontWeight = FontWeight.ExtraBold, color = palette.secondary)
                        }
                        Column {
                            Text("Peak Speed", fontSize = 11.5.sp, color = palette.textMuted)
                            Text(Formatters.speed(peakSpeed), fontWeight = FontWeight.ExtraBold, color = palette.primary)
                        }
                        Column {
                            Text("Standby Mounts", fontSize = 11.5.sp, color = palette.textMuted)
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
                                        color = palette.primary
                                    )
                                }
                                SparklineCanvas(
                                    samples = snap.history,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(26.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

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
                        "Live Multi-Thread Transfers (${allTransfers.size})",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp
                    )
                    if (allTransfers.isEmpty()) {
                        Text(
                            "No active transfers right now. Open any video, photo, or ZIP inside your phone's Main File Manager to watch live 4x parallel streaming.",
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
                                        color = palette.primary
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
                        Icon(Icons.Rounded.SystemUpdateAlt, null, tint = palette.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("App Update (Direct OTA)", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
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
                            contentColor = Color(0xFF031408)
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
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }

        // 2. Appearance (Theme + 5 Accents including Matrix Neon!)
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
                    Text("Appearance & Brand Theme", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)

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
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        val swatchColors = mapOf(
                            AccentPreset.MATRIX to Color(0xFF25F46A),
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
                    Text("Turbo Speed & System Integration", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)

                    SettingToggleRow(
                        title = "Mount inside Internal Storage (/FreeStorage)",
                        subtitle = "Shows mounted cloud drives directly inside Xiaomi, Samsung, Realme, Vivo & Google Main File Managers",
                        checked = settings.mirrorToInternalStorage,
                        onChecked = { v ->
                            container.store.updateSettings { it.copy(mirrorToInternalStorage = v) }
                            if (v && !InternalStorageMountBridge.hasAllFilesAccess(context)) {
                                InternalStorageMountBridge.requestAllFilesAccess(context)
                            }
                        }
                    )

                    Text("Max auto-hydrated file size in /FreeStorage", fontSize = 13.sp, color = palette.textSecondary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(128 to "128 MB", 512 to "512 MB", 2048 to "2 GB", 8192 to "8 GB").forEach { (mb, label) ->
                            FilterChip(
                                selected = settings.maxAutoMirrorFileSizeMb == mb,
                                onClick = { container.store.updateSettings { it.copy(maxAutoMirrorFileSizeMb = mb) } },
                                label = { Text(label) }
                            )
                        }
                    }

                    SettingToggleRow(
                        title = "Turbo Parallel VFS Mode (Recommended)",
                        subtitle = "4x parallel chunk downloads, 128 MB read-ahead & 24h instant RAM folder cache",
                        checked = settings.turboMode,
                        onChecked = { v -> container.store.updateSettings { it.copy(turboMode = v) } }
                    )

                    SettingToggleRow(
                        title = "Mount drives on app launch",
                        subtitle = "Pre-warms drives marked 'mount on launch' immediately",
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
                    Text("VFS Cache & Power", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Default Cache Ceiling", fontSize = 13.5.sp)
                        Text("${settings.defaultCacheSizeGb} GB", fontWeight = FontWeight.Bold, color = palette.primary)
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
                        subtitle = "Saves mobile data & battery on metered 4G/5G links",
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
                                    "Applied Turbo flags to $count running drive(s)",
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
                        text = "Includes all 33 original-icon connectors + Extra Engines pack (TeraBox, PikPak, SMB, iCloud Drive, Filen, 1fichier, Internxt, Zoho — 74+ backends) natively inside librclone.so.",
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
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = palette.textPrimary)
            Text(subtitle, fontSize = 12.sp, color = palette.textMuted)
        }
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}
