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

// Request and input checks for the launchpad's HTTP server. Everything here is a pure function of
// its arguments, so it can be tested without starting the server (see security.test.mjs).

import net from 'node:net';

/** Address the launchpad listens on unless another one is asked for. */
export const DEFAULT_BIND_HOST = '127.0.0.1';

const LOOPBACK_HOSTNAMES = ['localhost', '127.0.0.1', '[::1]'];
const WILDCARD_BIND_HOSTS = new Set(['0.0.0.0', '::']);

const HOSTNAME_PATTERN = /^(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)(?:\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)*$/;
const BRACKETED_IPV6_PATTERN = /^\[[0-9a-f:.]+\]$/;
const SERVER_URL_PATTERN = /^https?:\/\/[a-z0-9.\-[\]:]+(?:\/[A-Za-z0-9._~\-/%]*)?$/;
const MAX_SERVER_URL_LENGTH = 2048;

/** Parses a TCP port (1-65535) given as a decimal string or number, or returns null. */
export function parsePort(value) {
  const text = String(value ?? '').trim();
  if (!/^\d{1,5}$/.test(text)) return null;
  const port = Number(text);
  return port >= 1 && port <= 65535 ? port : null;
}

/**
 * Validates an address to listen on: `localhost` or an IPv4 or IPv6 address (without brackets).
 * Returns the address, or null when [value] is neither.
 */
export function parseBindHost(value) {
  const host = String(value ?? '').trim().toLowerCase();
  if (host === 'localhost' || net.isIP(host) !== 0) return host;
  return null;
}

/** Whether [bindHost] (as returned by [parseBindHost]) is reachable only from this machine. */
export function isLoopbackBindHost(bindHost) {
  if (bindHost === 'localhost' || bindHost === '::1') return true;
  return net.isIPv4(bindHost) && bindHost.startsWith('127.');
}

/**
 * Splits `host` or `host:port` (a `Host` header value, or a host given on the command line) into
 * `{ hostname, port }`, lower-cased, with `port` null when absent. IPv6 addresses must be in
 * brackets. Returns null for anything else, including values with a path, user info, or spaces.
 */
export function parseAuthority(value) {
  if (typeof value !== 'string') return null;
  const text = value.trim().toLowerCase();
  const match = text.match(/^(\[[^\]]*\]|[^:[\]]+)(?::(\d{1,5}))?$/);
  if (!match) return null;
  const hostname = match[1];
  if (!HOSTNAME_PATTERN.test(hostname) && !BRACKETED_IPV6_PATTERN.test(hostname)) return null;
  if (hostname.startsWith('[') && !net.isIPv6(hostname.slice(1, -1))) return null;
  if (match[2] === undefined) return { hostname, port: null };
  const port = parsePort(match[2]);
  return port === null ? null : { hostname, port };
}

/**
 * The hosts a request may name in its `Host` and `Origin` headers, as `{ hostname, port }` entries
 * (`port` null accepts any port):
 *
 * - `localhost`, `127.0.0.1`, and `[::1]` on the launchpad's port, always.
 * - The address the launchpad listens on, when it's a specific non-loopback address.
 * - Each of [extraHosts] (`host` or `host:port` strings), for a hostname or proxy the launchpad is
 *   reached through.
 *
 * Throws when an extra host isn't a valid `host` or `host:port`.
 */
export function buildAllowedHosts({ port, bindHost = DEFAULT_BIND_HOST, extraHosts = [] }) {
  const allowed = LOOPBACK_HOSTNAMES.map((hostname) => ({ hostname, port }));
  if (!isLoopbackBindHost(bindHost) && !WILDCARD_BIND_HOSTS.has(bindHost)) {
    allowed.push({ hostname: net.isIPv6(bindHost) ? `[${bindHost}]` : bindHost, port });
  }
  for (const extra of extraHosts) {
    const parsed = parseAuthority(extra);
    if (!parsed) throw new Error(`Invalid host: ${JSON.stringify(extra)}`);
    allowed.push(parsed);
  }
  return allowed;
}

function matchesAllowedHost(hostname, port, allowedHosts) {
  return allowedHosts.some(
    (entry) => entry.hostname === hostname && (entry.port === null || entry.port === port)
  );
}

/** Whether a `Host` header value names one of [allowedHosts]. A missing port means 80. */
export function isAllowedHostHeader(hostHeader, allowedHosts) {
  const parsed = parseAuthority(hostHeader);
  if (!parsed) return false;
  return matchesAllowedHost(parsed.hostname, parsed.port ?? 80, allowedHosts);
}

