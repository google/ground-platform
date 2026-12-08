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

import { UserRecord } from 'firebase-admin/auth';
import {
  DocumentData,
  DocumentReference,
  FieldPath,
  FieldValue,
  Firestore,
  GeoPoint,
  QuerySnapshot,
} from 'firebase-admin/firestore';
import type { Geometry } from 'geojson';
import { registry, toDocumentData } from '@ground/lib';
import { GroundProtos } from '@ground/proto';

import Pb = GroundProtos.ground.v1beta1;
import { toTimestampPb } from './audit-info';
import { QueryIterator, leftOuterJoinSorted } from './query-iterator';

const l = registry.getFieldIds(Pb.LocationOfInterest);
const sv = registry.getFieldIds(Pb.Survey);
const sb = registry.getFieldIds(Pb.Submission);
const ai = registry.getFieldIds(Pb.AuditInfo);

/** gRPC status code returned by Firestore when a document doesn't exist. */
const GRPC_STATUS_NOT_FOUND = 5;

/** How long cached property generator configs are reused before re-reading. */
const PROPERTY_GENERATORS_TTL_MS = 5 * 60 * 60 * 1000;

/**
 *
 */
type pseudoGeoJsonGeometry = {
  type: string;
  coordinates: any;
};

/**
 * Returns path to config colection.
 */
export const config = () => 'config';

/**
 * Returns the path of passlist entry doc with the specified id.
 */
export const passlistEntry = (entryId: string) => `passlist/${entryId}`;

/**
 * Returns the path of integrations doc.
 */
export const integrations = () => config() + '/integrations';

/**
 * Returns the path of mail doc.
 */
export const mail = () => config() + '/mail';

/**
 * Returns path to survey colection. This is a function for consistency with other path functions.
 */
export const surveys = () => 'surveys';

/**
 * Returns the path of survey doc with the specified id.
 */
export const survey = (surveyId: string) => surveys() + '/' + surveyId;

/**
 * Returns the path of job doc with the specified id.
 */
export const job = (surveyId: string, jobId: string) =>
  `${survey(surveyId)}/jobs/${jobId}`;

/**
 * Returns the path of the survey collection in the survey with the specified id.
 */
export const lois = (surveyId: string) => survey(surveyId) + '/lois';

/**
 * Returns the path of the LOI doc with the specified id.
 */
export const loi = (surveyId: string, loiId: string) =>
  lois(surveyId) + '/' + loiId;

/**
 * Returns the path of the submissions collection in the survey with the specified id.
 */
export const submissions = (surveyId: string) =>
  survey(surveyId) + '/submissions';

/**
 * Returns the path of the submission doc with the specified id.
 */
export const submission = (surveyId: string, submissionId: string) =>
  submissions(surveyId) + '/' + submissionId;

/**
 * Returns the path of template doc with the specified id.
 */
export const mailTemplate = (templateId: string) =>
  `${mail()}/templates/${templateId}`;

export class Datastore {
  private db_: Firestore;
  private propertyGenerators_?: QuerySnapshot;
  private propertyGeneratorsExpiry_ = 0;

  constructor(db: Firestore) {
    this.db_ = db;
    db.settings({ ignoreUndefinedProperties: true });
  }

  /**
   * Stores user email, name, and avatar to db for use in application LOIs.
   * These attributes are merged with other existing ones if already present.
   */
  async mergeUserProfile(user: UserRecord) {
    const { uid, email, displayName, photoURL } = user;
    await this.db_.doc(`users/${uid}`).set(
      {
        email,
        displayName,
        photoURL: photoURL && Datastore.trimPhotoURLSizeSuffix(photoURL),
      },
      { merge: true }
    );
  }

  async fetch_(
    docRef: DocumentReference
  ): Promise<DocumentData | null | undefined> {
    const doc = await docRef.get();
    return doc.exists ? doc.data() : null;
  }

  fetchDoc_(path: string) {
    return this.fetch_(this.db_.doc(path));
  }

  fetchCollection_(path: string) {
    return this.db_.collection(path).get();
  }

  /**
   * Returns the property generator configs, caching the result for up to
   * PROPERTY_GENERATORS_TTL_MS. These are global configs which change rarely,
   * and which would otherwise be re-read once per created LOI.
   */
  async fetchPropertyGenerators(): Promise<QuerySnapshot> {
    const now = Date.now();
    if (!this.propertyGenerators_ || now > this.propertyGeneratorsExpiry_) {
      this.propertyGenerators_ = await this.db_
        .collection(integrations() + '/propertyGenerators')
        .get();
      this.propertyGeneratorsExpiry_ = now + PROPERTY_GENERATORS_TTL_MS;
    }
    return this.propertyGenerators_;
  }

