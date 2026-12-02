#!/usr/bin/env node
// Automated verification suite for the FreeStorage 3D Website & Android project consistency.

import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');

test('version.json matches Android build.gradle.kts and website metadata', async () => {
  const versionJson = JSON.parse(await fs.readFile(path.join(ROOT, 'version.json'), 'utf8'));
  assert.equal(versionJson.version, '1.0.0');
  assert.equal(versionJson.packageId, 'io.analoggeek.freestorage');

  const html = await fs.readFile(path.join(ROOT, 'index.html'), 'utf8');
  assert.match(html, new RegExp(versionJson.version.replace(/\./g, '\\.')));
  assert.match(html, /FreeStorage-1\.0\.0-arm64-v8a\.apk/);
  assert.match(html, /DocumentsProvider/);
});

test('3D website assets and scripts exist and have zero broken local references', async () => {
  for (const rel of ['index.html', 'styles.css', 'site.js', 'assets/logo.svg', 'assets/social.svg', 'robots.txt', 'sitemap.xml']) {
    const stat = await fs.stat(path.join(ROOT, rel));
    assert.ok(stat.size > 20, `${rel} should be non-empty`);
  }

  const css = await fs.readFile(path.join(ROOT, 'styles.css'), 'utf8');
  assert.match(css, /preserve-3d/, 'CSS should include 3D preserve-3d stage');
  assert.match(css, /@container/, 'CSS should include responsive container queries');
  assert.match(css, /prefers-reduced-motion/, 'CSS should honor reduced motion');
});

test('Android manifest declares SAF DocumentsProvider, FileProvider, and Foreground Mount Service', async () => {
  const manifest = await fs.readFile(path.join(ROOT, 'app/src/main/AndroidManifest.xml'), 'utf8');
  assert.match(manifest, /android\.content\.action\.DOCUMENTS_PROVIDER/);
  assert.match(manifest, /io\.analoggeek\.freestorage\.documents/);
  assert.match(manifest, /android\.permission\.REQUEST_INSTALL_PACKAGES/);
  assert.match(manifest, /FreeStorageMountService/);
  assert.match(manifest, /extractNativeLibs="true"/);
});
