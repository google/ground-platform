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
package org.openforis.collectone.core.geo.geoid

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.core.geo.GeometryProtos
import org.openforis.collectone.core.geo.s2.S2CellId
import org.openforis.collectone.core.geo.s2.S2Point
import org.openforis.collectone.proto.common.Geometry
import org.openforis.collectone.proto.forms.GeoPoint

/** A golden covering produced by the AgStack reference code at one S2 level. */
internal data class GoldenCase(
  val name: String,
  val vertices: List<GeoPoint>,
  val level: Int,
  val tokenCount: Int,
  val firstToken: String,
  val lastToken: String,
  /** Full token list when short enough to inline, otherwise `null`. */
  val tokens: List<String>?,
  val geoId: String,
)

/** A random field with the AgStack reference level-13 and level-20 GeoIDs. */
internal data class RandomFieldCase(
  val vertices: List<GeoPoint>,
  val level13GeoId: String,
  val level20TokenCount: Int,
  val level20GeoId: String,
)

class AgStackGeoIdTest {

  private fun point(latitude: Double, longitude: Double) =
    GeoPoint(latitude = latitude, longitude = longitude)

  @Test
  fun forField_matchesGeoIdIssuedByProductionRegistry() {
    // Request and response from the AgStack Asset Registry README (`/register-field-boundary`).
    val ring =
      listOf(
        point(30.311450431756946, 76.88855767250062),
        point(30.310732833916543, 76.88841819763184),
        point(30.31070505582999, 76.88945889472961),
        point(30.311399505631794, 76.8894535303116),
        point(30.311450431756946, 76.88855767250062),
      )

    assertEquals(
      "0d8b4afb3b3332f75cf5b1889b0564a9e7a80f4bad239a9a593e1665210c3079",
      AgStackGeoId.forField(ring).primary,
    )
  }

  @Test
  fun forPoint_matchesGeoIdsIssuedByProductionRegistry() {
    // Responses from the AgStack Asset Registry README (`/register-point` and bulk points).
    assertEquals(
      "8c5c1d6ae4c50c574a05b44c0af6797c2001f518a35116c4642bd48edf769024",
      AgStackGeoId.forPoint(point(30.90706, 74.78209)),
    )
    assertEquals(
      "a28da121245cee30b3c901b00d62ba61855c82d0abca5dfb219ca16ac00aef2b",
      AgStackGeoId.forPoint(point(29.92052, 75.77439)),
    )
  }

  @Test
  fun cellTokens_matchReferenceImplementation_forGoldenCases() {
    for (case in GOLDEN_CASES) {
      val tokens = AgStackGeoId.cellTokens(case.vertices, case.level)

      assertEquals(case.tokenCount, tokens.size, "token count for ${case.name}")
      assertEquals(case.firstToken, tokens.first(), "first token for ${case.name}")
      assertEquals(case.lastToken, tokens.last(), "last token for ${case.name}")
      case.tokens?.let { assertEquals(it, tokens, "tokens for ${case.name}") }
      assertEquals(case.geoId, AgStackGeoId.hashTokens(tokens), "GeoID for ${case.name}")
    }
  }

  @Test
  fun forField_matchesReferenceImplementation_forRandomFields() {
    for ((index, case) in RANDOM_FIELD_CASES.withIndex()) {
      val candidates = AgStackGeoId.forField(case.vertices)

      assertEquals(case.level13GeoId, candidates.primary, "level-13 GeoID for random field $index")
      assertEquals(
        case.level20TokenCount,
        AgStackGeoId.cellTokens(case.vertices, AgStackGeoId.FIELD_FALLBACK_LEVEL).size,
        "level-20 token count for random field $index",
      )
      assertEquals(case.level20GeoId, candidates.fallback, "level-20 GeoID for random field $index")
    }
  }

  @Test
  fun cellTokens_ignoresVertexOrderAndRingClosure() {
    val ring = listOf(point(1.0, 2.0), point(1.001, 2.0), point(1.001, 2.001), point(1.0, 2.001))

    val expected = AgStackGeoId.cellTokens(ring, AgStackGeoId.FIELD_FALLBACK_LEVEL)

    assertEquals(
      expected,
      AgStackGeoId.cellTokens(ring.reversed() + ring.last(), AgStackGeoId.FIELD_FALLBACK_LEVEL),
    )
  }