  fetchMailConfig() {
    return this.fetchDoc_(mail());
  }

  fetchSurvey(surveyId: string) {
    return this.db_.doc(survey(surveyId)).get();
  }

  fetchJob(surveyId: string, jobId: string) {
    return this.db_.doc(job(surveyId, jobId)).get();
  }

  fetchLocationOfInterest(surveyId: string, loiId: string) {
    return this.fetchDoc_(loi(surveyId, loiId));
  }

  fetchSubmission(surveyId: string, submissionId: string) {
    return this.db_.doc(submission(surveyId, submissionId)).get();
  }

  fetchLocationsOfInterest(surveyId: string, jobId: string) {
    return this.db_
      .collection(lois(surveyId))
      .where(l.jobId, '==', jobId)
      .get();
  }

  fetchPartialLocationsOfInterest(
    surveyId: string,
    jobId: string,
    limit: number
  ) {
    return this.db_
      .collection(lois(surveyId))
      .where(l.jobId, '==', jobId)
      .orderBy(FieldPath.documentId())
      .select(String(l.ownerId), String(l.source), String(l.properties))
      .limit(limit);
  }

  fetchMailTemplate(templateId: string) {
    return this.fetchDoc_(mailTemplate(templateId));
  }

  fetchSheetsConfig(surveyId: string) {
    return this.fetchDoc_(`${survey(surveyId)}/sheets/config`);
  }

  /**
   * Fetches Location of Interests (LOIs) and their associated submissions for a given survey and job.
   *
   * @param surveyId The ID of the survey.
   * @param jobId The ID of the job.
   * @param ownerId The optional ID of the owner to filter submissions by.
   * @param pageSize The number of documents to fetch per page for efficient pagination using the `QueryIterator`, especially useful for large datasets.
   * @returns A Promise that resolves to an array of joined LOI and submission documents.
   */
  async fetchLoisSubmissions(
    surveyId: string,
    jobId: string,
    ownerId: string | null,
    pageSize: number
  ) {
    const loisQuery = this.db_
      .collection(lois(surveyId))
      .where(l.jobId, '==', jobId)
      .orderBy(FieldPath.documentId());
    let submissionsQuery = this.db_
      .collection(submissions(surveyId))
      .where(sb.jobId, '==', jobId)
      .orderBy(sb.loiId)
      .orderBy(FieldPath.documentId());
    if (ownerId) {
      submissionsQuery = submissionsQuery.where(sb.ownerId, '==', ownerId);
    }
    const loisIterator = new QueryIterator(loisQuery, pageSize);
    const submissionsIterator = new QueryIterator(submissionsQuery, pageSize);
    return leftOuterJoinSorted(
      loisIterator,
      loiDoc => loiDoc.id,
      submissionsIterator,
      submissionDoc => submissionDoc.get(sb.loiId)
    );
  }

  async insertLocationOfInterest(surveyId: string, loiDoc: DocumentData) {
    await this.db_.doc(survey(surveyId)).collection('lois').add(loiDoc);
  }

  /**
   * Bulk-inserts `loiDocs`, returning the id of the last one created so that
   * callers can name it when announcing the batch. Returns null when there was
   * nothing to insert.
   */
  async insertLocationsOfInterest(
    surveyId: string,
    loiDocs: DocumentData[]
  ): Promise<string | null> {
    const bulkWriter = this.db_.bulkWriter();
    const collectionRef = this.db_.collection(lois(surveyId));
    let lastId: string | null = null;
    const writes: Promise<unknown>[] = [];
    for (const loiDoc of loiDocs) {
      const docRef = collectionRef.doc();
      writes.push(bulkWriter.create(docRef, loiDoc));
      lastId = docRef.id;
    }
    // close() resolves even when writes fail, so check each one. Collect them
    // before waiting so a failure isn't left as an unhandled rejection.
    const results = Promise.allSettled(writes);
    await bulkWriter.close();
    const failures = (await results).filter(
      (result): result is PromiseRejectedResult => result.status === 'rejected'
    );
    if (failures.length > 0) {
      throw new Error(
        `Failed to store ${failures.length} of ${loiDocs.length} LOIs: ` +
          (failures[0].reason as Error).message
      );
    }
    return lastId;
  }

  async countSubmissionsForLoi(
    surveyId: string,
    loiId: string
  ): Promise<number> {
    const submissionsRef = this.db_.collection(submissions(surveyId));
    const submissionsForLoiQuery = submissionsRef.where(sb.loiId, '==', loiId);
    const snapshot = await submissionsForLoiQuery.count().get();
    return snapshot.data().count;
  }

