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

# Entity Datasets and Schemas

Entity Datasets (`EntityDatasetDef` in `entity_dataset_def.proto`) define preloaded and
field-created XForms Entity Lists (datasets) that data collectors can query,
create, or update during data collection. Collect One manages Entity Datasets
internally, which can be populated via CSV, GeoJSON, or KML imports.

## Entity Classifications (`EntityType`)

Open Foris Collect One distinguishes between two entity dataset classifications:

1.  **`ENTITY_TYPE_TABULAR`**: Relational, non-spatial records (such as registries of
    farmers, cooperative member rosters, or species taxonomies). Queried using
    `select_one_from_file` and offline `pulldata()`.
2.  **`ENTITY_TYPE_GEOSPATIAL`**: Relational records tied to spatial geometries (points,
    polylines, polygons). Rendered directly on the web and mobile map as
    interactive vector features with searchable attribute cards.

## Schema Definition (`EntityDatasetDef` and `EntityPropertyDefinition`)

Each `EntityDatasetDef` specifies its unique key property (`key_property`),
human-readable label property (`label_property`), expected spatial geometry type
(`geometry_type` for `ENTITY_TYPE_GEOSPATIAL` datasets), whether field data collectors can
register new entities on mobile (`field_creation_enabled`), and the typed
property definitions (`EntityPropertyDefinition`):

```protobuf
message EntityDatasetDef {
  string id = 1;
  string display_name = 2;
  string description = 3;
  EntityType type = 4;
  string key_property = 5;
  string label_property = 6;
  bool field_creation_enabled = 7;
  repeated EntityPropertyDefinition properties = 8;
  openforis.collectone.v1.forms.DataType geometry_type = 9;
  oneof generator {
    SamplingDesign sampling = 10;
    ImportProvenance imported = 11;
  }
  string editor_key = 12;
  string linked_form_key = 13;
  GeometryStyle default_style = 14;
  bool visible_by_default = 15;
  repeated DataTableRow rows = 16;
  int32 sort_order = 17;
}

message EntityPropertyDefinition {
  string id = 6;

  string name = 1;
  openforis.collectone.v1.forms.DataType type = 2;
  string label = 3;
  bool required = 4;
  openforis.collectone.v1.common.ConceptRef concept_ref = 5;
  int32 sort_order = 7;
}

message DataTableRow {
  string row_key = 1;
  map<string, string> values = 2;
  reserved 3;  // was `repeated forms.GeoPoint` vertices
  int32 sort_order = 4;
  openforis.collectone.v1.common.Geometry geometry = 5;
}
```

Media questions (`PHOTO`, `VIDEO`, `AUDIO`) can save attachments to `DATA_TYPE_BINARY`
(`PropertyType.MEDIA` in the Survey Editor) or `DATA_TYPE_STRING` entity properties.

### Reserved System Properties

In XForms / ProtoForms XPath expressions (`instance('<id>')/root/item[...]`) and
entity bindings (`entity_saveto`), every entity automatically exposes the
following reserved system properties mapped from `EntityRecord`:

*   **`"name"` / `"__id"`**: Entity UUID (`EntityRecord.entity_id`)
*   **`"label"`**: Human-readable label (`EntityRecord.label`)
*   **`"__version"`**: Revision number (`EntityRecord.revision`)
*   **`"geometry"`**: Spatial feature geometry (`EntityRecord.geometry`, for
    `ENTITY_TYPE_GEOSPATIAL` datasets)

> **Note:** `EntityDatasetDef` stores dataset-level `default_style` (field 14),
> `visible_by_default` (field 15), and inline `rows` (field 16, used for lookup
> data tables and editor drafts). Map layer stack ordering, visibility, and
> presentation for geospatial entity datasets are configured in
> `SurveyDef.map_config.layers` via `LayerDef`. See
> [Maps and Layer Styling](03-maps.md).

## Generated Datasets (Sample Designs)

A dataset records how its entities were produced in the `generator` oneof:

