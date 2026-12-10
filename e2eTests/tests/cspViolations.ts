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

import type { Page } from '@playwright/test';

/** What a page did against its Content-Security-Policy (the hosting headers the harness serves). */
export interface CspViolation {
  /** `enforce`: the browser blocked it. `report`: the report-only policy would have. */
  disposition: 'enforce' | 'report';
  /** The directive it broke, for example `connect-src`. */
  directive: string;
  /** What was loaded: the origin of a URL, or a keyword such as `inline` or `eval`. */
  blocked: string;
  /** How many times. */
  count: number;
}

/**
 * Records the Content-Security-Policy violations of [page] from now on, and returns a function that
 * lists them, one entry per disposition, directive and blocked origin.
 *
 * Violations in the page arrive as `securitypolicyviolation` events. Those in workers only show up
 * in the console, so console messages about the policy are recorded too, with `(console)` after
 * the directive; a violation in the page is therefore listed both ways.
 */
export async function recordCspViolations(page: Page): Promise<() => CspViolation[]> {
  const violations = new Map<string, CspViolation>();
  const add = (disposition: CspViolation['disposition'], directive: string, blocked: string) => {
    const key = `${disposition} ${directive} ${blocked}`;
    const known = violations.get(key);
    if (known) known.count++;
    else violations.set(key, { disposition, directive, blocked, count: 1 });
  };
  await page.exposeBinding(
    '__collectOneCspViolation',
    (_source, disposition: CspViolation['disposition'], directive: string, blockedUri: string) =>
      add(disposition, directive, originOf(blockedUri)),
  );
  await page.addInitScript(() => {
    document.addEventListener('securitypolicyviolation', (event) => {
      const report = (window as unknown as Record<string, (...args: string[]) => void>)
        .__collectOneCspViolation;
      report(event.disposition, event.effectiveDirective, event.blockedURI);
    });
  });
  page.on('console', (message) => {
    const text = message.text();
    if (!text.includes('Content Security Policy')) return;
    const reportOnly = /\[Report Only\]|report-only/i.test(text);
    const directive = /directive:? "([a-z-]+)/.exec(text)?.[1] ?? 'unknown';
    const url = /'([a-z]+:[^']*)'/.exec(text)?.[1];
    add(reportOnly ? 'report' : 'enforce', `${directive} (console)`, url ? originOf(url) : text);
  });
  return () => [...violations.values()];
}

/** The origin of [uri], or [uri] itself when it isn't a URL (`inline`, `eval`, `data`, ...). */
function originOf(uri: string): string {
  try {
    const { origin, protocol } = new URL(uri);
    return origin === 'null' ? protocol : origin;
  } catch {
    return uri;
  }
}
