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
  createGetRequestSpy,
  createResponseSpy,
} from './testing/http-test-helpers';
import { DecodedIdToken } from 'firebase-admin/auth';
import { DATA_COLLECTOR_ROLE, SURVEY_ORGANIZER_ROLE } from './common/auth';
import { resetDatastore } from './common/context';
import * as context from './common/context';
import { PassThrough } from 'stream';
import { Firestore } from 'firebase-admin/firestore';
import { StatusCodes } from 'http-status-codes';
import { exportGeojsonHandler } from './export-geojson';
import { registry } from '@ground/lib';
import { GroundProtos } from '@ground/proto';

import Pb = GroundProtos.ground.v1beta1;
const sv = registry.getFieldIds(Pb.Survey);
const j = registry.getFieldIds(Pb.Job);
const t = registry.getFieldIds(Pb.Task);
const l = registry.getFieldIds(Pb.LocationOfInterest);
const pr = registry.getFieldIds(Pb.LocationOfInterest.Property);
const p = registry.getFieldIds(Pb.Point);
const c = registry.getFieldIds(Pb.Coordinates);
const g = registry.getFieldIds(Pb.Geometry);
const pg = registry.getFieldIds(Pb.Polygon);
const lr = registry.getFieldIds(Pb.LinearRing);
const mq = registry.getFieldIds(Pb.Task.MultipleChoiceQuestion);
const op = registry.getFieldIds(Pb.Task.MultipleChoiceQuestion.Option);

type StorageFile = ReturnType<
  ReturnType<typeof context.getStorageBucket>['file']
>;

