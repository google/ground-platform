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

import { test as base, expect, type Locator, type Page } from '@playwright/test';
import { SERVER_URL } from '../harness/config.mjs';
import { recordCspViolations } from './cspViolations';

/** How long the server must have no calls in flight for the app to count as idle. */
const QUIET_MS = 750;

/** How long [expectScreen] keeps retrying before it reports the difference. */
const SCREEN_TIMEOUT_MS = 30_000;

/** Calls to the server in flight, and when the last one ended, per page. */
const serviceCalls = new WeakMap<Page, { inFlight: number; lastActivity: number }>();

export const test = base.extend({
  page: async ({ page }, use, testInfo) => {
    const reset = await fetch(`${SERVER_URL}/debug/reset`, { method: 'POST' });
    if (!reset.ok) {
      throw new Error(`POST /debug/reset failed: ${reset.status} ${reset.statusText}`);
    }

    // Only the local apps and the server. Without the Mapbox GL JS script the maps fall back
    // to Compose's own renderer, and Compose uses the fonts bundled with the app, so nothing on
    // screen depends on the network. Fulfilling external requests with 404 instead of aborting
    // avoids browser fetch() rejections in background thumbnail loaders.
    await page.route('**/*', (route) => {
      const { hostname } = new URL(route.request().url());
      return hostname === '127.0.0.1' || hostname === 'localhost'
        ? route.continue()
        : route.fulfill({ status: 404, body: '' });
    });
    const calls = { inFlight: 0, lastActivity: Date.now() };
    serviceCalls.set(page, calls);
    const isServiceCall = (url: string) => url.startsWith(SERVER_URL);
    page.on('request', (request) => {
      if (!isServiceCall(request.url())) return;
      calls.inFlight++;
      calls.lastActivity = Date.now();
    });
    const onDone = (request: { url(): string }) => {
      if (!isServiceCall(request.url())) return;
      calls.inFlight--;
      calls.lastActivity = Date.now();
    };
    page.on('requestfinished', onDone);
    page.on('requestfailed', onDone);
    const cspViolations = await recordCspViolations(page);
    await use(page);

    // The apps are served with their hosting headers. Anything the enforced policy blocked fails
    // the test; what only the report-only policy objects to is attached to the test's report,
    // except calls to the tests' server, whose address no hosting config can name.
    const violations = cspViolations();
    const reportOnly = violations.filter(
      (v) => v.disposition === 'report' && v.blocked !== new URL(SERVER_URL).origin,
    );
    if (reportOnly.length > 0) {
      await testInfo.attach('csp-report-only-violations', {
        body: JSON.stringify(reportOnly, null, 2),
        contentType: 'application/json',
      });
    }
    expect(
      violations.filter((v) => v.disposition === 'enforce'),
      'violations of the enforced Content-Security-Policy',
    ).toEqual([]);
  },
});

/**
 * Compose draws the whole UI into one canvas and mirrors its semantics into a hidden accessibility
 * tree, so tests find nodes with Playwright's role and text locators, then press where the node is
 * drawn: the canvas sits on top of the accessibility tree and receives the real pointer events.
 */
export async function tap(page: Page, locator: Locator): Promise<void> {
  const node = locator.first();
  await node.waitFor();
  const box = await node.boundingBox();
  if (!box) throw new Error(`${locator} has no bounds`);
  await page.mouse.click(box.x + box.width / 2, box.y + box.height / 2);
}

/**
 * Scrolls the Terms of Service text to the bottom, ticks the agreement checkbox, and clicks
 * Continue.
 */
export async function acceptTermsOfService(page: Page): Promise<void> {
  const checkbox = page.getByRole('checkbox', {
    name: 'I have read and agree to the Open Foris Ground Terms of Service.',
  });
  const continueButton = page.getByRole('button', { name: 'Continue', exact: true });
  await expect(checkbox).toBeVisible();
  await expect(continueButton).toBeVisible();

  const termsStart = page.getByText(/Lorem ipsum/).first();
  await termsStart.waitFor();
  const box = await termsStart.boundingBox();
  if (!box) throw new Error('Terms of Service text has no bounds');
  await page.mouse.move(box.x + box.width / 2, box.y + box.height / 2);
  await expect
    .poll(
      async () => {
        if (await checkbox.isEnabled()) return true;
        await page.mouse.wheel(0, 1_500);
        return checkbox.isEnabled();
      },
      { intervals: [100], timeout: 10_000 },
    )
    .toBe(true);
  await expect(checkbox).toBeEnabled();
  await tap(page, checkbox);
  await expect(continueButton).toBeEnabled();
  await tap(page, continueButton);
}

/**
 * Waits until the app has made no calls to the server for a moment, counting from now
 * at the earliest, so calls that an action just triggered have time to start.
 */
export async function waitForServiceIdle(page: Page): Promise<void> {
  const calls = serviceCalls.get(page)!;
  const start = Date.now();
  await expect
    .poll(
      () =>
        calls.inFlight === 0 && Date.now() - Math.max(calls.lastActivity, start) >= QUIET_MS,
      { intervals: [100], timeout: SCREEN_TIMEOUT_MS },
    )
    .toBe(true);
}

/**
 * Checks the page against the golden [name] once the app is idle.
 *
 * Playwright's screenshot assertion stops at the first stable screenshot, and a busy Wasm main
 * thread (for example while it applies a sync response) briefly looks stable. So this retries
 * until the screen matches or [SCREEN_TIMEOUT_MS] passes, and only then reports the difference.
 */
export async function expectScreen(page: Page, name: string): Promise<void> {
  await waitForServiceIdle(page);
  let missingGoldenError: unknown;
  await expect(async () => {
    try {
      await expect(page).toHaveScreenshot(name, { timeout: 5_000 });
    } catch (error) {
      // A missing golden won't appear by waiting.
      if (String(error).includes("doesn't exist")) {
        missingGoldenError = error;
        return;
      }
      throw error;
    }
  }).toPass({ intervals: [500], timeout: SCREEN_TIMEOUT_MS });
  if (missingGoldenError) throw missingGoldenError;
}

export { expect };
