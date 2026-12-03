package io.analoggeek.freestorage.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.analoggeek.freestorage.AppContainer
import io.analoggeek.freestorage.engine.OAuthSessionHandle
import io.analoggeek.freestorage.model.AuthMode
import io.analoggeek.freestorage.model.CloudProviderSpec
import io.analoggeek.freestorage.model.DriveConfig
import io.analoggeek.freestorage.model.FieldType
import io.analoggeek.freestorage.model.ProviderCatalog
import io.analoggeek.freestorage.model.ProviderField
import io.analoggeek.freestorage.saf.FileManagerLauncher
import io.analoggeek.freestorage.saf.FreeStorageDocumentsProvider
import io.analoggeek.freestorage.ui.theme.LocalFreeStoragePalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddDriveWizardDialog(
    container: AppContainer,
    existingDrives: List<DriveConfig>,
    defaultCacheGb: Int,
    initialProviderId: String? = null,
    onDismiss: () -> Unit,
    onDriveCreated: (DriveConfig) -> Unit
) {
    val palette = LocalFreeStoragePalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var step by remember { mutableIntStateOf(1) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedProvider by remember { mutableStateOf<CloudProviderSpec?>(null) }

    val fieldValues = remember { mutableStateMapOf<String, String>() }
    var showAdvancedFields by remember { mutableStateOf(false) }

    var oauthHandle by remember { mutableStateOf<OAuthSessionHandle?>(null) }
    var oauthAuthorizeUrl by remember { mutableStateOf<String?>(null) }
    var oauthTokenJson by remember { mutableStateOf<String?>(null) }
    var oauthWaiting by remember { mutableStateOf(false) }
    var showCookieWebView by remember { mutableStateOf(false) }

    val usedTags = remember(existingDrives) { existingDrives.map { it.mountTag.uppercase() }.toSet() }
    var driveName by remember { mutableStateOf("") }
    var mountTag by remember { mutableStateOf(ProviderCatalog.suggestMountTag(usedTags)) }
    var cacheSliderGb by remember { mutableFloatStateOf(defaultCacheGb.toFloat()) }
    var mountImmediately by remember { mutableStateOf(true) }
    var mountOnLaunch by remember { mutableStateOf(true) }
    var readOnly by remember { mutableStateOf(false) }
    var extraFlags by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    var submitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            oauthHandle?.cancel()
        }
    }

    fun selectProvider(provider: CloudProviderSpec) {
        oauthHandle?.cancel()
        selectedProvider = provider
        fieldValues.clear()
        provider.fields.forEach { f ->
            if (f.defaultValue.isNotEmpty()) {
                fieldValues[f.key] = f.defaultValue
            }
        }
        if (provider.id == "local") {
            val defaultVault = File(container.store.vaultsDir, "Vault-${existingDrives.size + 1}")
            fieldValues["_local_root"] = defaultVault.absolutePath
        }
        oauthAuthorizeUrl = null
        oauthTokenJson = null
        oauthWaiting = false
        driveName = provider.name
        mountTag = ProviderCatalog.suggestMountTag(usedTags)
        readOnly = provider.id == "gphotos" || provider.id == "http"
        errorMessage = null
        step = 2
    }

    LaunchedEffect(initialProviderId) {
        if (!initialProviderId.isNullOrBlank()) {
            ProviderCatalog.find(initialProviderId)?.let { selectProvider(it) }
        }
    }

    fun startOAuthFlow(provider: CloudProviderSpec) {
        oauthHandle?.cancel()
        oauthWaiting = true
        oauthAuthorizeUrl = null
        oauthTokenJson = null
        errorMessage = null

        oauthHandle = container.engine.startOAuth(
            rcloneType = provider.rcloneType,
            clientId = fieldValues["client_id"],
            clientSecret = fieldValues["client_secret"],
            onAuthorizeUrl = { url ->
                scope.launch(Dispatchers.Main) {
                    oauthAuthorizeUrl = url
                    FileManagerLauncher.openUrlInCustomTab(context, url)
                }
            },
            onTokenJson = { token ->
                scope.launch(Dispatchers.Main) {
                    oauthTokenJson = token
                    oauthWaiting = false
                    // Auto-advance to Step 3 as soon as OAuth succeeds for instant UX!
                    step = 3
                }
            },
            onError = { err ->
                scope.launch(Dispatchers.Main) {
                    oauthWaiting = false
                    errorMessage = err
                }
            }
        )
    }

    fun validateStep2(provider: CloudProviderSpec): Boolean {
        if (provider.auth == AuthMode.OAUTH && oauthTokenJson.isNullOrBlank()) {
            errorMessage = "Complete browser sign-in first."
            return false
        }
        if (provider.auth == AuthMode.COOKIE && fieldValues["cookie"].isNullOrBlank()) {
            errorMessage = "Sign in to ${provider.name} to capture your session cookie first."
            return false
        }
        for (field in provider.fields) {
            if (field.required && fieldValues[field.key].isNullOrBlank()) {
                errorMessage = "${field.label} is required."
                return false
            }
        }
        errorMessage = null
        return true
    }

    /**
     * Instant (<100ms) drive creation!
     * Writes rclone.conf directly, registers the SAF root in Android File Manager immediately,
     * closes the wizard with zero blocking wait, and mounts + pre-warms VFS in background!
     */
    fun submitCreateDriveInstant() {
        val provider = selectedProvider ?: return
        val cleanTag = mountTag.trim().uppercase().replace(":", "").take(2).ifBlank { "G" }
        if (existingDrives.any { it.mountTag.equals(cleanTag, ignoreCase = true) }) {
            errorMessage = "Mount tag $cleanTag: is already used by another drive. Pick a different tag."
            return
        }

        submitting = true
        errorMessage = null
        scope.launch {
            try {
                val id = "d${System.currentTimeMillis().toString(36).takeLast(6)}${(100..999).random()}"
                val remoteName = "fs_$id"
                val params = HashMap<String, String>()

                for (field in provider.fields) {
                    val rawVal = fieldValues[field.key]?.trim().orEmpty()
                    if (field.type == FieldType.CHECKBOX) {
                        params[field.key] = if (rawVal.equals("true", ignoreCase = true)) "true" else "false"
                        continue
                    }
                    if (rawVal.isEmpty()) continue
                    params[field.key] = if (field.obscure) {
                        container.engine.obscure(rawVal)
                    } else {
                        rawVal
                    }
                }

                if (provider.auth == AuthMode.OAUTH) {
                    params["token"] = requireNotNull(oauthTokenJson) { "Missing OAuth token" }
                }

                container.engine.createRemote(
                    remoteName = remoteName,
                    rcloneType = provider.rcloneType,
                    params = params
                )

                val newDrive = DriveConfig(
                    id = id,
                    name = driveName.trim().ifBlank { provider.name }.take(60),
                    providerId = provider.id,
                    rcloneType = provider.rcloneType,
                    remoteName = remoteName,
                    mountTag = cleanTag,
                    cacheSizeGb = cacheSliderGb.roundToInt().coerceIn(1, 256),
                    readOnly = readOnly,
                    mountOnLaunch = mountOnLaunch,
                    extraFlags = extraFlags.trim().take(300),
                    note = note.trim().take(140),
                    connected = true
                )

                container.store.addDrive(newDrive)
                FreeStorageDocumentsProvider.notifyRootsChanged(context)
                container.store.log("drive", "Added '${newDrive.name}' (${provider.name}) — mounting in background")

                // Launch Turbo mount + identity fetch asynchronously on detached scope so UI returns in 0ms!
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    if (mountImmediately) {
                        container.mounts.mount(newDrive.id)
                    }
                    container.mounts.refreshUserInfo(newDrive.id)
                    container.mounts.refreshQuota(newDrive.id)
                }

                withContext(Dispatchers.Main) {
                    submitting = false
                    onDriveCreated(newDrive)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    submitting = false
                    errorMessage = e.message ?: "Could not configure drive."
                }
            }
        }
    }

    if (showCookieWebView && selectedProvider != null) {
        val p = selectedProvider!!
        CookieCaptureDialog(
            providerName = p.name,
            loginUrl = p.cookieLoginUrl ?: "https://www.terabox.com/main",
            requiredCookie = p.requiredCookieName ?: "ndus",
            onCaptured = { cookieHeader ->
                fieldValues["cookie"] = cookieHeader
                showCookieWebView = false
                Toast.makeText(context, "${p.name} session captured!", Toast.LENGTH_SHORT).show()
                step = 3
            },
            onDismiss = { showCookieWebView = false }
        )
    }

    Dialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = palette.bg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top Wizard Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.bgElevated)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (step > 1) {
                        IconButton(
                            onClick = {
                                errorMessage = null
                                step -= 1
                            },
                            enabled = !submitting
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = palette.textPrimary)
                        }
                    } else {
                        Spacer(Modifier.width(6.dp))
                    }

                    selectedProvider?.let { p ->
                        if (step > 1) {
                            ProviderBrandIcon(providerId = p.id, size = 36.dp)
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (step) {
                                1 -> "Connect Cloud Storage"
                                2 -> "Sign in · ${selectedProvider?.name.orEmpty()}"
                                else -> "Turbo Mount · ${selectedProvider?.name.orEmpty()}"
                            },
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "Step $step of 3 · Mounts directly in Main File Manager",
                            fontSize = 12.sp,
                            color = palette.textSecondary
                        )
                    }

                    IconButton(onClick = { if (!submitting) onDismiss() }) {
                        Icon(Icons.Rounded.Close, "Close", tint = palette.textPrimary)
                    }
                }

                // Step Indicator Pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.bgElevated)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(1 to "1. Connector", 2 to "2. Sign in", 3 to "3. Mount").forEach { (num, label) ->
                        val active = step == num
                        val done = step > num
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            color = when {
                                active -> palette.primary.copy(alpha = 0.22f)
                                done -> palette.success.copy(alpha = 0.16f)
                                else -> palette.card
                            },
                            border = BorderStroke(
                                1.dp,
                                if (active) palette.primary else palette.border
                            )
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                                color = when {
                                    active -> palette.textPrimary
                                    done -> palette.success
                                    else -> palette.textMuted
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                when (step) {
                    1 -> Step1ProviderCatalog(
                        searchQuery = searchQuery,
                        onSearchChange = { searchQuery = it },
                        selectedCategory = selectedCategory,
                        onCategoryChange = { selectedCategory = it },
                        onSelectProvider = ::selectProvider,
                        modifier = Modifier.weight(1f)
                    )

                    2 -> {
                        val provider = selectedProvider!!
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Step2SignInBody(
                                context = context,
                                container = container,
                                provider = provider,
                                fieldValues = fieldValues,
                                showAdvanced = showAdvancedFields,
                                onToggleAdvanced = { showAdvancedFields = !showAdvancedFields },
                                oauthWaiting = oauthWaiting,
                                oauthAuthorizeUrl = oauthAuthorizeUrl,
                                oauthTokenJson = oauthTokenJson,
                                onStartOAuth = { startOAuthFlow(provider) },
                                onOpenCookieBrowser = { showCookieWebView = true }
                            )

                            errorMessage?.let { ErrorBanner(it) }

                            Button(
                                onClick = {
                                    if (validateStep2(provider)) {
                                        step = 3
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.primary,
                                    contentColor = Color(0xFF031408)
                                )
                            ) {
                                Text("Continue to Mount Options", fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }

                    3 -> {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            OutlinedTextField(
                                value = driveName,
                                onValueChange = { driveName = it },
                                label = { Text("Drive display name") },
                                placeholder = { Text("Work Drive, TeraBox 1 TB, Media Vault…") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = mountTag,
                                onValueChange = { mountTag = it.uppercase().take(2) },
                                label = { Text("Drive letter / tag") },
                                supportingText = {
                                    Text("Shown in Main File Manager as '${driveName.ifBlank { "Drive" }} (${mountTag.ifBlank { "G" }}:)'")
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = palette.card,
                                border = BorderStroke(1.dp, palette.border)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Turbo VFS Cache Ceiling", fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "${cacheSliderGb.roundToInt()} GB",
                                            color = palette.secondary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Slider(
                                        value = cacheSliderGb,
                                        onValueChange = { cacheSliderGb = it },
                                        valueRange = 1f..64f
                                    )
                                    Text(
                                        "4x parallel chunk downloader + 24h in-RAM folder cache for instant browsing.",
                                        fontSize = 11.5.sp,
                                        color = palette.textMuted
                                    )
                                }
                            }

                            ToggleCardRow(
                                title = "Mount immediately in Main File Manager",
                                subtitle = "Appears instantly in Android's Files app & auto-wakes on tap",
                                checked = mountImmediately,
                                onCheckedChange = { mountImmediately = it }
                            )

                            ToggleCardRow(
                                title = "Auto-mount on launch & boot",
                                subtitle = "Keeps this cloud drive ready automatically",
                                checked = mountOnLaunch,
                                onCheckedChange = { mountOnLaunch = it }
                            )

                            ToggleCardRow(
                                title = "Read-only protection",
                                subtitle = "Prevents apps from modifying or deleting cloud files",
                                checked = readOnly,
                                onCheckedChange = { readOnly = it }
                            )

                            OutlinedTextField(
                                value = extraFlags,
                                onValueChange = { extraFlags = it },
                                label = { Text("Extra engine flags (optional)") },
                                placeholder = { Text("--drive-chunk-size 64M") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            errorMessage?.let { ErrorBanner(it) }

                            Button(
                                onClick = { submitCreateDriveInstant() },
                                enabled = !submitting,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.primary,
                                    contentColor = Color(0xFF031408)
                                )
                            ) {
                                Icon(Icons.Rounded.Bolt, null, modifier = Modifier.size(19.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Instant Mount in File Manager", fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Step1ProviderCatalog(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    selectedCategory: String,
    onCategoryChange: (String) -> Unit,
    onSelectProvider: (CloudProviderSpec) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalFreeStoragePalette.current
    val categories = remember { listOf("All") + ProviderCatalog.categories }

    val filtered = remember(searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        ProviderCatalog.providers.filter { p ->
            val catOk = selectedCategory == "All" || p.category == selectedCategory
            val qOk = q.isEmpty() ||
                p.name.lowercase().contains(q) ||
                p.blurb.lowercase().contains(q) ||
                p.rcloneType.lowercase().contains(q)
            catOk && qOk
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            placeholder = { Text("Search 33 connectors (Google Drive, TeraBox, OneDrive, S3…)") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { onCategoryChange(cat) },
                    label = { Text(cat, fontSize = 12.5.sp) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(filtered, key = { it.id }) { provider ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onSelectProvider(provider) },
                    shape = RoundedCornerShape(18.dp),
                    color = palette.card,
                    border = BorderStroke(1.dp, palette.border)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        ProviderBrandIcon(
                            providerId = provider.id,
                            size = 48.dp
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = provider.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.5.sp,
                                    color = palette.textPrimary
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = palette.cardHighlight
                                ) {
                                    Text(
                                        text = when (provider.auth) {
                                            AuthMode.OAUTH -> "1-Tap OAuth"
                                            AuthMode.COOKIE -> "Browser Login"
                                            AuthMode.FOLDER -> "Local"
                                            AuthMode.FORM -> "Keys / Login"
                                        },
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.secondary,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = provider.blurb,
                                fontSize = 12.5.sp,
                                color = palette.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Step2SignInBody(
    context: Context,
    container: AppContainer,
    provider: CloudProviderSpec,
    fieldValues: MutableMap<String, String>,
    showAdvanced: Boolean,
    onToggleAdvanced: () -> Unit,
    oauthWaiting: Boolean,
    oauthAuthorizeUrl: String?,
    oauthTokenJson: String?,
    onStartOAuth: () -> Unit,
    onOpenCookieBrowser: () -> Unit
) {
    val palette = LocalFreeStoragePalette.current

    if (provider.auth == AuthMode.OAUTH) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = palette.card,
            border = BorderStroke(1.dp, palette.borderStrong)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Official ${provider.name} Sign-In",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.5.sp,
                    color = palette.textPrimary
                )
                Text(
                    text = "Opens ${provider.name}'s official account chooser in your browser — connect unlimited accounts side by side.",
                    fontSize = 12.5.sp,
                    color = palette.textSecondary
                )

                if (!oauthTokenJson.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = palette.success)
                        Text(
                            "Authorized! Ready to mount.",
                            color = palette.success,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Button(
                    onClick = onStartOAuth,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primary,
                        contentColor = Color(0xFF031408)
                    )
                ) {
                    Icon(Icons.Rounded.OpenInBrowser, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (oauthTokenJson != null) "Switch / Pick Another Account" else "Sign in with ${provider.name}",
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                if (oauthWaiting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.primary)
                        Text(
                            text = "Approve in browser — FreeStorage will advance automatically!",
                            fontSize = 12.sp,
                            color = palette.secondary
                        )
                    }
                }

                if (!oauthAuthorizeUrl.isNullOrBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { FileManagerLauncher.openUrlInCustomTab(context, oauthAuthorizeUrl) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Reopen Link", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("OAuth URL", oauthAuthorizeUrl))
                                Toast.makeText(context, "Sign-in URL copied", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Copy Link", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    if (provider.auth == AuthMode.COOKIE) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = palette.card,
            border = BorderStroke(1.dp, palette.borderStrong)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${provider.name} Isolated Browser Login",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.5.sp,
                    color = palette.textPrimary
                )
                Text(
                    text = "Log into ${provider.name} inside the isolated window — FreeStorage automatically captures your '${provider.requiredCookieName ?: "ndus"}' cookie and advances immediately.",
                    fontSize = 12.5.sp,
                    color = palette.textSecondary
                )

                if (!fieldValues["cookie"].isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = palette.success)
                        Text(
                            "Session cookie captured!",
                            color = palette.success,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Button(
                    onClick = onOpenCookieBrowser,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primary,
                        contentColor = Color(0xFF031408)
                    )
                ) {
                    Icon(Icons.Rounded.Cookie, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign in to ${provider.name}", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }

    if (provider.auth == AuthMode.FOLDER) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = palette.card,
            border = BorderStroke(1.dp, palette.border)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Quick Folder Presets", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                val presets = listOf(
                    "App Private Vault" to File(container.store.vaultsDir, "PersonalVault").absolutePath,
                    "Downloads" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath,
                    "Documents" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS).absolutePath
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.forEach { (label, path) ->
                        OutlinedButton(
                            onClick = { fieldValues["_local_root"] = path },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.Folder, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(label, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    val basicFields = provider.fields.filter { !it.advanced }
    val advancedFields = provider.fields.filter { it.advanced }

    basicFields.forEach { field ->
        DynamicProviderFieldInput(
            field = field,
            value = fieldValues[field.key].orEmpty(),
            onValueChange = { fieldValues[field.key] = it }
        )
    }

    if (advancedFields.isNotEmpty()) {
        TextButton(onClick = onToggleAdvanced) {
            Text(
                if (showAdvanced) "Hide advanced options (${advancedFields.size})"
                else "Show advanced options (${advancedFields.size})"
            )
        }
        if (showAdvanced) {
            advancedFields.forEach { field ->
                DynamicProviderFieldInput(
                    field = field,
                    value = fieldValues[field.key].orEmpty(),
                    onValueChange = { fieldValues[field.key] = it }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DynamicProviderFieldInput(
    field: ProviderField,
    value: String,
    onValueChange: (String) -> Unit
) {
    val palette = LocalFreeStoragePalette.current
    var passwordVisible by remember { mutableStateOf(false) }

    when (field.type) {
        FieldType.CHECKBOX -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.card)
                    .clickable {
                        val next = !value.equals("true", ignoreCase = true)
                        onValueChange(next.toString())
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = value.equals("true", ignoreCase = true),
                    onCheckedChange = { onValueChange(it.toString()) }
                )
                Spacer(Modifier.width(8.dp))
                Text(field.label, color = palette.textPrimary, fontSize = 14.sp)
            }
        }

        FieldType.SELECT -> {
            var expanded by remember { mutableStateOf(false) }
            val currentLabel = field.options.firstOrNull { it.first == value }?.second
                ?: value.ifBlank { field.defaultValue }

            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = !expanded }
            ) {
                OutlinedTextField(
                    value = currentLabel,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(field.label) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    field.options.forEach { (optKey, optLabel) ->
                        DropdownMenuItem(
                            text = { Text(optLabel) },
                            onClick = {
                                onValueChange(optKey)
                                expanded = false
                            }
                        )
                    }
                }
            }
        }

        else -> {
            val isSecret = field.type == FieldType.PASSWORD || field.secret
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                label = {
                    Text(if (field.required) "${field.label} *" else field.label)
                },
                placeholder = if (field.placeholder.isNotBlank()) {
                    { Text(field.placeholder) }
                } else null,
                supportingText = if (field.help.isNotBlank()) {
                    { Text(field.help) }
                } else null,
                singleLine = true,
                visualTransformation = if (isSecret && !passwordVisible) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = when {
                        field.type == FieldType.NUMBER -> KeyboardType.Number
                        isSecret -> KeyboardType.Password
                        else -> KeyboardType.Text
                    }
                ),
                trailingIcon = if (isSecret) {
                    {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle secret visibility"
                            )
                        }
                    }
                } else null,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ToggleCardRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalFreeStoragePalette.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.card,
        border = BorderStroke(1.dp, palette.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = palette.textPrimary)
                Text(subtitle, fontSize = 12.sp, color = palette.textSecondary)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun ErrorBanner(text: String) {
    val palette = LocalFreeStoragePalette.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = palette.danger.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.4f))
    ) {
        Text(
            text = text,
            color = palette.danger,
            fontSize = 13.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        )
    }
}
