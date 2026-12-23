<!--
  Copyright 2026 The Collect One Authors.

  Licensed under the Apache License, Version 2.0 (the "License");
  you may not use this file except in compliance with the License.
  You may obtain a copy of the License at

      https://www.apache.org/licenses/LICENSE-2.0

  Unless required by applicable law or agreed to in writing, software
  distributed under the License is distributed on an "AS IS" BASIS,
  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
  See the License for the specific language governing permissions and
  limitations under the License.
-->

# Entity Records

> **Note:** Some features described in this document are not in the current build; they are held out and tracked in #2768.


`EntityRecord` (defined in `entity_record.proto`) represents a persistent,
versioned entity instance within an Entity Dataset (`EntityDatasetDef`).

## Schema Definition

```protobuf
// Whether a record's latest local change has reached the server.
enum SyncStatus {
  SYNC_STATUS_UNSPECIFIED = 0;  // Read as synced.
  SYNC_STATUS_SYNCED = 1;
  SYNC_STATUS_UPLOADING = 2;
  SYNC_STATUS_FAILED = 3;
}

message PlotLock {
  string entity_id = 1;
  string locked_by_user_id = 2;
  google.protobuf.Timestamp locked_at = 3;
  google.protobuf.Timestamp expires_at = 4;
}

message QualityRollup {
  int32 completed_reviews = 1;
  int32 required_reviews = 2;
  double agreement_score = 3;
  bool has_disagreement = 4;
}

message EntityConflict {
  string conflict_id = 1;
  string field_key = 2;
  int64 base_revision = 3;
  int64 conflicting_revision = 4;
  openforis.collectone.v1.forms.TypedValue incoming_value = 5;
  string incoming_user_id = 6;
  string source_submission_id = 7;
  google.protobuf.Timestamp incoming_timestamp = 8;
}

message EntityRecord {
  string entity_id = 1;
  string dataset_id = 2;
  int64 revision = 3;
  string label = 4;

  // Legacy geometry, read only for rows written before `geometry`.
  oneof legacy_geometry {
    openforis.collectone.v1.forms.GeoPoint point = 5;
    openforis.collectone.v1.forms.GeoTrace trace = 6;
    openforis.collectone.v1.forms.GeoShape shape = 7;
  }

  map<string, openforis.collectone.v1.forms.TypedValue> properties = 8;
  openforis.collectone.v1.common.AuditInfo audit_info = 9;
  bool is_field_created = 10;
  bool is_deleted = 11;
  string s2_cell_token = 12;
  string survey_id = 13;
  google.protobuf.Timestamp commit_timestamp = 14;
  PlotLock active_lock = 15;
  QualityRollup quality_rollup = 16;
  repeated EntityConflict unresolved_conflicts = 17;
  string dataset_name = 18;
  string layer_id = 19;
  string geo_id = 20;
  reserved 21;  // geometry_type_label
  double area_hectares = 22;
  double perimeter_meters = 23;
  reserved 24, 25, 26;  // coordinates_label, normalized_x, normalized_y
  google.type.Color color = 27;
  string singular_type_label = 28;
  SyncStatus sync_status = 29;

  // Exposed to XForms / ProtoForms XPath expressions and `entity_saveto` bindings
  // under the reserved system property name "geometry".
  openforis.collectone.v1.common.Geometry geometry = 30;
}
```

When queried in ProtoForms XPath expressions
(`instance('<dataset_id>')/root/item[...]`) or updated via form entity bindings
(`entity_saveto`), `EntityRecord` exposes four reserved system properties
alongside custom `properties`:

*   **`"name"` / `"__id"`**: Maps to `entity_id`
*   **`"label"`**: Maps to `label`
*   **`"__version"`**: Maps to `revision`
*   **`"geometry"`**: Maps to `geometry`, the canonical GeoJSON geometry described
    in [Geometry](05-geometry.md)

## Collaborative Interpretation, QA/QC, and Spatial Identity

