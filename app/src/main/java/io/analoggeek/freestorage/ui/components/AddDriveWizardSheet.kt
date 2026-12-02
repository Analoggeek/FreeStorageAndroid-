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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import io.analoggeek.freestorage.ui.theme.LocalFreeStoragePalette
import kotlinx.coroutines.Dispatchers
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

    // OAuth & Cookie state
    var oauthHandle by remember { mutableStateOf<OAuthSessionHandle?>(null) }
    var oauthAuthorizeUrl by remember { mutableStateOf<String?>(null) }
    var oauthTokenJson by remember { mutableStateOf<String?>(null) }
    var oauthWaiting by remember { mutableStateOf(false) }
    var showCookieWebView by remember { mutableStateOf(false) }

    // Step 3 options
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
    var canSkipProbe by remember { mutableStateOf(false) }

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
        canSkipProbe = false
        step = 2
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
            errorMessage = "Complete browser sign-in first (or paste OAuth token)."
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

    fun submitCreateDrive(forceSkipProbe: Boolean = false) {
        val provider = selectedProvider ?: return
        val cleanTag = mountTag.trim().uppercase().replace(":", "").take(2).ifBlank { "F" }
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

                val probe = container.engine.probe(remoteName, timeoutSeconds = 35)
                if (!probe.ok && !forceSkipProbe) {
                    container.engine.deleteRemote(remoteName)
                    canSkipProbe = true
                    errorMessage = probe.error ?: "Provider refused connection."
                    submitting = false
                    return@launch
                }

                val userIdentity = runCatching { container.engine.userInfo(remoteName) }.getOrNull()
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
                    connected = probe.ok,
                    user = userIdentity
                )

                container.store.addDrive(newDrive)
                container.store.log("drive", "Added '${newDrive.name}' (${provider.name})")

                if (mountImmediately) {
                    container.mounts.mount(newDrive.id)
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
                Toast.makeText(context, "${p.name} session cookie captured!", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showCookieWebView = false }
        )
    }

    Dialog(
        onDismissRequest = {
            if (!submitting) onDismiss()
        },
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
                    verticalAlignment = Alignment.CenterVertically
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
                        Spacer(Modifier.width(8.dp))
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (step) {
                                1 -> "Add Cloud Drive"
                                2 -> "Sign in · ${selectedProvider?.name.orEmpty()}"
                                else -> "Mount Options · ${selectedProvider?.name.orEmpty()}"
                            },
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "Step $step of 3 · Direct Android SAF Mount",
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
                    listOf(1 to "1. Provider", 2 to "2. Sign in", 3 to "3. Mount").forEach { (num, label) ->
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
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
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
                                    contentColor = Color.White
                                )
                            ) {
                                Text("Continue to Mount Options", fontWeight = FontWeight.Bold)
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
                                label = { Text("Drive tag / letter") },
                                supportingText = {
                                    Text("Shown in Android File Manager as '${driveName.ifBlank { "Drive" }} (${mountTag.ifBlank { "G" }}:)'")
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
                                        Text("VFS Cache Ceiling", fontWeight = FontWeight.SemiBold)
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
                                        "Stages active reads & writes locally for instant seeking in File Manager.",
                                        fontSize = 11.5.sp,
                                        color = palette.textMuted
                                    )
                                }
                            }

                            ToggleCardRow(
                                title = "Mount immediately in Android File Manager",
                                subtitle = "Appears right away in your phone's Files app sidebar",
                                checked = mountImmediately,
                                onCheckedChange = { mountImmediately = it }
                            )

                            ToggleCardRow(
                                title = "Auto-mount when FreeStorage starts",
                                subtitle = "Reconnects automatically on launch & boot",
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
                                placeholder = { Text("--dir-cache-time 5m") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = note,
                                onValueChange = { note = it },
                                label = { Text("Note (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            errorMessage?.let { ErrorBanner(it) }

                            Button(
                                onClick = { submitCreateDrive(forceSkipProbe = false) },
                                enabled = !submitting,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.primary,
                                    contentColor = Color.White
                                )
                            ) {
                                if (submitting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Verifying & Mounting…", fontWeight = FontWeight.Bold)
                                } else {
                                    Text("Connect & Mount Drive", fontWeight = FontWeight.Bold)
                                }
                            }

                            if (canSkipProbe && !submitting) {
                                OutlinedButton(
                                    onClick = { submitCreateDrive(forceSkipProbe = true) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("Save Drive Anyway (Skip Connectivity Check)")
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
            placeholder = { Text("Search 33 providers (Google Drive, TeraBox, S3, WebDAV…)") },
            singleLine = true,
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
                val color = Color(provider.colorHex)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSelectProvider(provider) },
                    shape = RoundedCornerShape(16.dp),
                    color = palette.card,
                    border = BorderStroke(1.dp, palette.border)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(color.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = provider.badgeCode,
                                color = color,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = provider.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = palette.textPrimary
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = palette.cardHighlight
                                ) {
                                    Text(
                                        text = when (provider.auth) {
                                            AuthMode.OAUTH -> "OAuth"
                                            AuthMode.COOKIE -> "Cookie Sign-In"
                                            AuthMode.FOLDER -> "Folder"
                                            AuthMode.FORM -> "Keys / Login"
                                        },
                                        fontSize = 10.5.sp,
                                        color = palette.secondary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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

    // OAuth card
    if (provider.auth == AuthMode.OAUTH) {
        Surface(
            shape = RoundedCornerShape(16.dp),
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
                    text = "Browser OAuth Sign-In",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.5.sp,
                    color = palette.textPrimary
                )
                Text(
                    text = "Opens ${provider.name}'s official consent screen in your browser so you can pick any account — add as many accounts as you want.",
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
                            "Authorized! Token captured securely.",
                            color = palette.success,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Button(
                    onClick = onStartOAuth,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.OpenInBrowser, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (oauthTokenJson != null) "Sign in with a Different Account"
                        else "Open ${provider.name} Sign-In"
                    )
                }

                if (oauthWaiting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Waiting for browser approval… Return here once approved.",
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

    // Cookie sign-in card (TeraBox)
    if (provider.auth == AuthMode.COOKIE) {
        Surface(
            shape = RoundedCornerShape(16.dp),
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
                    text = "${provider.name} Isolated Browser Sign-In",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.5.sp,
                    color = palette.textPrimary
                )
                Text(
                    text = "Opens a fresh isolated sign-in window. Log into ${provider.name} normally — FreeStorage captures the session cookie ('${provider.requiredCookieName ?: "ndus"}') automatically and wipes the temporary browser.",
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
                            "Session cookie ready!",
                            color = palette.success,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Button(
                    onClick = onOpenCookieBrowser,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Cookie, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign in with ${provider.name} Browser")
                }
            }
        }
    }

    // Local folder presets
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
