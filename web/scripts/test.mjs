/**
 * Copyright 2026 The Ground Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *    https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import { spawnSync } from 'node:child_process';
import { rmSync, writeFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { getHeapStatistics } from 'node:v8';

const webDir = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const mapsApiPath = join(webDir, 'google-maps-api.js');
const mapsApiUrl =
  'https://maps.googleapis.com/maps/api/js?sensor=false&libraries=geometry,marker';

// The test build needs more than Node's 2 GB default heap on 8 GB machines.
const minHeapMb = 4096;

function runNode(script, args = [], env = process.env) {
  const { status, error } = spawnSync(process.execPath, [script, ...args], {
    cwd: webDir,
    stdio: 'inherit',
    env,
  });
  if (error) throw error;
  return status ?? 1;
}

function timestamp() {
  const d = new Date();
  const pad = n => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

async function downloadMapsApi() {
  console.log('Downloading Google Maps API for testing...');
  let body = '';
  try {
    const response = await fetch(mapsApiUrl);
    if (!response.ok) throw new Error(`HTTP ${response.status}`);
    body = await response.text();
  } catch (error) {
    console.warn(
      `Warning: could not download the Google Maps API: ${error.message}`
    );
  }
  writeFileSync(mapsApiPath, `// Download time: ${timestamp()}\n${body}`);
}

const require = createRequire(import.meta.url);
const ngArgs = ['test', ...process.argv.slice(2)];

// Without an explicit --watch=false, headless runs can fail with "Some of your
// tests did a full page reload!" (angular/angular-cli#28271).
const { isHeadless } = require('../karma.conf.js');
if (isHeadless && !ngArgs.some(arg => /^--(no-)?watch(=|$)/.test(arg))) {
  ngArgs.push('--watch=false');
}

function ngEnv() {
  const nodeOptions = process.env.NODE_OPTIONS ?? '';
  const heapMb = getHeapStatistics().heap_size_limit / 2 ** 20;
  if (heapMb >= minHeapMb || nodeOptions.includes('--max-old-space-size')) {
    return process.env;
  }
  return {
    ...process.env,
    NODE_OPTIONS: `${nodeOptions} --max-old-space-size=${minHeapMb}`.trim(),
  };
}

let exitCode = runNode(
  join(webDir, '..', 'scripts', 'generate-build-info.mjs')
);
if (exitCode === 0) {
  await downloadMapsApi();
  try {
    const ngBin = join(
      dirname(require.resolve('@angular/cli/package.json')),
      'bin',
      'ng.js'
    );
    exitCode = runNode(ngBin, ngArgs, ngEnv());
  } finally {
    rmSync(mapsApiPath, { force: true });
  }
}
process.exit(exitCode);
