package io.analoggeek.freestorage.ui.components

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import io.analoggeek.freestorage.AppContainer
import io.analoggeek.freestorage.model.CloudFileEntry
import io.analoggeek.freestorage.model.DriveConfig
import io.analoggeek.freestorage.model.Formatters
import io.analoggeek.freestorage.saf.FileManagerLauncher
import io.analoggeek.freestorage.saf.FreeStorageDocumentsProvider
import io.analoggeek.freestorage.ui.theme.LocalFreeStoragePalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

@Composable
fun DriveExplorerDialog(
    container: AppContainer,
    drive: DriveConfig,
    onDismiss: () -> Unit
) {
    val palette = LocalFreeStoragePalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentPath by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<CloudFileEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var busyLabel by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showMkdirDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }

    fun loadDir(path: String) {
        loading = true
        errorText = null
        scope.launch {
            val ports = container.mounts.activeRuntimePorts(drive.id)
            if (ports == null) {
                withContext(Dispatchers.Main) {
                    loading = false
                    errorText = "Drive is not currently mounted."
                }
                return@launch
            }
            val fetched = withContext(Dispatchers.IO) {
                container.engine.listRemoteDirBlocking(
                    rcPort = ports.first,
                    remoteSpec = "${drive.remoteName}:",
                    relativePath = path,
                    recurse = false
                )
            }
            withContext(Dispatchers.Main) {
                loading = false
                if (fetched == null) {
                    errorText = "Could not load folder '$path'."
                } else {
                    entries = fetched.sortedWith(compareByDescending<CloudFileEntry> { it.isDir }.thenBy { it.name.lowercase() })
                }
            }
        }
    }

    LaunchedEffect(currentPath) {
        loadDir(currentPath)
    }

    val uploadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { pickedUri: Uri? ->
        if (pickedUri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ports = container.mounts.activeRuntimePorts(drive.id) ?: return@launch
            busyLabel = "Uploading file…"
            try {
                withContext(Dispatchers.IO) {
                    var fileName = "upload_${System.currentTimeMillis()}"
                    context.contentResolver.query(pickedUri, null, null, null, null)?.use { cursor ->
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && cursor.moveToFirst()) {
                            fileName = cursor.getString(idx) ?: fileName
                        }
                    }
                    val tmp = File(container.store.safStageDir, "up_${System.nanoTime()}_$fileName")
                    context.contentResolver.openInputStream(pickedUri)?.use { input ->
                        FileOutputStream(tmp).use { out -> input.copyTo(out) }
                    }
                    val targetRel = if (currentPath.isEmpty()) fileName else "$currentPath/$fileName"
                    val encoded = targetRel.split('/').filter { it.isNotEmpty() }.joinToString("/") { Uri.encode(it) }
                    val req = Request.Builder()
                        .url("http://127.0.0.1:${ports.second}/$encoded")
                        .header("Authorization", container.mounts.davAuthHeader)
                        .put(tmp.asRequestBody("application/octet-stream".toMediaType()))
                        .build()
                    container.engine.httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) throw IllegalStateException("Upload failed (HTTP ${resp.code})")
                    }
                    tmp.delete()
                    FreeStorageDocumentsProvider.notifyRootsChanged(context)
                }
                busyLabel = null
                loadDir(currentPath)
                Toast.makeText(context, "Uploaded to ${drive.name}", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                busyLabel = null
                Toast.makeText(context, "Upload error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    if (showMkdirDialog) {
        AlertDialog(
            onDismissRequest = { showMkdirDialog = false },
            title = { Text("New Folder") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Folder name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val clean = newFolderName.trim().replace('/', '_')
                        if (clean.isNotEmpty()) {
                            showMkdirDialog = false
                            newFolderName = ""
                            scope.launch {
                                val ports = container.mounts.activeRuntimePorts(drive.id) ?: return@launch
                                busyLabel = "Creating folder…"
                                val rel = if (currentPath.isEmpty()) clean else "$currentPath/$clean"
                                withContext(Dispatchers.IO) {
                                    container.engine.rcLongBlocking(
                                        ports.first,
                                        "operations/mkdir",
                                        JSONObject().put("fs", "${drive.remoteName}:").put("remote", rel)
                                    )
                                }
                                busyLabel = null
                                loadDir(currentPath)
                            }
                        }
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showMkdirDialog = false }) { Text("Cancel") }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.bgElevated)
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (currentPath.isEmpty()) {
                                onDismiss()
                            } else {
                                val slash = currentPath.lastIndexOf('/')
                                currentPath = if (slash < 0) "" else currentPath.substring(0, slash)
                            }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = palette.textPrimary)
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${drive.name} (${drive.mountTag}:)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (currentPath.isEmpty()) "/ (Root)" else "/$currentPath",
                            fontSize = 12.sp,
                            color = palette.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(onClick = { loadDir(currentPath) }) {
                        Icon(Icons.Rounded.Refresh, "Refresh", tint = palette.textSecondary)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, "Close", tint = palette.textPrimary)
                    }
                }

                // Action toolbar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.bgElevated)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            FileManagerLauncher.openMountedDriveInFileManager(context, drive.id)
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("System Files", fontSize = 12.sp)
                    }

                    if (!drive.readOnly) {
                        OutlinedButton(
                            onClick = { showMkdirDialog = true },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.CreateNewFolder, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Folder", fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = { uploadLauncher.launch("*/*") },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.UploadFile, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Upload", fontSize = 12.sp)
                        }
                    }
                }

                if (busyLabel != null) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = palette.primary)
                    Text(
                        text = busyLabel!!,
                        fontSize = 12.sp,
                        color = palette.secondary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                when {
                    loading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = palette.primary)
                        }
                    }

                    errorText != null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(errorText!!, color = palette.danger)
                        }
                    }

                    entries.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("This folder is empty.", color = palette.textMuted)
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(entries, key = { it.path + it.name }) { item ->
                                val itemRel = if (currentPath.isEmpty()) item.name else "$currentPath/${item.name}"
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            if (item.isDir) {
                                                currentPath = itemRel
                                            } else {
                                                scope.launch {
                                                    val ports = container.mounts.activeRuntimePorts(drive.id)
                                                        ?: return@launch
                                                    busyLabel = "Opening ${item.name}…"
                                                    try {
                                                        val outFile = withContext(Dispatchers.IO) {
                                                            val expDir = File(context.cacheDir, "exports").apply { mkdirs() }
                                                            val dst = File(expDir, item.name)
                                                            val encoded = itemRel.split('/').filter { it.isNotEmpty() }
                                                                .joinToString("/") { Uri.encode(it) }
                                                            val req = Request.Builder()
                                                                .url("http://127.0.0.1:${ports.second}/$encoded")
                                                                .header("Authorization", container.mounts.davAuthHeader)
                                                                .get()
                                                                .build()
                                                            container.engine.httpClient.newCall(req).execute().use { resp ->
                                                                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                                                                FileOutputStream(dst).use { out ->
                                                                    resp.body?.byteStream()?.copyTo(out)
                                                                }
                                                            }
                                                            dst
                                                        }
                                                        busyLabel = null
                                                        val uri = FileProvider.getUriForFile(
                                                            context,
                                                            "${context.packageName}.fileprovider",
                                                            outFile
                                                        )
                                                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                                            setDataAndType(uri, item.mimeType.ifBlank { "*/*" })
                                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                        }
                                                        context.startActivity(Intent.createChooser(viewIntent, item.name))
                                                    } catch (e: Exception) {
                                                        busyLabel = null
                                                        Toast.makeText(context, "Could not open file: ${e.message}", Toast.LENGTH_LONG).show()
                                                    }
                                                }
                                            }
                                        },
                                    shape = RoundedCornerShape(14.dp),
                                    color = palette.card,
                                    border = BorderStroke(1.dp, palette.border)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (item.isDir) Icons.Rounded.Folder else Icons.AutoMirrored.Rounded.InsertDriveFile,
                                            contentDescription = null,
                                            tint = if (item.isDir) palette.secondary else palette.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.name,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 14.sp,
                                                color = palette.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (item.isDir) "Folder" else Formatters.bytes(item.size),
                                                fontSize = 12.sp,
                                                color = palette.textMuted
                                            )
                                        }
                                        if (!drive.readOnly) {
                                            IconButton(
                                                onClick = {
                                                    scope.launch {
                                                        val ports = container.mounts.activeRuntimePorts(drive.id)
                                                            ?: return@launch
                                                        busyLabel = "Deleting ${item.name}…"
                                                        withContext(Dispatchers.IO) {
                                                            val encoded = itemRel.split('/').filter { it.isNotEmpty() }
                                                                .joinToString("/") { Uri.encode(it) }
                                                            val req = Request.Builder()
                                                                .url("http://127.0.0.1:${ports.second}/$encoded")
                                                                .header("Authorization", container.mounts.davAuthHeader)
                                                                .delete()
                                                                .build()
                                                            runCatching {
                                                                container.engine.httpClient.newCall(req).execute().close()
                                                            }
                                                        }
                                                        busyLabel = null
                                                        loadDir(currentPath)
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Delete",
                                                    tint = palette.danger,
                                                    modifier = Modifier.size(20.dp)
                                                )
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
    }
}
