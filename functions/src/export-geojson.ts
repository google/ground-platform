/**
 * Copyright 2025 The Ground Authors.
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

import { Request } from 'firebase-functions/v2/https';
import type { Response } from 'express';
import { canExport, hasOrganizerRole } from './common/auth';
import { getDatastore } from './common/context';
import {
  createExportWriteStream,
  serveExport,
  wantsRefresh,
} from './common/export-cache';
import { isAccessibleLoi } from './common/utils';
import { propertiesPbToObject } from './common/loi-properties';
import { DecodedIdToken } from 'firebase-admin/auth';
import { QueryDocumentSnapshot } from 'firebase-admin/firestore';
import { StatusCodes } from 'http-status-codes';
import { pipeline } from 'stream/promises';
import { toMessage } from '@ground/lib';
import { GroundProtos } from '@ground/proto';
import { toGeoJsonGeometry } from '@ground/lib';

import Pb = GroundProtos.ground.v1beta1;

/**
 * Iterates over all LOIs in a job returning a valid GeoJSON file.
 */
export async function exportGeojsonHandler(
  req: Request,
  res: Response,
  user: DecodedIdToken
) {
  const db = getDatastore();
  const { uid: userId } = user;
  const surveyId = req.query.survey as string;
  const jobId = req.query.job as string;

  const surveyDoc = await db.fetchSurvey(surveyId);
  if (!surveyDoc.exists) {
    res.status(StatusCodes.NOT_FOUND).send('Survey not found');
    return;
  }
  if (!canExport(user, surveyDoc)) {
    res.status(StatusCodes.FORBIDDEN).send('Permission denied');
    return;
  }
  const survey = toMessage(surveyDoc.data()!, Pb.Survey);
  if (survey instanceof Error) {
    res
      .status(StatusCodes.INTERNAL_SERVER_ERROR)
      .send('Unsupported or corrupt survey');
    return;
  }

  const jobDoc = await db.fetchJob(surveyId, jobId);
  if (!jobDoc.exists || !jobDoc.data()) {
    res.status(StatusCodes.NOT_FOUND).send('Job not found');
    return;
  }
  const job = toMessage(jobDoc.data()!, Pb.Job);
  if (job instanceof Error) {
    res
      .status(StatusCodes.INTERNAL_SERVER_ERROR)
      .send('Unsupported or corrupt job');
    return;
  }
  const { name: jobName } = job;

  const isOrganizer = hasOrganizerRole(user, surveyDoc);

  const canViewAll =
    isOrganizer ||
    survey.dataVisibility === Pb.Survey.DataVisibility.ALL_SURVEY_PARTICIPANTS;

  const ownerIdFilter = canViewAll ? null : userId;

  const fileName = getFileName(jobName);

  await serveExport(
    res,
    { surveyId, jobId, ownerIdFilter, extension: 'geojson' },
    userId,
    async file => {
      // Fetch all locations of interest
      const rows = await db.fetchLocationsOfInterest(surveyId, jobId);

      // `pipeline` writes the next chunk only once Storage can take it, so the
      // file doesn't pile up in memory, and fails if the upload fails.
      await pipeline(
        toFeatureCollection(rows.docs, ownerIdFilter),
        createExportWriteStream(file, {
          contentType: 'application/json',
          contentDisposition: `attachment; filename=${fileName}`,
        })
      );
    },
    wantsRefresh(req, isOrganizer)
  );
}

/**
 * Yields the GeoJSON FeatureCollection of the accessible LOIs in `docs`, in
 * chunks, skipping LOIs that can't be read.
 */
function* toFeatureCollection(
  docs: QueryDocumentSnapshot[],
  ownerIdFilter: string | null
): Generator<string> {
  yield '{\n  "type": "FeatureCollection",\n  "features": [\n';
  let first = true;
  for (const doc of docs) {
    let feature: ReturnType<typeof buildFeature>;
    try {
      const loi = toMessage(doc.data(), Pb.LocationOfInterest);
      if (loi instanceof Error) throw loi;
      if (!isAccessibleLoi(loi, ownerIdFilter)) continue;
      feature = buildFeature(loi);
    } catch (e) {
      console.debug('Skipping row', e);
      continue;
    }
    if (!feature) continue;
    // Separate features with a comma, except before the first one.
    yield (first ? '' : ',\n') + JSON.stringify(feature, null, 2);
    first = false;
  }
  yield '\n  ]\n}';
}

function buildFeature(loi: Pb.LocationOfInterest) {
  if (!loi.geometry) {
    console.debug(`Skipping LOI ${loi.id} - missing geometry`);
    return null;
  }
  return {
    type: 'Feature',
    properties: propertiesPbToObject(loi.properties),
    geometry: toGeoJsonGeometry(loi.geometry),
  };
}

/**
 * Returns the file name in lowercase (replacing any special characters with '-') for csv export
 */
function getFileName(jobName: string | null) {
  jobName = jobName || 'ground-export';
  const fileBase = jobName.toLowerCase().replace(/[^a-z0-9]/gi, '-');
  return `${fileBase}.geojson`;
}