  @Test
  fun cellTokens_areSortedAndAtRequestedLevel() {
    val ring = listOf(point(-14.797, -39.274), point(-14.795, -39.272))

    val tokens = AgStackGeoId.cellTokens(ring, 18)

    assertTrue(tokens.isNotEmpty())
    // A level-L token encodes 3 + 2L + 1 bits, rounded up to whole hex digits (before trailing
    // zeros are stripped, so it can only be shorter).
    assertTrue(tokens.all { it.length <= (3 + 2 * 18 + 1 + 3) / 4 })
    assertEquals(tokens.sortedBy { it.padEnd(16, '0').toULong(16) }, tokens)
  }

  @Test
  fun hashTokens_ofNoTokens_isSha256OfEmptyInput() {
    assertEquals(
      "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
      AgStackGeoId.hashTokens(emptyList()),
    )
  }

  @Test
  fun cellTokens_rejectsInvalidInput() {
    assertFailsWith<IllegalArgumentException> { AgStackGeoId.cellTokens(emptyList(), 13) }
    assertFailsWith<IllegalArgumentException> {
      AgStackGeoId.cellTokens(listOf(point(90.5, 0.0)), 13)
    }
    assertFailsWith<IllegalArgumentException> {
      AgStackGeoId.cellTokens(listOf(point(0.0, -180.1)), 13)
    }
    assertFailsWith<IllegalArgumentException> {
      AgStackGeoId.cellTokens(listOf(point(Double.NaN, 0.0)), 13)
    }
    assertFailsWith<IllegalArgumentException> {
      AgStackGeoId.cellTokens(listOf(point(0.0, 0.0)), 31)
    }
  }

  @Test
  fun forGeometry_andMatchesGeometry_supportPointPolygonAndLineString() {
    val pointGeometry = GeometryProtos.point(30.90706, 74.78209)
    val pointCandidates = assertNotNull(AgStackGeoId.forGeometry(pointGeometry))
    assertEquals(
      "8c5c1d6ae4c50c574a05b44c0af6797c2001f518a35116c4642bd48edf769024",
      pointCandidates.primary,
    )
    assertEquals(pointCandidates.primary, pointCandidates.fallback)
    assertTrue(AgStackGeoId.matchesGeometry(pointCandidates.primary, pointGeometry))

    val polygonGeometry =
      GeometryProtos.polygon(
        listOf(
          listOf(
            GeometryProtos.position(30.311450431756946, 76.88855767250062),
            GeometryProtos.position(30.310732833916543, 76.88841819763184),
            GeometryProtos.position(30.31070505582999, 76.88945889472961),
            GeometryProtos.position(30.311399505631794, 76.8894535303116),
          )
        )
      )
    val polygonCandidates = assertNotNull(AgStackGeoId.forGeometry(polygonGeometry))
    assertEquals(
      "0d8b4afb3b3332f75cf5b1889b0564a9e7a80f4bad239a9a593e1665210c3079",
      polygonCandidates.primary,
    )
    assertTrue(AgStackGeoId.matchesGeometry(polygonCandidates.primary, polygonGeometry))
    assertTrue(AgStackGeoId.matchesGeometry(polygonCandidates.fallback, polygonGeometry))
    assertFalse(AgStackGeoId.matchesGeometry(pointCandidates.primary, polygonGeometry))
    assertFalse(AgStackGeoId.matchesGeometry("P001", polygonGeometry))

    val lineGeometry =
      GeometryProtos.lineString(
        listOf(
          GeometryProtos.position(1.0, 2.0),
          GeometryProtos.position(1.001, 2.001),
        )
      )
    val lineCandidates = assertNotNull(AgStackGeoId.forGeometry(lineGeometry))
    assertTrue(AgStackGeoId.isValidFormat(lineCandidates.primary))
    assertTrue(AgStackGeoId.matchesGeometry(lineCandidates.primary, lineGeometry))

    assertNull(AgStackGeoId.forGeometry(Geometry()))
  }

