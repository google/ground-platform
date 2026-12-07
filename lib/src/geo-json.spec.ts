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

import { Geometry } from 'geojson';
import { toGeoJsonGeometry, toGeometryPb } from './geo-json';

describe('toGeoJsonGeometry()', () => {
  it('keeps coordinates on the equator and the prime meridian', () => {
    const origin: Geometry = { type: 'Point', coordinates: [0, 0] };

    expect(toGeoJsonGeometry(toGeometryPb(origin))).toEqual(origin);
  });

  it('rejects points with a missing coordinate', () => {
    expect(() =>
      toGeoJsonGeometry({ point: { coordinates: { longitude: 10 } } })
    ).toThrowError('Invalid position: coordinates missing');
  });
});
