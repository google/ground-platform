/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

// Run with: node --test devTools/launchpad/security.test.mjs

import assert from 'node:assert/strict';
import { test } from 'node:test';
import {
  DEFAULT_BIND_HOST,
  buildAllowedHosts,
  checkRequest,
  isAllowedHostHeader,
  isAllowedOrigin,
  isLoopbackBindHost,
  parseAuthority,
  parseBindHost,
  parsePort,
  validateServerUrl
} from './security.mjs';

const PORT = 8099;
const loopbackOnly = buildAllowedHosts({ port: PORT });

function request(method, headers) {
  return checkRequest({ method, headers }, loopbackOnly);
}

const JSON_TYPE = { 'content-type': 'application/json' };

test('listens on the loopback address by default', () => {
  assert.equal(DEFAULT_BIND_HOST, '127.0.0.1');
  assert.equal(isLoopbackBindHost(DEFAULT_BIND_HOST), true);
});

test('isLoopbackBindHost tells loopback addresses from the rest', () => {
  for (const host of ['127.0.0.1', '127.1.2.3', '::1', 'localhost']) {
    assert.equal(isLoopbackBindHost(host), true, host);
  }
  for (const host of ['0.0.0.0', '::', '192.168.1.5', '10.0.0.1', 'fe80::1']) {
    assert.equal(isLoopbackBindHost(host), false, host);
  }
});

test('parseBindHost accepts localhost and IP addresses only', () => {
  assert.equal(parseBindHost('127.0.0.1'), '127.0.0.1');
  assert.equal(parseBindHost('0.0.0.0'), '0.0.0.0');
  assert.equal(parseBindHost('::1'), '::1');
  assert.equal(parseBindHost('LOCALHOST'), 'localhost');
  for (const bad of ['', 'example.com', '127.0.0.1:80', '[::1]', '1.2.3', 'a b', undefined]) {
    assert.equal(parseBindHost(bad), null, String(bad));
  }
});

test('parsePort accepts 1 to 65535 only', () => {
  assert.equal(parsePort('8099'), 8099);
  assert.equal(parsePort(1), 1);
  assert.equal(parsePort('65535'), 65535);
  for (const bad of ['0', '65536', '-1', '80a', '', ' ', '8e3', '1.5', undefined, null]) {
    assert.equal(parsePort(bad), null, String(bad));
  }
});

test('parseAuthority splits host and port and refuses anything else', () => {
  assert.deepEqual(parseAuthority('LocalHost:8099'), { hostname: 'localhost', port: 8099 });
  assert.deepEqual(parseAuthority('example.com'), { hostname: 'example.com', port: null });
  assert.deepEqual(parseAuthority('[::1]:8099'), { hostname: '[::1]', port: 8099 });
  for (const bad of [
    '',
    'localhost:',
    'localhost:0',
    'localhost:99999',
    'localhost:80:80',
    'user@localhost',
    'localhost/path',
    'local host',
    'localhost\r\nX: y',
    '::1',
    '[zz]',
    '-bad-.example',
    undefined,
    42
  ]) {
    assert.equal(parseAuthority(bad), null, String(bad));
  }
});

test('by default only loopback names on the launchpad port are allowed hosts', () => {
  for (const host of ['localhost:8099', '127.0.0.1:8099', '[::1]:8099', 'LOCALHOST:8099']) {
    assert.equal(isAllowedHostHeader(host, loopbackOnly), true, host);
  }
  for (const host of [
    'localhost',
    'localhost:8080',
    '127.0.0.1:9000',
    'evil.example:8099',
    'localhost.evil.example:8099',
    '192.168.1.5:8099',
    '0.0.0.0:8099',
    '',
    undefined
  ]) {
    assert.equal(isAllowedHostHeader(host, loopbackOnly), false, String(host));
  }
});

test('a port-less Host header means port 80', () => {
  const onPort80 = buildAllowedHosts({ port: 80 });
  assert.equal(isAllowedHostHeader('localhost', onPort80), true);
  assert.equal(isAllowedHostHeader('localhost:8099', onPort80), false);
});

