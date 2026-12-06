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

import { Firestore, getFirestore } from 'firebase-admin/firestore';
import { initializeFirebaseApp } from '../common/context';

function emulatorHost(): string {
  const host = process.env.FIRESTORE_EMULATOR_HOST;
  if (!host) {
    // Without it, the Admin SDK would talk to a real project.
    throw new Error('Run these tests with `nx run functions:test:emulator`.');
  }
  return host;
}

/** The Admin SDK's Firestore, connected to the emulator. */
export function emulatorFirestore(): Firestore {
  emulatorHost();
  initializeFirebaseApp();
  return getFirestore();
}

/** Deletes every document in the emulator. */
export async function clearFirestore(): Promise<void> {
  const project = process.env.GCLOUD_PROJECT;
  const res = await fetch(
    `http://${emulatorHost()}/emulator/v1/projects/${project}/databases/(default)/documents`,
    { method: 'DELETE' }
  );
  if (!res.ok) throw new Error(`Clearing the emulator failed: ${res.status}`);
}
