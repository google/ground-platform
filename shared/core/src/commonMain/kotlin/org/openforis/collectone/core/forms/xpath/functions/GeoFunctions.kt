/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
package org.openforis.collectone.core.forms.xpath.functions

import org.openforis.collectone.core.forms.xpath.model.XPathValue

/** ODK XForms geographic functions (§6.6) and Collect One geometry extensions. */
internal object GeoFunctions {

  val table: Map<String, EagerFunctionSpec> = xpathFunctionTable {
    define("area", arity = 1..1) {
      val points = GeodesicCalculations.extractPoints(args[0])
      XPathValue.Number(GeodesicCalculations.calculateAreaSquareMeters(points))
    }
    define("distance", arity = 1..Int.MAX_VALUE) {
      // ODK XForms §6.6 defines 1-arg distance(nodeset|geotrace|geoshape). Extension: accepts 2+
      // point args (distance(p1, p2, ...)), returning 0.0 when any argument resolves to empty.
      if (args.size == 1) {
        val points = GeodesicCalculations.extractPoints(args[0])
        XPathValue.Number(GeodesicCalculations.totalDistanceMeters(points))
      } else {
        val points = mutableListOf<org.openforis.collectone.proto.forms.GeoPoint>()
        var missingArg = false
        for (arg in args) {
          val extracted = GeodesicCalculations.extractPoints(arg)
          if (extracted.isEmpty()) {
            missingArg = true
            break
          }
          points.addAll(extracted)
        }
        if (missingArg || points.size < 2) {
          XPathValue.Number(0.0)
        } else {
          XPathValue.Number(GeodesicCalculations.totalDistanceMeters(points))
        }
      }
    }
    define("geofence", arity = 2..2) {
      // Collect One extension: ray-casting point-in-polygon check (true on exact vertex match).
      val pt = GeodesicCalculations.extractPoints(args[0]).firstOrNull()
      val polygon = GeodesicCalculations.extractPoints(args[1])
      val inside =
        if (pt != null && polygon.size >= 3) {
          GeodesicCalculations.isPointInPolygon(pt, polygon)
        } else {
          false
        }
      XPathValue.Bool(inside)
    }
    define("intersects", arity = 1..2) {
      // Collect One extension: accepts 1..2 args and checks self-intersection of the first path.
      val points = GeodesicCalculations.extractPoints(args[0])
      XPathValue.Bool(GeodesicCalculations.hasSelfIntersection(points))
    }
  }
}
