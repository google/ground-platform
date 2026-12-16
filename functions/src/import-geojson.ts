/**
 * Copyright 2021 The Ground Authors.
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
import { StatusCodes } from 'http-status-codes';
import { getDatastore } from './common/context';
import { broadcastUpdate } from './common/broadcast';
import { toTimestampPb } from './common/audit-info';
import Busboy from 'busboy';
import JSONStream from 'jsonstream-ts';
import { canImport } from './common/auth';
import { DecodedIdToken } from 'firebase-admin/auth';
import { DocumentData } from 'firebase-admin/firestore';
import { GroundProtos } from '@ground/proto';
import {
  isGeometryValid,
  registry,
  toDocumentData,
  toGeometryPb,
} from '@ground/lib';
import { Feature, GeoJsonProperties } from 'geojson';
import { ErrorHandler } from './handlers';

import Pb = GroundProtos.ground.v1beta1;

const l = registry.getFieldIds(Pb.LocationOfInterest);

class BadRequestError extends Error {
  statusCode = StatusCodes.BAD_REQUEST;
}

/**
 * Names of the coordinate reference systems that GeoJSON files may declare and
 * we accept, in upper case: names are compared regardless of case. All of them
 * are WGS 84 in longitude, latitude order.
 */
const SUPPORTED_CRS_NAMES = [
  'URN:OGC:DEF:CRS:OGC:1.3:CRS84',
  'URN:OGC:DEF:CRS:OGC::CRS84',
  'OGC:CRS84',
  'CRS84',
  'EPSG:4326',
];

/** How to convert a file to the one coordinate system supported. */
const REPROJECT_HINT =
  'Only WGS84 (EPSG:4326, longitude/latitude in degrees) is supported. ' +
  'Convert the file first, for example with ' +
  '"ogr2ogr -f GeoJSON -t_srs EPSG:4326 output.geojson input.geojson", ' +
  'or in QGIS with Export > Save Features As... > GeoJSON, ' +
  'setting the CRS to EPSG:4326.';

/**
 * Read the body of a multipart HTTP POSTed form containing a GeoJson 'file'
 * and required 'survey' id and 'job' id to the database.
 */
