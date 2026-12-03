package io.analoggeek.freestorage.model

/**
 * Curated multi-cloud provider catalog inspired directly by FreeDrive's 33 one-click
 * providers + rclone-extra backends (74+ total backends supported out of the box via
 * the bundled rclone-extra Android engine).
 */
object ProviderCatalog {

    val providers: List<CloudProviderSpec> = listOf(
        CloudProviderSpec(
            id = "gdrive",
            name = "Google Drive",
            rcloneType = "drive",
            category = "Cloud storage",
            blurb = "My Drive, Shared Drives and Shared-with-me folders.",
            auth = AuthMode.OAUTH,
            colorHex = 0xFF4285F4,
            badgeCode = "GD",
            fields = listOf(
                ProviderField(
                    key = "scope",
                    label = "Access level",
                    type = FieldType.SELECT,
                    defaultValue = "drive",
                    options = listOf(
                        "drive" to "Full access to everything",
                        "drive.readonly" to "Read-only — safest",
                        "drive.file" to "Only files FreeStorage creates"
                    )
                ),
                ProviderField(
                    key = "team_drive",
                    label = "Shared Drive ID",
                    placeholder = "optional — 0AbCdEf…",
                    help = "Leave empty for My Drive. Paste a Shared Drive ID to mount it.",
                    advanced = true
                ),
                ProviderField(
                    key = "root_folder_id",
                    label = "Root folder ID",
                    placeholder = "optional",
                    help = "Mount a specific subfolder instead of the entire drive.",
                    advanced = true
                ),
                ProviderField(
                    key = "client_id",
                    label = "Custom OAuth Client ID",
                    placeholder = "optional (own GCP app)",
                    advanced = true
                ),
                ProviderField(
                    key = "client_secret",
                    label = "Custom OAuth Client Secret",
                    type = FieldType.PASSWORD,
                    placeholder = "optional",
                    secret = true,
                    advanced = true
                )
            )
        ),
        CloudProviderSpec(
            id = "terabox",
            name = "TeraBox (1 TB)",
            rcloneType = "terabox",
            category = "Cloud storage",
            blurb = "Free 1 TB TeraBox cloud accounts via isolated cookie capture.",
            auth = AuthMode.COOKIE,
            colorHex = 0xFF3E7BFA,
            badgeCode = "TB",
            engineTier = "extra",
            cookieLoginUrl = "https://www.terabox.com/main",
            cookieDomainPart = "terabox",
            requiredCookieName = "ndus",
            fields = listOf(
                ProviderField(
                    key = "cookie",
                    label = "Session cookie",
                    type = FieldType.PASSWORD,
                    required = true,
                    secret = true,
                    placeholder = "ndus=… (auto-captured via browser sign-in)",
                    help = "Tap 'Sign in with TeraBox Browser' above to capture automatically, or paste your ndus=… cookie."
                ),
                ProviderField(
                    key = "upload_threads",
                    label = "Parallel upload threads",
                    type = FieldType.NUMBER,
                    defaultValue = "5",
                    advanced = true
                ),
                ProviderField(
                    key = "delete_permanently",
                    label = "Empty trash after delete",
                    type = FieldType.CHECKBOX,
                    defaultValue = "false",
                    advanced = true
                )
            )
        ),
        CloudProviderSpec(
            id = "onedrive",
            name = "Microsoft OneDrive",
            rcloneType = "onedrive",
            category = "Cloud storage",
            blurb = "Personal OneDrive, Microsoft 365 & SharePoint libraries.",
            auth = AuthMode.OAUTH,
            colorHex = 0xFF0078D4,
            badgeCode = "OD",
            fields = listOf(
                ProviderField(
                    key = "drive_type",
                    label = "Account type",
                    type = FieldType.SELECT,
                    defaultValue = "personal",
                    options = listOf(
                        "personal" to "OneDrive Personal",
                        "business" to "OneDrive for Business",
                        "documentLibrary" to "SharePoint Document Library"
                    )
                ),
                ProviderField(key = "drive_id", label = "Drive / Library ID", placeholder = "optional", advanced = true),
                ProviderField(key = "client_id", label = "OAuth Client ID", placeholder = "optional", advanced = true),
                ProviderField(key = "client_secret", label = "OAuth Client Secret", type = FieldType.PASSWORD, secret = true, advanced = true)
            )
        ),
        CloudProviderSpec(
            id = "dropbox",
            name = "Dropbox",
            rcloneType = "dropbox",
            category = "Cloud storage",
            blurb = "Dropbox files, Paper docs and shared team folders.",
            auth = AuthMode.OAUTH,
            colorHex = 0xFF0061FF,
            badgeCode = "DB",
            fields = listOf(
                ProviderField(key = "client_id", label = "App Key", placeholder = "optional", advanced = true),
                ProviderField(key = "client_secret", label = "App Secret", type = FieldType.PASSWORD, secret = true, advanced = true)
            )
        ),
        CloudProviderSpec(
            id = "mega",
            name = "MEGA",
            rcloneType = "mega",
            category = "Cloud storage",
            blurb = "End-to-end encrypted MEGA cloud accounts.",
            auth = AuthMode.FORM,
            colorHex = 0xFFD9272E,
            badgeCode = "MG",
            fields = listOf(
                ProviderField(key = "user", label = "Email", required = true, placeholder = "you@example.com"),
                ProviderField(key = "pass", label = "Password", type = FieldType.PASSWORD, required = true, obscure = true, secret = true)
            )
        ),
        CloudProviderSpec(
            id = "box",
            name = "Box",
            rcloneType = "box",
            category = "Cloud storage",
            blurb = "Enterprise Box folders and collaborative workspaces.",
            auth = AuthMode.OAUTH,
            colorHex = 0xFF0061D5,
            badgeCode = "BX",
            fields = listOf(
                ProviderField(key = "root_folder_id", label = "Root folder ID", placeholder = "0 (all files)", advanced = true)
            )
        ),
        CloudProviderSpec(
            id = "pcloud",
            name = "pCloud",
            rcloneType = "pcloud",
            category = "Cloud storage",
            blurb = "US and EU pCloud storage regions.",
            auth = AuthMode.OAUTH,
            colorHex = 0xFF20BDFF,
            badgeCode = "PC",
            fields = listOf(
                ProviderField(
                    key = "region",
                    label = "Region",
                    type = FieldType.SELECT,
                    defaultValue = "us",
                    options = listOf("us" to "United States", "eu" to "Europe")
                )
            )
        ),
        CloudProviderSpec(
            id = "protondrive",
            name = "Proton Drive",
            rcloneType = "protondrive",
            category = "Cloud storage",
            blurb = "Zero-access encrypted Proton Drive storage.",
            auth = AuthMode.FORM,
            colorHex = 0xFF6D4AFF,
            badgeCode = "PD",
            fields = listOf(
                ProviderField(key = "username", label = "Proton username / email", required = true),
                ProviderField(key = "password", label = "Password", type = FieldType.PASSWORD, required = true, obscure = true, secret = true),
                ProviderField(key = "2fa", label = "Two-factor code", placeholder = "optional — 6 digits", advanced = true)
            )
        ),
        CloudProviderSpec(
            id = "pikpak",
            name = "PikPak",
            rcloneType = "pikpak",
            category = "Cloud storage",
            blurb = "PikPak cloud downloads and media library.",
            auth = AuthMode.FORM,
            colorHex = 0xFF00B3FF,
            badgeCode = "PP",
            engineTier = "extra",
            fields = listOf(
                ProviderField(key = "user", label = "Email", required = true),
                ProviderField(key = "pass", label = "Password", type = FieldType.PASSWORD, required = true, obscure = true, secret = true)
            )
        ),
        CloudProviderSpec(
            id = "yandex",
            name = "Yandex Disk",
            rcloneType = "yandex",
            category = "Cloud storage",
            blurb = "Yandex Disk cloud files and shared folders.",
            auth = AuthMode.OAUTH,
            colorHex = 0xFFFC3F1D,
            badgeCode = "YD"
        ),
        CloudProviderSpec(
            id = "jottacloud",
            name = "Jottacloud",
            rcloneType = "jottacloud",
            category = "Cloud storage",
            blurb = "Nordic cloud storage with archive support.",
            auth = AuthMode.FORM,
            colorHex = 0xFFFF6B00,
            badgeCode = "JC",
            fields = listOf(
                ProviderField(key = "user", label = "Username", required = true),
                ProviderField(key = "pass", label = "Password / Personal Login Token", type = FieldType.PASSWORD, required = true, obscure = true, secret = true)
            )
        ),
        CloudProviderSpec(
            id = "koofr",
            name = "Koofr",
            rcloneType = "koofr",
            category = "Cloud storage",
            blurb = "Koofr and compatible Storegate cloud accounts.",
            auth = AuthMode.FORM,
            colorHex = 0xFF20B46A,
            badgeCode = "KF",
            fields = listOf(
                ProviderField(
                    key = "provider",
                    label = "Service",
                    type = FieldType.SELECT,
                    defaultValue = "koofr",
                    options = listOf("koofr" to "Koofr", "storegate" to "Storegate")
                ),
                ProviderField(key = "user", label = "Email", required = true),
                ProviderField(key = "password", label = "App Password", type = FieldType.PASSWORD, required = true, obscure = true, secret = true)
            )
        ),
        CloudProviderSpec(
            id = "gphotos",
            name = "Google Photos",
            rcloneType = "googlephotos",
            category = "Photos",
            blurb = "Browse your Google Photos albums directly in Android File Manager.",
            auth = AuthMode.OAUTH,
            colorHex = 0xFFFFB800,
            badgeCode = "GP",
            fields = listOf(
                ProviderField(key = "read_only", label = "Read-only", type = FieldType.CHECKBOX, defaultValue = "true"),
                ProviderField(key = "include_archived", label = "Include archived media", type = FieldType.CHECKBOX, defaultValue = "false")
            )
        ),
        CloudProviderSpec(
            id = "iclouddrive",
            name = "iCloud Drive",
            rcloneType = "iclouddrive",
            category = "Photos",
            blurb = "Apple iCloud Drive folders on your Android phone.",
            auth = AuthMode.FORM,
            colorHex = 0xFF3D9BF7,
            badgeCode = "IC",
            engineTier = "extra",
            fields = listOf(
                ProviderField(key = "apple_id", label = "Apple ID", required = true),
                ProviderField(key = "password", label = "Password", type = FieldType.PASSWORD, required = true, obscure = true, secret = true),
                ProviderField(key = "trust_token", label = "Trust token", placeholder = "optional after 2FA", advanced = true)
            )
        ),
        CloudProviderSpec(
            id = "s3",
            name = "Amazon S3 / R2 / MinIO",
            rcloneType = "s3",
            category = "Object storage",
            blurb = "AWS S3, Cloudflare R2, MinIO or any S3-compatible bucket.",
            auth = AuthMode.FORM,
            colorHex = 0xFFFF9900,
            badgeCode = "S3",
            fields = listOf(
                ProviderField(
                    key = "provider",
                    label = "S3 Vendor",
                    type = FieldType.SELECT,
                    defaultValue = "AWS",
                    options = listOf(
                        "AWS" to "Amazon S3",
                        "Cloudflare" to "Cloudflare R2",
                        "Minio" to "MinIO",
                        "Other" to "Other S3-Compatible"
                    )
                ),
                ProviderField(key = "access_key_id", label = "Access Key ID", required = true),
                ProviderField(key = "secret_access_key", label = "Secret Access Key", type = FieldType.PASSWORD, required = true, secret = true),
                ProviderField(key = "region", label = "Region", placeholder = "us-east-1 (or 'auto' for R2)", advanced = true),
                ProviderField(key = "endpoint", label = "Endpoint URL", placeholder = "https://…r2.cloudflarestorage.com", advanced = true),
                ProviderField(key = "acl", label = "ACL", placeholder = "private", advanced = true)
            )
        ),
        CloudProviderSpec(
            id = "b2",
            name = "Backblaze B2",
            rcloneType = "b2",
            category = "Object storage",
            blurb = "High-speed Backblaze B2 object storage buckets.",
            auth = AuthMode.FORM,
            colorHex = 0xFFE21E29,
            badgeCode = "B2",
            fields = listOf(
                ProviderField(key = "account", label = "Application Key ID", required = true),
                ProviderField(key = "key", label = "Application Key", type = FieldType.PASSWORD, required = true, secret = true),
                ProviderField(key = "hard_delete", label = "Hard delete files", type = FieldType.CHECKBOX, defaultValue = "false", advanced = true)
            )
        ),
        CloudProviderSpec(
            id = "azureblob",
            name = "Azure Blob Storage",
            rcloneType = "azureblob",
            category = "Object storage",
            blurb = "Containers in a Microsoft Azure storage account.",
            auth = AuthMode.FORM,
            colorHex = 0xFF0078D4,
            badgeCode = "AZ",
            fields = listOf(
                ProviderField(key = "account", label = "Storage Account Name", required = true),
                ProviderField(key = "key", label = "Account Key", type = FieldType.PASSWORD, required = true, secret = true)
            )
        ),
        CloudProviderSpec(
            id = "gcs",
            name = "Google Cloud Storage",
            rcloneType = "googlecloudstorage",
            category = "Object storage",
            blurb = "GCS buckets in Google Cloud projects.",
            auth = AuthMode.FORM,
            colorHex = 0xFF4285F4,
            badgeCode = "GC",
            fields = listOf(
                ProviderField(key = "project_number", label = "Project Number", placeholder = "optional"),
                ProviderField(key = "anonymous", label = "Public / anonymous buckets", type = FieldType.CHECKBOX, defaultValue = "false")
            )
        ),
        CloudProviderSpec(
            id = "storj",
            name = "Storj",
            rcloneType = "storj",
            category = "Object storage",
            blurb = "Decentralised encrypted object storage.",
            auth = AuthMode.FORM,
            colorHex = 0xFF2683FF,
            badgeCode = "SJ",
            fields = listOf(
                ProviderField(key = "access_grant", label = "Access Grant", type = FieldType.PASSWORD, required = true, obscure = true, secret = true)
            )
        ),
        CloudProviderSpec(
            id = "swift",
            name = "OpenStack Swift",
            rcloneType = "swift",
            category = "Object storage",
            blurb = "Containers in an OpenStack Swift cluster.",
            auth = AuthMode.FORM,
            colorHex = 0xFFED1844,
            badgeCode = "SW",
            fields = listOf(
                ProviderField(key = "auth", label = "Auth URL", placeholder = "https://auth.example.com/v3", required = true),
                ProviderField(key = "user", label = "Username / ID", required = true),
                ProviderField(key = "key", label = "Password / API Key", type = FieldType.PASSWORD, required = true, obscure = true, secret = true),
                ProviderField(key = "tenant", label = "Tenant / Project", placeholder = "optional", advanced = true),
                ProviderField(key = "region", label = "Region", placeholder = "optional", advanced = true)
            )
        ),
        CloudProviderSpec(
            id = "webdav",
            name = "WebDAV / Nextcloud",
            rcloneType = "webdav",
            category = "Servers & NAS",
            blurb = "Nextcloud, ownCloud, Synology, Koofr and any WebDAV server.",
            auth = AuthMode.FORM,
            colorHex = 0xFF00A3E0,
            badgeCode = "WD",
            fields = listOf(
                ProviderField(key = "url", label = "WebDAV URL", placeholder = "https://cloud.example.com/remote.php/dav/files/me", required = true),
                ProviderField(
                    key = "vendor",
                    label = "Server Type",
                    type = FieldType.SELECT,
                    defaultValue = "nextcloud",
                    options = listOf(
                        "nextcloud" to "Nextcloud",
                        "owncloud" to "ownCloud",
                        "other" to "Generic WebDAV"
                    )
                ),
                ProviderField(key = "user", label = "Username", required = true),
                ProviderField(key = "pass", label = "Password / App Token", type = FieldType.PASSWORD, required = true, obscure = true, secret = true)
            )
        ),
        CloudProviderSpec(
            id = "sftp",
            name = "SFTP / SSH Server",
            rcloneType = "sftp",
            category = "Servers & NAS",
            blurb = "Linux servers, Raspberry Pi or NAS over SSH/SFTP.",
            auth = AuthMode.FORM,
            colorHex = 0xFF7C5CFF,
            badgeCode = "SF",
            fields = listOf(
                ProviderField(key = "host", label = "Host / IP", placeholder = "192.168.1.50 or nas.example.com", required = true),
                ProviderField(key = "user", label = "Username", required = true),
                ProviderField(key = "pass", label = "Password", type = FieldType.PASSWORD, obscure = true, secret = true, placeholder = "required unless using key"),
                ProviderField(key = "port", label = "Port", type = FieldType.NUMBER, defaultValue = "22", advanced = true)
            )
        ),
        CloudProviderSpec(
            id = "smb",
            name = "SMB / Windows Share",
            rcloneType = "smb",
            category = "Servers & NAS",
            blurb = "Windows shared folders, Samba & home NAS boxes on Wi-Fi/VPN.",
            auth = AuthMode.FORM,
            colorHex = 0xFF00A4EF,
            badgeCode = "SM",
            engineTier = "extra",
            fields = listOf(
                ProviderField(key = "host", label = "Host / IP", placeholder = "192.168.1.10", required = true),
                ProviderField(key = "user", label = "Username", placeholder = "guest or user", required = true),
                ProviderField(key = "pass", label = "Password", type = FieldType.PASSWORD, required = true, obscure = true, secret = true),
                ProviderField(key = "domain", label = "Domain / Workgroup", placeholder = "WORKGROUP (optional)", advanced = true),
                ProviderField(key = "port", label = "Port", type = FieldType.NUMBER, defaultValue = "445", advanced = true)
            )
        ),
        CloudProviderSpec(
            id = "ftp",
            name = "FTP / FTPS",
            rcloneType = "ftp",
            category = "Servers & NAS",
            blurb = "Classic FTP and explicit TLS hosting servers.",
            auth = AuthMode.FORM,
            colorHex = 0xFF5A6B7B,
            badgeCode = "FT",
            fields = listOf(
                ProviderField(key = "host", label = "Host", required = true),
                ProviderField(key = "user", label = "Username", required = true),
                ProviderField(key = "pass", label = "Password", type = FieldType.PASSWORD, required = true, obscure = true, secret = true),
                ProviderField(key = "port", label = "Port", type = FieldType.NUMBER, defaultValue = "21", advanced = true),
                ProviderField(key = "tls", label = "Use explicit TLS", type = FieldType.CHECKBOX, defaultValue = "false", advanced = true)
            )
        ),
        CloudProviderSpec(
            id = "seafile",
            name = "Seafile",
            rcloneType = "seafile",
            category = "Self-hosted",
            blurb = "Self-hosted Seafile libraries with encrypted folder support.",
            auth = AuthMode.FORM,
            colorHex = 0xFFF5A623,
            badgeCode = "SE",
            fields = listOf(
                ProviderField(key = "url", label = "Server URL", placeholder = "https://seafile.example.com", required = true),
                ProviderField(key = "user", label = "Email", required = true),
                ProviderField(key = "pass", label = "Password", type = FieldType.PASSWORD, required = true, obscure = true, secret = true),
                ProviderField(key = "2fa", label = "Two-factor code", placeholder = "optional", advanced = true)
            )
        ),
        CloudProviderSpec(
            id = "local",
            name = "Local Vault / Phone Folder",
            rcloneType = "local",
            category = "Self-hosted",
            blurb = "Expose an isolated app vault or local Android folder as a dedicated SAF drive.",
            auth = AuthMode.FOLDER,
            colorHex = 0xFF34D399,
            badgeCode = "LV",
            fields = listOf(
                ProviderField(
                    key = "_local_root",
                    label = "Folder path",
                    type = FieldType.FOLDER,
                    required = true,
                    placeholder = "Tap a preset vault or enter path",
                    help = "Exposes this directory as a dedicated mounted drive root in Android's File Manager."
                )
            )
        ),
        CloudProviderSpec(
            id = "http",
            name = "HTTP Directory Index",
            rcloneType = "http",
            category = "Self-hosted",
            blurb = "Mount any Caddy, Nginx or Apache directory listing as a read-only drive.",
            auth = AuthMode.FORM,
            colorHex = 0xFF94A3B8,
            badgeCode = "HT",
            fields = listOf(
                ProviderField(key = "url", label = "Base URL", placeholder = "https://files.example.com/pub/", required = true)
            )
        ),
        CloudProviderSpec(
            id = "filen",
            name = "Filen",
            rcloneType = "filen",
            category = "Extra engines",
            blurb = "End-to-end encrypted Filen cloud storage.",
            auth = AuthMode.FORM,
            colorHex = 0xFF4B4BFF,
            badgeCode = "FL",
            engineTier = "extra",
            fields = listOf(
                ProviderField(key = "user", label = "Email", required = true),
                ProviderField(key = "password", label = "Password", type = FieldType.PASSWORD, required = true, obscure = true, secret = true)
            )
        ),
        CloudProviderSpec(
            id = "internxt",
            name = "Internxt",
            rcloneType = "internxt",
            category = "Extra engines",
            blurb = "Privacy-first zero-knowledge Internxt Drive.",
            auth = AuthMode.FORM,
            colorHex = 0xFF0F62FE,
            badgeCode = "IX",
            engineTier = "extra",
            fields = listOf(
                ProviderField(key = "email", label = "Email", required = true),
                ProviderField(key = "password", label = "Password", type = FieldType.PASSWORD, required = true, obscure = true, secret = true)
            )
        ),
        CloudProviderSpec(
            id = "fichier",
            name = "1fichier",
            rcloneType = "fichier",
            category = "Extra engines",
            blurb = "1fichier high-capacity cloud storage.",
            auth = AuthMode.FORM,
            colorHex = 0xFFF5A623,
            badgeCode = "1F",
            engineTier = "extra",
            fields = listOf(
                ProviderField(key = "api_key", label = "API Key", type = FieldType.PASSWORD, required = true, secret = true)
            )
        ),
        CloudProviderSpec(
            id = "zoho",
            name = "Zoho WorkDrive",
            rcloneType = "zoho",
            category = "Extra engines",
            blurb = "Zoho WorkDrive team folders (.in, .com, .eu).",
            auth = AuthMode.OAUTH,
            colorHex = 0xFFE42527,
            badgeCode = "ZH",
            engineTier = "extra",
            fields = listOf(
                ProviderField(key = "region", label = "Region", placeholder = "in / com / eu", defaultValue = "in", advanced = true)
            )
        ),
        CloudProviderSpec(
            id = "opendrive",
            name = "OpenDrive",
            rcloneType = "opendrive",
            category = "Extra engines",
            blurb = "OpenDrive cloud storage accounts.",
            auth = AuthMode.FORM,
            colorHex = 0xFF00B0F0,
            badgeCode = "OD",
            engineTier = "extra",
            fields = listOf(
                ProviderField(key = "username", label = "Username", required = true),
                ProviderField(key = "password", label = "Password", type = FieldType.PASSWORD, required = true, obscure = true, secret = true)
            )
        ),
        CloudProviderSpec(
            id = "ulozto",
            name = "Ulož.to",
            rcloneType = "ulozto",
            category = "Extra engines",
            blurb = "Ulož.to cloud disk storage.",
            auth = AuthMode.FORM,
            colorHex = 0xFFCC0000,
            badgeCode = "UL",
            engineTier = "extra",
            fields = listOf(
                ProviderField(key = "username", label = "Username", required = true),
                ProviderField(key = "password", label = "Password", type = FieldType.PASSWORD, required = true, obscure = true, secret = true)
            )
        )
    )

    private val byId = providers.associateBy { it.id }

    val categories: List<String> = providers.map { it.category }.distinct()

    fun find(id: String): CloudProviderSpec? = byId[id]

    fun suggestMountTag(usedTags: Set<String>): String {
        val preferred = listOf("G", "T", "M", "H", "S", "N", "P", "K", "V", "X", "Z")
        for (letter in preferred + ('D'..'Z').map { it.toString() }) {
            if (letter !in usedTags) return letter
        }
        return "F"
    }
}
