/**
 * Copyright 2019 The Ground Authors.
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

import { Datastore } from './datastore';
import { MailService } from './mail-service';
import { smtpPassword } from './secrets';
import { getApp, initializeApp } from 'firebase-admin/app';
import { getFirestore } from 'firebase-admin/firestore';
import { getStorage } from 'firebase-admin/storage';
import { randomUUID } from 'crypto';

let datastore: Datastore | undefined;
let mailService: MailService | undefined;

export function initializeFirebaseApp() {
  try {
    getApp();
  } catch {
    initializeApp();
  }
}

export function getDatastore(): Datastore {
  if (datastore) return datastore;
  initializeFirebaseApp();
  datastore = new Datastore(getFirestore());
  return datastore;
}

export async function getMailService(): Promise<MailService | undefined> {
  if (mailService) return mailService;
  const mailServerConfig =
    await MailService.getMailServerConfig(getDatastore());
  if (!mailServerConfig) return;
  // The SMTP password lives in Secret Manager, never in Firestore.
  const password = smtpPassword.value();
  if (!password) {
    console.error('SMTP_PASSWORD secret is not set; unable to send mail');
    return;
  }
  mailService = new MailService({ ...mailServerConfig, password });
  return mailService;
}

export function resetDatastore() {
  datastore = undefined;
}

export function getStorageBucket() {
  initializeFirebaseApp();
  return getStorage().bucket();
}

/**
 * Returns a download URL for the given file, giving it a Firebase Storage
 * download token if it has none. The URL does not require IAM signing
 * permissions.
 */
export async function getFirebaseDownloadUrl(file: {
  name: string;
  bucket: { name: string };
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  setMetadata: (metadata: any) => Promise<unknown>;
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  getMetadata: () => Promise<[any, ...unknown[]]>;
}): Promise<string> {
  // Reuse the token the file already has: replacing it would invalidate the
  // URLs handed out before, which matters for files that are served repeatedly.
  const [metadata] = await file.getMetadata();
  let token: string | undefined =
    metadata?.metadata?.firebaseStorageDownloadTokens?.split(',')[0];
  if (!token) {
    token = randomUUID();
    await file.setMetadata({
      metadata: { firebaseStorageDownloadTokens: token },
    });
  }
  const encoded = encodeURIComponent(file.name);
  return `https://firebasestorage.googleapis.com/v0/b/${file.bucket.name}/o/${encoded}?alt=media&token=${token}`;
}
