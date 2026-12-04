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

import { spawn } from 'node:child_process';
import fs from 'node:fs/promises';
import { createRequire } from 'node:module';
import net from 'node:net';
import os from 'node:os';
import path from 'node:path';
import process from 'node:process';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const require = createRequire(import.meta.url);

function getFreePort() {
  return new Promise((resolve, reject) => {
    const server = net.createServer();
    server.unref();
    server.on('error', reject);
    server.listen(0, '127.0.0.1', () => {
      const address = server.address();
      const port = typeof address === 'object' && address ? address.port : 0;
      server.close(err => (err ? reject(err) : resolve(port)));
    });
  });
}

async function main() {
  const [firestorePort, firestoreWsPort, hubPort, loggingPort] =
    await Promise.all([
      getFreePort(),
      getFreePort(),
      getFreePort(),
      getFreePort(),
    ]);

  const tmpDir = await fs.mkdtemp(
    path.join(os.tmpdir(), 'ground-firestore-rules-')
  );
  const configPath = path.join(tmpDir, 'firebase.json');
  const firebaseCli = require.resolve('firebase-tools/lib/bin/firebase.js');
  const jasmineBin = path.join(
    path.dirname(require.resolve('jasmine')),
    '..',
    'bin',
    'jasmine.js'
  );
  const jasmineConfig = path.join(__dirname, 'jasmine.json');
  const specPaths = (await fs.readdir(__dirname))
    .filter(file => file.endsWith('.spec.mjs'))
    .map(file => path.join(__dirname, file));

  const config = {
    firestore: {
      rules: path.join(__dirname, 'firestore.rules'),
    },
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
  };

  await fs.writeFile(configPath, JSON.stringify(config, null, 2));

  // Unique per run so parallel runs don't collide.
  const projectId = `demo-firestore-rules-${process.pid}`;
  const testCmd = [
    process.execPath,
    jasmineBin,
    `--config=${jasmineConfig}`,
    ...specPaths,
  ]
    .map(arg => JSON.stringify(arg))
    .join(' ');

  try {
    const exitCode = await new Promise((resolve, reject) => {
      const child = spawn(
        process.execPath,
        [
          firebaseCli,
          'emulators:exec',
          '--project',
          projectId,
          '--only',
          'firestore',
          '--config',
          configPath,
          testCmd,
        ],
        {
          cwd: tmpDir,
          stdio: 'inherit',
          env: {
            ...process.env,
            GCLOUD_PROJECT: projectId,
          },
        }
      );
      child.on('error', reject);
      child.on('close', code => resolve(code ?? 1));
    });
    process.exitCode = exitCode;
  } finally {
    // Windows can lock the directory briefly after the emulator exits.
    try {
      await fs.rm(tmpDir, {
        recursive: true,
        force: true,
        maxRetries: 10,
        retryDelay: 200,
      });
    } catch (err) {
      console.warn(
        `Warning: could not remove ${tmpDir} (${err.code}). An emulator ` +
          'process may still be running. On Windows, make sure a JDK bin ' +
          "directory comes before Oracle's javapath shim on PATH."
      );
    }
  }
}

await main();