```protobuf
message EntityDatasetDef {
  // ... fields 1–9 above ...
  oneof generator {
    SamplingDesign sampling = 10;
    ImportProvenance imported = 11;
  }
  // ... fields 12–17 above ...
}
```

*   **`sampling`**: the entities are sample plots produced by the
    deterministic sampling engine in `shared/core`
    (`org.openforis.collectone.core.sampling`).
*   **`imported`**: the entities came from an uploaded file (`file_name`,
    `format` — `FORMAT_GEOJSON`, `FORMAT_KML`, or `FORMAT_CSV`, `imported_at`, `input_hash`,
    `feature_count`).

Either way the entities are stored as ordinary `EntityRecord`s with real
geometry. The generator is provenance: it makes the dataset auditable, and lets
organizers regenerate it while no submissions reference it. Nothing recomputes
geometry at runtime.

### Sampling Design (`SamplingDesign`)

| Field | Meaning |
| :--- | :--- |
| `method` | `METHOD_SYSTEMATIC_GRID`, `METHOD_SIMPLE_RANDOM`, `METHOD_STRATIFIED_RANDOM` or `METHOD_CLUSTER` |
| `area_ref` | `survey_area` (the survey area's parts form one unnamed stratum) or `strata_layer` (a polygon dataset ID plus the property holding the stratum ID) |
| `spacing_m` | Distance between plot centers for grids |
| `count` | Number of plots, or of clusters for `METHOD_CLUSTER` |
| `min_distance_m` | Minimum distance between plot (or cluster) centers; 0 disables it |
| `allocation`, `custom_counts` | `ALLOCATION_EQUAL`, `ALLOCATION_PROPORTIONAL` (to stratum area) or `ALLOCATION_CUSTOM` counts per stratum ID; counts are rounded with the largest-remainder method so they always sum to `count` |
| `cluster_plots_per_side`, `cluster_plot_spacing_m` | Square pattern of plots around each cluster center; plots outside the area are dropped |
| `plot_shape`, `plot_size_m` | `PLOT_SHAPE_SQUARE` (side) or `PLOT_SHAPE_CIRCLE` (diameter) stored as polygons, or `PLOT_SHAPE_POINT` |
| `shuffle` | Shuffle `sample_order` with a seeded Fisher–Yates shuffle |
| `seed`, `engine_version` | Same inputs, seed and engine version give identical plots on every platform |
| `sub_plot` | `SubPlotDesign`: `MODE_NONE`, `MODE_CENTER`, `MODE_GRID` (`grid_n` × `grid_n`, `spacing_m` apart), `MODE_RANDOM` (`count` points inside the plot, seeded per plot) or `MODE_USER_DRAWN` (`allowed_geometry_types`) |
| `generated_at`, `input_hash`, `feature_count` | Detect stale designs: a hash mismatch with the current area, strata and parameters means the plots no longer match the design |

How the engine works:

*   Plot centers are laid out in a Lambert azimuthal equal-area projection
    centered on the area, so grids are in true meters near the center and
    random designs are uniform on the ground.
*   Coordinates are rounded to 1e-7° (about 1 cm).
*   A plot belongs to the first stratum whose polygon contains its center.
*   Randomness comes from a pinned SplitMix64 generator, not the platform's
    random API.

### Reserved Plot Properties

Generated plots carry these properties. Uploaded and migrated plots use the same
names, so clients treat all plots alike:

| Property | Content |
| :--- | :--- |
| `plot_id` | Stable plot ID unique within the design (`P000001`, …); the dataset `key_property` |
| `stratum` | Stratum ID; empty for unstratified designs |
| `sample_order` | 1-based visiting order, shuffled when `shuffle` is set |
| `inclusion_weight` | Hectares represented by the plot: stratum area ÷ plots in the stratum |
| `cluster_id` | Cluster ID for `METHOD_CLUSTER` designs (`C000001`, …); empty otherwise |
| `samples` | Sub-plot sample points in ODK geotrace format (see below) |
| `sample_ids` | Optional space-separated sample IDs, one per point in `samples` |

Plot geometry is a polygon `Geometry` with one closed ring: 5 positions for
squares, and 25 for circles (24 vertices plus the closing one). `PLOT_SHAPE_POINT` plots
use a point `Geometry`.

**`samples` encoding**: points separated by `;` with no surrounding spaces. Each
point is exactly four space-separated numbers, `lat lng altitude accuracy`, with
altitude and accuracy set to 0 and at most 7 decimals:

```text
-1.0001234 37.0004321 0 0;-1.0002 37.0005 0 0;-1.0003 37.0006 0 0
```

`SampleEncoding` in `shared/core` writes and reads this format
byte-identically on every platform.

*   **`ListEntitiesRequest.field_mask` handling**: when `field_mask`
    (a `google.protobuf.FieldMask`) is unset or has no paths
    (the default), `ListEntities` returns full `EntityRecord`s unchanged,
    including `samples` and `sample_ids`. `EntityFieldMask.forLightweightSync()`
    (used for web console map/workflow syncs) also includes `"samples"` and
    `"sample_ids"` in `CORE_PROPERTY_KEYS` so plot sample points stay available
    without loading hundreds of arbitrary tabular columns. Only
    `EntityFieldMask.forTableTile(propertyKeys)` omits `samples` unless
    explicitly requested in `propertyKeys`.

### Interpretation Form Template

Desk labels for sample points are **repeat instances** in the interpretation
submission, one per sample point, keyed by `sample_id`. The template uses only
standard ODK XForms constructs, so it behaves the same in Collect One, ODK
Collect and Enketo:

| type | name | label | calculation / repeat_count | read_only |
| :--- | :--- | :--- | :--- | :--- |
| select_one_from_file plots.csv | `plot` | Plot | | |
| calculate | `samples` | | `instance('plots')/root/item[name=${plot}]/samples` | |
| calculate | `sample_ids` | | `instance('plots')/root/item[name=${plot}]/sample_ids` | |
| calculate | `sample_count` | | `if(string-length(${samples}) = 0, 0, string-length(${samples}) - string-length(translate(${samples}, ';', '')) + 1)` | |
| begin repeat | `sample` | Sample | repeat_count: `${sample_count}` | |
| calculate | `sample_id` | | `if(string-length(${sample_ids}) = 0, position(..), selected-at(${sample_ids}, position(..) - 1))` | |
| geopoint | `location` | Sample location | `concat(selected-at(translate(${samples}, ';', ' '), 4 * (position(..) - 1)), ' ', selected-at(translate(${samples}, ';', ' '), 4 * (position(..) - 1) + 1), ' 0 0')` | yes |
| select_one land_cover | `land_cover` | Land cover | | |
| end repeat | | | | |

*   **Why `translate()`**: `selected-at()` splits its argument on spaces, while
    geotrace points are separated by `;` and contain spaces themselves.
    `translate(samples, ';', ' ')` flattens the geotrace into one
    space-separated list. Because every point has exactly four numbers, point
    *i* starts at token `4 × (i − 1)`.
*   **Launching from a plot**: general entity-reference pre-filling on form
    launch is implemented (`FormWizardLaunch.prepopulateEntityReference` for
    `LaunchFormUseCase.ENTITY_REFERENCE_PATHS`: `/data/target_entity`,
    `/data/sample_plot_entity`, `/data/past_individual_id`, and
    `/data/primary_respondent_id`). Pre-filling `/data/plot` specifically for
    this interpretation template when launched via
    `FormLaunchConfig.target_entity_dataset_id` is still planned.
*   **Tests**: the XForms equivalent of this template is
    `InterpretationFormTemplateTest` in `shared/core`. The test checks that the
    shared form engine creates one pre-filled repeat instance per sample, and
    that the form round-trips XML → proto → XML unchanged.

### Client Map Rendering & Active Question Coloring

> **Status: Planned / Design Specification.** Interactive map rendering of
> repeat sample points, box-selection bound to `FormSession` repeat indices, and
> active-question swatch coloring are design specifications not yet implemented
> in clients.

Once `plot` is set on `FormSession`, the repeat instances `/data/sample[1..M]`
become the single client-side source of truth for both sample geometry and
answers:

*   **Geometry & Selection**: the client renders each repeat instance's first
    spatial field (`location`) on the map. Clicking or box-selecting points on
    the map selects the corresponding repeat indices in `FormSession`. In
    `MODE_USER_DRAWN` mode (`no_add_remove = false`, no `repeat_count`), drawing a
    feature on the map appends a repeat instance and populates its spatial
    field, using the same rendering and selection path.
*   **Active Question Swatch Coloring**: sample points are colored according to
    the **currently focused question** inside the repeat (defaulting to the
    first question in the repeat when the plot opens):
    *   **Not relevant (`!fieldState.isRelevant`)**: when a conditional child
        question is focused (e.g. `forest_type` with
        `relevant = "../land_cover = 'tree'"`), sample points where the
        question is not relevant are dimmed and non-selectable.
    *   **Unanswered (`fieldState.isEmpty`)**: rendered in the neutral
        unanswered style.
    *   **Answered Choice (`CONTROL_TYPE_SELECT_ONE` / `CONTROL_TYPE_SELECT_MULTIPLE`)**:
        colored using `ResolvedChoiceOption.properties["color"]` (populated from
        `ChoiceItem.properties["color"]` or the `color` column of an
        `<itemset>` secondary instance).
    *   **Answered Input (`CONTROL_TYPE_INPUT` / `CONTROL_TYPE_RANGE`)**: colored using a
        single answered accent swatch.

### Sample-to-Plot Aggregation

> **Status: Planned / Design Specification (except in-form XPath rollups).**
> Standard XPath 1.0 rollups over `/data/sample` work in the shared form engine
> today. Schema-driven `RepeatDef` plot summary CSV export and server-side
> multi-interpreter modal consensus aggregation (`K > 1` submissions per plot)
> are planned design specifications not yet implemented.

Each interpreter's pass over a plot is stored as a single `SubmissionRecord`
(`entity_id = plot.entity_id`) containing plot-level fields at the root of
`RecordInstance.data` (`confidence`, `flagged`, `flagged_reason`, and any
plot-level questions) and sample-level answers in
`fields["sample"].repeat_value.nodes`:

*   **In-Form XPath Rollups**: real-time percentages, cross-question validation
    rules (e.g. sum-to-100% or incompatible plot/sample answers), and
    single-interpreter `entity_saveto` bindings use standard XPath 1.0 over
    `/data/sample` (e.g.
    `round(100 * count(/data/sample[land_cover = 'tree']) div /data/sample_count, 2)`).
*   **Schema-Driven Plot Summary Export (planned)**: for plot-level CSV exports
    without requiring per-option calculated fields in `FormDef`, the aggregator
    walks the controls inside `RepeatDef`:
    *   `CONTROL_TYPE_SELECT_ONE` / `CONTROL_TYPE_SELECT_MULTIPLE`: emits
        `<question>:<option>` columns with `100 × matchCount ÷ sampleCount`.
    *   Numeric inputs (`DATA_TYPE_INT32`, `DATA_TYPE_DOUBLE`): emits plot summary
        statistics (`mean`, `sum`, `min`, `max`).
    *   Text inputs (`DATA_TYPE_STRING`): joins distinct non-empty answers with `;`.
*   **Multi-Interpreter Consensus (`K > 1` submissions per plot, planned)**:
    groups repeat nodes across non-quarantined `SubmissionRecord`s for the plot
    by `sample_id`, computes the modal answer per sample question (or `null` on
    a tie) and disagreement rate, and rolls the consensus sample labels up to
    the plot's canonical summary and `EntityRecord.properties["status"]`.

### Plot Review Forms

The **Plot review** section under a generated layer's sample design (web
Survey editor) sets up a desk-to-field review of its plots
(`PlotReviewWorkflow`), following the base case journey in
[`ceo-integration.md`](../../../product/ceo-integration.md):