export function importGeoJsonCallback(
  req: Request,
  res: Response,
  user: DecodedIdToken,
  done: () => void,
  error: ErrorHandler
) {
  if (req.method !== 'POST') {
    return error(
      StatusCodes.METHOD_NOT_ALLOWED,
      `Expected method POST, got ${req.method}`
    );
  }

  const busboy = Busboy({ headers: req.headers });

  let hasError = false;

  // Whether a file part has started. The form fields are read as they stream
  // in, and the file handler checks the caller's permissions against them as
  // they are when the file starts, so no field may change after that.
  let fileStarted = false;

  // The survey the caller was found allowed to import into. The LOIs are only
  // ever written to this survey, whatever else the form says.
  let authorizedSurveyId: string | undefined;

  // Dictionary used to accumulate task step values, keyed by step name.
  const params: { [name: string]: string } = {};

  // Accumulate LOI documents to be bulk-inserted once the file is fully parsed.
  const loiDocs: DocumentData[] = [];

  // Number of features skipped because their coordinates are not valid
  // longitudes and latitudes, as when the file is in a projected system.
  let outOfRangeCount = 0;

  const db = getDatastore();

  const ownerId = user.uid;

  // This code will process each file uploaded.
  busboy.on('file', async (_fieldname, fileStream) => {
    fileStarted = true;
    if (hasError) {
      fileStream.resume();
      return;
    }
    try {
      const { survey: surveyId, job: jobId } = params;
      if (!surveyId || !jobId) {
        return fail(StatusCodes.BAD_REQUEST, 'Missing survey and/or job ID');
      }
      const survey = await db.fetchSurvey(surveyId);
      // The request may have failed while the survey was being fetched.
      if (hasError) {
        fileStream.resume();
        return;
      }
      if (!survey.exists) {
        return fail(StatusCodes.NOT_FOUND, `Survey ${surveyId} not found`);
      }
      if (!canImport(user, survey)) {
        return fail(
          StatusCodes.FORBIDDEN,
          `User does not have permission to import into survey ${surveyId}`
        );
      }
      authorizedSurveyId = surveyId;

      console.debug(
        `Importing GeoJSON into survey '${surveyId}', job '${jobId}'`
      );

      const parser = JSONStream.parse(['features', true], undefined);

      fileStream.pipe(
        parser
          .on('header', (data: any) => {
            try {
              onGeoJsonType(data.type);
              if (data.crs) onGeoJsonCrs(data.crs);
            } catch (error: any) {
              busboy.emit('error', error);
            }
          })
          .on('data', (data: any) => {
            if (!hasError) onGeoJsonFeature(data, jobId);
          })
          // Malformed JSON. Without a listener the error would be thrown and
          // crash the instance, along with any other request it is serving.
          .on('error', (err: Error) =>
            fail(StatusCodes.BAD_REQUEST, err.message)
          )
      );
    } catch (err) {
      busboy.emit('error', err);
    }
  });

  // Handle non-file fields in the task. survey, job, and clientTimestamp must
  // appear before the file: one that comes later is rejected, as it could
  // otherwise change what the file was authorised for.
  busboy.on('field', (key, val) => {
    if (hasError) return;
    if (fileStarted) {
      busboy.emit(
        'error',
        new BadRequestError(`Field '${key}' must be sent before the file`)
      );
      return;
    }
    params[key] = val;
  });

  // Triggered once all uploaded files are processed by Busboy.
  busboy.on('finish', async () => {
    if (hasError) return;
    try {
      const surveyId = authorizedSurveyId;
      if (!surveyId) {
        return fail(StatusCodes.BAD_REQUEST, 'Missing file');
      }

      // Stamped here rather than while parsing: a large file takes minutes to
      // read, and clients delta-sync on last_modified, so the timestamp has to
      // sit as close to the write as possible or the batch sorts before a
      // checkpoint taken while it was still being parsed.
      if (loiDocs.length === 0 && outOfRangeCount > 0) {
        return fail(
          StatusCodes.BAD_REQUEST,
          `None of the ${outOfRangeCount} features has coordinates within ` +
            `longitude ±180 and latitude ±90. ${REPROJECT_HINT}`
        );
      }

      stampAuditInfo(loiDocs, toAuditInfoPb(ownerId, params.clientTimestamp));

      const lastLoiId = await db.insertLocationsOfInterest(surveyId, loiDocs);
      const count = loiDocs.length;
      console.debug(`${count} LOIs imported`);

      if (lastLoiId) {
        await broadcastUpdate(
          { type: 'loi', surveyId, loiId: lastLoiId, deleted: false },
          new Date().toISOString()
        );
      }

      res.send(JSON.stringify({ count }));
      done();
    } catch (err) {
      console.debug(err);
      error(StatusCodes.BAD_REQUEST, (err as Error).message);
    }
  });

  busboy.on('error', (err: any) => {
    console.error('Busboy error', err);
    fail(err.statusCode || StatusCodes.INTERNAL_SERVER_ERROR, err.message);
  });

  /**
   * Fails the request, once: nothing is written after a failure, and later
   * parts of the form are ignored.
   */
  function fail(statusCode: number, message: string) {
    if (hasError) return;
    hasError = true;
    error(statusCode, message);
  }

  // Start processing the body data.
  // Use this for Cloud Functions rather than `req.pipe(busboy)`:
  // https://github.com/mscdex/busboy/issues/229#issuecomment-648303108
  busboy.end(req.rawBody);

  /**
   * This function is called by Busboy during file parsing to ensure that the GeoJSON
   * data being processed is valid. It checks for the presence of the required 'type'
   * property and verifies that its value is 'FeatureCollection'.
   */
  function onGeoJsonType(geoJsonType: string | undefined) {
    if (!geoJsonType)
      throw new BadRequestError('Invalid GeoJSON: Missing "type" property');

    if (geoJsonType !== 'FeatureCollection') {
      throw new BadRequestError(
        `Unsupported GeoJSON Type: Expected 'FeatureCollection', got '${geoJsonType}'`
      );
    }
  }

  /**
   * This function is called by Busboy during file parsing to ensure that the
   * GeoJSON data, if it declares a coordinate reference system, declares WGS84.
   * The `crs` member was removed from the standard (RFC 7946), but older files
   * may have it.
   */
  function onGeoJsonCrs(
    geoJsonCrs: { type?: string; properties?: { name?: unknown } } | undefined
  ) {
    if (!geoJsonCrs) return;
    const name =
      geoJsonCrs.type === 'name' ? geoJsonCrs.properties?.name : undefined;
    // The file is untrusted: the name may be anything, not just a string.
    if (
      typeof name === 'string' &&
      SUPPORTED_CRS_NAMES.includes(name.trim().toUpperCase())
    ) {
      return;
    }
    throw new BadRequestError(
      `Unsupported GeoJSON CRS: ${JSON.stringify(geoJsonCrs)}. ${REPROJECT_HINT}`
    );
  }

  /**
   * This function is called by Busboy during file parsing to validate and process
   * GeoJSON Feature objects within the file. It checks the feature type, geometry
   * validity, and converts the feature to a document data format for insertion.
   */
  function onGeoJsonFeature(geoJsonFeature: any, jobId: string) {
    if (!geoJsonFeature) {
      console.debug('Skipping null Feature');
      return;
    }
    if (geoJsonFeature.type !== 'Feature') {
      console.debug(
        `Skipping Feature with invalid type ${geoJsonFeature.type}`
      );
      return;
    }
    // A feature without a geometry is valid GeoJSON, but of no use here.
    if (!geoJsonFeature.geometry) {
      console.debug('Skipping Feature with missing geometry');
      return;
    }
    let valid: boolean;
    try {
      valid = isGeometryValid(geoJsonFeature.geometry);
    } catch (e) {
      // Not a geometry at all, such as one with no coordinates. Unlike
      // coordinates out of range, it says nothing about the file's CRS.
      console.debug('Skipping Feature with malformed geometry', e);
      return;
    }
    if (!valid) {
      outOfRangeCount++;
      console.debug(
        `Skipping Feature with invalid coordinates ${JSON.stringify(
          geoJsonFeature.geometry
        )}`
      );
      return;
    }
    try {
      loiDocs.push(
        toDocumentData(toLoiPb(geoJsonFeature as Feature, jobId, ownerId))
      );
    } catch (loiErr) {
      console.debug('Skipping LOI', loiErr);
    }
  }
}