describe('export()', () => {
  let mockFirestore: Firestore;
  let storageChunks: string[];
  let mockFile: jasmine.SpyObj<StorageFile>;
  const FIREBASE_DOWNLOAD_URL_PREFIX =
    'https://firebasestorage.googleapis.com/v0/b/test-bucket/o/';
  const email = 'somebody@test.it';
  const userId = 'user5000';
  const survey = {
    [sv.name]: 'Test survey',
    [sv.acl]: {
      [email]: DATA_COLLECTOR_ROLE,
    },
    [sv.dataVisibility]: Pb.Survey.DataVisibility.CONTRIBUTOR_AND_ORGANIZERS,
  };
  const job1 = {
    id: 'job123',
    [j.name]: 'Test job',
    [j.tasks]: [
      {
        [t.id]: 'task001',
        [t.prompt]: 'What is the meaning of life?',
        [t.textQuestion]: {
          ['1' /* type */]: Pb.Task.TextQuestion.Type.SHORT_TEXT,
        },
      },
      {
        [t.id]: 'task002',
        [t.prompt]: 'How much?',
        [t.numberQuestion]: {
          ['1' /* type */]: Pb.Task.NumberQuestion.Type.FLOAT,
        },
      },
      {
        [t.id]: 'task003',
        [t.prompt]: 'When?',
        [t.dateTimeQuestion]: {
          ['1' /* type */]: Pb.Task.DateTimeQuestion.Type.BOTH_DATE_AND_TIME,
        },
      },
      {
        [t.id]: 'task004',
        [t.prompt]: 'Which ones?',
        [t.multipleChoiceQuestion]: {
          [mq.type]: Pb.Task.MultipleChoiceQuestion.Type.SELECT_MULTIPLE,
          [mq.options]: [
            {
              [op.id]: 'aaa',
              [op.index]: 1,
              [op.label]: 'AAA',
            },
            {
              [op.id]: 'bbb',
              [op.index]: 2,
              [op.label]: 'BBB',
            },
          ],
          [mq.hasOtherOption]: true,
        },
      },
      {
        [t.id]: 'task005',
        [t.prompt]: 'Where are you now?',
        [t.captureLocation]: {
          ['1' /* min_accuracy_meters */]: 999999,
        },
      },
      {
        [t.id]: 'task006',
        [t.prompt]: 'Take a photo',
        [t.takePhoto]: {
          ['1' /* min_heading_degrees */]: 0,
          ['2' /* max_heading_degrees */]: 360,
        },
      },
    ],
  };
  const pointLoi1 = {
    id: 'loi100',
    [l.id]: 'loi100',
    [l.jobId]: job1.id,
    [l.customTag]: 'POINT_001',
    [l.geometry]: {
      [g.point]: {
        [p.coordinates]: { [c.latitude]: 10.1, [c.longitude]: 125.6 },
      },
    },
    [l.submissionCount]: 0,
    [l.source]: Pb.LocationOfInterest.Source.FIELD_DATA,
    [l.properties]: {
      area: { [pr.numericValue]: 3.08 },
      name: { [pr.stringValue]: 'Dinagat Islands' },
    },
    [l.ownerId]: userId,
  };
  const pointLoi2 = {
    id: 'loi200',
    [l.id]: 'loi200',
    [l.jobId]: job1.id,
    [l.customTag]: 'POINT_002',
    [l.geometry]: {
      [g.point]: {
        [p.coordinates]: { [c.latitude]: 47.05, [c.longitude]: 8.3 },
      },
    },
    [l.submissionCount]: 0,
    [l.source]: Pb.LocationOfInterest.Source.FIELD_DATA,
    [l.properties]: {
      name: { [pr.stringValue]: 'Luzern' },
    },
  };
  const testCases = [
    {
      desc: 'export point',
      jobId: job1.id,
      survey: survey,
      jobs: [job1],
      lois: [pointLoi1, pointLoi2],
      expectedFilename: 'test-job.geojson',
      expectedGeojson: {
        type: 'FeatureCollection',
        features: [
          {
            type: 'Feature',
            properties: { area: 3.08, name: 'Dinagat Islands' },
            geometry: { type: 'Point', coordinates: [125.6, 10.1] },
          },
        ],
      },
    },
  ];

  beforeEach(() => {
    mockFirestore = createMockFirestore();
    stubAdminApi(mockFirestore);
    storageChunks = [];
    const writeStream = new PassThrough();
    writeStream.on('data', (chunk: Buffer) =>
      storageChunks.push(chunk.toString())
    );
    mockFile = jasmine.createSpyObj<StorageFile>('file', [
      'createWriteStream',
      'setMetadata',
    ]);
    mockFile.createWriteStream.and.returnValue(writeStream);
    // setMetadata() is overloaded, so its spy type only fits the callback form.
    (mockFile.setMetadata as jasmine.Spy).and.resolveTo([{}]);
    Object.defineProperty(mockFile, 'name', {
      value: 'temp/user5000/job.geojson',
    });
    Object.defineProperty(mockFile, 'bucket', {
      value: { name: 'test-bucket' },
    });
    const mockBucket = jasmine.createSpyObj('bucket', ['file']);
    mockBucket.file.and.returnValue(mockFile);
    spyOn(context, 'getStorageBucket').and.returnValue(mockBucket);
  });

  afterEach(() => {
    resetDatastore();
  });

  testCases.forEach(
    ({ desc, jobId, survey, jobs, lois, expectedFilename, expectedGeojson }) =>
      it(desc, async () => {
        // Populate database.
        mockFirestore.doc(`surveys/${survey.id}`).set(survey);
        jobs?.forEach(({ id, ...job }) =>
          mockFirestore.doc(`surveys/${survey.id}/jobs/${id}`).set(job)
        );
        lois?.forEach(({ id, ...loi }) =>
          mockFirestore.doc(`surveys/${survey.id}/lois/${id}`).set(loi)
        );

        // Build mock request and response.
        const req = await createGetRequestSpy({
          url: '/exportGeojson',
          query: {
            survey: survey.id,
            job: jobId,
          },
        });
        const res = createResponseSpy();

        // Run export handler.
        await exportGeojsonHandler(req, res, {
          email,
          uid: userId,
        } as DecodedIdToken);

        // Check post-conditions.
        expect(res.redirect as jasmine.Spy).toHaveBeenCalledTimes(1);
        const redirectUrl: string = (
          res.redirect as jasmine.Spy
        ).calls.mostRecent().args[0];
        expect(redirectUrl).toContain(FIREBASE_DOWNLOAD_URL_PREFIX);
        expect(mockFile.createWriteStream).toHaveBeenCalledWith(
          jasmine.objectContaining({
            metadata: jasmine.objectContaining({
              contentDisposition: `attachment; filename=${expectedFilename}`,
            }),
          })
        );
        const output = JSON.parse(storageChunks.join(''));
        expect(output).toEqual(expectedGeojson);
        expect(JSON.stringify(output)).toEqual(JSON.stringify(expectedGeojson));
      })
  );

  describe('who sees which LOIs', () => {
    const organizer = { email: 'organizer@test.it', uid: 'organizer1' };
    const collector = { email, uid: userId };
    const othersPoint = {
      ...pointLoi2,
      [l.ownerId]: 'user2',
    };
    const importedPolygon = {
      id: 'loi300',
      [l.id]: 'loi300',
      [l.jobId]: job1.id,
      [l.source]: Pb.LocationOfInterest.Source.IMPORTED,
      [l.geometry]: {
        [g.polygon]: {
          [pg.shell]: {
            [lr.coordinates]: [
              { [c.latitude]: 1, [c.longitude]: 2 },
              { [c.latitude]: 3, [c.longitude]: 4 },
              { [c.latitude]: 5, [c.longitude]: 6 },
              { [c.latitude]: 1, [c.longitude]: 2 },
            ],
          },
        },
      },
      [l.properties]: { name: { [pr.stringValue]: 'Imported' } },
    };
    const ownFeature = {
      type: 'Feature',
      properties: { area: 3.08, name: 'Dinagat Islands' },
      geometry: { type: 'Point', coordinates: [125.6, 10.1] },
    };
    const othersFeature = {
      type: 'Feature',
      properties: { name: 'Luzern' },
      geometry: { type: 'Point', coordinates: [8.3, 47.05] },
    };
    const importedFeature = {
      type: 'Feature',
      properties: { name: 'Imported' },
      geometry: {
        type: 'Polygon',
        coordinates: [
          [
            [2, 1],
            [4, 3],
            [6, 5],
            [2, 1],
          ],
        ],
      },
    };

    async function exportAs(
      user: { email: string; uid: string },
      dataVisibility: Pb.Survey.DataVisibility,
      lois: object[] = [pointLoi1, othersPoint, importedPolygon]
    ) {
      await mockFirestore.doc('surveys/s1').set({
        [sv.name]: 'Test survey',
        [sv.acl]: {
          [email]: DATA_COLLECTOR_ROLE,
          [organizer.email]: SURVEY_ORGANIZER_ROLE,
        },
        [sv.generalAccess]: Pb.Survey.GeneralAccess.RESTRICTED,
        [sv.dataVisibility]: dataVisibility,
      });
      const { id: jobId, ...job } = job1;
      await mockFirestore.doc(`surveys/s1/jobs/${jobId}`).set(job);
      for (const { id, ...loi } of lois as { id: string }[]) {
        await mockFirestore.doc(`surveys/s1/lois/${id}`).set(loi);
      }
      const req = await createGetRequestSpy({
        url: '/exportGeojson',
        query: { survey: 's1', job: jobId },
      });
      const res = createResponseSpy();
      await exportGeojsonHandler(req, res, user as DecodedIdToken);
      return res;
    }

    function exportedFeatures(): object[] {
      return JSON.parse(storageChunks.join('')).features;
    }

    it('gives collectors only their own and imported LOIs when data is restricted', async () => {
      await exportAs(
        collector,
        Pb.Survey.DataVisibility.CONTRIBUTOR_AND_ORGANIZERS
      );

      expect(exportedFeatures()).toEqual(
        jasmine.arrayWithExactContents([ownFeature, importedFeature])
      );
    });

    it('gives collectors every LOI when all participants may view data', async () => {
      await exportAs(
        collector,
        Pb.Survey.DataVisibility.ALL_SURVEY_PARTICIPANTS
      );

      expect(exportedFeatures()).toEqual(
        jasmine.arrayWithExactContents([
          ownFeature,
          othersFeature,
          importedFeature,
        ])
      );
    });

    it('gives organizers every LOI even when data is restricted', async () => {
      await exportAs(
        organizer,
        Pb.Survey.DataVisibility.CONTRIBUTOR_AND_ORGANIZERS
      );

      expect(exportedFeatures()).toEqual(
        jasmine.arrayWithExactContents([
          ownFeature,
          othersFeature,
          importedFeature,
        ])
      );
    });

    it('refuses users with no role, writing no file', async () => {
      const res = await exportAs(
        { email: 'outsider@test.it', uid: 'outsider1' },
        Pb.Survey.DataVisibility.ALL_SURVEY_PARTICIPANTS
      );

      expect(res.status).toHaveBeenCalledWith(StatusCodes.FORBIDDEN);
      expect(mockFile.createWriteStream).not.toHaveBeenCalled();
    });

    it('writes valid GeoJSON when LOIs are skipped', async () => {
      spyOn(console, 'debug');
      const noGeometry = { ...pointLoi1, id: 'loi000', [l.id]: 'loi000' };
      delete (noGeometry as Record<string, unknown>)[l.geometry];

      await exportAs(
        organizer,
        Pb.Survey.DataVisibility.CONTRIBUTOR_AND_ORGANIZERS,
        [noGeometry, pointLoi1, noGeometry, othersPoint]
      );

      expect(exportedFeatures()).toEqual(
        jasmine.arrayWithExactContents([ownFeature, othersFeature])
      );
    });
  });
});
