/**
 * Copyright 2024 The Ground Authors.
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

import {
  createMockFirestore,
  stubAdminApi,
} from '@ground/lib/testing/firestore';
import {
  createPostRequestSpy,
  createResponseSpy,
} from './testing/http-test-helpers';
import { importGeoJsonCallback } from './import-geojson';
import { DecodedIdToken } from 'firebase-admin/auth';
import { Blob, FormData } from 'formdata-node';
import { StatusCodes } from 'http-status-codes';
import { invokeCallbackAsync } from './handlers';
import { Request } from 'firebase-functions/v2/https';
import { DATA_COLLECTOR_ROLE, SURVEY_ORGANIZER_ROLE } from './common/auth';
import { getDatastore, resetDatastore } from './common/context';
import * as broadcastModule from './common/broadcast';
import { Firestore } from 'firebase-admin/firestore';
import { registry } from '@ground/lib';
import { GroundProtos } from '@ground/proto';

import Pb = GroundProtos.ground.v1beta1;
const LAST_LOI_ID = 'loi-last';

const sv = registry.getFieldIds(Pb.Survey);
const l = registry.getFieldIds(Pb.LocationOfInterest);
const pr = registry.getFieldIds(Pb.LocationOfInterest.Property);
const g = registry.getFieldIds(Pb.Geometry);
const p = registry.getFieldIds(Pb.Point);
const c = registry.getFieldIds(Pb.Coordinates);
const pg = registry.getFieldIds(Pb.Polygon);
const lr = registry.getFieldIds(Pb.LinearRing);
const mp = registry.getFieldIds(Pb.MultiPolygon);
const ai = registry.getFieldIds(Pb.AuditInfo);
const ts = registry.getFieldIds(GroundProtos.google.protobuf.Timestamp);

// Clock of the device requesting the import, as reported in the form data.
const clientTimeMillis = Date.UTC(2026, 0, 2, 3, 4, 5);

const importAuditInfo = {
  [ai.clientTimestamp]: {
    [ts.seconds]: clientTimeMillis / 1000,
    [ts.nanos]: 0,
  },
  [ai.serverTimestamp]: {
    [ts.seconds]: jasmine.any(Number),
    [ts.nanos]: 0,
  },
};

describe('importGeoJson()', () => {
  let mockFirestore: Firestore;
  const surveyId = 'survey001';
  const jobId = 'job123';
  const email = 'somebody@test.it';
  const survey = {
    [sv.name]: 'Test',
    [sv.acl]: {
      [email]: SURVEY_ORGANIZER_ROLE,
    },
  };
  const testProperties = {
    name: 'Dinagat Islands',
    area: 3.08,
  };
  const geoJsonWithPoint = {
    type: 'FeatureCollection',
    features: [
      {
        type: 'Feature',
        geometry: {
          type: 'Point',
          coordinates: [125.6, 10.1],
        },
        properties: testProperties,
      },
    ],
  };
  const pointLoi = {
    [l.jobId]: 'job123',
    [l.geometry]: {
      [g.point]: {
        [p.coordinates]: { [c.latitude]: 10.1, [c.longitude]: 125.6 },
      },
    },
    [l.submissionCount]: 0,
    [l.source]: 1, // IMPORTED
    [l.properties]: {
      name: { [pr.stringValue]: 'Dinagat Islands' },
      area: { [pr.numericValue]: 3.08 },
    },
    [l.created]: importAuditInfo,
    [l.lastModified]: importAuditInfo,
  };
  const geoJsonWithPolygon = {
    type: 'FeatureCollection',
    features: [
      {
        type: 'Feature',
        geometry: {
          type: 'Polygon',
          coordinates: [
            [
              [100.0, 0.0],
              [101.0, 0.0],
              [101.0, 1.0],
              [100.0, 0.0],
            ],
          ],
        },
      },
    ],
  };
  const polygonLoi = {
    [l.jobId]: 'job123',
    [l.geometry]: {
      [g.polygon]: {
        [pg.shell]: {
          [lr.coordinates]: [
            { [c.latitude]: 0, [c.longitude]: 100 },
            { [c.latitude]: 0, [c.longitude]: 101 },
            { [c.latitude]: 1, [c.longitude]: 101 },
            { [c.latitude]: 0, [c.longitude]: 100 },
          ],
        },
      },
    },
    [l.submissionCount]: 0,
    [l.source]: 1, // IMPORTED
    [l.created]: importAuditInfo,
    [l.lastModified]: importAuditInfo,
  };
  const geoJsonWithMultiPolygon = {
    type: 'FeatureCollection',
    features: [
      {
        type: 'Feature',
        geometry: {
          type: 'MultiPolygon',
          coordinates: [
            [
              [
                [100.0, 0.0],
                [101.0, 0.0],
                [101.0, 1.0],
                [100.0, 0.0],
              ],
            ],
            [
              [
                [120.0, 1.0],
                [121.0, 1.0],
                [121.0, 2.0],
                [120.0, 1.0],
              ],
            ],
          ],
        },
      },
    ],
  };
  const multiPolygonLoi = {
    [l.jobId]: 'job123',
    [l.geometry]: {
      [g.multiPolygon]: {
        [mp.polygons]: [
          // polygons[0]
          {
            [pg.shell]: {
              [lr.coordinates]: [
                { [c.latitude]: 0, [c.longitude]: 100 },
                { [c.latitude]: 0, [c.longitude]: 101 },
                { [c.latitude]: 1, [c.longitude]: 101 },
                { [c.latitude]: 0, [c.longitude]: 100 },
              ],
            },
          },
          // polygons[1]
          {
            [pg.shell]: {
              [lr.coordinates]: [
                { [c.latitude]: 1, [c.longitude]: 120 },
                { [c.latitude]: 1, [c.longitude]: 121 },
                { [c.latitude]: 2, [c.longitude]: 121 },
                { [c.latitude]: 1, [c.longitude]: 120 },
              ],
            },
          },
        ],
      },
    },
    [l.submissionCount]: 0,
    [l.source]: 1, // IMPORTED
    [l.created]: importAuditInfo,
    [l.lastModified]: importAuditInfo,
  };
  const geoJsonWithNonCRS84Point = {
    type: 'FeatureCollection',
    features: [
      {
        type: 'Feature',
        geometry: {
          type: 'Point',
          coordinates: [300, 10.1],
        },
        properties: testProperties,
      },
    ],
  };

  const testCases = [
    {
      desc: 'imports points',
      input: geoJsonWithPoint,
      expectedStatus: StatusCodes.OK,
      expected: [pointLoi],
    },
    {
      desc: 'imports polygons',
      input: geoJsonWithPolygon,
      expectedStatus: StatusCodes.OK,
      expected: [polygonLoi],
    },
    {
      desc: 'imports multi-polygons',
      input: geoJsonWithMultiPolygon,
      expectedStatus: StatusCodes.OK,
      expected: [multiPolygonLoi],
    },
    {
      desc: 'imports unsupported feature type',
      input: { ...geoJsonWithPoint, type: 'UnsupportedFeature' },
      expectedStatus: StatusCodes.BAD_REQUEST,
      expected: [],
    },
    {
      desc: 'rejects a file whose coordinates are not longitude/latitude',
      input: geoJsonWithNonCRS84Point,
      expectedStatus: StatusCodes.BAD_REQUEST,
      expected: [],
    },
    {
      desc: 'rejects a file in another CRS',
      input: {
        type: 'FeatureCollection',
        crs: { type: 'name', properties: { name: 'EPSG:3857' } },
        features: geoJsonWithPoint.features,
      },
      expectedStatus: StatusCodes.BAD_REQUEST,
      expected: [],
    },
    {
      desc: 'rejects a CRS that is not given by name',
      input: {
        type: 'FeatureCollection',
        crs: { type: 'link', properties: { href: 'http://x/crs.wkt' } },
        features: geoJsonWithPoint.features,
      },
      expectedStatus: StatusCodes.BAD_REQUEST,
      expected: [],
    },
    {
      desc: 'imports a file declaring CRS84',
      input: {
        type: 'FeatureCollection',
        crs: {
          type: 'name',
          properties: { name: 'urn:ogc:def:crs:OGC:1.3:CRS84' },
        },
        features: geoJsonWithPoint.features,
      },
      expectedStatus: StatusCodes.OK,
      expected: [pointLoi],
    },
    {
      desc: 'imports a file declaring its CRS in another case',
      input: {
        type: 'FeatureCollection',
        crs: { type: 'name', properties: { name: 'epsg:4326' } },
        features: geoJsonWithPoint.features,
      },
      expectedStatus: StatusCodes.OK,
      expected: [pointLoi],
    },
    {
      desc: 'imports a file declaring EPSG:4326',
      input: {
        type: 'FeatureCollection',
        crs: { type: 'name', properties: { name: 'EPSG:4326' } },
        features: geoJsonWithPoint.features,
      },
      expectedStatus: StatusCodes.OK,
      expected: [pointLoi],
    },
  ];

  let insertLocationsOfInterestSpy: jasmine.Spy;
  let broadcastSpy: jasmine.Spy;

  beforeEach(() => {
    mockFirestore = createMockFirestore();
    stubAdminApi(mockFirestore);
    const db = getDatastore();
    insertLocationsOfInterestSpy = spyOn(
      db,
      'insertLocationsOfInterest'
    ).and.returnValue(Promise.resolve(LAST_LOI_ID));
    broadcastSpy = spyOn(broadcastModule, 'broadcastUpdate').and.returnValue(
      Promise.resolve('')
    );
  });

  afterEach(() => {
    resetDatastore();
  });

  function createPostData(
    surveyId: string,
    jobId: string,
    geoJson: object,
    clientTimestamp?: number
  ) {
    const form = new FormData();
    form.append('survey', surveyId);
    form.append('job', jobId);
    // Fields are read as they stream in, so they must precede the file.
    if (clientTimestamp !== undefined) {
      form.append('clientTimestamp', clientTimestamp.toString());
    }
    form.append('file', new Blob([JSON.stringify(geoJson)]), 'file.json');
    return form;
  }

  async function runImport(geoJson: object, clientTimestamp?: number) {
    const req = await createPostRequestSpy(
      { url: '/importGeoJson' },
      createPostData(surveyId, jobId, geoJson, clientTimestamp)
    );
    const res = createResponseSpy();
    try {
      // Ideally we would call `importGeoJson` directly rather than via `invokeCallbackAsync`,
      // but that would require mocking all middleware which may be overkill.
      await invokeCallbackAsync(importGeoJsonCallback, req, res, {
        email,
      } as DecodedIdToken);
    } catch (err) {
      console.log(err);
    }
    return res;
  }

  testCases.forEach(({ desc, input, expectedStatus, expected }) =>
    it(desc, async () => {
      // Add survey.
      mockFirestore.doc(`surveys/${surveyId}`).set(survey);

      const res = await runImport(input, clientTimeMillis);

      expect(res.status).toHaveBeenCalledOnceWith(expectedStatus);
      if (expectedStatus === StatusCodes.OK) {
        expect(insertLocationsOfInterestSpy).toHaveBeenCalledOnceWith(
          surveyId,
          expected
        );
      } else {
        expect(insertLocationsOfInterestSpy).not.toHaveBeenCalled();
      }
    })
  );

  it('names the way to convert the file when its CRS is not supported', async () => {
    mockFirestore.doc(`surveys/${surveyId}`).set(survey);

    const res = await runImport({
      type: 'FeatureCollection',
      crs: { type: 'name', properties: { name: 'EPSG:3857' } },
      features: geoJsonWithPoint.features,
    });

    expect(res.end as jasmine.Spy).toHaveBeenCalledWith(
      jasmine.stringContaining('ogr2ogr')
    );
  });

  it('rejects a CRS whose name is not a string, saying how to convert', async () => {
    mockFirestore.doc(`surveys/${surveyId}`).set(survey);

    const res = await runImport({
      type: 'FeatureCollection',
      crs: { type: 'name', properties: { name: 4326 } },
      features: geoJsonWithPoint.features,
    });

    expect(res.status).toHaveBeenCalledOnceWith(StatusCodes.BAD_REQUEST);
    expect(res.end as jasmine.Spy).toHaveBeenCalledWith(
      jasmine.stringContaining('ogr2ogr')
    );
    expect(insertLocationsOfInterestSpy).not.toHaveBeenCalled();
  });

  it('skips null features and malformed geometries', async () => {
    mockFirestore.doc(`surveys/${surveyId}`).set(survey);

    const res = await runImport(
      {
        ...geoJsonWithPoint,
        features: [
          null,
          { type: 'Feature', geometry: { type: 'Point' }, properties: {} },
          {
            type: 'Feature',
            geometry: { type: 'Polygon', coordinates: 'oops' },
            properties: {},
          },
          ...geoJsonWithPoint.features,
        ],
      },
      clientTimeMillis
    );

    expect(res.status).toHaveBeenCalledOnceWith(StatusCodes.OK);
    expect(insertLocationsOfInterestSpy).toHaveBeenCalledOnceWith(surveyId, [
      pointLoi,
    ]);
  });

  it('does not take malformed geometries for coordinates out of range', async () => {
    mockFirestore.doc(`surveys/${surveyId}`).set(survey);

    const res = await runImport({
      ...geoJsonWithPoint,
      features: [
        { type: 'Feature', geometry: { type: 'Point' }, properties: {} },
      ],
    });

    expect(res.status).toHaveBeenCalledOnceWith(StatusCodes.OK);
    expect(insertLocationsOfInterestSpy).toHaveBeenCalledOnceWith(surveyId, []);
  });

  it('skips features without a geometry', async () => {
    mockFirestore.doc(`surveys/${surveyId}`).set(survey);

    const res = await runImport(
      {
        ...geoJsonWithPoint,
        features: [
          { type: 'Feature', geometry: null, properties: {} },
          { type: 'Feature', properties: {} },
          ...geoJsonWithPoint.features,
        ],
      },
      clientTimeMillis
    );

    expect(res.status).toHaveBeenCalledOnceWith(StatusCodes.OK);
    expect(insertLocationsOfInterestSpy).toHaveBeenCalledOnceWith(surveyId, [
      pointLoi,
    ]);
  });

  it('does not take features without a geometry for out of range ones', async () => {
    mockFirestore.doc(`surveys/${surveyId}`).set(survey);

    const res = await runImport({
      ...geoJsonWithPoint,
      features: [{ type: 'Feature', geometry: null, properties: {} }],
    });

    expect(res.status).toHaveBeenCalledOnceWith(StatusCodes.OK);
    expect(insertLocationsOfInterestSpy).toHaveBeenCalledOnceWith(surveyId, []);
  });

  it('keeps the features in range when others are out of range', async () => {
    mockFirestore.doc(`surveys/${surveyId}`).set(survey);

    const res = await runImport(
      {
        ...geoJsonWithPoint,
        features: [
          ...geoJsonWithPoint.features,
          ...geoJsonWithNonCRS84Point.features,
        ],
      },
      clientTimeMillis
    );

    expect(res.status).toHaveBeenCalledOnceWith(StatusCodes.OK);
    expect(insertLocationsOfInterestSpy).toHaveBeenCalledOnceWith(surveyId, [
      pointLoi,
    ]);
  });

  it('announces the imported batch with a single message', async () => {
    mockFirestore.doc(`surveys/${surveyId}`).set(survey);

    await runImport(geoJsonWithPoint, clientTimeMillis);

    expect(broadcastSpy).toHaveBeenCalledTimes(1);
    const [update] = broadcastSpy.calls.mostRecent().args;
    expect(update).toEqual({
      type: 'loi',
      surveyId,
      loiId: LAST_LOI_ID,
      deleted: false,
    });
  });

  it('announces nothing when no LOI was imported', async () => {
    mockFirestore.doc(`surveys/${surveyId}`).set(survey);
    insertLocationsOfInterestSpy.and.returnValue(Promise.resolve(null));

    await runImport(geoJsonWithPoint, clientTimeMillis);

    expect(broadcastSpy).not.toHaveBeenCalled();
  });

  it('falls back to the server clock when no client timestamp is sent', async () => {
    mockFirestore.doc(`surveys/${surveyId}`).set(survey);

    await runImport(geoJsonWithPoint);

    const [, docs] = insertLocationsOfInterestSpy.calls.mostRecent().args;
    const created = docs[0][l.created];
    expect(created[ai.clientTimestamp]).toEqual(created[ai.serverTimestamp]);
  });

  it('bulk-inserts all features in a single call', async () => {
    mockFirestore.doc(`surveys/${surveyId}`).set(survey);
    const geoJsonWithMultiplePoints = {
      type: 'FeatureCollection',
      features: [
        {
          type: 'Feature',
          geometry: { type: 'Point', coordinates: [125.6, 10.1] },
          properties: {},
        },
        {
          type: 'Feature',
          geometry: { type: 'Point', coordinates: [126.0, 11.0] },
          properties: {},
        },
        {
          type: 'Feature',
          geometry: { type: 'Point', coordinates: [127.0, 12.0] },
          properties: {},
        },
      ],
    };

    await runImport(geoJsonWithMultiplePoints);

    // All features must be passed to a single bulk insert call, not one call per feature.
    expect(insertLocationsOfInterestSpy).toHaveBeenCalledTimes(1);
    const [calledSurveyId, calledDocs] =
      insertLocationsOfInterestSpy.calls.mostRecent().args;
    expect(calledSurveyId).toBe(surveyId);
    expect(calledDocs.length).toBe(3);
  });

  describe('when the form names a survey the caller cannot import into', () => {
    const otherSurveyId = 'survey002';

    type Part = { name: string; value: string; filename?: string };

    const field = (name: string, value: string): Part => ({ name, value });
    const file = (filename: string): Part => ({
      name: 'file',
      value: JSON.stringify(geoJsonWithPoint),
      filename,
    });

    /**
     * Sends a multipart form whose parts are in exactly the given order. The
     * `FormData` helpers can't be used for this: they group fields that share
     * a name, so they can't send `survey` both before and after the file.
     */
    async function runParts(parts: Part[]) {
      const boundary = 'test-boundary';
      const body =
        parts
          .map(({ name, value, filename }) =>
            [
              `--${boundary}`,
              `Content-Disposition: form-data; name="${name}"` +
                (filename ? `; filename="${filename}"` : ''),
              ...(filename ? ['Content-Type: application/json'] : []),
              '',
              value,
              '',
            ].join('\r\n')
          )
          .join('') + `--${boundary}--\r\n`;
      const req = jasmine.createSpyObj<Request>('request', [], {
        url: '/importGeoJson',
        method: 'POST',
        headers: {
          'content-type': `multipart/form-data; boundary=${boundary}`,
        },
        rawBody: Buffer.from(body),
      });
      const res = createResponseSpy();
      try {
        await invokeCallbackAsync(importGeoJsonCallback, req, res, {
          email,
        } as DecodedIdToken);
      } catch (err) {
        console.log(err);
      }
      return res;
    }

    beforeEach(() => {
      // The caller is an organizer of `surveyId`, but only a data collector of
      // the other survey.
      mockFirestore.doc(`surveys/${surveyId}`).set(survey);
      mockFirestore.doc(`surveys/${otherSurveyId}`).set({
        [sv.name]: 'Someone else',
        [sv.acl]: { [email]: DATA_COLLECTOR_ROLE },
      });
    });

    function insertedSurveyIds(): string[] {
      return insertLocationsOfInterestSpy.calls
        .allArgs()
        .map(([insertedSurveyId]) => insertedSurveyId);
    }

    it('does not import into it when it is named before the file', async () => {
      const res = await runParts([
        field('survey', otherSurveyId),
        field('job', jobId),
        file('file.json'),
      ]);

      expect(res.status).toHaveBeenCalledWith(StatusCodes.FORBIDDEN);
      expect(insertedSurveyIds()).toEqual([]);
    });

    it('does not import into it when it is named after the file', async () => {
      const res = await runParts([
        field('survey', surveyId),
        field('job', jobId),
        file('file.json'),
        field('survey', otherSurveyId),
      ]);

      expect(res.status).toHaveBeenCalledWith(StatusCodes.BAD_REQUEST);
      expect(insertedSurveyIds()).toEqual([]);
    });

    it('does not import into it when it is named between two files', async () => {
      const res = await runParts([
        field('survey', surveyId),
        field('job', jobId),
        file('file1.json'),
        field('survey', otherSurveyId),
        file('file2.json'),
      ]);

      expect(res.status).toHaveBeenCalledWith(StatusCodes.BAD_REQUEST);
      expect(insertedSurveyIds()).toEqual([]);
    });

    it('rejects a field that arrives after the file, even for the same survey', async () => {
      const res = await runParts([
        field('survey', surveyId),
        field('job', jobId),
        file('file.json'),
        field('job', 'another-job'),
      ]);

      expect(res.status).toHaveBeenCalledWith(StatusCodes.BAD_REQUEST);
      expect(insertedSurveyIds()).toEqual([]);
    });
  });

  it('rejects a request without a file', async () => {
    mockFirestore.doc(`surveys/${surveyId}`).set(survey);
    const form = new FormData();
    form.append('survey', surveyId);
    form.append('job', jobId);
    const req = await createPostRequestSpy({ url: '/importGeoJson' }, form);
    const res = createResponseSpy();
    try {
      await invokeCallbackAsync(importGeoJsonCallback, req, res, {
        email,
      } as DecodedIdToken);
    } catch {
      // Expected to reject.
    }

    expect(res.status).toHaveBeenCalledWith(StatusCodes.BAD_REQUEST);
    expect(insertLocationsOfInterestSpy).not.toHaveBeenCalled();
  });

  it('rejects a file that is not valid JSON', async () => {
    mockFirestore.doc(`surveys/${surveyId}`).set(survey);
    const form = new FormData();
    form.append('survey', surveyId);
    form.append('job', jobId);
    form.append(
      'file',
      new Blob(['{"type":"FeatureCollection","features":[{oops}]}']),
      'file.json'
    );
    const req = await createPostRequestSpy({ url: '/importGeoJson' }, form);
    const res = createResponseSpy();
    try {
      await invokeCallbackAsync(importGeoJsonCallback, req, res, {
        email,
      } as DecodedIdToken);
    } catch {
      // Expected to reject.
    }

    expect(res.status).toHaveBeenCalledOnceWith(StatusCodes.BAD_REQUEST);
    expect(insertLocationsOfInterestSpy).not.toHaveBeenCalled();
  });

  it('surfaces errors thrown during async file processing', async () => {
    // Make fetchSurvey reject to simulate an unexpected async error in the file handler.
    const db = getDatastore();
    spyOn(db, 'fetchSurvey').and.returnValue(
      Promise.reject(new Error('Database connection failed'))
    );

    const req = await createPostRequestSpy(
      { url: '/importGeoJson' },
      createPostData(surveyId, jobId, geoJsonWithPoint)
    );
    const res = createResponseSpy();

    try {
      await invokeCallbackAsync(importGeoJsonCallback, req, res, {
        email,
      } as DecodedIdToken);
    } catch {
      // Expected to reject.
    }

    expect(res.status).toHaveBeenCalledWith(StatusCodes.INTERNAL_SERVER_ERROR);
  });
});
