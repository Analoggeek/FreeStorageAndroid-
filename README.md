<div align="center">

<img src="assets/logo.png" alt="Free Storage Android — Store More • Worry Less" width="148" height="148" />

# Free Storage Android (`v1.3.0 Turbo`)

**STORE MORE • WORRY LESS — Mount every cloud account you own directly inside your phone's Main File Manager with `<1ms` Turbo VFS speed, 33 original connector icons, and zero root.**

Inspired by [FreeDrive for Windows](https://github.com/Analoggeek/FreeDrive) · Powered by bundled `rclone-extra v1.76` + Android Native Storage Access Framework (`DocumentsProvider`) + Loopback OEM FTP Bridge.

[![Latest Release](https://img.shields.io/github/v/release/Analoggeek/FreeStorageAndroid-?style=flat-square&logo=android&label=APK%20Release&color=22c55e)](https://github.com/Analoggeek/FreeStorageAndroid-/releases/latest)
[![Build Status](https://img.shields.io/github/actions/workflow/status/Analoggeek/FreeStorageAndroid-/build.yml?style=flat-square&logo=githubactions&label=Android%20CI)](https://github.com/Analoggeek/FreeStorageAndroid-/actions/workflows/build.yml)
[![Platform](https://img.shields.io/badge/Android-8.0%20–%2015%2B%20(No%20Root)-22c55e?style=flat-square&logo=android)](#download--install)
[![Backends](https://img.shields.io/badge/Cloud%20Connectors-33%20Original%20Icons%20%7C%2074%2B%20Engines-a3e635?style=flat-square)](#supported-cloud-providers)
[![License: MIT](https://img.shields.io/badge/License-MIT-34d399?style=flat-square)](LICENSE)

[**Download Latest v1.3.0 Turbo APK**](https://github.com/Analoggeek/FreeStorageAndroid-/releases/latest) ·
[**Hinglish Quickstart**](docs/quickstart-hinglish.md) ·
[**v1.3.0 Release Notes**](docs/release-notes/v1.3.0.md) ·
[**Changelog**](CHANGELOG.md)

</div>

---

## Why FreeStorage?

Mobile cloud apps trap your files inside separate walled-garden silos, cap you at a single logged-in account, or force you to download an entire 6 GB video before watching five seconds of it.

**FreeStorage** brings the full multi-cloud engine of [**FreeDrive**](https://github.com/Analoggeek/FreeDrive) natively to **Android phones and tablets**:

- **True Virtual External Storage Volumes (0 GB Phone Storage Used):** Uses Android's `DocumentsProvider` (SAF) + persisted `COLUMN_CAPACITY_BYTES` / `COLUMN_AVAILABLE_BYTES` so every cloud account appears as a separate **External Storage Volume** alongside *Internal Storage* and *USB/SD Card* — **never creating or copying folders into local storage**. Includes 1-tap Home Screen pinning of Android's External Storage Manager on Xiaomi, Realme, Oppo, Vivo, and Samsung devices.
- **100% Unthrottled Full Internet Speed & `<1ms` Instant Data Access:** Holds `WIFI_MODE_FULL_LOW_LATENCY` + `PARTIAL_WAKE_LOCK`, uses Android native `netd` DNS (`GODEBUG=netdns=cgo`), pre-warms your entire recursive folder tree in RAM for `72h`, caps thumbnail headers to `512 KB`, and streams directly Cloud-to-RAM (`--vfs-cache-mode writes`, `16M → 1G` chunks, `512 KB` persistent sockets).
- **Unlimited Simultaneous Cloud Drives:** Mount 3 Google Drives, 2 TeraBox 1 TB vaults, a OneDrive account, a Cloudflare R2 bucket, and your home NAS SMB share all at once. Each drive runs in its own isolated `librclone.so` process with its own VFS cache ceiling and live telemetry port.
- **33 One-Click Providers · 74+ Built-In Backends:** Ships with `gulp79/rclone-extra v1.76.0` natively compiled for Android (`arm64-v8a`, `armeabi-v7a`, `x86_64`) — TeraBox, PikPak, Proton Drive, iCloud Drive, Filen, Internxt, SMB, S3, and Google Drive all work out of the box with zero extra downloads.
- **Instant 4K Video Streaming & Seeking:** Scrubbing a multi-gigabyte MKV/MP4 from your File Manager streams only the requested byte-ranges via a `32 MB` chunked VFS cache + `64 MB` read-ahead window.
- **1-Tap Direct In-App Update Button:** Built-in OTA updater checks GitHub Releases, downloads the exact APK for your phone's CPU ABI, verifies its `.sha256` checksum, and launches Android's native Package Installer in one tap.

---

## Download & Install

Grab the signed APK from [**GitHub Releases**](https://github.com/Analoggeek/FreeStorageAndroid-/releases/latest):

| File | Architecture | Recommended For |
|---|---|---|
| **`FreeStorage-1.3.0-arm64-v8a.apk`** | 64-bit ARM (`arm64-v8a`) | **99% of modern Android phones & tablets (Recommended)** |
| `FreeStorage-1.3.0-armeabi-v7a.apk` | 32-bit ARM (`armeabi-v7a`) | Older 32-bit Android devices |
| `FreeStorage-1.3.0-x86_64.apk` | 64-bit x86 (`x86_64`) | Android Studio Emulators & x86 Chromebooks |
| `FreeStorage-1.3.0-universal.apk` | All ABIs combined | Universal single-file installer |

Every APK is accompanied by a `.sha256` checksum file on the release page and signed with a persistent release certificate so future **Direct In-App Updates** install seamlessly over existing versions without losing any connected drives.

---

## Feature Matrix: FreeDrive (Windows) → FreeStorage (Android)

| Capability | FreeDrive (Windows 10/11) | FreeStorage (Android 8.0 – 15+) |
|---|---|---|
| **System File Manager Mount** | WinFsp Drive Letters (`G:`, `T:`) | **Native SAF `DocumentsProvider` Volumes** |
| **Root / Kernel Mod Required?** | Installs WinFsp MSI | **None — 100% Unrooted Official Android APIs** |
| **Simultaneous Cloud Drives** | Unlimited | **Unlimited** |
| **Cloud Engine** | `rclone.exe` + Extra Pack | **Pre-bundled `librclone.so` (`rclone-extra v1.76.0`, 74+ backends)** |
| **OAuth Multi-Account Sign-In** | Fresh browser profile + loopback | **Custom Tabs / Browser + Loopback `rclone authorize`** |
| **TeraBox (1 TB) Sign-In** | Edge CDP `ndus` cookie capture | **Isolated WebView auto-`ndus` capture (auto-wipes cookies)** |
| **4K Random-Access Streaming** | WinFsp + 32 MB VFS chunks | **`ProxyFileDescriptorCallback` HTTP `Range` + 32 MB VFS chunks** |
| **Live Telemetry & Sparklines** | 2s RC polling + 90-pt sparklines | **2s RC polling + 90-pt Compose Canvas sparklines** |
| **Account Email & Quota** | `config userinfo` + `about` | **`config userinfo` + `about` shown on card & SAF root** |
| **Power & Mobile Data Controls** | Low-BW (`3 MB/s`) + Idle Unmount | **Foreground Service + Low-BW (`3 MB/s`) + Idle Unmount + Boot Mount** |
| **Self-Update** | Re-run `Setup.exe` | **1-Tap Direct In-App OTA Update + SHA-256 Verification** |
| **UI & Personalization** | Dark/Light + 4 Accents | **Jetpack Compose Material 3 · Dark/Light + 4 Accents** |

---

## Supported Cloud Providers

33 providers have dedicated one-click wizards, and all 74+ `rclone-extra` backends are compiled directly into the APK:

| Category | Built-In Providers |
|---|---|
| **Personal Cloud** | Google Drive · **TeraBox (1 TB)** · Microsoft OneDrive · Dropbox · MEGA · Box · pCloud · Proton Drive · Yandex Disk · Koofr · Jottacloud · Mail.ru Cloud · HiDrive |
| **Photos** | Google Photos |
| **Object / S3** | Amazon S3 · Cloudflare R2 · MinIO / Custom S3 · Backblaze B2 · Google Cloud Storage · Azure Blob Storage · Storj DCS |
| **NAS & Protocols** | WebDAV · SFTP / SSH · FTP / FTPS · **SMB / Windows Share (CIFS)** |
| **Self-Hosted** | Nextcloud · ownCloud · Seafile · Local Folder Vault |
| **Extra Community Backends** | **PikPak** · **iCloud Drive** · **Filen** · **1fichier** · **Internxt** · **Zoho WorkDrive** · ShareFile · Gofile · Pixeldrain · OpenDrive · SugarSync · Put.io · Quatrix · प्रीमियमize.me |

---

## Architecture Overview

```text
┌────────────────────────────────────────────────────────────────────────────┐
│  Android System File Manager (Files / DocumentsUI / VLC / Solid Explorer)  │
└─────────────────────────────────────┬──────────────────────────────────────┘
                                      │ Binder IPC (DocumentsContract + ProxyFileDescriptor)
┌─────────────────────────────────────▼──────────────────────────────────────┐
│  FreeStorageDocumentsProvider (io.analoggeek.freestorage.documents)        │
│   • Dynamic SAF Roots per mounted drive (email + real free/total quota)    │
│   • openDocument("r"): StorageManager.openProxyFileDescriptor              │
│       └─► 512 KB sliding HTTP Range window (instant video seeking)         │
│   • openDocument("w"): Staged cache fd -> atomic PUT write-back on close   │
│   • create / rename / delete / move / copy / searchDocuments               │
└──────────────────┬───────────────────────────────────────┬─────────────────┘
                   │ 127.0.0.1:<davPort> (192-bit auth)    │ 127.0.0.1:<rcPort>
┌──────────────────▼───────────────────────────────────────▼─────────────────┐
│  Per-Drive Supervised Native Engine (librclone.so · rclone-extra v1.76.0)  │
│   • --vfs-cache-mode full  --vfs-read-chunk-size 32M  --vfs-read-ahead 64M │
│   • --vfs-write-back 5s    --transfers 6              --checkers 12        │
│   • Two-signal readiness check + 2s live telemetry + Foreground Service    │
└─────────────────────────────────────┬──────────────────────────────────────┘
                                      │ HTTPS / S3 / WebDAV / SFTP / SMB
                         33+ Cloud & NAS Storage Providers
```

---

## Repository Layout

```text
FreeStorageAndroid-/
├── app/
│   ├── build.gradle.kts                         # AGP 8.7 + Compose M3 + ABI splits + PKCS#12 signing
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml              # SAF DocumentsProvider, ForegroundService, FileProvider
│       │   ├── java/io/analoggeek/freestorage/
│       │   │   ├── engine/                      # RcloneEngine.kt & MountManager.kt (per-drive VFS + RC)
│       │   │   ├── saf/                         # FreeStorageDocumentsProvider.kt & FileManagerLauncher.kt
│       │   │   ├── service/                     # FreeStorageMountService.kt & BootReceiver.kt
│       │   │   ├── update/                      # AppUpdater.kt (GitHub Releases SHA-256 OTA installer)
│       │   │   ├── model/                       # Models.kt & ProviderCatalog.kt (33 providers)
│       │   │   ├── store/                       # AppStore.kt (atomic JSON persistence + log redaction)
│       │   │   └── ui/                          # Compose screens, DriveCard, Wizard, CookieCapture, UpdateSheet
│       │   └── res/                             # Adaptive icons, SAF vector roots, network security config
│       └── test/                                # JVM unit tests (SafDocId, semver, redaction, serialization)
├── index.html / styles.css / site.js            # Zero-dependency 3D interactive smartphone showcase website
├── scripts/
│   ├── serve-site.mjs                           # 0.0.0.0 Live Preview web server
│   └── test-site.mjs                            # Automated website & manifest verification suite
├── docs/
│   ├── freedrive-analysis.md                    # Complete FreeDrive reverse-engineering & Android mapping
│   ├── quickstart-hinglish.md                   # Step-by-step Hinglish user guide
│   └── release-notes/v1.0.0.md                  # Release notes
└── .github/workflows/build.yml                  # Automated CI build, APK signing & GitHub Release pipeline
```

---

## Build From Source

### Prerequisites
- **JDK 17** and **Android SDK 35**
- Native `rclone-android-all.zip` binaries from [`gulp79/rclone-extra`](https://github.com/gulp79/rclone-extra/releases/latest) placed under:
  - `app/src/main/jniLibs/arm64-v8a/librclone.so`
  - `app/src/main/jniLibs/armeabi-v7a/librclone.so`
  - `app/src/main/jniLibs/x86_64/librclone.so`

### Build & Test Commands
```bash
# Run 3D marketing website & manifest checks
npm run test:site

# Preview the 3D website locally on http://0.0.0.0:3000
npm run site

# Run Android JVM unit tests & build signed release APKs
gradle testReleaseUnitTest assembleRelease
```

---

## Security & Privacy

- **Zero Telemetry & Zero Middleman Servers:** FreeStorage talks strictly between your Android device and the cloud providers you configure (plus GitHub's Releases API when checking for updates).
- **Private App Sandbox (`0600`):** `rclone.conf`, `drives.json`, and VFS caches live inside Android's private `/data/data/io.analoggeek.freestorage/` sandbox (`android:allowBackup="false"`), inaccessible to other apps on unrooted devices.
- **Per-Launch Ephemeral Loopback Credentials:** Every internal loopback WebDAV server binds strictly to `127.0.0.1` and requires a freshly generated 192-bit random secret per app process launch.
- **Isolated Cookie Capture:** TeraBox login runs in an incognito WebView that wipes all cookies before opening and immediately after extracting `ndus`.
- **Automatic Secret Redaction:** Diagnostic ZIP bundles strip tokens, passwords, `Authorization` headers, and cookies before export.

---

## Acknowledgements & Licence

- Inspired by [**FreeDrive**](https://github.com/Analoggeek/FreeDrive) by [@Analoggeek](https://github.com/Analoggeek).
- Powered by [**rclone**](https://github.com/rclone/rclone) (MIT, Nick Craig-Wood & contributors) and [**rclone-extra**](https://github.com/gulp79/rclone-extra) (MIT, gulp79). See [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).
- Released under the [**MIT Licence**](LICENSE).
