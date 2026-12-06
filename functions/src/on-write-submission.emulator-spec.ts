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
import { DocumentSnapshot, Firestore } from 'firebase-admin/firestore';
import { Change, FirestoreEvent } from 'firebase-functions/v2/firestore';
import { onWriteSubmissionHandler } from './on-write-submission';
import { clearFirestore, emulatorFirestore } from './testing/emulator';

import Pb = GroundProtos.ground.v1beta1;

const l = registry.getFieldIds(Pb.LocationOfInterest);
const sb = registry.getFieldIds(Pb.Submission);
const ai = registry.getFieldIds(Pb.AuditInfo);
const ts = registry.getFieldIds(GroundProtos.google.protobuf.Timestamp);

describe('onWriteSubmissionHandler() against the Firestore emulator', () => {
  const surveyId = 'survey1';
  const loiPath = `surveys/${surveyId}/lois/loi1`;
  const createdSeconds = Date.UTC(2026, 0, 2) / 1000;
  const created = {
    [ai.userId]: 'user1',
    [ai.serverTimestamp]: { [ts.seconds]: createdSeconds },
  };
  let firestore: Firestore;

  beforeAll(() => (firestore = emulatorFirestore()));

  beforeEach(async () => {
    await clearFirestore();
    await firestore.doc(loiPath).set({
      [l.jobId]: 'job1',
      [l.created]: created,
      [l.lastModified]: created,
    });
  });

  /** Writes or deletes a submission, then runs the trigger for that change. */
  async function changeSubmission(id: string, exists: boolean) {
    const ref = firestore.doc(`surveys/${surveyId}/submissions/${id}`);
    const before = await ref.get();
    if (exists) await ref.set({ [sb.loiId]: 'loi1', [sb.jobId]: 'job1' });
    else await ref.delete();
    const after = await ref.get();
    return {
      run: () =>
        onWriteSubmissionHandler({
          params: { surveyId },
          data: { before, after },
        } as unknown as FirestoreEvent<Change<DocumentSnapshot> | undefined>),
    };
  }

  async function submissionCount() {
    return (await firestore.doc(loiPath).get()).get(l.submissionCount);
  }

  it('counts submissions as they are created and deleted, even concurrently', async () => {
    const creations = await Promise.all(
      ['s1', 's2', 's3'].map(id => changeSubmission(id, true))
    );
    await Promise.all(creations.map(change => change.run()));
    expect(await submissionCount()).toBe(3);

    await (await changeSubmission('s2', false)).run();
    expect(await submissionCount()).toBe(2);
    // Contending transactions back off and retry, which can take seconds.
  }, 30_000);

  it("bumps the LOI's server modification time so clients sync the count", async () => {
    await (await changeSubmission('s1', true)).run();

    const lastModified = (await firestore.doc(loiPath).get()).get(
      l.lastModified
    );
    expect(lastModified[ai.userId]).toBe('user1');
    expect(lastModified[ai.serverTimestamp][ts.seconds]).toBeGreaterThan(
      createdSeconds
    );
  });

  it('ignores submissions of LOIs that no longer exist', async () => {
    const change = await changeSubmission('s1', true);
    await firestore.doc(loiPath).delete();

    await expectAsync(change.run()).toBeResolved();
    expect((await firestore.doc(loiPath).get()).exists).toBeFalse();
  });
});
