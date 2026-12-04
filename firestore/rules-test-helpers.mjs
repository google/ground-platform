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

import { Buffer } from 'buffer';
import http from 'http';
import process from 'process';

const { GCLOUD_PROJECT: PROJECT_ID, FIRESTORE_EMULATOR_HOST } = process.env;
if (!PROJECT_ID || !FIRESTORE_EMULATOR_HOST) {
  throw new Error(
    'Run these specs with `node run-rules-tests.mjs` (`nx run firestore:test`).'
  );
}
const firestorePort = Number(FIRESTORE_EMULATOR_HOST.split(':').pop());
const docsBasePath = `/v1/projects/${PROJECT_ID}/databases/(default)/documents`;

// Proto field numbers from proto/src/ground/v1beta1/*.proto.
export const SURVEY = {
  ACL: '4',
  GENERAL_ACCESS: '8',
  DATA_VISIBILITY: '9',
};

export const ROLE = {
  VIEWER: 1,
  DATA_COLLECTOR: 2,
  SURVEY_ORGANIZER: 3,
};

export const GENERAL_ACCESS = {
  RESTRICTED: 1,
  UNLISTED: 2,
  PUBLIC: 3,
};

export const DATA_VISIBILITY = {
  CONTRIBUTOR_AND_ORGANIZERS: 1,
  ALL_SURVEY_PARTICIPANTS: 2,
};

export const LOI = {
  ID: '1',
  JOB_ID: '2',
  OWNER_ID: '5',
  SOURCE: '9',
};

export const LOI_SOURCE = {
  IMPORTED: 1,
  FIELD_DATA: 2,
};

export const SUBMISSION = {
  ID: '1',
  LOI_ID: '2',
  JOB_ID: '4',
  OWNER_ID: '5',
  CREATED: '6',
  LAST_MODIFIED: '7',
  TASK_DATA: '8',
};

export const AUDIT_INFO = {
  USER_ID: '1',
  CLIENT_TIMESTAMP: '2',
  SERVER_TIMESTAMP: '3',
  DISPLAY_NAME: '4',
  PHOTO_URL: '5',
  EMAIL_ADDRESS: '6',
};

export const ORGANIZER = {
  uid: 'uidOrganizer',
  email: 'organizer@ground.test',
  name: 'Survey Organizer',
};

export const COLLECTOR = {
  uid: 'uidCollectorA',
  email: 'collector-a@ground.test',
  name: 'Collector A',
};

export const OTHER_COLLECTOR = {
  uid: 'uidCollectorB',
  email: 'collector-b@ground.test',
  name: 'Collector B',
};

export const VIEWER = {
  uid: 'uidViewer',
  email: 'viewer@ground.test',
  name: 'Viewer',
};

/** Signed in, but has no role in any of the test surveys. */
export const OUTSIDER = {
  uid: 'uidOutsider',
  email: 'outsider@elsewhere.test',
  name: 'Outsider',
};

/**
 * Performs an HTTP request against the local Firestore emulator.
 */
function httpRequest(method, urlPath, { headers = {}, body } = {}) {
  return new Promise((resolve, reject) => {
    const payload = body === undefined ? undefined : JSON.stringify(body);
    const req = http.request(
      {
        hostname: '127.0.0.1',
        port: firestorePort,
        path: urlPath,
        method,
        headers: {
          ...(payload !== undefined
            ? {
                'Content-Type': 'application/json',
                'Content-Length': Buffer.byteLength(payload),
              }
            : {}),
          ...headers,
        },
      },
      res => {
        const chunks = [];
        res.on('data', chunk => chunks.push(chunk));
        res.on('end', () => {
          const text = Buffer.concat(chunks).toString('utf8');
          resolve({ status: res.statusCode ?? 0, text });
        });
      }
    );
    req.on('error', reject);
    if (payload !== undefined) {
      req.write(payload);
    }
    req.end();
  });
}

/**
 * Encodes a JS value into Firestore REST v1 Value format.
 */
function toFirestoreValue(value) {
  if (value === null) {
    return { nullValue: null };
  }
  if (typeof value === 'boolean') {
    return { booleanValue: value };
  }
  if (typeof value === 'number') {
    return Number.isInteger(value)
      ? { integerValue: String(value) }
      : { doubleValue: value };
  }
  if (typeof value === 'string') {
    return { stringValue: value };
  }
  if (Array.isArray(value)) {
    return { arrayValue: { values: value.map(toFirestoreValue) } };
  }
  if (typeof value === 'object') {
    return { mapValue: { fields: toFirestoreFields(value) } };
  }
  throw new Error(`Unsupported Firestore value: ${typeof value}`);
}

function toFirestoreFields(obj) {
  const fields = {};
  for (const [key, val] of Object.entries(obj)) {
    if (val !== undefined) {
      fields[key] = toFirestoreValue(val);
    }
  }
  return fields;
}

/**
 * Builds an unsecured Firebase Auth JWT accepted by the Firestore Emulator.
 */
