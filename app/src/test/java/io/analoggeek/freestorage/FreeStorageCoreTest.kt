package io.analoggeek.freestorage

import io.analoggeek.freestorage.model.AccentPreset
import io.analoggeek.freestorage.model.AccountIdentity
import io.analoggeek.freestorage.model.AppSettings
import io.analoggeek.freestorage.model.AuthMode
import io.analoggeek.freestorage.model.DriveConfig
import io.analoggeek.freestorage.model.Formatters
import io.analoggeek.freestorage.model.ProviderCatalog
import io.analoggeek.freestorage.model.SafDocId
import io.analoggeek.freestorage.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FreeStorageCoreTest {

    @Test
    fun providerCatalogContains33OneClickProviders() {
        assertEquals(33, ProviderCatalog.providers.size)
        val gdrive = ProviderCatalog.find("gdrive")
        assertNotNull(gdrive)
        assertEquals(AuthMode.OAUTH, gdrive?.auth)

        val terabox = ProviderCatalog.find("terabox")
        assertNotNull(terabox)
        assertEquals(AuthMode.COOKIE, terabox?.auth)
        assertEquals("ndus", terabox?.requiredCookieName)
    }

    @Test
    fun safDocumentIdRoundTripsAndChecksHierarchy() {
        val rootDoc = SafDocId.build("d123", "")
        assertEquals("d123:", rootDoc)
        assertEquals("d123" to "", SafDocId.parse(rootDoc))

        val nested = SafDocId.build("d123", "/Movies/2026/Interstellar.mkv/")
        assertEquals("d123:Movies/2026/Interstellar.mkv", nested)
        assertEquals("Movies/2026", SafDocId.parentPath("Movies/2026/Interstellar.mkv"))
        assertEquals("Interstellar.mkv", SafDocId.fileName("Movies/2026/Interstellar.mkv"))

        assertTrue(SafDocId.isChild("d123:", nested))
        assertTrue(SafDocId.isChild("d123:Movies", nested))
        assertFalse(SafDocId.isChild("d123:Music", nested))
        assertFalse(SafDocId.isChild("d999:", nested))
    }

    @Test
    fun semanticVersionComparisonHandlesReleaseTags() {
        assertTrue(Formatters.compareVersions("1.0.0", "1.0.1") > 0)
        assertTrue(Formatters.compareVersions("v1.0.0", "v1.2.0") > 0)
        assertEquals(0, Formatters.compareVersions("1.0.0", "v1.0.0"))
        assertTrue(Formatters.compareVersions("1.2.0", "1.1.9") < 0)
    }

    @Test
    fun secretRedactionStripsTokensAndCookies() {
        val raw = """Error with access_token=ya29.secret123 and cookie: ndus=Yv8abc999; lang=en"""
        val clean = Formatters.redactSecrets(raw)
        assertFalse(clean.contains("ya29.secret123"))
        assertFalse(clean.contains("Yv8abc999"))
        assertTrue(clean.contains("[REDACTED]"))
    }

    @Test
    fun driveAndSettingsSerializeCleanly() {
        val drive = DriveConfig(
            id = "d_abc",
            name = "Work Drive",
            providerId = "gdrive",
            rcloneType = "drive",
            remoteName = "fs_d_abc",
            mountTag = "G",
            cacheSizeGb = 16,
            readOnly = true,
            user = AccountIdentity(email = "alex@example.com", name = "Alex")
        )
        val restored = DriveConfig.fromJson(drive.toJson())
        assertEquals(drive.id, restored.id)
        assertEquals("alex@example.com", restored.user?.email)
        assertTrue(restored.readOnly)

        val settings = AppSettings(
            theme = ThemeMode.LIGHT,
            accent = AccentPreset.EMERALD,
            lowBandwidthMode = true,
            cacheMaxAge = "24h"
        )
        val restoredSettings = AppSettings.fromJson(settings.toJson())
        assertEquals(ThemeMode.LIGHT, restoredSettings.theme)
        assertEquals(AccentPreset.EMERALD, restoredSettings.accent)
        assertTrue(restoredSettings.lowBandwidthMode)
    }
}
