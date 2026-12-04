/**
 * Copyright 2026 The Ground Authors.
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

// Runs a command against a throwaway Firestore emulator:
//
//   node scripts/firestore-emulator-exec.mjs [--rules=<file>] -- <command...>
//
// The command runs in the current directory with FIRESTORE_EMULATOR_HOST and
// GCLOUD_PROJECT set. Ports are picked at random so runs don't collide with
// each other or with a long-running emulator suite.

import { spawn } from 'node:child_process';
import fs from 'node:fs/promises';
import { createRequire } from 'node:module';
import net from 'node:net';
import os from 'node:os';
import path from 'node:path';
import process from 'node:process';
import { fileURLToPath } from 'node:url';

const require = createRequire(import.meta.url);

const separator = process.argv.indexOf('--');
if (separator < 0 || separator === process.argv.length - 1) {
  console.error(
    'Usage: firestore-emulator-exec.mjs [--rules=<file>] -- <command...>'
  );
  process.exit(2);
}
const options = Object.fromEntries(
  process.argv
    .slice(2, separator)
    .map(arg => arg.replace(/^--/, '').split(/=(.*)/s).slice(0, 2))
);
const command = process.argv.slice(separator + 1);

// Leaves plain words unquoted: on Windows, a quoted command name breaks the
// .cmd shims that package managers put on PATH.
function quote(args) {
  return args
    .map(arg => (/^[\w./:=@+-]+$/.test(arg) ? arg : JSON.stringify(arg)))
    .join(' ');
}

function run(file, args, spawnOptions) {
  return new Promise((resolve, reject) => {
    const child = spawn(file, args, { stdio: 'inherit', ...spawnOptions });
    child.on('error', reject);
    child.on('close', code => resolve(code ?? 1));
  });
}

function getFreePort() {
  return new Promise((resolve, reject) => {
    const server = net.createServer();
    server.unref();
    server.on('error', reject);
    server.listen(0, '127.0.0.1', () => {
      const { port } = server.address();
      server.close(err => (err ? reject(err) : resolve(port)));
    });
  });
}

if (options.cwd) {
  // Started by emulators:exec below, which runs in a temp directory so the
  // emulator's debug logs don't land in the repo: go back to the caller's.
  process.exitCode = await run(quote(command), [], {
    cwd: options.cwd,
    shell: true,
  });
} else {
  const [firestorePort, firestoreWsPort, hubPort, loggingPort] =
    await Promise.all([
      getFreePort(),
      getFreePort(),
      getFreePort(),
      getFreePort(),
    ]);

  const tmpDir = await fs.mkdtemp(path.join(os.tmpdir(), 'ground-emulator-'));
  const configPath = path.join(tmpDir, 'firebase.json');
  await fs.writeFile(
    configPath,
    JSON.stringify({
      ...(options.rules && {
        firestore: { rules: path.resolve(options.rules) },
      }),
      emulators: {
        singleProjectMode: true,
        hub: { host: '127.0.0.1', port: hubPort },
        logging: { host: '127.0.0.1', port: loggingPort },
        firestore: {
          host: '127.0.0.1',
          port: firestorePort,
          websocketPort: firestoreWsPort,
        },
        ui: { enabled: false },
      },
    })
  );

  // Unique per run so parallel runs don't collide.
  const projectId = `demo-ground-emulator-${process.pid}`;
  const script = quote([
    process.execPath,
    fileURLToPath(import.meta.url),
    `--cwd=${process.cwd()}`,
    '--',
    ...command,
  ]);

  try {
    process.exitCode = await run(
      process.execPath,
      [
        require.resolve('firebase-tools/lib/bin/firebase.js'),
        'emulators:exec',
        '--project',
        projectId,
        '--only',
        'firestore',
        '--config',
        configPath,
        script,
      ],
      { cwd: tmpDir, env: { ...process.env, GCLOUD_PROJECT: projectId } }
    );
  } finally {
    // Windows can lock the directory briefly after the emulator exits.
    await fs
      .rm(tmpDir, {
        recursive: true,
        force: true,
        maxRetries: 10,
        retryDelay: 200,
      })
      .catch(err =>
        console.warn(`Warning: could not remove ${tmpDir} (${err.code}).`)
      );
  }
}