test('listening on a specific address allows that address; a wildcard allows nothing more', () => {
  const specific = buildAllowedHosts({ port: PORT, bindHost: '192.168.1.5' });
  assert.equal(isAllowedHostHeader('192.168.1.5:8099', specific), true);
  assert.equal(isAllowedHostHeader('192.168.1.6:8099', specific), false);
  assert.equal(isAllowedHostHeader('localhost:8099', specific), true);

  const ipv6 = buildAllowedHosts({ port: PORT, bindHost: 'fd00::5' });
  assert.equal(isAllowedHostHeader('[fd00::5]:8099', ipv6), true);

  for (const bindHost of ['0.0.0.0', '::']) {
    const wildcard = buildAllowedHosts({ port: PORT, bindHost });
    assert.deepEqual(wildcard, loopbackOnly);
    assert.equal(isAllowedHostHeader('workstation.example:8099', wildcard), false);
  }
});

test('extra hosts are allowed on any port, or on the one given', () => {
  const allowed = buildAllowedHosts({
    port: PORT,
    extraHosts: ['Workstation.Example', '8099-proxy.example:443']
  });
  assert.equal(isAllowedHostHeader('workstation.example:8099', allowed), true);
  assert.equal(isAllowedHostHeader('workstation.example', allowed), true);
  assert.equal(isAllowedHostHeader('8099-proxy.example:443', allowed), true);
  assert.equal(isAllowedHostHeader('8099-proxy.example:8099', allowed), false);
  assert.equal(isAllowedHostHeader('other.example:8099', allowed), false);
  assert.equal(isAllowedOrigin('https://workstation.example', allowed), true);
  assert.equal(isAllowedOrigin('https://8099-proxy.example', allowed), true);
  assert.equal(isAllowedOrigin('http://8099-proxy.example', allowed), false);
});

test('buildAllowedHosts refuses malformed extra hosts', () => {
  for (const bad of ['http://example.com', 'a b', '*', 'example.com/path', '']) {
    assert.throws(() => buildAllowedHosts({ port: PORT, extraHosts: [bad] }), /Invalid host/, bad);
  }
});

test('only the launchpad origin is an allowed origin', () => {
  for (const origin of ['http://localhost:8099', 'http://127.0.0.1:8099', 'http://[::1]:8099']) {
    assert.equal(isAllowedOrigin(origin, loopbackOnly), true, origin);
  }
  for (const origin of [
    'https://evil.example',
    'http://evil.example:8099',
    'http://localhost:8092',
    'http://localhost',
    'https://localhost',
    'http://localhost:8099.evil.example',
    'http://localhost:8099@evil.example',
    'http://localhost:8099/path',
    'ftp://localhost:8099',
    'null',
    '',
    undefined
  ]) {
    assert.equal(isAllowedOrigin(origin, loopbackOnly), false, String(origin));
  }
});

test('same-origin page requests are accepted', () => {
  assert.deepEqual(request('GET', { host: 'localhost:8099' }), { ok: true });
  assert.deepEqual(
    request('POST', { host: 'localhost:8099', origin: 'http://localhost:8099', ...JSON_TYPE }),
    { ok: true }
  );
  assert.deepEqual(
    request('POST', {
      host: '127.0.0.1:8099',
      origin: 'http://127.0.0.1:8099',
      'sec-fetch-site': 'same-origin',
      'content-type': 'application/json; charset=utf-8'
    }),
    { ok: true }
  );
});

test('requests from scripts, which send no Origin, are accepted with a JSON content type', () => {
  assert.deepEqual(request('POST', { host: 'localhost:8099', ...JSON_TYPE }), { ok: true });
});

test('requests addressed to another host are refused (DNS rebinding)', () => {
  for (const method of ['GET', 'POST']) {
    const verdict = request(method, { host: 'evil.example:8099', ...JSON_TYPE });
    assert.equal(verdict.ok, false);
    assert.equal(verdict.status, 403);
    assert.match(verdict.error, /Host/);
  }
  assert.equal(request('GET', {}).status, 403);
});

test('requests from another origin are refused, whatever the method', () => {
  for (const method of ['GET', 'HEAD', 'POST', 'OPTIONS', 'PUT', 'DELETE']) {
    const verdict = request(method, {
      host: 'localhost:8099',
      origin: 'https://evil.example',
      ...JSON_TYPE
    });
    assert.equal(verdict.ok, false, method);
    assert.equal(verdict.status, 403, method);
    assert.match(verdict.error, /Origin/);
  }
  assert.equal(request('POST', { host: 'localhost:8099', origin: 'null', ...JSON_TYPE }).status, 403);
  // Another local dev server (the web console's port) is another origin too.
  assert.equal(
    request('POST', { host: 'localhost:8099', origin: 'http://localhost:8092', ...JSON_TYPE }).status,
    403
  );
});

