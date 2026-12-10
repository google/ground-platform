/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */

(async function () {
  const statusText = document.getElementById('status-text');
  const otaBtn = document.getElementById('ota-install-btn');
  const ipaBtn = document.getElementById('ipa-download-btn');
  const otaHelp = document.getElementById('ota-help');
  const sideloadHelp = document.getElementById('sideload-help');
  const missingHelp = document.getElementById('missing-help');
  const hostLabel = document.getElementById('host-label');

  hostLabel.textContent = window.location.host || '';

  async function isHostedBinary(path, kind) {
    try {
      const response = await fetch(path, {
        method: 'GET',
        cache: 'no-store',
        headers: { Range: 'bytes=0-63' },
      });
      if (!response.ok) return false;
      const contentType = (response.headers.get('content-type') || '').toLowerCase();
      // Reject SPA HTML fallbacks even if a host overrides Content-Type on the URL.
      if (contentType.includes('text/html')) {
        if (response.body) response.body.cancel().catch(function () {});
        return false;
      }
      if (!response.body) return false;
      const reader = response.body.getReader();
      const result = await reader.read();
      reader.cancel().catch(function () {});
      const bytes = result && result.value;
      if (!bytes || bytes.length < 4) return false;
      if (kind === 'ipa') {
        // An .ipa is a ZIP archive starting with the local file header signature (PK\x03\x04).
        return bytes[0] === 0x50 && bytes[1] === 0x4b && bytes[2] === 0x03 && bytes[3] === 0x04;
      }
      if (kind === 'plist') {
        if (!contentType.includes('xml')) return false;
        const head = new TextDecoder().decode(bytes.subarray(0, 64)).trimStart().toLowerCase();
        return head.startsWith('<?xml') || head.startsWith('<plist');
      }
      return true;
    } catch (e) {
      return false;
    }
  }

  const [hasIpa, hasManifest] = await Promise.all([
    isHostedBinary('./collect-one.ipa', 'ipa'),
    isHostedBinary('./collect-one-ios.plist', 'plist'),
  ]);

  const isHttps = window.location.protocol === 'https:';

  if (hasIpa && hasManifest && isHttps) {
    const manifestUrl = new URL('collect-one-ios.plist', window.location.origin + '/').href;
    otaBtn.href = 'itms-services://?action=download-manifest&url=' + manifestUrl;
    otaBtn.hidden = false;
    ipaBtn.hidden = false;
    otaHelp.hidden = false;
    sideloadHelp.hidden = false;
    statusText.textContent = 'Install directly in Safari on iOS or download the .ipa file to sideload.';
  } else if (hasIpa) {
    ipaBtn.className = 'btn btn-primary';
    ipaBtn.hidden = false;
    sideloadHelp.hidden = false;
    statusText.textContent = isHttps
      ? 'Download the .ipa file to sideload onto an iOS device.'
      : 'Download the .ipa file to sideload (one-tap Safari install requires HTTPS).';
  } else {
    missingHelp.hidden = false;
    statusText.textContent = 'Build collect-one.ipa on macOS and stage it alongside this deployment.';
  }
})();