| Form | Availability | Questions (and the plot properties they update) | Status rules (first match wins) |
| :--- | :--- | :--- | :--- |
| **Desk check**: a new **Desk visual check** Form, or an adopted interpretation Form | Web | `desk_land_cover` (new Forms only) or the adopted Form's own questions, `desk_confidence` (0–100); with field validation also `needs_field_check` and `flag_reason` | `needs_field_check = yes`, `desk_confidence` below the threshold, or `sample_order` within the spot checks → `! Needs field validation`; otherwise `✓ Desk verified` |
| **Field verification** (optional) | Mobile | `plot_reached`, `field_location` (GPS, not saved to the plot), `field_land_cover`, `field_photo`, `field_notes` | `plot_reached = no` → `✕ Not reachable`; otherwise `✓ Field verified` |

*   Both Forms update the plot they're opened from (`SaveToMode.UPDATE`,
    `EntityIdSource.SELECTED_FEATURE`), so desk and field answers end up side
    by side on each plot. Desk answers are saved to plot properties of the
    same names.
*   **Create-survey wizard**: Step 4 offers **Verify plots in the field
    (mobile)** for sample plots interpreted on imagery. The wizard's
    interpretation Form (or the purpose's template Form) becomes the desk
    check: the review adds the confidence and flagging questions and the
    status rules to it rather than adding a Desk visual check Form. The
    wizard's Form sync leaves the review Forms' availability, save-to, and
    status rules alone, sets the review up again when a purpose or starter
    template replaces the interpretation Form, and removes it when the survey
    stops using sample plots for visual interpretation.
*   **Spot checks**: with **Shuffle visiting order** on, `sample_order` is a
    seeded random permutation of the plots, so the plots with
    `sample_order ≤ N` are a simple random subsample. Sending them to the
    field along with the flagged plots measures how accurate desk checks are
    on plots interpreters were sure about.
*   **Blind field checks**: when desk answers are hidden from field crews, no
    desk answer is saved to the plot (they stay in the desk submissions)
    except `flag_reason`.
*   The Forms are the only record of the setup: the panel reads the options
    back from the Forms that update the layer and have the review questions
    (found by name), so organizers can keep editing them. Changing an option
    rewrites the desk check's mappings, both Forms' availability, and their
    status rules. Turning the review off removes the field Form and a Desk
    visual check Form; an adopted desk check stays, without the questions and
    status rules the review added. Status rules survive publishing and
    syncing: `FormImport` reads them back from the status `calculate` binds
    (`StatusRulesImport`).
*   **Known limit**: every submission sets the plot's status, and published
    Forms embed the plots as they were when the survey was published. A desk
    check submitted again after a field visit therefore replaces
    `✓ Field verified`; status rules can't read field results until entity
    lists are refreshed when a Form is opened.

## Example: Geospatial Plot Dataset

```textproto
entity_datasets {
  id: "plots"
  display_name: "Smallholder Plots"
  description: "Registered agroforestry plots with verified perimeters."
  type: ENTITY_TYPE_GEOSPATIAL
  key_property: "plot_id"
  label_property: "farmer_name"
  geometry_type: DATA_TYPE_GEOSHAPE
  field_creation_enabled: true
  properties {
    name: "plot_id"
    type: DATA_TYPE_STRING
    label: "Plot ID"
    required: true
  }
  properties {
    name: "farmer_name"
    type: DATA_TYPE_STRING
    label: "Farmer Name"
    required: true
  }
  properties {
    name: "area_hectares"
    type: DATA_TYPE_DOUBLE
    label: "Area (ha)"
    required: false
  }
}
```