  @Test
  fun level20OverlapFraction_distinguishesAdjacentSmallPlotsFromDuplicateBoundaries() {
    val plotA =
      GeometryProtos.polygon(
        listOf(
          listOf(
            GeometryProtos.position(30.31080, 76.88850),
            GeometryProtos.position(30.31080, 76.88880),
            GeometryProtos.position(30.31100, 76.88880),
            GeometryProtos.position(30.31100, 76.88850),
          )
        )
      )
    val adjacentPlotB =
      GeometryProtos.polygon(
        listOf(
          listOf(
            GeometryProtos.position(30.31110, 76.88900),
            GeometryProtos.position(30.31110, 76.88930),
            GeometryProtos.position(30.31130, 76.88930),
            GeometryProtos.position(30.31130, 76.88900),
          )
        )
      )
    val duplicatePlotA =
      GeometryProtos.polygon(
        listOf(
          listOf(
            GeometryProtos.position(30.3108001, 76.8885001),
            GeometryProtos.position(30.3108001, 76.8888001),
            GeometryProtos.position(30.3110001, 76.8888001),
            GeometryProtos.position(30.3110001, 76.8885001),
          )
        )
      )

    assertEquals(AgStackGeoId.computeCandidate(plotA), AgStackGeoId.computeCandidate(adjacentPlotB))
    assertTrue(
      AgStackGeoId.level20OverlapFraction(plotA, adjacentPlotB) <
        AgStackGeoId.DUPLICATE_OVERLAP_THRESHOLD
    )
    assertTrue(
      AgStackGeoId.level20OverlapFraction(plotA, duplicatePlotA) >=
        AgStackGeoId.DUPLICATE_OVERLAP_THRESHOLD
    )
    assertTrue(AgStackGeoId.s2CellToken(plotA).isNotEmpty())
  }

  @Test
  fun leafCellChildren_throwsIllegalArgumentException() {
    val leaf = S2CellId.fromPoint(S2Point(1.0, 0.0, 0.0))

    assertTrue(leaf.isLeaf())
    assertFailsWith<IllegalArgumentException> { leaf.children() }
  }

  @Test
  fun oversizedPolygon_failsClosedWithoutExhaustingMemory() {
    val globalRing =
      listOf(point(-80.0, -170.0), point(-80.0, 170.0), point(80.0, 170.0), point(80.0, -170.0))
    val globalPolygon =
      GeometryProtos.polygon(
        listOf(
          listOf(
            GeometryProtos.position(-80.0, -170.0),
            GeometryProtos.position(-80.0, 170.0),
            GeometryProtos.position(80.0, 170.0),
            GeometryProtos.position(80.0, -170.0),
          )
        )
      )

    assertFailsWith<IllegalArgumentException> {
      AgStackGeoId.cellTokens(globalRing, AgStackGeoId.FIELD_FALLBACK_LEVEL)
    }
    assertNull(AgStackGeoId.forGeometry(globalPolygon))
    assertEquals("", AgStackGeoId.computeCandidate(globalPolygon))
    assertTrue(AgStackGeoId.level20CellTokens(globalPolygon).isEmpty())
    assertEquals(0.0, AgStackGeoId.level20OverlapFraction(globalPolygon, globalPolygon))
  }

  @Test
  fun computeCandidate_usesLevel13Only_andSucceedsWhenLevel20ExceedsLimit() {
    // 0.5° × 0.5° spans ~2,500 level-13 cells (well under the cap) but >30M level-20 cells.
    val regionalPolygon =
      GeometryProtos.polygon(
        listOf(
          listOf(
            GeometryProtos.position(0.0, 0.0),
            GeometryProtos.position(0.0, 0.5),
            GeometryProtos.position(0.5, 0.5),
            GeometryProtos.position(0.5, 0.0),
          )
        )
      )

    val candidate = AgStackGeoId.computeCandidate(regionalPolygon)
    assertTrue(AgStackGeoId.isValidFormat(candidate))
    assertNull(AgStackGeoId.forGeometry(regionalPolygon))
    assertTrue(AgStackGeoId.matchesGeometry(candidate, regionalPolygon))
    assertTrue(AgStackGeoId.level20CellTokens(regionalPolygon).isEmpty())
  }
}