Beyond core attributes and geometry, `EntityRecord` fields 13–29 carry operational
bookkeeping and workflow state:

*   **Collaborative Plot Locks (`active_lock = 15`)**: `PlotLock` tracks an active
    5-minute desk interpretation lease acquired or renewed via
    `DataService.AcquirePlotLock` and released via `DataService.ReleasePlotLock`
    (`shared/protos/data/plot_lock.proto`).
*   **Quality Rollup (`quality_rollup = 16`)**: `QualityRollup` summarizes
    multi-interpreter QA/QC progress (`completed_reviews`, `required_reviews`,
    `agreement_score`, `has_disagreement`).
*   **Offline Edit Conflicts (`unresolved_conflicts = 17`)**: `EntityConflict`
    preserves non-destructive property-level conflicts recorded when a client mutates an
    entity property against a stale `base_revision`, awaiting organizer resolution.
*   **AgStack GeoID (`geo_id = 20`)**: Deterministic spatial asset identifier for plot
    deduplication and supply-chain traceability. Like `s2_cell_token`, the server
    validates and recomputes `geo_id` from `geometry` on write rather than trusting
    client-supplied values.
*   **Sync & Display Metadata**: `survey_id = 13`, `commit_timestamp = 14`,
    `dataset_name = 18`, `layer_id = 19`, `area_hectares = 22`,
    `perimeter_meters = 23`, `color = 27`, `singular_type_label = 28`, and
    `sync_status = 29` (fields `21`, `24`, `25`, and `26` are reserved legacy
    display/normalized fields).

## Geometry Size

Polygon geometries have closed rings (see [Geometry](05-geometry.md)). Their
vertex count, counting every ring's closing vertex, is limited by the per-tier `QuotaLimits.max_area_vertices` quota
(see [Access Control & Quotas](../survey/04-access-control-and-quotas.md)), not
by a fixed schema rule. Generated sample plots use 5 coordinates for squares
and 25 for circles (24 vertices plus the closing one).

## Spatial Cell Index (`s2_cell_token`)

Every geospatial entity carries the token of the
[S2](https://s2geometry.io/) level-13 cell (about 1 km²) containing its
representative point:

| Geometry | Representative point |
| :--- | :--- |
| Point | The point itself |
| LineString | The first vertex |
| Polygon | The average of the exterior ring's vertices, excluding the closing vertex |
| Multi-part (`MultiPoint`, `MultiLineString`, `MultiPolygon`) | The representative point of the first part |

The token is the hex cell ID with trailing zeros removed (`S2CellId::ToToken`).
`shared/core` computes it with `s2CellToken(lat, lng)` in
`org.openforis.collectone.core.geo.s2`. Writers set it alongside every geometry
change, and servers recompute it rather than trusting clients. Because S2 cell
IDs order cells along a space-filling curve, the backend can answer
bounding-box queries (`ListEntitiesRequest.bbox`) with cell-range scans on any
key-value store. This keeps viewport loading and selective mobile sync cheap to
add without a schema migration.

## Example: Geospatial Plot Entity Record

```textproto
entity_id: "ent-plot-7721"
dataset_id: "plots"
revision: 1
label: "Plot 104 - Grace Wanjiku"
geometry {
  polygon {
    rings {
      positions { longitude: 34.75190 latitude: -0.28270 altitude_meters: 1580.2 }
      positions { longitude: 34.75210 latitude: -0.28285 altitude_meters: 1581.0 }
      positions { longitude: 34.75195 latitude: -0.28300 altitude_meters: 1580.5 }
      positions { longitude: 34.75190 latitude: -0.28270 altitude_meters: 1580.2 }
    }
  }
}
properties {
  key: "farmer_name"
  value { string_value: "Grace Wanjiku" }
}
properties {
  key: "area_hectares"
  value { double_value: 1.42 }
}
is_field_created: true
is_deleted: false
audit_info {
  created_by: "uid_112233445"
  create_time { seconds: 1789350000 }
}
```