/**
 * Convert the provided GeoJSON LocationOfInterest and jobId into a
 * LocationOfInterest for insertion into the data store.
 */
function toLoiPb(
  feature: Feature,
  jobId: string,
  ownerId: string
): Pb.LocationOfInterest {
  const { id, geometry, properties } = feature;
  const geometryPb = toGeometryPb(geometry);
  return new Pb.LocationOfInterest({
    jobId,
    ownerId,
    customTag: id?.toString(),
    source: Pb.LocationOfInterest.Source.IMPORTED,
    geometry: geometryPb,
    properties: toLoiPbProperties(properties),
  });
}

/** Sets `auditInfo` as both created and lastModified on every doc in `loiDocs`. */
function stampAuditInfo(loiDocs: DocumentData[], auditInfo: Pb.AuditInfo) {
  const auditData = toDocumentData(
    new Pb.LocationOfInterest({
      created: auditInfo,
      lastModified: auditInfo,
    })
  ) as DocumentData;
  // Only the two audit fields: toDocumentData also emits defaults for every
  // other field, which would overwrite the ones already set on the doc.
  for (const loiDoc of loiDocs) {
    loiDoc[l.created] = auditData[l.created];
    loiDoc[l.lastModified] = auditData[l.lastModified];
  }
}

function toAuditInfoPb(
  ownerId: string,
  clientTimestamp?: string
): Pb.AuditInfo {
  const serverTimeMillis = Date.now();
  const clientTimeMillis = toMillis(clientTimestamp) ?? serverTimeMillis;
  return new Pb.AuditInfo({
    userId: ownerId,
    clientTimestamp: toTimestampPb(clientTimeMillis),
    serverTimestamp: toTimestampPb(serverTimeMillis),
  });
}

function toMillis(value: string | undefined): number | null {
  if (!value) return null;
  const millis = Number(value);
  if (!Number.isFinite(millis)) {
    console.debug(`Ignoring invalid client timestamp '${value}'`);
    return null;
  }
  return millis;
}

export function toLoiPbProperties(properties: GeoJsonProperties): {
  [k: string]: Pb.LocationOfInterest.Property;
} {
  return Object.fromEntries(
    Object.entries(properties ?? {}).map(([k, v]) => [k, toLoiPbProperty(v)])
  );
}

function toLoiPbProperty(value: any): Pb.LocationOfInterest.Property {
  return new Pb.LocationOfInterest.Property(
    typeof value === 'number'
      ? { numericValue: value }
      : { stringValue: value?.toString() || '' }
  );
}
