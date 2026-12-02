# Changelog

All notable changes to **FreeStorage for Android** are documented in this file.

## [1.0.0] — 2026-12-02

### Added
- **Direct Android File Manager Mounting (`FreeStorageDocumentsProvider`):** Native Storage Access Framework (`DocumentsProvider`) integration exposing every mounted cloud remote as a real storage root inside Android's Files app, Solid Explorer, Material Files, and system file pickers without root.
- **Random-Access Streaming (`ProxyFileDescriptorCallback`):** Byte-range sliding window reader backed by per-drive `librclone.so` VFS (`32 MB` chunks, `64 MB` read-ahead) for instant 4K video playback and seeking.
- **Unlimited Simultaneous Cloud Drives:** Independent supervised native `rclone-extra v1.76.0` processes per drive with isolated loopback WebDAV + RC ports, dedicated cache ceilings, and rotating redacted logs.
- **33 Curated One-Click Providers + 74+ Built-In Backends:** Google Drive, TeraBox (1 TB), OneDrive, Dropbox, MEGA, Box, pCloud, Proton Drive, PikPak, iCloud Drive, Amazon S3, Cloudflare R2, MinIO, Backblaze B2, Azure Blob, Google Cloud Storage, Storj, WebDAV, Nextcloud, ownCloud, SFTP, FTP/FTPS, SMB/CIFS, Filen, 1fichier, Internxt, Zoho WorkDrive, Yandex Disk, Jottacloud, Koofr, Google Photos, Seafile, and Local Vaults.
- **Multi-Account Authentication Flows:** Loopback browser OAuth, isolated TeraBox `ndus` cookie-capture WebView, obscured credential forms, and local alias vaults.
- **1-Tap Direct In-App OTA Updater (`AppUpdater`):** Checks GitHub Releases, downloads matching ABI APK with live transfer speed, verifies `.sha256` digest, handles install permissions, and triggers Android's `PackageInstaller`.
- **Material 3 Professional UI:** 4-tab Jetpack Compose interface (*Dashboard*, *Drives*, *Activity*, *Settings*), built-in Drive Explorer sheet, 90-sample live throughput sparklines, Dark/Light themes, and 4 accent palettes (*Aurora*, *Emerald*, *Sunset*, *Mono*).
- **3D Interactive Website:** Zero-dependency CSS-3D smartphone showcase landing page (`index.html`, `styles.css`, `site.js`) with live GitHub Release APK hydration.
