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

import * as adminMessaging from 'firebase-admin/messaging';
import { broadcastUpdate } from './broadcast';

describe('broadcastUpdate()', () => {
  const EVENT_TIME = '2026-01-01T00:00:00Z';
  let send: jasmine.Spy;
  let functionsEmulator: string | undefined;

  beforeEach(() => {
    functionsEmulator = process.env.FUNCTIONS_EMULATOR;
    delete process.env.FUNCTIONS_EMULATOR;
    send = jasmine.createSpy('send').and.resolveTo('message-id');
    spyOn(adminMessaging, 'getMessaging').and.returnValue({
      send,
    } as unknown as adminMessaging.Messaging);
    spyOn(console, 'debug');
  });

  afterEach(() => {
    if (functionsEmulator === undefined) delete process.env.FUNCTIONS_EMULATOR;
    else process.env.FUNCTIONS_EMULATOR = functionsEmulator;
  });

  it("sends the update to the survey's topic, collapsed per survey", async () => {
    const id = await broadcastUpdate(
      { type: 'job', surveyId: 'survey1', jobId: 'job1' },
      EVENT_TIME
    );

    expect(id).toBe('message-id');
    expect(send).toHaveBeenCalledOnceWith({
      topic: 'survey1',
      data: {
        type: 'job',
        surveyId: 'survey1',
        jobId: 'job1',
        eventTime: EVENT_TIME,
      },
      android: { collapseKey: 'survey1', priority: 'normal' },
    });
  });

  it('sends every value as a string', async () => {
    await broadcastUpdate(
      { type: 'loi', surveyId: 'survey1', loiId: 'loi1', deleted: false },
      EVENT_TIME
    );

    expect(send.calls.mostRecent().args[0].data).toEqual({
      type: 'loi',
      surveyId: 'survey1',
      loiId: 'loi1',
      deleted: 'false',
      eventTime: EVENT_TIME,
    });
  });
});
