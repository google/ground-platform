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
import { registry } from '@ground/lib';
import { GroundProtos } from '@ground/proto';
import { DecodedIdToken } from 'firebase-admin/auth';
import { Firestore } from 'firebase-admin/firestore';
import { PassThrough } from 'stream';
import { DATA_COLLECTOR_ROLE, SURVEY_ORGANIZER_ROLE } from './common/auth';
import * as context from './common/context';
import { exportCsvHandler } from './export-csv';
import { clearFirestore, emulatorFirestore } from './testing/emulator';
import {
  createGetRequestSpy,
  createResponseSpy,
} from './testing/http-test-helpers';

import Pb = GroundProtos.ground.v1beta1;

const sv = registry.getFieldIds(Pb.Survey);
const j = registry.getFieldIds(Pb.Job);
const t = registry.getFieldIds(Pb.Task);
const l = registry.getFieldIds(Pb.LocationOfInterest);
const pr = registry.getFieldIds(Pb.LocationOfInterest.Property);
const g = registry.getFieldIds(Pb.Geometry);
const p = registry.getFieldIds(Pb.Point);
const c = registry.getFieldIds(Pb.Coordinates);
const sb = registry.getFieldIds(Pb.Submission);
const d = registry.getFieldIds(Pb.TaskData);

/** Splits a CSV line written by the export, which quotes every string. */
function parseCsvLine(line: string): string[] {
  return [...line.matchAll(/("(?:[^"]|"")*"|[^,]*)(?:,|$)/g)]
    .slice(0, -1)
    .map(([, value]) => value.replace(/^"|"$/g, '').replace(/""/g, '"'));
}

describe('exportCsvHandler() against the Firestore emulator', () => {
  const surveyId = 'survey1';
  const jobId = 'job1';
  const alice = { email: 'alice@example.com', uid: 'alice' };
  const bob = { email: 'bob@example.com', uid: 'bob' };
  const organizer = { email: 'organizer@example.com', uid: 'organizer' };
  let firestore: Firestore;
  let csvChunks: string[];

  beforeAll(() => (firestore = emulatorFirestore()));

  beforeEach(async () => {
    await clearFirestore();
    csvChunks = [];
    const writeStream = new PassThrough();
    writeStream.on('data', (chunk: Buffer) => csvChunks.push(chunk.toString()));
    const file = {
      name: 'temp/export.csv',
      bucket: { name: 'test-bucket' },
      createWriteStream: () => writeStream,
      setMetadata: () => Promise.resolve([{}]),
    };
    spyOn(context, 'getStorageBucket').and.returnValue({
      file: () => file,
    } as unknown as ReturnType<typeof context.getStorageBucket>);

    await firestore.doc(`surveys/${surveyId}`).set({
      [sv.name]: 'Survey',
      [sv.acl]: {
        [alice.email]: DATA_COLLECTOR_ROLE,
        [bob.email]: DATA_COLLECTOR_ROLE,
        [organizer.email]: SURVEY_ORGANIZER_ROLE,
      },
      [sv.dataVisibility]: Pb.Survey.DataVisibility.CONTRIBUTOR_AND_ORGANIZERS,
    });
    await firestore.doc(`surveys/${surveyId}/jobs/${jobId}`).set({
      [j.name]: 'Job',
      [j.tasks]: [
        { [t.id]: 'task1', [t.prompt]: 'Name', [t.textQuestion]: {} },
      ],
    });
    const lois: [string, object][] = [
      ['A', { [l.ownerId]: alice.uid }],
      ['B', { [l.ownerId]: bob.uid }],
      [
        'I',
        {
          [l.source]: Pb.LocationOfInterest.Source.IMPORTED,
          [l.properties]: { region: { [pr.stringValue]: 'North' } },
        },
      ],
      ['E', { [l.ownerId]: alice.uid }],
    ];
    const submissions: [string, string, string][] = [
      ['A', alice.uid, 'alice on A'],
      ['B', bob.uid, 'bob on B'],
      ['I', alice.uid, 'alice on I'],
      ['I', bob.uid, 'bob on I'],
    ];
    await Promise.all([
      ...lois.map(([tag, fields]) =>
        firestore.doc(`surveys/${surveyId}/lois/loi${tag}`).set({
          [l.jobId]: jobId,
          [l.customTag]: tag,
          [l.source]: Pb.LocationOfInterest.Source.FIELD_DATA,
          [l.geometry]: {
            [g.point]: {
              [p.coordinates]: { [c.latitude]: 1, [c.longitude]: 2 },
            },
          },
          ...fields,
        })
      ),
      ...submissions.map(([tag, ownerId, answer], i) =>
        firestore.doc(`surveys/${surveyId}/submissions/s${i}`).set({
          [sb.loiId]: `loi${tag}`,
          [sb.jobId]: jobId,
          [sb.ownerId]: ownerId,
          [sb.taskData]: [
            {
              [d.id]: `d${i}`,
              [d.taskId]: 'task1',
              [d.textResponse]: { '1': answer },
            },
          ],
        })
      ),
    ]);
  });

  /** Exports the job as `user`, returning the rows by column name. */
  async function exportAs(user: { email: string; uid: string }) {
    const req = await createGetRequestSpy({
      url: '/exportCsv',
      query: { survey: surveyId, job: jobId },
      headers: {},
    });
    await exportCsvHandler(req, createResponseSpy(), user as DecodedIdToken);
    const [header, ...lines] = csvChunks.join('').trim().split('\n');
    const columns = parseCsvLine(header);
    return lines.map(line => {
      const values = parseCsvLine(line);
      return Object.fromEntries(columns.map((name, i) => [name, values[i]]));
    });
  }

  it('gives organizers every submission, and LOIs without any once', async () => {
    const rows = await exportAs(organizer);

    expect(rows.map(row => [row['system:index'], row['data:Name']])).toEqual(
      jasmine.arrayWithExactContents([
        ['A', 'alice on A'],
        ['B', 'bob on B'],
        ['I', 'alice on I'],
        ['I', 'bob on I'],
        ['E', ''],
      ])
    );
    expect(rows.find(row => row['system:index'] === 'I')!.region).toBe('North');
  });

  it('gives collectors only their own data and imported LOIs when data is restricted', async () => {
    const rows = await exportAs(alice);

    expect(rows.map(row => [row['system:index'], row['data:Name']])).toEqual(
      jasmine.arrayWithExactContents([
        ['A', 'alice on A'],
        ['I', 'alice on I'],
        ['E', ''],
      ])
    );
  });
});
