# Deep Architectural Analysis of `Analoggeek/FreeDrive` & Android Native Blueprint

This document captures the full reverse-engineering and architectural analysis of [`Analoggeek/FreeDrive`](https://github.com/Analoggeek/FreeDrive) (`v1.1.5`) and explains how every subsystem was translated natively into **FreeStorage for Android**.

---

## 1. How `FreeDrive` Works Internally (Windows Reference)

`FreeDrive` is an open-source, zero-paywall rebuild of LocalDrive for Windows 10/11 (`x64`) that mounts unlimited cloud accounts as real Windows drive letters (`G:`, `H:`, `M:`, etc.).

### 1.1 Runtime & Packaging Stack (`scripts/build-windows.mjs`, `scripts/fetch-vendor.mjs`)
- **Single-Executable Architecture (Node SEA + Win32 Host):** Instead of shipping a bloated 200 MB Electron bundle, `FreeDrive` compiles its backend (`app/src/main/main.js`) with `esbuild`, embeds its HTML/CSS/JS UI plus a gzip-compressed `rclone.exe.gz` inside a Node 22 Single-Executable Application (`SEA`) blob, and launches Microsoft Edge WebView2 (`--app=http://127.0.0.1:<port>/?t=<sessionToken>`) for the native desktop UI.
- **WinFsp Kernel Bridge:** On Windows, `rclone mount` talks to **WinFsp** (`WinFsp.Launcher`), exposing cloud remotes as kernel-level drive letters visible in Windows Explorer and every desktop app.

### 1.2 Cloud Provider Catalog (`app/src/main/providers.js`)
- Ships **33 curated one-click providers** across 6 categories (*Personal Cloud*, *Photos*, *Object / S3*, *NAS & Protocols*, *Self-Hosted*, *Extra Engines*) plus raw access to **74 total backends** when the optional `gulp79/rclone-extra` engine pack is installed.
- Uses **4 distinct authentication modes**:
  1. `oauth` — Launches `rclone authorize <type>` on a local callback server using a fresh, isolated browser profile (`oauth.js`) so connecting multiple Google Drive / OneDrive / Dropbox accounts never reuses the previous account's session.
  2. `cookie` — Used for **TeraBox (1 TB)** (`cookies.js`). Spawns Edge with `--remote-debugging-port` and an isolated temp profile, polls CDP `Network.getAllCookies` until the `ndus` cookie appears after login, builds `ndus=<value>; lang=en`, and deletes the temp profile so the user's password never touches FreeDrive.
  3. `form` — Guided credential forms for S3, Cloudflare R2, MinIO, Backblaze B2, Azure Blob, Storj, WebDAV, Nextcloud, SFTP, FTP, SMB, MEGA, pCloud, Proton Drive, PikPak, iCloud Drive, etc. Secret fields (`obscure: true`) are passed through `rclone obscure` before writing `rclone.conf`.
  4. `folder` — Local directory vault mounted as its own drive.

### 1.3 Mount Supervision, VFS Cache & RC Telemetry (`engine.js`, `mounts.js`)
- **Isolated Process Per Drive:** Every mounted drive spawns its own `rclone` child process with a dedicated loopback Remote Control (`--rc-addr 127.0.0.1:479xx`) port, its own VFS cache directory, and its own rotating log file.
- **VFS Performance Profile:**
  - `--vfs-cache-mode full` with configurable per-drive `--vfs-cache-max-size <N>G` and `--vfs-cache-max-age` (`6h` / `24h` / `72h` / `168h`).
  - `--vfs-read-chunk-size 32M`, `--vfs-read-chunk-size-limit 2G`, `--vfs-read-ahead 64M`, `--buffer-size 32M`, `--vfs-write-back 5s`, `--transfers 6`, `--checkers 12`.
- **Two-Signal Readiness Check:** A drive only transitions from `mounting` → `mounted` once BOTH the RC endpoint (`rc/noop`) responds AND the filesystem mount point passes a real directory/stat check.
- **2-Second Telemetry Loop:** Polls `core/stats` and `vfs/stats` every 2 seconds to stream live upload/download speed, active file transfers, VFS cache occupancy, and a 90-sample throughput sparkline, plus `config userinfo` and `about` for account email and storage quota.
- **Power & Bandwidth Controls:** Low-bandwidth cap (`--bwlimit 3M`), idle auto-unmount (`15` / `30` / `60` minutes of zero transfers), per-drive VFS cache eviction, secret-redacted diagnostics export, Dark/Light modes + 4 accent themes (*Aurora*, *Emerald*, *Sunset*, *Mono*), and a zero-dependency 3D aurora landing website.

---

## 2. Translating `FreeDrive` 1-to-1 for Unrooted Android Mobiles

Unrooted Android phones forbid apps from opening `/dev/fuse` directly or creating global POSIX mounts visible to other apps. Instead, Android's official kernel-backed integration layer for system-wide virtual drives is the **Storage Access Framework (`DocumentsProvider` + `StorageManager.openProxyFileDescriptor`)**.

| Subsystem | FreeDrive (Windows 10/11) | FreeStorage (Android 8.0 – 15+) |
|---|---|---|
| **System File Manager Integration** | WinFsp kernel drive letters (`G:`, `T:`) in Explorer | `FreeStorageDocumentsProvider` (`io.analoggeek.freestorage.documents`) appearing directly in Android's native **Files** sidebar, Solid Explorer, Material Files & system Open/Save pickers |
| **Cloud Engine Binary** | `rclone.exe` + downloadable Extra Pack | Native Android NDK `librclone.so` (`gulp79/rclone-extra v1.76.0` for `arm64-v8a`, `armeabi-v7a`, `x86_64`) **pre-bundled** with all 74+ backends enabled out of the box |
| **Per-Drive Data & Control Plane** | `rclone mount` + `--rc-addr 127.0.0.1:479xx` | Per-drive `librclone.so serve webdav` (`127.0.0.1:<davPort>` with 192-bit session auth) + `--rc-addr 127.0.0.1:<rcPort>` with identical VFS full-cache & chunk flags |
| **Random-Access 4K Video Seeking** | WinFsp kernel reads -> VFS 32 MB chunks | `StorageManager.openProxyFileDescriptor` -> 512 KB HTTP `Range: bytes=start-end` sliding window -> VFS 32 MB chunks + 64 MB read-ahead |
| **Write, Rename, Move, Search** | WinFsp POSIX calls | Staged cache fd write-back (`PUT` on close), WebDAV `MOVE`/`COPY`/`MKCOL`/`DELETE` + cross-drive RC `operations/movefile`, and recursive SAF search |
| **OAuth Multi-Account Sign-In** | Detached browser temp profile + loopback | Android Custom Tabs / system browser + `librclone.so authorize <type>` loopback listener (`127.0.0.1:53682`) |
| **TeraBox (1 TB) Cookie Capture** | Edge CDP `Network.getAllCookies` | `CookieCaptureSheet` isolated `WebView` — clears `CookieManager` before & after capturing `ndus` |
| **Background Persistence** | System Tray + `HKCU\...\Run` | `FreeStorageMountService` (`foregroundServiceType="dataSync"`) with live notification actions + `BootReceiver` |
| **Self-Updating Mechanism** | Re-run Windows `Setup.exe` | **Direct 1-Tap In-App Updater (`AppUpdater.kt`)** — queries GitHub Releases, picks device ABI APK, verifies `.sha256`, handles install permission, and launches `PackageInstaller` via `FileProvider` |
| **Native Mobile UI** | WebView2 HTML/CSS (Dark/Light + 4 Accents) | Native **Jetpack Compose Material 3** (`Dashboard`, `Drives`, `Activity`, `Settings`, Built-In Drive Explorer, Dark/Light + *Aurora*, *Emerald*, *Sunset*, *Mono* accents) |
