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

import * as messagingModule from 'firebase-admin/messaging';
import { broadcastUpdate } from './broadcast';

describe('broadcastUpdate()', () => {
  const EVENT_TIME = '2026-01-02T03:04:06.000Z';
  let send: jasmine.Spy;

  beforeEach(() => {
    send = jasmine.createSpy('send').and.resolveTo('message1');
    spyOn(messagingModule, 'getMessaging').and.returnValue({
      send,
    } as unknown as messagingModule.Messaging);
  });

  it("wakes the iOS app silently with the survey's change", async () => {
    await broadcastUpdate(
      { type: 'loi', surveyId: 'survey1', loiId: 'loi1', deleted: true },
      EVENT_TIME
    );

    expect(send).toHaveBeenCalledOnceWith(
      jasmine.objectContaining({
        topic: 'survey1',
        data: {
          type: 'loi',
          surveyId: 'survey1',
          loiId: 'loi1',
          deleted: 'true',
          eventTime: EVENT_TIME,
        },
        android: { collapseKey: 'survey1', priority: 'normal' },
        apns: {
          headers: {
            'apns-push-type': 'background',
            'apns-priority': '5',
            'apns-collapse-id': 'survey1',
          },
          payload: { aps: { contentAvailable: true } },
        },
      })
    );
  });
});