test('state-changing requests marked cross-site by the browser are refused', () => {
  for (const site of ['cross-site', 'same-site']) {
    const verdict = request('POST', { host: 'localhost:8099', 'sec-fetch-site': site, ...JSON_TYPE });
    assert.equal(verdict.status, 403, site);
  }
  assert.deepEqual(
    request('POST', { host: 'localhost:8099', 'sec-fetch-site': 'none', ...JSON_TYPE }),
    { ok: true }
  );
});

test('state-changing requests need a JSON content type', () => {
  const base = { host: 'localhost:8099', origin: 'http://localhost:8099' };
  for (const contentType of [
    undefined,
    '',
    'text/plain',
    'application/x-www-form-urlencoded',
    'multipart/form-data; boundary=x',
    'text/plain; application/json',
    'application/jsonx'
  ]) {
    const headers = contentType === undefined ? base : { ...base, 'content-type': contentType };
    const verdict = request('POST', headers);
    assert.equal(verdict.ok, false, String(contentType));
    assert.equal(verdict.status, 415, String(contentType));
  }
  assert.deepEqual(request('POST', { ...base, 'content-type': 'Application/JSON' }), { ok: true });
  // Reads don't need one.
  assert.deepEqual(request('GET', base), { ok: true });
});

test('validateServerUrl accepts http and https URLs and normalizes them', () => {
  const cases = {
    'http://localhost:8080': 'http://localhost:8080',
    'http://localhost:8080/': 'http://localhost:8080',
    'HTTP://LocalHost:8080': 'http://localhost:8080',
    'http://10.0.2.2:8080': 'http://10.0.2.2:8080',
    'http://[::1]:8080': 'http://[::1]:8080',
    'https://service-abc123.a.run.app': 'https://service-abc123.a.run.app',
    'https://example.com:443/api/v1/': 'https://example.com/api/v1',
    'https://example.com/a%20b': 'https://example.com/a%20b',
    // The URL parser percent-encodes quotes in a path.
    'http://example.com/"quoted"': 'http://example.com/%22quoted%22'
  };
  for (const [input, url] of Object.entries(cases)) {
    assert.deepEqual(validateServerUrl(input), { ok: true, url }, input);
  }
});

test('validateServerUrl refuses values that could add lines or escapes to local.properties', () => {
  for (const bad of [
    'http://localhost:8080\nMAPBOX_ACCESS_TOKEN=x',
    'http://localhost:8080\r\nFOO=bar',
    'http://localhost:8080/\u2028FOO=bar',
    'http://localhost:8080\\\nFOO=bar',
    'http://localhost:8080/\\u000aFOO=bar',
    'http://localhost:8080/a\tb',
    'http://localhost:8080/a b',
    ' http://localhost:8080',
    'http://localhost:8080\0'
  ]) {
    const result = validateServerUrl(bad);
    assert.equal(result.ok, false, JSON.stringify(bad));
    assert.equal(typeof result.error, 'string');
  }
});

test('validateServerUrl refuses other schemes, shapes, and types', () => {
  for (const bad of [
    '',
    'localhost:8080',
    '//localhost:8080',
    '/etc/passwd',
    'file:///etc/passwd',
    'javascript:alert(1)',
    'ftp://example.com',
    'http://',
    'http:localhost:8080',
    'http://user:pass@example.com',
    'http://user@example.com',
    'http://example.com/?q=1',
    'http://example.com/#frag',
    'http://example.com?',
    'http://example.com/$&',
    "http://example.com/$'",
    'http://example.com/a;b',
    'http://exa mple.com',
    'http://example.com:99999',
    `http://example.com/${'a'.repeat(2048)}`,
    undefined,
    null,
    8080,
    ['http://localhost:8080'],
    { url: 'http://localhost:8080' }
  ]) {
    assert.equal(validateServerUrl(bad).ok, false, JSON.stringify(bad));
  }
});
