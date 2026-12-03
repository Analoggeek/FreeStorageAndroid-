#!/usr/bin/env node
// Automated verification suite for the FreeStorage 3D Website & Android v1.3.0 consistency.

import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');

test('version.json matches Android v1.3.0 and website metadata', async () => {
  const versionJson = JSON.parse(await fs.readFile(path.join(ROOT, 'version.json'), 'utf8'));
  assert.equal(versionJson.version, '1.3.0');
  assert.equal(versionJson.versionCode, 130);
  assert.equal(versionJson.packageId, 'io.analoggeek.freestorage');

  const html = await fs.readFile(path.join(ROOT, 'index.html'), 'utf8');
  assert.match(html, new RegExp(versionJson.version.replace(/\./g, '\\.')));
  assert.match(html, /FreeStorage-1\.3\.0-arm64-v8a\.apk/);
  assert.match(html, /assets\/logo\.png/);
  assert.match(html, /DocumentsProvider/);
});

test('custom brand logo assets, pure External Storage architecture, and 3D website files exist', async () => {
  for (const rel of [
    'index.html',
    'styles.css',
    'site.js',
    'assets/logo.png',
    'app/src/main/res/drawable-nodpi/app_logo.png',
    'app/src/main/res/mipmap-xxxhdpi/ic_launcher.png',
    'app/src/main/java/io/analoggeek/freestorage/ui/components/ProviderBrandIcon.kt',
    'app/src/main/java/io/analoggeek/freestorage/saf/FreeStorageDocumentsProvider.kt',
    'app/src/main/java/io/analoggeek/freestorage/saf/FileManagerLauncher.kt',
    'robots.txt',
    'sitemap.xml',
  ]) {
    const stat = await fs.stat(path.join(ROOT, rel));
    assert.ok(stat.size > 20, `${rel} should be non-empty`);
  }

  // Ensure local folder-mirroring bridge was completely removed
  await assert.rejects(
    fs.stat(path.join(ROOT, 'app/src/main/java/io/analoggeek/freestorage/engine/InternalStorageMountBridge.kt')),
    'InternalStorageMountBridge.kt must not exist in v1.3.0'
  );

  const css = await fs.readFile(path.join(ROOT, 'styles.css'), 'utf8');
  assert.match(css, /preserve-3d/, 'CSS should include 3D preserve-3d stage');
  assert.match(css, /@container/, 'CSS should include responsive container queries');
  assert.match(css, /prefers-reduced-motion/, 'CSS should honor reduced motion');
});

test('Android manifest declares Low-Latency Wi-Fi Lock, SAF External Storage Volume, and zero MANAGE_EXTERNAL_STORAGE', async () => {
  const manifest = await fs.readFile(path.join(ROOT, 'app/src/main/AndroidManifest.xml'), 'utf8');
  assert.doesNotMatch(manifest, /android\.permission\.MANAGE_EXTERNAL_STORAGE/);
  assert.match(manifest, /android\.permission\.ACCESS_WIFI_STATE/);
  assert.match(manifest, /android\.permission\.WAKE_LOCK/);
  assert.match(manifest, /android\.content\.action\.DOCUMENTS_PROVIDER/);
  assert.match(manifest, /io\.analoggeek\.freestorage\.documents/);
  assert.match(manifest, /INSTALL_SHORTCUT/);
  assert.match(manifest, /android\.permission\.REQUEST_INSTALL_PACKAGES/);
  assert.match(manifest, /FreeStorageMountService/);
  assert.match(manifest, /extractNativeLibs="true"/);
});
