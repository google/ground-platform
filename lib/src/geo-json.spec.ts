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
import { Geometry } from 'geojson';

import { isGeometryValid, toGeoJsonGeometry, toGeometryPb } from './geo-json';

import Pb = GroundProtos.ground.v1beta1;

const SHELL = [
  [10, 20],
  [11, 20],
  [11, 21],
  [10, 20],
];
const HOLE = [
  [10.2, 20.2],
  [10.4, 20.2],
  [10.4, 20.4],
  [10.2, 20.2],
];

const point: Geometry = { type: 'Point', coordinates: [-122.08, 37.42] };
const polygon: Geometry = { type: 'Polygon', coordinates: [SHELL, HOLE] };
const multiPolygon: Geometry = {
  type: 'MultiPolygon',
  coordinates: [[SHELL], [SHELL, HOLE]],
};

describe('toGeometryPb() and toGeoJsonGeometry()', () => {
  for (const geometry of [point, polygon, multiPolygon]) {
    it(`round-trip a ${geometry.type}`, () => {
      expect(toGeoJsonGeometry(toGeometryPb(geometry))).toEqual(geometry);
    });
  }

  it('round-trip coordinates on the equator and the prime meridian', () => {
    const origin: Geometry = { type: 'Point', coordinates: [0, 0] };

    expect(toGeoJsonGeometry(toGeometryPb(origin))).toEqual(origin);
  });
});

describe('toGeometryPb()', () => {
  it('stores longitude and latitude in the matching fields', () => {
    const pb = toGeometryPb(point);

    expect(pb.point!.coordinates!.longitude).toBe(-122.08);
    expect(pb.point!.coordinates!.latitude).toBe(37.42);
  });

  it('rejects unsupported geometry types', () => {
    expect(() =>
      toGeometryPb({ type: 'LineString', coordinates: SHELL })
    ).toThrowError("Unsupported GeoJSON type 'LineString'");
  });

  it('rejects positions without a latitude', () => {
    expect(() =>
      toGeometryPb({ type: 'Point', coordinates: [10] })
    ).toThrowError('Missing coordinate(s)');
  });

  it('rejects polygons without a shell and empty multipolygons', () => {
    expect(() =>
      toGeometryPb({ type: 'Polygon', coordinates: [] })
    ).toThrowError('Missing required polygon shell coordinates');
    expect(() =>
      toGeometryPb({ type: 'MultiPolygon', coordinates: [] })
    ).toThrowError('Empty multi-polygon');
  });
});

describe('toGeoJsonGeometry()', () => {
  it('rejects geometries of no supported type', () => {
    expect(() => toGeoJsonGeometry({})).toThrowError(
      'Unsupported or missing geometry'
    );
  });

  it('rejects geometries with missing coordinates', () => {
    expect(() => toGeoJsonGeometry({ point: {} })).toThrowError(
      'Invalid Point: coordinates missing'
    );
    expect(() =>
      toGeoJsonGeometry({ point: { coordinates: { longitude: 10 } } })
    ).toThrowError('Invalid position: coordinates missing');
    expect(() => toGeoJsonGeometry({ polygon: {} })).toThrowError(
      'Invalid Polygon: shell coordinates missing'
    );
    expect(() => toGeoJsonGeometry({ polygon: { shell: {} } })).toThrowError(
      'Invalid LinearRing: coordinates missing'
    );
    expect(() => toGeoJsonGeometry({ multiPolygon: {} })).toThrowError(
      'Invalid multi-polygon: coordinates missing'
    );
  });

  it('reads proto messages as well as plain objects', () => {
    const pb = new Pb.Geometry({
      point: new Pb.Point({
        coordinates: new Pb.Coordinates({ longitude: 1, latitude: 2 }),
      }),
    });

    expect(toGeoJsonGeometry(pb)).toEqual({
      type: 'Point',
      coordinates: [1, 2],
    });
  });
});

describe('isGeometryValid()', () => {
  it('accepts geometries within longitude and latitude bounds', () => {
    expect(isGeometryValid(point)).toBeTrue();
    expect(isGeometryValid(polygon)).toBeTrue();
    expect(isGeometryValid(multiPolygon)).toBeTrue();
    expect(
      isGeometryValid({ type: 'Point', coordinates: [-180, 90] })
    ).toBeTrue();
  });

  it('rejects positions out of bounds', () => {
    expect(
      isGeometryValid({ type: 'Point', coordinates: [181, 0] })
    ).toBeFalse();
    expect(
      isGeometryValid({ type: 'Point', coordinates: [0, -91] })
    ).toBeFalse();
  });

  it('rejects polygons and multipolygons with any position out of bounds', () => {
    const badRing = [...SHELL.slice(0, 2), [10, 95], SHELL[0]];

    expect(
      isGeometryValid({ type: 'Polygon', coordinates: [SHELL, badRing] })
    ).toBeFalse();
    expect(
      isGeometryValid({
        type: 'MultiPolygon',
        coordinates: [[SHELL], [badRing]],
      })
    ).toBeFalse();
  });
});
