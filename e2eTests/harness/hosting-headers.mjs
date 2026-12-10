/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

// The response headers an app's Firebase Hosting config (`firebase.json`, `hosting.headers`) sets
// for a request path, so the tests run the apps under the same Content-Security-Policy and
// cross-origin headers as a deployment.
//
// Like Firebase Hosting, every entry whose `source` glob matches the path applies, and when two
// entries set the same header the later one wins. Cache-Control is left out: the harness serves
// bundles that are rebuilt in place, which the long-lived caching of a deployment would hide.

import fs from 'node:fs';

const SKIPPED_HEADERS = new Set(['cache-control']);

/**
 * The regular expression for a `source` glob: `**` crosses directories, `*` stays within one,
 * `@(a|b)` is one of the alternatives, and `!(a|b)` is a path segment that is none of them.
 */
export function globToRegExp(glob) {
  let out = '';
  let i = 0;
  // Parentheses of the extended globs still open: true for the `!(` groups, which end differently.
  const groups = [];
  while (i < glob.length) {
    const rest = glob.slice(i);
    if (rest.startsWith('**/')) {
      out += '(?:.*/)?';
      i += 3;
    } else if (rest.startsWith('**')) {
      out += '.*';
      i += 2;
    } else if (rest[0] === '*') {
      out += '[^/]*';
      i += 1;
    } else if (rest.startsWith('@(')) {
      out += '(?:';
      groups.push(false);
      i += 2;
    } else if (rest.startsWith('!(')) {
      out += '(?!(?:';
      groups.push(true);
      i += 2;
    } else if (rest[0] === '|' && groups.length > 0) {
      out += '|';
      i += 1;
    } else if (rest[0] === ')' && groups.length > 0) {
      out += groups.pop() ? ')(?:/|$))[^/]*' : ')';
      i += 1;
    } else {
      out += rest[0].replace(/[.+?^${}()|[\]\\]/g, '\\$&');
      i += 1;
    }
  }
  return new RegExp(`^${out}$`);
}

/** Returns a function from a request path to the headers `firebaseJsonPath` sets for it. */
export function hostingHeaders(firebaseJsonPath) {
  const config = JSON.parse(fs.readFileSync(firebaseJsonPath, 'utf8'));
  const entries = (config.hosting?.headers ?? []).map((entry) => ({
    source: globToRegExp(entry.source),
    headers: entry.headers.filter(({ key }) => !SKIPPED_HEADERS.has(key.toLowerCase())),
  }));
  return (pathname) => {
    const result = {};
    for (const entry of entries) {
      if (!entry.source.test(pathname)) continue;
      for (const { key, value } of entry.headers) result[key.toLowerCase()] = value;
    }
    return result;
  };
}
