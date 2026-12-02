package io.analoggeek.freestorage.engine

import android.content.Context
import io.analoggeek.freestorage.model.AccountIdentity
import io.analoggeek.freestorage.model.CloudFileEntry
import io.analoggeek.freestorage.model.Formatters
import io.analoggeek.freestorage.model.QuotaInfo
import io.analoggeek.freestorage.store.AppStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.time.Instant
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

data class CommandResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String
)

data class ProbeResult(
    val ok: Boolean,
    val latencyMs: Long,
    val entriesCount: Int = 0,
    val error: String? = null
)

interface OAuthSessionHandle {
    fun cancel()
}

/**
 * Native Android wrapper around bundled librclone.so (rclone-extra v1.76.0).
 * Supports all 33 one-click providers + extra community backends (TeraBox, PikPak, SMB,
 * iCloud Drive, Filen, Internxt, 1fichier, Zoho, OpenDrive, Ulož.to — 74+ backends total).
 */
class RcloneEngine(
    private val context: Context,
    private val store: AppStore
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val rcFastClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(1500, TimeUnit.MILLISECONDS)
        .readTimeout(3500, TimeUnit.MILLISECONDS)
        .build()

    @Volatile
    private var cachedVersion: String? = null

    fun binaryFile(): File {
        val nativeDir = File(context.applicationInfo.nativeLibraryDir)
        return File(nativeDir, "librclone.so")
    }

    fun isEnginePresent(): Boolean {
        val bin = binaryFile()
        return bin.exists() && bin.length() > 1_000_000L
    }

    fun baseEnv(): Map<String, String> = mapOf(
        "RCLONE_CONFIG" to store.rcloneConfigFile.absolutePath,
        "TMPDIR" to context.cacheDir.absolutePath,
        "HOME" to store.dataDir.absolutePath,
        "XDG_CONFIG_HOME" to store.dataDir.absolutePath,
        "XDG_CACHE_HOME" to context.cacheDir.absolutePath
    )

    suspend fun version(): String? = withContext(Dispatchers.IO) {
        cachedVersion?.let { return@withContext it }
        if (!isEnginePresent()) return@withContext null
        val res = runCommand(listOf("version"), timeoutSeconds = 15)
        val combined = "${res.stdout}\n${res.stderr}"
        val match = Regex("""rclone\s+(v[0-9][^\s]*)""").find(combined)
        val ver = match?.groupValues?.getOrNull(1)
        cachedVersion = ver
        ver
    }

    suspend fun runCommand(
        args: List<String>,
        timeoutSeconds: Long = 35L
    ): CommandResult = withContext(Dispatchers.IO) {
        val bin = binaryFile()
        if (!bin.exists()) {
            return@withContext CommandResult(
                exitCode = -1,
                stdout = "",
                stderr = "Bundled storage engine (librclone.so) not found in ${bin.parent}."
            )
        }
        val cmd = listOf(bin.absolutePath) + args
        val pb = ProcessBuilder(cmd).apply {
            directory(store.dataDir)
            environment().putAll(baseEnv())
        }
        val process = pb.start()
        val stdoutBuilder = StringBuilder()
        val stderrBuilder = StringBuilder()

        val outThread = Thread {
            runCatching {
                BufferedReader(InputStreamReader(process.inputStream, Charsets.UTF_8)).useLines { lines ->
                    lines.forEach { stdoutBuilder.appendLine(it) }
                }
            }
        }.apply { isDaemon = true; start() }

        val errThread = Thread {
            runCatching {
                BufferedReader(InputStreamReader(process.errorStream, Charsets.UTF_8)).useLines { lines ->
                    lines.forEach { stderrBuilder.appendLine(it) }
                }
            }
        }.apply { isDaemon = true; start() }

        val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
        if (!finished) {
            process.destroyForcibly()
            return@withContext CommandResult(
                exitCode = 124,
                stdout = stdoutBuilder.toString(),
                stderr = "Operation timed out after ${timeoutSeconds}s."
            )
        }
        outThread.join(1500)
        errThread.join(1500)
        CommandResult(
            exitCode = process.exitValue(),
            stdout = stdoutBuilder.toString(),
            stderr = stderrBuilder.toString()
        )
    }

    suspend fun obscure(plainSecret: String): String = withContext(Dispatchers.IO) {
        val res = runCommand(listOf("obscure", plainSecret), timeoutSeconds = 15)
        if (res.exitCode != 0) {
            throw IllegalStateException("Could not obscure secret: ${cleanError(res.stderr)}")
        }
        res.stdout.trim()
    }

    /**
     * Creates or replaces an rclone remote in rclone.conf.
     * For local folders ("local" provider), maps via rclone's "alias" backend so
     * "fs_<id>:" points directly to the chosen directory root.
     */
    suspend fun createRemote(
        remoteName: String,
        rcloneType: String,
        params: Map<String, String>
    ) = withContext(Dispatchers.IO) {
        val actualType: String
        val actualParams: Map<String, String>
        if (rcloneType == "local") {
            val rootPath = params["_local_root"]?.trim().orEmpty()
            require(rootPath.isNotEmpty()) { "Choose a local vault or folder path first." }
            val folder = File(rootPath)
            if (!folder.exists()) {
                folder.mkdirs()
            }
            require(folder.exists() && folder.canRead()) {
                "Folder '$rootPath' does not exist or cannot be read by FreeStorage."
            }
            actualType = "alias"
            actualParams = mapOf("remote" to folder.absolutePath)
        } else {
            actualType = rcloneType
            actualParams = params.filterKeys { it != "_local_root" }
        }

        val args = mutableListOf(
            "config", "create",
            "--config", store.rcloneConfigFile.absolutePath,
            "--non-interactive",
            remoteName,
            actualType
        )
        for ((k, v) in actualParams) {
            if (v.isNotBlank()) {
                args.add("$k=$v")
            }
        }
        val res = runCommand(args, timeoutSeconds = 45)
        lockConfigFilePermissions()
        if (res.exitCode != 0) {
            throw IllegalStateException(
                classifyError(res.stderr).ifBlank { "The storage engine rejected these credentials." }
            )
        }
    }

    suspend fun deleteRemote(remoteName: String) = withContext(Dispatchers.IO) {
        runCommand(
            listOf("config", "delete", "--config", store.rcloneConfigFile.absolutePath, remoteName),
            timeoutSeconds = 15
        )
        lockConfigFilePermissions()
    }

    suspend fun probe(remoteName: String, timeoutSeconds: Long = 40L): ProbeResult = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        val res = runCommand(
            listOf(
                "lsjson",
                "$remoteName:",
                "--max-depth", "1",
                "--no-modtime",
                "--config", store.rcloneConfigFile.absolutePath
            ),
            timeoutSeconds = timeoutSeconds
        )
        val ms = System.currentTimeMillis() - started
        if (res.exitCode != 0) {
            return@withContext ProbeResult(
                ok = false,
                latencyMs = ms,
                error = classifyError(res.stderr)
            )
        }
        return@withContext try {
            val arr = JSONArray(res.stdout.ifBlank { "[]" })
            ProbeResult(ok = true, latencyMs = ms, entriesCount = arr.length())
        } catch (_: Exception) {
            ProbeResult(ok = false, latencyMs = ms, error = "Unexpected response from cloud provider.")
        }
    }

    suspend fun userInfo(remoteName: String): AccountIdentity? = withContext(Dispatchers.IO) {
        val res = runCommand(
            listOf(
                "config", "userinfo",
                "$remoteName:",
                "--json",
                "--config", store.rcloneConfigFile.absolutePath
            ),
            timeoutSeconds = 20
        )
        if (res.exitCode == 0 && res.stdout.isNotBlank()) {
            runCatching {
                val obj = JSONObject(res.stdout)
                val email = listOf("email", "Email", "user", "username", "mail")
                    .mapNotNull { key -> obj.optString(key, "").takeIf { it.isNotBlank() && it != "null" } }
                    .firstOrNull()
                val name = listOf("name", "Name", "displayName", "display_name")
                    .mapNotNull { key -> obj.optString(key, "").takeIf { it.isNotBlank() && it != "null" } }
                    .firstOrNull()
                val plan = listOf("plan", "account_type", "space_type")
                    .mapNotNull { key -> obj.optString(key, "").takeIf { it.isNotBlank() && it != "null" } }
                    .firstOrNull()
                if (email != null || name != null) {
                    return@withContext AccountIdentity(email = email, name = name, plan = plan)
                }
            }
        }
        val plain = runCommand(
            listOf(
                "config", "userinfo",
                "$remoteName:",
                "--config", store.rcloneConfigFile.absolutePath
            ),
            timeoutSeconds = 20
        )
        if (plain.exitCode != 0 || plain.stdout.isBlank()) return@withContext null
        val emailMatch = Regex("""[\w.+-]+@[\w.-]+\.[A-Za-z]{2,}""").find(plain.stdout)?.value
        var parsedName: String? = null
        plain.stdout.lineSequence().forEach { line ->
            val parts = line.split(":", limit = 2)
            if (parts.size == 2 && parts[0].trim().equals("name", ignoreCase = true)) {
                parsedName = parts[1].trim()
            }
        }
        if (emailMatch == null && parsedName == null) return@withContext null
        AccountIdentity(email = emailMatch, name = parsedName, raw = plain.stdout.trim().take(200))
    }

    suspend fun about(remoteName: String): QuotaInfo? = withContext(Dispatchers.IO) {
        val res = runCommand(
            listOf(
                "about",
                "$remoteName:",
                "--json",
                "--config", store.rcloneConfigFile.absolutePath
            ),
            timeoutSeconds = 25
        )
        if (res.exitCode != 0 || res.stdout.isBlank()) return@withContext null
        runCatching {
            val obj = JSONObject(res.stdout)
            QuotaInfo(
                totalBytes = if (obj.has("total") && !obj.isNull("total")) obj.optLong("total") else null,
                usedBytes = if (obj.has("used") && !obj.isNull("used")) obj.optLong("used") else null,
                freeBytes = if (obj.has("free") && !obj.isNull("free")) obj.optLong("free") else null
            )
        }.getOrNull()
    }

    /**
     * Runs `rclone authorize <type> --auth-no-open-browser` on a background thread.
     * Captures the loopback authorization URL (127.0.0.1:53682/auth?...) so the Android UI
     * opens it in Chrome Custom Tabs / Browser, then extracts the resulting JSON token.
     */
    fun startOAuth(
        rcloneType: String,
        clientId: String? = null,
        clientSecret: String? = null,
        onAuthorizeUrl: (String) -> Unit,
        onTokenJson: (String) -> Unit,
        onError: (String) -> Unit
    ): OAuthSessionHandle {
        val bin = binaryFile()
        if (!bin.exists()) {
            onError("Storage engine binary (librclone.so) is missing.")
            return object : OAuthSessionHandle { override fun cancel() {} }
        }

        val args = mutableListOf(
            bin.absolutePath,
            "authorize",
            rcloneType,
            "--auth-no-open-browser",
            "--config",
            store.rcloneConfigFile.absolutePath
        )
        if (!clientId.isNullOrBlank()) {
            args.add("--client-id")
            args.add(clientId.trim())
        }
        if (!clientSecret.isNullOrBlank()) {
            args.add("--client-secret")
            args.add(clientSecret.trim())
        }

        val cancelled = AtomicBoolean(false)
        val tokenDelivered = AtomicBoolean(false)
        val procRef = AtomicReference<Process?>(null)

        val worker = Thread {
            try {
                val pb = ProcessBuilder(args).apply {
                    directory(store.dataDir)
                    redirectErrorStream(true)
                    environment().putAll(baseEnv())
                }
                val proc = pb.start()
                procRef.set(proc)

                runCatching {
                    proc.outputStream.write("n\n".toByteArray(Charsets.UTF_8))
                    proc.outputStream.flush()
                }

                val accumulated = StringBuilder()
                var urlEmitted = false
                val urlRegex = Regex("""https?://[^\s"'<>]+""")
                val tokenBlockRegex = Regex("""--->\s*(\{[\s\S]*?\})\s*<---""")

                BufferedReader(InputStreamReader(proc.inputStream, Charsets.UTF_8)).use { reader ->
                    val buf = CharArray(512)
                    while (!cancelled.get()) {
                        val read = reader.read(buf)
                        if (read < 0) break
                        val chunk = String(buf, 0, read)
                        accumulated.append(chunk)
                        val full = accumulated.toString()

                        if (!urlEmitted) {
                            val m = urlRegex.find(full)
                            if (m != null) {
                                urlEmitted = true
                                store.log("oauth", "OAuth loopback URL ready for $rcloneType")
                                onAuthorizeUrl(m.value)
                            }
                        }

                        if (!tokenDelivered.get()) {
                            val tm = tokenBlockRegex.findAll(full).lastOrNull()
                            if (tm != null) {
                                val candidate = tm.groupValues[1].trim()
                                val valid = runCatching {
                                    JSONObject(candidate).has("access_token") || JSONObject(candidate).length() > 0
                                }.getOrDefault(false)
                                if (valid && tokenDelivered.compareAndSet(false, true)) {
                                    store.log("oauth", "OAuth token captured for $rcloneType")
                                    onTokenJson(candidate)
                                    break
                                }
                            }
                        }
                    }
                }
                proc.waitFor(5, TimeUnit.SECONDS)
                if (!tokenDelivered.get() && !cancelled.get()) {
                    onError(classifyError(accumulated.toString()).ifBlank { "Browser sign-in was cancelled or timed out." })
                }
            } catch (e: Exception) {
                if (!cancelled.get() && !tokenDelivered.get()) {
                    onError(e.message ?: "OAuth sign-in failed.")
                }
            } finally {
                runCatching { procRef.get()?.destroyForcibly() }
            }
        }.apply {
            name = "FreeStorage-OAuth-$rcloneType"
            isDaemon = true
            start()
        }

        return object : OAuthSessionHandle {
            override fun cancel() {
                cancelled.set(true)
                runCatching { procRef.get()?.destroyForcibly() }
                worker.interrupt()
            }
        }
    }

    /* ----------------------------------------------------------- Loopback RC API */

    fun rcBlocking(port: Int, endpoint: String, payload: JSONObject = JSONObject()): JSONObject? {
        val req = Request.Builder()
            .url("http://127.0.0.1:$port/${endpoint.trimStart('/')}")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        return runCatching {
            rcFastClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) JSONObject() else JSONObject(body)
            }
        }.getOrNull()
    }

    fun rcLongBlocking(port: Int, endpoint: String, payload: JSONObject = JSONObject()): JSONObject? {
        val req = Request.Builder()
            .url("http://127.0.0.1:$port/${endpoint.trimStart('/')}")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) JSONObject() else JSONObject(body)
            }
        }.getOrNull()
    }

    fun rcAliveBlocking(port: Int): Boolean {
        val resp = rcBlocking(port, "rc/noop")
        return resp != null
    }

    fun davAliveBlocking(davPort: Int, user: String, pass: String): Boolean {
        val req = Request.Builder()
            .url("http://127.0.0.1:$davPort/")
            .method("OPTIONS", null)
            .header("Authorization", Credentials.basic(user, pass))
            .build()
        return runCatching {
            rcFastClient.newCall(req).execute().use { resp ->
                resp.code in 200..299 || resp.code == 405
            }
        }.getOrDefault(false)
    }

    fun listRemoteDirBlocking(
        rcPort: Int,
        remoteSpec: String,
        relativePath: String,
        recurse: Boolean = false
    ): List<CloudFileEntry>? {
        val opt = JSONObject().apply {
            if (recurse) put("recurse", true)
        }
        val payload = JSONObject().apply {
            put("fs", remoteSpec)
            put("remote", relativePath.trim('/'))
            put("opt", opt)
        }
        val res = rcLongBlocking(rcPort, "operations/list", payload) ?: return null
        val list = res.optJSONArray("list") ?: return emptyList()
        val entries = ArrayList<CloudFileEntry>(list.length())
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            val isDir = item.optBoolean("IsDir", false)
            val name = item.optString("Name", "")
            val path = item.optString("Path", name)
            val size = item.optLong("Size", 0L).coerceAtLeast(0L)
            val mime = if (isDir) {
                "inode/directory"
            } else {
                item.optString("MimeType", "application/octet-stream").ifBlank { "application/octet-stream" }
            }
            val modTimeIso = item.optString("ModTime", "")
            val modEpoch = runCatching { Instant.parse(modTimeIso).toEpochMilli() }
                .getOrDefault(System.currentTimeMillis())
            entries.add(
                CloudFileEntry(
                    path = path,
                    name = name,
                    isDir = isDir,
                    size = size,
                    mimeType = mime,
                    modTimeEpochMs = modEpoch
                )
            )
        }
        return entries
    }

    fun statRemoteItemBlocking(
        rcPort: Int,
        remoteSpec: String,
        relativePath: String
    ): CloudFileEntry? {
        val clean = relativePath.trim('/')
        if (clean.isEmpty()) {
            return CloudFileEntry(
                path = "",
                name = "",
                isDir = true,
                size = 0L,
                mimeType = "inode/directory",
                modTimeEpochMs = System.currentTimeMillis()
            )
        }
        val payload = JSONObject().apply {
            put("fs", remoteSpec)
            put("remote", clean)
        }
        val res = rcLongBlocking(rcPort, "operations/stat", payload) ?: return null
        val item = res.optJSONObject("item") ?: return null
        val isDir = item.optBoolean("IsDir", false)
        val name = item.optString("Name", clean.substringAfterLast('/'))
        val size = item.optLong("Size", 0L).coerceAtLeast(0L)
        val mime = if (isDir) {
            "inode/directory"
        } else {
            item.optString("MimeType", "application/octet-stream").ifBlank { "application/octet-stream" }
        }
        val modEpoch = runCatching { Instant.parse(item.optString("ModTime", "")).toEpochMilli() }
            .getOrDefault(System.currentTimeMillis())
        return CloudFileEntry(
            path = item.optString("Path", clean),
            name = name,
            isDir = isDir,
            size = size,
            mimeType = mime,
            modTimeEpochMs = modEpoch
        )
    }

    private fun lockConfigFilePermissions() {
        runCatching {
            store.rcloneConfigFile.setReadable(false, false)
            store.rcloneConfigFile.setReadable(true, true)
            store.rcloneConfigFile.setWritable(false, false)
            store.rcloneConfigFile.setWritable(true, true)
        }
    }

    fun cleanError(raw: String): String =
        Formatters.redactSecrets(raw)
            .lineSequence()
            .map { it.replace(Regex("""^[0-9/\s:]+(INFO|NOTICE|ERROR|CRITICAL|DEBUG)\s*:\s*""", RegexOption.IGNORE_CASE), "").trim() }
            .filter { it.isNotBlank() }
            .lastOrNull()
            ?.take(240)
            .orEmpty()

    fun classifyError(raw: String): String {
        val cleaned = cleanError(raw)
        return when {
            Regex("""\b(401|unauthor|login|cookie|ndus|expired)\b""", RegexOption.IGNORE_CASE).containsMatchIn(cleaned) ->
                "Sign-in expired or invalid — please sign in again."
            Regex("""\b403\b|forbidden""", RegexOption.IGNORE_CASE).containsMatchIn(cleaned) ->
                "Access denied by the cloud provider (HTTP 403)."
            Regex("""\b429\b|rate.?limit|too many requests""", RegexOption.IGNORE_CASE).containsMatchIn(cleaned) ->
                "Provider is rate-limiting requests. Wait a moment and retry."
            Regex("""timeout|unreachable|no such host|network""", RegexOption.IGNORE_CASE).containsMatchIn(cleaned) ->
                "Network unreachable — check your mobile data or Wi-Fi connection."
            else -> cleaned
        }
    }
}
