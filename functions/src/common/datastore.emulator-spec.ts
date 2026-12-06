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
import { Firestore } from 'firebase-admin/firestore';
import { clearFirestore, emulatorFirestore } from '../testing/emulator';
import { getDatastore } from './context';
import { Datastore } from './datastore';

import Pb = GroundProtos.ground.v1beta1;

const l = registry.getFieldIds(Pb.LocationOfInterest);
const sb = registry.getFieldIds(Pb.Submission);

describe('Datastore against the Firestore emulator', () => {
  const surveyId = 'survey1';
  let firestore: Firestore;
  let db: Datastore;

  beforeAll(() => {
    firestore = emulatorFirestore();
    db = getDatastore();
  });

  beforeEach(clearFirestore);

  describe('fetchLoisSubmissions()', () => {
    function addLoi(id: string, jobId = 'job1') {
      return firestore
        .doc(`surveys/${surveyId}/lois/${id}`)
        .set({ [l.jobId]: jobId });
    }

    function addSubmission(
      id: string,
      loiId: string,
      ownerId: string,
      jobId = 'job1'
    ) {
      return firestore.doc(`surveys/${surveyId}/submissions/${id}`).set({
        [sb.loiId]: loiId,
        [sb.jobId]: jobId,
        [sb.ownerId]: ownerId,
      });
    }

    beforeEach(async () => {
      // Mixed-case ids: the join only works if Firestore orders LOI ids the
      // same way as the submissions' LOI id field.
      await Promise.all([
        addLoi('A1'),
        addLoi('B2'),
        addLoi('a3'),
        addLoi('b4'),
        addLoi('other', 'job2'),
        addSubmission('s1', 'A1', 'alice'),
        addSubmission('s2', 'A1', 'bob'),
        addSubmission('s3', 'a3', 'alice'),
        addSubmission('s4', 'b4', 'bob'),
        addSubmission('s5', 'b4', 'alice'),
        addSubmission('s6', 'b4', 'bob'),
        addSubmission('s7', 'other', 'alice', 'job2'),
      ]);
    });

    async function pairs(ownerId: string | null) {
      const result: [string, string | undefined][] = [];
      // A page size of 2 makes both queries span several pages.
      const rows = await db.fetchLoisSubmissions(surveyId, 'job1', ownerId, 2);
      for await (const [loiDoc, submissionDoc] of rows) {
        result.push([loiDoc.id, submissionDoc?.id]);
      }
      return result;
    }

    it('pairs every LOI of the job with each of its submissions, across pages', async () => {
      expect(await pairs(null)).toEqual(
        jasmine.arrayWithExactContents([
          ['A1', 's1'],
          ['A1', 's2'],
          ['B2', undefined],
          ['a3', 's3'],
          ['b4', 's4'],
          ['b4', 's5'],
          ['b4', 's6'],
        ])
      );
    });

    it("pairs LOIs with only the given owner's submissions", async () => {
      expect(await pairs('alice')).toEqual(
        jasmine.arrayWithExactContents([
          ['A1', 's1'],
          ['B2', undefined],
          ['a3', 's3'],
          ['b4', 's5'],
        ])
      );
    });
  });

  describe('insertLocationsOfInterest()', () => {
    it('writes every LOI, returning the id of the last one', async () => {
      const lastId = await db.insertLocationsOfInterest(surveyId, [
        { [l.customTag]: 'first' },
        { [l.customTag]: 'second' },
        { [l.customTag]: 'last' },
      ]);

      const lois = await firestore.collection(`surveys/${surveyId}/lois`).get();
      expect(lois.docs.map(doc => doc.get(l.customTag))).toEqual(
        jasmine.arrayWithExactContents(['first', 'second', 'last'])
      );
      expect(
        (await firestore.doc(`surveys/${surveyId}/lois/${lastId}`).get()).get(
          l.customTag
        )
      ).toBe('last');
    });

    it('rejects when an LOI is too large to store', async () => {
      await expectAsync(
        db.insertLocationsOfInterest(surveyId, [
          { [l.customTag]: 'fits' },
          // Firestore documents are limited to 1 MiB, which a detailed
          // imported polygon can exceed.
          { [l.customTag]: 'x'.repeat(1_100_000) },
        ])
      ).toBeRejected();
    });
  });
});
