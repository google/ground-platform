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

import { execFileSync } from 'node:child_process';
import { copyFileSync, mkdirSync, readdirSync } from 'node:fs';
import { createRequire } from 'node:module';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const projectRoot = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const srcDir = join(projectRoot, 'src');
const distDir = join(projectRoot, 'dist');
const require = createRequire(import.meta.url);
const cliDir = dirname(require.resolve('protobufjs-cli/package.json'));

// pbjs expands the glob itself.
const protos = 'src/ground/v1beta1/*.proto';

function run(bin, args) {
  execFileSync(process.execPath, [join(cliDir, 'bin', bin), ...args], {
    cwd: projectRoot,
    stdio: 'inherit',
  });
}

try {
  mkdirSync(distDir, { recursive: true });
  run('pbjs', [
    '-p',
    'src',
    protos,
    '-t',
    'static-module',
    '--root',
    'ground',
    '-o',
    'dist/ground-protos.js',
  ]);
  run('pbjs', [
    '-p',
    'src',
    protos,
    '-t',
    'json',
    '-o',
    'dist/ground-protos.json',
  ]);
  run('pbts', ['dist/ground-protos.js', '-o', 'dist/ground-protos.d.ts']);
  for (const file of readdirSync(srcDir)) {
    if (file.startsWith('index.')) {
      copyFileSync(join(srcDir, file), join(distDir, file));
    }
  }
} catch (error) {
  // The tool has already printed its error.
  process.exit(error.status ?? 1);
}
