package io.analoggeek.freestorage.ui.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.analoggeek.freestorage.BuildConfig
import io.analoggeek.freestorage.R
import io.analoggeek.freestorage.model.Formatters
import io.analoggeek.freestorage.model.ReleaseUpdateInfo
import io.analoggeek.freestorage.model.UpdateUiState
import io.analoggeek.freestorage.saf.FileManagerLauncher
import io.analoggeek.freestorage.ui.theme.LocalFreeStoragePalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateSheet(
    state: UpdateUiState,
    onCheckNow: () -> Unit,
    onDownloadAndInstall: (ReleaseUpdateInfo) -> Unit,
    onInstallReadyApk: (String) -> Unit,
    onCancelDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalFreeStoragePalette.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val deviceAbi = Build.SUPPORTED_ABIS?.firstOrNull() ?: "arm64-v8a"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.bgElevated,
        contentColor = palette.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF040906))
                        .border(1.dp, palette.primary.copy(alpha = 0.55f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.app_logo),
                        contentDescription = "FreeStorage Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(44.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Direct OTA App Updater",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Installed: v${BuildConfig.VERSION_NAME} · ABI: $deviceAbi",
                        fontSize = 12.5.sp,
                        color = palette.textSecondary
                    )
                }
            }

            when (state) {
                is UpdateUiState.Idle, is UpdateUiState.Checking -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.card,
                        border = BorderStroke(1.dp, palette.border)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(26.dp),
                                strokeWidth = 2.6.dp,
                                color = palette.primary
                            )
                            Column {
                                Text(
                                    text = "Checking GitHub Releases…",
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary
                                )
                                Text(
                                    text = "Querying ${BuildConfig.GITHUB_REPO} for signed APK packages",
                                    fontSize = 12.sp,
                                    color = palette.textSecondary
                                )
                            }
                        }
                    }
                }

                is UpdateUiState.Available -> {
                    ReleaseDetailsCard(info = state.info, highlightNew = true)
                    Button(
                        onClick = { onDownloadAndInstall(state.info) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primary,
                            contentColor = Color(0xFF031408)
                        )
                    ) {
                        Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Update Now to v${state.info.latestVersion} (${Formatters.bytes(state.info.apkSizeBytes)})",
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                is UpdateUiState.UpToDate -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.success.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, palette.success.copy(alpha = 0.36f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = palette.success
                            )
                            Column {
                                Text(
                                    text = "FreeStorage is up to date!",
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary
                                )
                                Text(
                                    text = "Running latest Turbo build (v${BuildConfig.VERSION_NAME}).",
                                    fontSize = 12.5.sp,
                                    color = palette.textSecondary
                                )
                            }
                        }
                    }

                    state.info?.let { latest ->
                        ReleaseDetailsCard(info = latest, highlightNew = false)
                        OutlinedButton(
                            onClick = { onDownloadAndInstall(latest) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, palette.borderStrong)
                        ) {
                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Download & Reinstall Latest APK (${latest.apkName})")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCheckNow,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(13.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Check Again")
                        }
                        OutlinedButton(
                            onClick = {
                                FileManagerLauncher.openUrlInCustomTab(
                                    context,
                                    "https://github.com/${BuildConfig.GITHUB_REPO}/releases"
                                )
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(13.dp)
                        ) {
                            Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Releases Page")
                        }
                    }
                }

                is UpdateUiState.Downloading -> {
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Downloading ${state.info.apkName}",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.5.sp,
                                    color = palette.textPrimary
                                )
                                Text(
                                    text = "${state.progressPercent}%",
                                    fontWeight = FontWeight.Bold,
                                    color = palette.secondary
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (state.progressPercent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = palette.primary,
                                trackColor = palette.border
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${Formatters.bytes(state.downloadedBytes)} / ${Formatters.bytes(state.totalBytes)}",
                                    fontSize = 12.sp,
                                    color = palette.textSecondary
                                )
                                Text(
                                    text = Formatters.speed(state.speedBps),
                                    fontSize = 12.sp,
                                    color = palette.secondary
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onCancelDownload,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(13.dp)
                    ) {
                        Text("Cancel Download")
                    }
                }

                is UpdateUiState.ReadyToInstall -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.success.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, palette.success.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Verified, null, tint = palette.success)
                                Text(
                                    text = if (state.verifiedSha256) {
                                        "APK Downloaded & SHA-256 Verified"
                                    } else {
                                        "APK Downloaded & Ready to Install"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary
                                )
                            }
                            Text(
                                text = "If Android asked to allow installs from FreeStorage, tap Install Now below to finish updating.",
                                fontSize = 12.5.sp,
                                color = palette.textSecondary
                            )
                        }
                    }

                    Button(
                        onClick = { onInstallReadyApk(state.apkPath) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.success,
                            contentColor = Color(0xFF04130D)
                        )
                    ) {
                        Text("Install Update Now", fontWeight = FontWeight.ExtraBold)
                    }
                }

                is UpdateUiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.danger.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.38f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, null, tint = palette.danger)
                            Text(
                                text = state.message,
                                fontSize = 13.sp,
                                color = palette.danger
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onCheckNow,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(13.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.primary,
                                contentColor = Color(0xFF031408)
                            )
                        ) {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                FileManagerLauncher.openUrlInCustomTab(
                                    context,
                                    "https://github.com/${BuildConfig.GITHUB_REPO}/releases/latest"
                                )
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(13.dp)
                        ) {
                            Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open GitHub")
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ReleaseDetailsCard(info: ReleaseUpdateInfo, highlightNew: Boolean) {
    val palette = LocalFreeStoragePalette.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.card,
        border = BorderStroke(
            1.dp,
            if (highlightNew) palette.primary.copy(alpha = 0.5f) else palette.border
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = info.title,
                fontWeight = FontWeight.Bold,
                fontSize = 15.5.sp,
                color = palette.textPrimary
            )
            Text(
                text = "Package: ${info.apkName} · ${Formatters.bytes(info.apkSizeBytes)}",
                fontSize = 12.sp,
                color = palette.secondary
            )
            if (info.releaseNotes.isNotBlank()) {
                Text(
                    text = info.releaseNotes.take(900),
                    fontSize = 12.5.sp,
                    color = palette.textSecondary,
                    lineHeight = 18.sp
                )
            }
        }
    }
}
