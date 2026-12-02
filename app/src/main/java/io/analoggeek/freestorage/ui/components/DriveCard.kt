package io.analoggeek.freestorage.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.analoggeek.freestorage.model.DriveConfig
import io.analoggeek.freestorage.model.Formatters
import io.analoggeek.freestorage.model.MountRuntimeSnapshot
import io.analoggeek.freestorage.model.MountState
import io.analoggeek.freestorage.model.ProviderCatalog
import io.analoggeek.freestorage.ui.theme.LocalFreeStoragePalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriveCard(
    drive: DriveConfig,
    runtime: MountRuntimeSnapshot,
    onMountToggle: () -> Unit,
    onOpenInFileManager: () -> Unit,
    onBrowseInApp: () -> Unit,
    onTestConnection: () -> Unit,
    onRefreshInfo: () -> Unit,
    onClearCache: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalFreeStoragePalette.current
    val provider = ProviderCatalog.find(drive.providerId)
    val badgeColor = Color(provider?.colorHex ?: 0xFF7C5CFF)
    var menuOpen by remember { mutableStateOf(false) }

    val isMounted = runtime.state == MountState.MOUNTED
    val isBusy = runtime.state == MountState.STARTING || runtime.state == MountState.STOPPING

    val statusColor = when (runtime.state) {
        MountState.MOUNTED -> palette.success
        MountState.STARTING, MountState.STOPPING -> palette.secondary
        MountState.ERROR -> palette.danger
        MountState.IDLE -> palette.textMuted
    }

    val statusLabel = when (runtime.state) {
        MountState.MOUNTED -> "Mounted in File Manager · ${Formatters.durationSince(runtime.mountedSince)}"
        MountState.STARTING -> "Mounting SAF & VFS…"
        MountState.STOPPING -> "Flushing & unmounting…"
        MountState.ERROR -> "Mount error"
        MountState.IDLE -> "Offline"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = palette.card,
        border = BorderStroke(
            width = 1.dp,
            color = if (isMounted) palette.primary.copy(alpha = 0.42f) else palette.border
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(badgeColor.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = provider?.badgeCode ?: "FS",
                        color = badgeColor,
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
                            text = drive.name,
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = palette.cardHighlight,
                            border = BorderStroke(1.dp, palette.borderStrong)
                        ) {
                            Text(
                                text = "SAF · ${drive.mountTag}:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.secondary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Text(
                        text = buildString {
                            append(provider?.name ?: drive.rcloneType)
                            drive.user?.displayLabel?.let { append(" · $it") }
                            if (drive.readOnly) append(" · Read-only")
                        },
                        fontSize = 12.5.sp,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Drive actions",
                            tint = palette.textSecondary
                        )
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Test connection") },
                            leadingIcon = { Icon(Icons.Rounded.VerifiedUser, null) },
                            onClick = {
                                menuOpen = false
                                onTestConnection()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Refresh account & quota") },
                            leadingIcon = { Icon(Icons.Rounded.Refresh, null) },
                            onClick = {
                                menuOpen = false
                                onRefreshInfo()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Clear VFS cache") },
                            leadingIcon = { Icon(Icons.Rounded.CleaningServices, null) },
                            onClick = {
                                menuOpen = false
                                onClearCache()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Move card up") },
                            leadingIcon = { Icon(Icons.Rounded.ArrowUpward, null) },
                            onClick = {
                                menuOpen = false
                                onMoveUp()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Move card down") },
                            leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null) },
                            onClick = {
                                menuOpen = false
                                onMoveDown()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Remove drive", color = palette.danger) },
                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = palette.danger) },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            // Status + Speed Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 2.dp,
                            color = statusColor
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                    }
                    Text(
                        text = statusLabel,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = statusColor
                    )
                }

                if (isMounted) {
                    Text(
                        text = "▲ ${Formatters.speed(runtime.stats.speedBps)}",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.secondary
                    )
                }
            }

            // Error callout if failed
            if (!runtime.error.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.danger.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = runtime.error,
                        fontSize = 12.sp,
                        color = palette.danger,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            // Quota & Sparkline when mounted or quota known
            val quota = runtime.quota
            if (quota != null && (quota.totalBytes != null || quota.usedBytes != null)) {
                val total = quota.totalBytes ?: 0L
                val used = quota.usedBytes ?: 0L
                val progress = if (total > 0L) (used.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (total > 0L) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = palette.primary,
                            trackColor = palette.border
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (total > 0L) {
                                "${Formatters.bytes(used)} of ${Formatters.bytes(total)}"
                            } else {
                                "Used: ${Formatters.bytes(used)}"
                            },
                            fontSize = 11.5.sp,
                            color = palette.textMuted
                        )
                        quota.freeBytes?.let { free ->
                            Text(
                                text = "${Formatters.bytes(free)} free",
                                fontSize = 11.5.sp,
                                color = palette.textMuted
                            )
                        }
                    }
                }
            }

            if (isMounted) {
                SparklineCanvas(
                    samples = runtime.history,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp),
                    lineColor = palette.secondary
                )
            }

            // Actions
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onMountToggle,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isMounted) palette.danger.copy(alpha = 0.16f) else palette.primary,
                        contentColor = if (isMounted) palette.danger else Color.White
                    )
                ) {
                    Icon(
                        imageVector = if (isMounted) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isMounted) "Unmount" else "Mount Drive",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }

                if (isMounted) {
                    OutlinedButton(
                        onClick = onOpenInFileManager,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, palette.borderStrong)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = palette.secondary
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "File Manager",
                            color = palette.textPrimary,
                            fontSize = 13.sp
                        )
                    }

                    OutlinedButton(
                        onClick = onBrowseInApp,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, palette.borderStrong)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = palette.primary
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Browse",
                            color = palette.textPrimary,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}
