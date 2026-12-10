/**
 * Copyright 2018 The Ground Authors.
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

import 'module-alias/register';
import { onSchedule } from 'firebase-functions/scheduler';
import {
  onDocumentCreated,
  onDocumentDeleted,
  onDocumentUpdated,
  onDocumentWritten,
} from 'firebase-functions/v2/firestore';
import {
  onHttpsRequest,
  onHttpsRequestAsync,
  onUnauthenticatedHttpsRequest,
} from './handlers';
import { handleProfileRefresh } from './profile-refresh';
import { sessionLoginHandler } from './session-login';
import { sessionLogoutHandler } from './session-logout';
import { importGeoJsonCallback } from './import-geojson';
import { exportCsvHandler } from './export-csv';
import { exportGeojsonHandler } from './export-geojson';
import { exportMediaHandler } from './export-media';
import { cleanTempHandler } from './clean-temp';
import { cleanOrphanMediaHandler } from './clean-orphan-media';
import { onCall } from 'firebase-functions/v2/https';
import { onCreateLoiHandler } from './on-create-loi';
import { onCreatePasslistEntryHandler } from './on-create-passlist-entry';
import { onDeleteSubmissionHandler } from './on-delete-submission';
import { onDeleteLoiHandler } from './on-delete-loi';
import { onUpdateLoiHandler } from './on-update-loi';
import { onWriteJobHandler } from './on-write-job';
import { onWriteSubmissionHandler } from './on-write-submission';
import { onWriteSurveyHandler } from './on-write-survey';
import {
  job,
  loi,
  passlistEntry,
  submission,
  survey,
} from './common/datastore';
import { initializeFirebaseApp } from './common/context';
import { smtpPassword } from './common/secrets';

// Ensure Firebase is initialized.
initializeFirebaseApp();

/** Template for passlist entry write triggers capturing passlist entry id. */
const passlistEntryPathTemplate = passlistEntry('{entryId}');

/** Template for job write triggers capturing survey and job id. */
const jobPathTemplate = job('{surveyId}', '{jobId}');

/** Template for LOI write triggers capturing survey and LOI id. */
const loiPathTemplate = loi('{surveyId}', '{loiId}');

/** Template for submission write triggers capturing survey and submission id. */
const submissionPathTemplate = submission('{surveyId}', '{submissionId}');

/** Template for survey write triggers capturing survey id. */
const surveyPathTemplate = survey('{surveyId}');

export const profile = {
  refresh: onCall(request => handleProfileRefresh(request)),
};

export const onCreatePasslistEntry = onDocumentCreated(
  { document: passlistEntryPathTemplate, secrets: [smtpPassword] },
  onCreatePasslistEntryHandler
);

export const importGeoJson = onHttpsRequestAsync(importGeoJsonCallback, {
  memory: '4GiB',
  timeoutSeconds: 3600,
  cpu: 2,
});

export const exportCsv = onHttpsRequest(exportCsvHandler, {
  memory: '4GiB',
  timeoutSeconds: 3600,
  cpu: 2,
});

export const exportGeojson = onHttpsRequest(exportGeojsonHandler, {
  memory: '4GiB',
  timeoutSeconds: 3600,
  cpu: 2,
});

export const exportMedia = onHttpsRequest(exportMediaHandler);

export const onCreateLoi = onDocumentCreated(
  loiPathTemplate,
  onCreateLoiHandler
);

export const onWriteJob = onDocumentWritten(jobPathTemplate, onWriteJobHandler);

export const onUpdateLoi = onDocumentUpdated(
  loiPathTemplate,
  onUpdateLoiHandler
);

export const onDeleteLoi = onDocumentDeleted(
  loiPathTemplate,
  onDeleteLoiHandler
);

export const onWriteSubmission = onDocumentWritten(
  submissionPathTemplate,
  onWriteSubmissionHandler
);

export const onDeleteSubmission = onDocumentDeleted(
  submissionPathTemplate,
  onDeleteSubmissionHandler
);

export const onWriteSurvey = onDocumentWritten(
  surveyPathTemplate,
  onWriteSurveyHandler
);

export const sessionLogin = onHttpsRequest(sessionLoginHandler);

export const sessionLogout =
  onUnauthenticatedHttpsRequest(sessionLogoutHandler);

export const cleanTemp = onSchedule('every 1 hours', cleanTempHandler);

export const cleanOrphanMedia = onSchedule(
  'every 24 hours',
  cleanOrphanMediaHandler
);