  async updateSubmissionCount(surveyId: string, loiId: string, count: number) {
    const loiRef = this.db_.doc(loi(surveyId, loiId));
    try {
      await loiRef.update({ [l.submissionCount]: count });
    } catch (e) {
      if ((e as { code?: number }).code === GRPC_STATUS_NOT_FOUND) return;
      throw e;
    }
  }

  async adjustSubmissionCount(surveyId: string, loiId: string, delta: number) {
    const loiRef = this.db_.doc(loi(surveyId, loiId));
    await this.db_.runTransaction(async tx => {
      const loiDoc = (await tx.get(loiRef)).data();
      if (!loiDoc) return;
      const lastModified = loiDoc[l.lastModified] ?? loiDoc[l.created] ?? {};
      tx.update(loiRef, {
        [l.submissionCount]: FieldValue.increment(delta),
        [l.lastModified]: {
          ...lastModified,
          [ai.serverTimestamp]: toDocumentData(toTimestampPb(Date.now())),
        },
      });
    });
  }

  async updateLoiProperties(
    surveyId: string,
    loiId: string,
    loiDoc: DocumentData
  ) {
    const loiRef = this.db_.doc(loi(surveyId, loiId));
    const update: DocumentData = { [l.properties]: loiDoc[l.properties] };
    if (l.created in loiDoc) update[l.created] = loiDoc[l.created];
    if (l.lastModified in loiDoc)
      update[l.lastModified] = loiDoc[l.lastModified];
    await loiRef.update(update);
  }

  async updateSurveyAuditInfo(surveyId: string, surveyDoc: DocumentData) {
    const surveyRef = this.db_.doc(survey(surveyId));
    const update: DocumentData = {};
    if (sv.created in surveyDoc) update[sv.created] = surveyDoc[sv.created];
    if (sv.lastModified in surveyDoc)
      update[sv.lastModified] = surveyDoc[sv.lastModified];
    // Firestore rejects an update with no fields.
    if (Object.keys(update).length === 0) return;
    await surveyRef.update(update);
  }

  static toFirestoreMap(geometry: any) {
    return Object.fromEntries(
      Object.entries(geometry).map(([key, value]) => [
        key,
        Datastore.toFirestoreValue(value),
      ])
    );
  }

  static toFirestoreValue(value: any): any {
    if (value === null) {
      return null;
    }
    if (Array.isArray(value)) {
      if (value.length === 2 && value.every(x => typeof x === 'number')) {
        // Note: GeoJSON coordinates are in lng-lat order. We reverse that order for GeoPoint, which uses
        // lat-lng order.
        return new GeoPoint(value[1] as number, value[0] as number);
      }
      // Convert array to map.
      return Object.fromEntries(
        value.map((x, i) => [i, Datastore.toFirestoreValue(x)])
      );
    }
    return value;
  }

  /**
   *
   * @param geoJsonGeometry pseudo GeoJSON geometry object, should have the following fields:
   * {
   *    type: string
   *    geometry: any (note that this is expected to be a map rather than a list of lists because of how we store data in Firestore)
   * }
   *
   * @returns GeoJSON geometry object (with geometry as list of lists)
   */
  static fromFirestoreMap(geoJsonGeometry: object): Geometry {
    const geometryObject = geoJsonGeometry as pseudoGeoJsonGeometry;
    if (!geometryObject) {
      throw new Error(
        `${geoJsonGeometry} is not of type pseudoGeoJsonGeometry`
      );
    }

    geometryObject.coordinates = this.fromFirestoreValue(
      geometryObject.coordinates
    );

    return geometryObject as unknown as Geometry;
  }

  static fromFirestoreValue(coordinates: any) {
    if (coordinates instanceof GeoPoint) {
      // Note: GeoJSON coordinates are in lng-lat order.
      return [coordinates.longitude, coordinates.latitude];
    }

    if (typeof coordinates !== 'object') {
      return coordinates;
    }
    const result = new Array<any>(coordinates.length);

    Object.entries(coordinates).map(([i, nestedValue]) => {
      const index = Number.parseInt(i);
      if (!Number.isInteger(index)) {
        return coordinates;
      }

      result[index] = this.fromFirestoreValue(nestedValue);
    });

    return result;
  }

  /**
   * Removes a possible size suffix from the user's photo URL.
   *
   * @param photoURL The user's photo URL.
   */
  static trimPhotoURLSizeSuffix(photoURL: string): string {
    return photoURL.replace(/=s.*$/g, '');
  }
}