export function makeAuthToken(uid, claims = {}) {
  const header = Buffer.from(
    JSON.stringify({ alg: 'none', typ: 'JWT' })
  ).toString('base64url');
  const payload = Buffer.from(
    JSON.stringify({
      iss: `https://securetoken.google.com/${PROJECT_ID}`,
      aud: PROJECT_ID,
      iat: 1700000000,
      exp: 1900000000,
      sub: uid,
      user_id: uid,
      firebase: {
        identities: {},
        sign_in_provider: 'google.com',
      },
      ...claims,
    })
  ).toString('base64url');
  return `${header}.${payload}.`;
}

/** Returns an auth token with the user's email and name claims. */
export function tokenFor({ uid, email, name }) {
  return makeAuthToken(uid, { email, name });
}

export function makeAuditInfo(
  { uid, email, name, photoUrl },
  seconds = 1700000100
) {
  return {
    [AUDIT_INFO.USER_ID]: uid,
    [AUDIT_INFO.CLIENT_TIMESTAMP]: { 1: seconds },
    [AUDIT_INFO.SERVER_TIMESTAMP]: { 1: seconds },
    ...(name !== undefined ? { [AUDIT_INFO.DISPLAY_NAME]: name } : {}),
    ...(photoUrl !== undefined ? { [AUDIT_INFO.PHOTO_URL]: photoUrl } : {}),
    ...(email !== undefined ? { [AUDIT_INFO.EMAIL_ADDRESS]: email } : {}),
  };
}

export function makeSurvey({
  acl,
  generalAccess = GENERAL_ACCESS.RESTRICTED,
  dataVisibility = DATA_VISIBILITY.CONTRIBUTOR_AND_ORGANIZERS,
}) {
  return {
    [SURVEY.ACL]: acl,
    [SURVEY.GENERAL_ACCESS]: generalAccess,
    [SURVEY.DATA_VISIBILITY]: dataVisibility,
  };
}

function authHeaders(token) {
  return token ? { Authorization: `Bearer ${token}` } : {};
}

/** Deletes every document in the emulator. */
export async function clearDocs() {
  const res = await httpRequest(
    'DELETE',
    `/emulator/v1/projects/${PROJECT_ID}/databases/(default)/documents`,
    { headers: { Authorization: 'Bearer owner' } }
  );
  expect(res.status).toBe(200);
}

/** Writes a document as the emulator owner, bypassing security rules. */
export async function seedDoc(docPath, data) {
  const res = await httpRequest('PATCH', `${docsBasePath}/${docPath}`, {
    headers: { Authorization: 'Bearer owner' },
    body: { fields: toFirestoreFields(data) },
  });
  expect(res.status).toBe(200);
}

export async function getDocAs(docPath, token) {
  return httpRequest('GET', `${docsBasePath}/${docPath}`, {
    headers: authHeaders(token),
  });
}

export async function createDoc(collectionPath, docId, data, token) {
  return httpRequest(
    'POST',
    `${docsBasePath}/${collectionPath}?documentId=${encodeURIComponent(docId)}`,
    {
      headers: authHeaders(token),
      body: { fields: toFirestoreFields(data) },
    }
  );
}

/**
 * Mirrors Android's `batch.set(ref, values, SetOptions.merge())` and Web's
 * `setDoc(ref, values, { merge: true })` using top-level `updateMask` keys.
 */
export async function mergeDoc(docPath, data, token) {
  const query = Object.keys(data)
    .map(key => `updateMask.fieldPaths=${encodeURIComponent(`\`${key}\``)}`)
    .join('&');
  return httpRequest('PATCH', `${docsBasePath}/${docPath}?${query}`, {
    headers: authHeaders(token),
    body: { fields: toFirestoreFields(data) },
  });
}

export async function overwriteDoc(docPath, data, token) {
  return httpRequest('PATCH', `${docsBasePath}/${docPath}`, {
    headers: authHeaders(token),
    body: { fields: toFirestoreFields(data) },
  });
}

export async function deleteDocAs(docPath, token) {
  return httpRequest('DELETE', `${docsBasePath}/${docPath}`, {
    headers: authHeaders(token),
  });
}

/**
 * Returns a query filter. Each field path segment is quoted, since proto
 * field numbers and emails aren't valid unquoted segments.
 */
export function where(fieldPath, op, value) {
  return {
    fieldFilter: {
      field: { fieldPath: fieldPath.map(key => `\`${key}\``).join('.') },
      op,
      value: toFirestoreValue(value),
    },
  };
}

/**
 * Runs a query on `collectionId` under `parentPath` ('' for top-level
 * collections). Resolves to the matching document IDs, or to `null` if the
 * rules deny the query.
 */
export async function queryAs(parentPath, collectionId, filters, token) {
  const parent = parentPath ? `${docsBasePath}/${parentPath}` : docsBasePath;
  const structuredQuery = { from: [{ collectionId }] };
  if (filters.length === 1) {
    structuredQuery.where = filters[0];
  } else if (filters.length > 1) {
    structuredQuery.where = { compositeFilter: { op: 'AND', filters } };
  }
  const res = await httpRequest('POST', `${parent}:runQuery`, {
    headers: authHeaders(token),
    body: { structuredQuery },
  });
  if (res.status === 403) return null;
  expect(res.status).toBe(200);
  return JSON.parse(res.text)
    .filter(result => result.document)
    .map(result => result.document.name.split('/').pop())
    .sort();
}
