# FreeStorage for Android — Hinglish Quickstart Guide

Namaste! **FreeStorage** ([FreeDrive](https://github.com/Analoggeek/FreeDrive) ka native Android version) aapke saare cloud storage accounts — **Google Drive, TeraBox (1 TB), OneDrive, Dropbox, MEGA, S3, WebDAV, SMB** aur 30+ providers — ko seedha aapke phone ke **Android File Manager (Files app)** mein real storage drive ki tarah mount kar deta hai. **Koi root nahi chahiye, koi subscription nahi, aur unlimited drives ek saath chalte hain!**

---

## Step 1 — APK Download & Install Karein

1. GitHub Releases page kholein:
   👉 **[Download Latest FreeStorage APK](https://github.com/Analoggeek/FreeStorageAndroid-/releases/latest)**
2. Apne phone ke liye **`FreeStorage-1.0.0-arm64-v8a.apk`** download karein (aaj ke 99% Android phones ke liye yeh best aur sabse fast APK hai; purane phone ke liye `universal.apk` bhi available hai).
3. APK tap karke install karein aur **FreeStorage** open karein.

---

## Step 2 — Cloud Account Connect Karein (`+ Add` Button)

Top-right ya bottom floating **`+ Add`** button dabayein:

- **Google Drive / OneDrive / Dropbox / Box / pCloud:**
  - Provider chunein → **Sign in with Browser** tap karein.
  - Browser mein apna account select karke **Allow** karein — FreeStorage automatically token capture karke wapas app mein aa jayega. Aap multiple Google Drive accounts (`Personal`, `Work`, `College`) ek saath add kar sakte hain!
- **TeraBox (1 TB Free Cloud):**
  - **TeraBox** select karein → **Sign in to TeraBox (Isolated Browser)** tap karein.
  - Built-in isolated browser mein TeraBox login karein. Jaise hi login complete hoga, FreeStorage apne aap `ndus` session cookie capture kar lega aur browser data wipe kar dega (aapka password kahin save nahi hota).
- **S3 / Cloudflare R2 / WebDAV / Nextcloud / SFTP / SMB / MEGA:**
  - Provider select karke Access Key / URL / Password fill karein (passwords `rclone obscure` se encrypt hokar private sandbox mein rehte hain).
- **Local Vault (Zero-Login Instant Test):**
  - Agar bina kisi cloud login ke turant test karna ho, toh **Local Folder Vault** select karein!

---

## Step 3 — Android File Manager Mein Direct Use Karein

1. Drive add hote hi woh auto-mount ho jayegi (green **Mounted** badge dikhega).
2. Drive card par **`File Manager`** button tap karein (ya apne phone ka native **Files** app khol kar left `☰` menu dekhein).
3. Wahan aapka cloud drive (`Work Drive (G:)`, `TeraBox (T:)`, etc.) bilkul internal storage ki tarah dikhega!
   - **Movies Stream Karein:** VLC ya MX Player mein 4K MKV/MP4 seedha play aur fast-forward karein — poori file download hone ka wait nahi karna padega.
   - **Kisi Bhi App Se Direct Save Karein:** WhatsApp, Chrome, PDF editor ya Camera backup mein "Save to…" chunein aur seedha apne mounted cloud drive mein save karein.
   - **Built-In Browse Button:** Agar kisi OEM phone ka custom file manager SAF sidebar chhupa deta hai, toh card par **`Browse`** button se aap app ke andar bhi upload, download, folder create, aur open-with kar sakte hain.

---

## Step 4 — Direct 1-Tap In-App Update (`Update` Button)

Naya version aane par aapko browser mein jaakar APK dhoondhne ki zaroorat nahi hai:

1. App ke top bar mein **`Update`** button (ya **Settings → Direct In-App Update**) tap karein.
2. FreeStorage GitHub se latest version check karega, aapke phone ke exact processor (`arm64-v8a`) ka APK download karega, **SHA-256 checksum verify** karega, aur seedha Android installer khol kar app update kar dega — aapke saare connected drives safe rahenge!
