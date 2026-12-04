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
import { List } from 'immutable';

import { Coordinate } from 'app/models/geometry/coordinate';
import { LinearRing } from 'app/models/geometry/linear-ring';
import { MultiPolygon } from 'app/models/geometry/multi-polygon';
import { Point } from 'app/models/geometry/point';
import { Polygon } from 'app/models/geometry/polygon';

import { geometryPbToModel } from './geometry-data-converter';

import Pb = GroundProtos.ground.v1beta1;

const coord = (longitude: number, latitude: number) => ({
  longitude,
  latitude,
});

const ring = (...points: [number, number][]) => ({
  coordinates: points.map(([lng, lat]) => coord(lng, lat)),
});

const modelRing = (...points: [number, number][]) =>
  new LinearRing(List(points.map(([x, y]) => new Coordinate(x, y))));

const SHELL: [number, number][] = [
  [10, 20],
  [11, 20],
  [11, 21],
  [10, 20],
];
const HOLE: [number, number][] = [
  [10.2, 20.2],
  [10.4, 20.2],
  [10.4, 20.4],
  [10.2, 20.2],
];

describe('geometryPbToModel', () => {
  it('converts a point, with longitude as x and latitude as y', () => {
    const geometry = geometryPbToModel({
      point: { coordinates: coord(-122.08, 37.42) },
    });

    expect(geometry).toEqual(new Point(new Coordinate(-122.08, 37.42)));
  });

  it('converts a polygon with holes', () => {
    const geometry = geometryPbToModel({
      polygon: { shell: ring(...SHELL), holes: [ring(...HOLE)] },
    });

    expect(geometry).toEqual(
      new Polygon(modelRing(...SHELL), List([modelRing(...HOLE)]))
    );
  });

  it('converts a polygon without holes', () => {
    const geometry = geometryPbToModel({ polygon: { shell: ring(...SHELL) } });

    expect(geometry).toEqual(new Polygon(modelRing(...SHELL), List()));
  });

  it('converts a multipolygon', () => {
    const geometry = geometryPbToModel({
      multiPolygon: {
        polygons: [
          { shell: ring(...SHELL) },
          { shell: ring(...SHELL), holes: [ring(...HOLE)] },
        ],
      },
    });

    expect(geometry).toEqual(
      new MultiPolygon(
        List([
          new Polygon(modelRing(...SHELL), List()),
          new Polygon(modelRing(...SHELL), List([modelRing(...HOLE)])),
        ])
      )
    );
  });

  it('accepts coordinates on the equator and the prime meridian', () => {
    const geometry = geometryPbToModel(
      Pb.Geometry.create({ point: { coordinates: coord(0, 0) } })
    );

    expect(geometry).toEqual(new Point(new Coordinate(0, 0)));
  });

  it('rejects geometries of no supported type', () => {
    expect(() => geometryPbToModel({})).toThrowError(
      'Unsupported or missing geometry type'
    );
  });

  it('rejects points without coordinates', () => {
    expect(() => geometryPbToModel({ point: {} })).toThrowError(
      'Point has no coordinates'
    );
  });

  it('rejects incomplete coordinates', () => {
    expect(() =>
      geometryPbToModel({ point: { coordinates: { longitude: 10 } } })
    ).toThrowError('Incomplete coordinate');
  });

  it('rejects polygons without a shell and multipolygons without polygons', () => {
    expect(() => geometryPbToModel({ polygon: {} })).toThrowError(
      'Missing coordinates in LinearRing'
    );
    expect(() => geometryPbToModel({ multiPolygon: {} })).toThrowError(
      'Missing polygons in MultiPolygon'
    );
  });
});