/**
 * Whether an `Origin` header value is an `http://` or `https://` origin on one of [allowedHosts].
 * `null` (sandboxed frames, `file:` pages) and every other scheme are refused.
 */
export function isAllowedOrigin(originHeader, allowedHosts) {
  if (typeof originHeader !== 'string') return false;
  const match = originHeader.trim().toLowerCase().match(/^(https?):\/\/([^/?#@\s]+)$/);
  if (!match) return false;
  const parsed = parseAuthority(match[2]);
  if (!parsed) return false;
  const defaultPort = match[1] === 'https' ? 443 : 80;
  return matchesAllowedHost(parsed.hostname, parsed.port ?? defaultPort, allowedHosts);
}

function firstHeader(value) {
  return Array.isArray(value) ? value[0] : value;
}

/**
 * Decides whether the server handles a request, from its method and headers (lower-cased names, as
 * in Node's `req.headers`). Returns `{ ok: true }` or `{ ok: false, status, error }`.
 *
 * - `Host` must name an allowed host, so a page on another domain that resolves to this machine
 *   (DNS rebinding) is refused.
 * - `Origin`, when sent, must be an allowed origin, so pages on other sites are refused.
 * - Requests other than `GET` and `HEAD` must also have a JSON content type, which a page on
 *   another site can't send without a CORS preflight (and the launchpad grants none), and must not
 *   be marked cross-site by the browser (`Sec-Fetch-Site`).
 */
export function checkRequest({ method, headers }, allowedHosts) {
  if (!isAllowedHostHeader(firstHeader(headers.host), allowedHosts)) {
    return { ok: false, status: 403, error: 'Host not allowed' };
  }

  const origin = firstHeader(headers.origin);
  if (origin !== undefined && !isAllowedOrigin(origin, allowedHosts)) {
    return { ok: false, status: 403, error: 'Origin not allowed' };
  }

  const verb = String(method || '').toUpperCase();
  if (verb === 'GET' || verb === 'HEAD') return { ok: true };

  if (origin === undefined) {
    const fetchSite = firstHeader(headers['sec-fetch-site']);
    if (fetchSite !== undefined && fetchSite !== 'same-origin' && fetchSite !== 'none') {
      return { ok: false, status: 403, error: 'Cross-site request not allowed' };
    }
  }

  const contentType = String(firstHeader(headers['content-type']) || '');
  if (contentType.split(';')[0].trim().toLowerCase() !== 'application/json') {
    return { ok: false, status: 415, error: 'Content-Type must be application/json' };
  }
  return { ok: true };
}

/**
 * Validates a server URL before it's written to `local.properties`. Accepts an absolute `http://`
 * or `https://` URL with a host, an optional port, and an optional path; refuses user info, a
 * query, a fragment, whitespace, control characters, backslashes, and anything else that could
 * start another line or be read as an escape in a properties file.
 *
 * Returns `{ ok: true, url }` with the URL to write (normalized, without a trailing slash), or
 * `{ ok: false, error }`.
 */
export function validateServerUrl(value) {
  const fail = (error) => ({ ok: false, error });
  if (typeof value !== 'string') return fail('The URL must be a string');
  if (value.length === 0 || value.length > MAX_SERVER_URL_LENGTH) {
    return fail(`The URL must be 1 to ${MAX_SERVER_URL_LENGTH} characters long`);
  }
  // Checked before parsing: the URL parser drops tabs and newlines and rewrites backslashes.
  if (!/^[\x21-\x7e]+$/.test(value) || value.includes('\\')) {
    return fail('The URL must not contain whitespace, control, non-ASCII, or backslash characters');
  }

  let parsed;
  try {
    parsed = new URL(value);
  } catch (_) {
    return fail('The URL is not a valid absolute URL');
  }
  if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
    return fail('The URL must start with http:// or https://');
  }
  if (!/^https?:\/\//i.test(value)) return fail('The URL must start with http:// or https://');
  if (!parsed.hostname) return fail('The URL must have a host');
  if (parsed.username || parsed.password || value.includes('@')) {
    return fail('The URL must not contain user info');
  }
  if (parsed.search || parsed.hash || value.includes('?') || value.includes('#')) {
    return fail('The URL must not have a query or fragment');
  }

  const pathname = parsed.pathname.replace(/\/+$/, '');
  const url = `${parsed.origin}${pathname}`;
  if (!SERVER_URL_PATTERN.test(url)) return fail('The URL contains characters that are not allowed');
  return { ok: true, url };
}
