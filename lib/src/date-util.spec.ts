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

import { GroundProtos } from '@ground/proto';

import { timestampToInt } from './date-util';

const { Timestamp } = GroundProtos.google.protobuf;

describe('timestampToInt()', () => {
  it('returns the time in milliseconds', () => {
    expect(timestampToInt(new Timestamp({ seconds: 1641534444 }))).toBe(
      1641534444000
    );
  });

  it('returns 0 for missing timestamps or seconds', () => {
    expect(timestampToInt(null)).toBe(0);
    expect(timestampToInt(undefined)).toBe(0);
    expect(timestampToInt({})).toBe(0);
    expect(timestampToInt({ seconds: null })).toBe(0);
  });
});
