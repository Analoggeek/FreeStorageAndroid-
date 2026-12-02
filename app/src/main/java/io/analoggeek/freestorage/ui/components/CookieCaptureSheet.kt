package io.analoggeek.freestorage.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.analoggeek.freestorage.ui.theme.LocalFreeStoragePalette
import kotlinx.coroutines.delay

/**
 * Isolated WebView cookie-capture modal for providers like TeraBox (1 TB).
 *
 * Mirrors FreeDrive's throw-away browser profile behaviour on Android:
 * wipes cookies & WebStorage before opening so you can sign into multiple TeraBox
 * accounts independently, watches for the required session cookie (`ndus`), captures
 * the cookie header automatically, and wipes the WebView session immediately after.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CookieCaptureDialog(
    providerName: String,
    loginUrl: String,
    requiredCookie: String,
    onCaptured: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalFreeStoragePalette.current
    var currentUrl by remember { mutableStateOf(loginUrl) }
    var loading by remember { mutableStateOf(true) }
    var initialized by remember { mutableStateOf(false) }

    val candidateUrls = remember(loginUrl) {
        listOf(
            loginUrl,
            "https://www.terabox.com",
            "https://www.1024terabox.com",
            "https://www.terabox.app",
            "https://terabox.com"
        ).distinct()
    }

    LaunchedEffect(Unit) {
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.removeAllCookies {
            cm.flush()
            WebStorage.getInstance().deleteAllData()
            initialized = true
        }
    }

    LaunchedEffect(initialized) {
        if (!initialized) return@LaunchedEffect
        val cm = CookieManager.getInstance()
        while (true) {
            delay(1100L)
            for (u in candidateUrls + currentUrl) {
                val rawCookie = runCatching { cm.getCookie(u) }.getOrNull().orEmpty()
                if (rawCookie.isNotBlank() &&
                    (requiredCookie.isBlank() || rawCookie.contains("$requiredCookie="))
                ) {
                    // Clean up temporary session data after capturing
                    cm.removeAllCookies(null)
                    cm.flush()
                    WebStorage.getInstance().deleteAllData()
                    onCaptured(rawCookie.trim())
                    return@LaunchedEffect
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                CookieManager.getInstance().removeAllCookies(null)
                WebStorage.getInstance().deleteAllData()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = palette.bg
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.bgElevated)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = palette.success,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sign in to $providerName",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Isolated session · Auto-closes once '$requiredCookie' cookie appears",
                            fontSize = 11.5.sp,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = palette.textPrimary
                        )
                    }
                }

                if (loading) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = palette.primary
                    )
                }

                if (!initialized) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = palette.primary)
                    }
                } else {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.databaseEnabled = true
                                settings.userAgentString =
                                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        loading = true
                                        if (!url.isNullOrBlank()) currentUrl = url
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        loading = false
                                        if (!url.isNullOrBlank()) currentUrl = url
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean = false
                                }
                                loadUrl(loginUrl)
                            }
                        }
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.bgElevated)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "Your password stays on $providerName's page — FreeStorage only captures the session cookie and wipes this temporary browser afterward.",
                        fontSize = 11.5.sp,
                        color = palette.textMuted
                    )
                }
            }
        }
    }
}
