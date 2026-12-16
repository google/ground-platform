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

# Concepts and the Dictionary

A **concept** (`ConceptDef`) is a standard field definition in an
organization's library. Taken together, the concepts available to a survey form
its **dictionary**. Linking a form question to a concept tells Collect One what
the answer *means*, so answers can be validated, exported, and aggregated
consistently across surveys, organizations, and languages.

## Concept Schema (`ConceptDef`)

Library entries are translated independently of any form, so their text uses
`LocalizedText`, a map from BCP-47 language tag to text, rather than
`openforis.collectone.v1.forms.LocalizedString` (which holds a single language's
variants inside a form's `TranslationCatalog`).

```protobuf
// Text in one or more languages.
message LocalizedText {
  // BCP-47 language tag (e.g., "en", "fr", "es", "vi", "sw") to text.
  map<string, string> values = 1;
}

message ConceptDef {
  // Stable ID. Global concepts use `<vocabulary>.<name>` (e.g.,
  // "eudr.commodity"); organization concepts use
  // `org.<organization_id>.<name>`.
  string id = 1;

  // Revision of this concept's metadata. Clarifications and new translations
  // increment the version; a change in meaning requires a new ID.
  int32 version = 2;

  // Owning library (the reserved "All users" organization for global concepts). Omitted in global
  // seed files, where it is implied.
  string organization_id = 3;

  // Localized display label and description.
  LocalizedText label = 4;
  LocalizedText description = 5;

  // Localized synonyms used by Survey Designer search.
  repeated LocalizedText keywords = 6;

  // Suggested data type and unit (UCUM code, e.g., "har" for hectares, "m3",
  // "kg").
  openforis.collectone.v1.forms.DataType data_type = 7;
  string unit = 8;

  // Allowed values for select concepts.
  CodeList code_list = 9;

  // How dashboards roll up answers.
  Aggregation aggregation = 10;

  // What may leave the organization and what is suppressed publicly.
  PrivacyClass privacy_class = 11;

  // Goal mapping (e.g., "deforestation_free_supply_chains") and MAP pillar.
  // For organization concepts these are suggestions, reported separately.
  repeated string goals = 12;
  Pillar pillar = 13;

  // Source framework references (e.g., regulation article URLs).
  repeated string references = 14;

  LibraryStatus status = 15;

  // For promoted concepts: the previous organization concept IDs that now
  // resolve to this concept.
  repeated string aliases = 16;

  openforis.collectone.v1.common.AuditInfo audit_info = 17;
  int32 sort_order = 18;
}

message CodeList {
  repeated CodeListItem items = 1;
}

message CodeListItem {
  // Language-independent value (e.g., "coffee").
  string code = 1;
  LocalizedText label = 2;

  // External identifiers (e.g., HS code, AGROVOC URI), keyed by scheme
  // (e.g., "hs", "agrovoc").
  map<string, string> external_ids = 3;

  // Display order of this code item within the code list (0-based).
  int32 sort_order = 4;
}

enum Aggregation {
  AGGREGATION_UNSPECIFIED = 0;
  // Count distinct map features with a non-empty answer.
  COUNT_DISTINCT_FEATURES = 1;
  // Count distinct map features per code-list value.
  COUNT_BY_CODE = 2;
  SUM = 3;
  MEAN = 4;
  // Share of map features with each code-list value.
  SHARE_BY_CODE = 5;
  // Not aggregated (e.g., names and identifiers).
  NONE = 6;
}

enum PrivacyClass {
  PRIVACY_CLASS_UNSPECIFIED = 0;
  // Aggregates may appear in platform-wide and public dashboards.
  AGGREGATE_PUBLIC = 1;
  // Aggregates are visible only within the owning organization.
  ORG_ONLY = 2;
  // Excluded from all cross-organization and public aggregates.
  SENSITIVE = 3;
}

enum Pillar {
  PILLAR_UNSPECIFIED = 0;
  MITIGATION = 1;
  ADAPTATION = 2;
  PROTECTION = 3;
}

enum LibraryStatus {
  LIBRARY_STATUS_UNSPECIFIED = 0;
  DRAFT = 1;
  STABLE = 2;
  DEPRECATED = 3;
}
```

## IDs and Versioning

| Rule | Example |
| :--- | :--- |
| Global IDs use `<vocabulary>.<name>` | `eudr.commodity`, `ferm.trees_surviving`, `core.area_ha` |
| Organization IDs use `org.<organization_id>.<name>` | `org.toroton-fcs.cherry_delivery_kg` |
| Clarifications, new translations, and new code-list values increment `version` | `eudr.commodity@2` adds Vietnamese labels |
| A change in meaning, unit, or aggregation requires a **new ID** | `ferm.area_restored_ha` → `ferm.area_under_restoration_ha` |
| Removing a code-list value is not allowed; deprecate the concept instead | — |
| Promoting an organization concept to the global library records the old ID in `aliases` | `aliases: "org.toroton-fcs.shade_tree_count"` |

## Linking Form Fields (`ConceptRef`)

Questions link to concepts through a `ConceptRef`. Concept links are
meaningful only to Collect One, so, following the ProtoForms compatibility boundary
in `GEMINI.md`, they are **not** a typed field of
`openforis.collectone.v1.forms`. Instead, two complementary mechanisms carry them:

*   **Typed survey-level links (authoritative)**: `SurveyDef` stores the links
    for each of its forms, keyed by field path. Validation, exports, and
    aggregation read these.
*   **Generic foreign-attribute preservation (portable)**: ProtoForms preserves
    any foreign-namespace attribute it does not model, so the
    `collectone:concept` attribute travels with a standalone `FormDef` and
    round-trips through XForms and XLSForm like any other tool's extension.

```protobuf
// openforis.collectone.v1.common (shared/protos/common/concept_ref.proto)
message ConceptRef {
  // Concept ID, including the `org.<organization_id>.` prefix for
  // organization concepts.
  string concept_id = 1;
  int32 version = 2;
}

// openforis.collectone.v1.survey
message FormConceptLinks {
  string form_id = 1;
  // Field path (e.g., "/data/commodity") to concept.
  map<string, openforis.collectone.v1.common.ConceptRef> field_concepts = 2;
}

message SurveyDef {
  // ... fields 1–20 ...
  repeated FormConceptLinks form_concept_links = 21;
}

message EntityPropertyDefinition {
  // ... fields 1–4 ...
  openforis.collectone.v1.common.ConceptRef concept_ref = 5;
}

// openforis.collectone.v1.forms (generic XForms round-trip fidelity)
message ForeignAttribute {
  // Stable identifier for sparse mutation addressing (defaults to
  // `qualified_name` when unset).
  string id = 4;

  string namespace_uri = 1;
  // Qualified name as written in the source document (e.g.,
  // "collectone:concept").
  string qualified_name = 2;
  string value = 3;
}

message FieldBinding {
  // Stable identifier for sparse mutation addressing (defaults to `field_path`
  // when unset).
  string id = 18;

  // ... fields 1–16 ...
  repeated ForeignAttribute foreign_attributes = 17;
}
```

*   **Keeping the two in sync**: survey-level links are authoritative inside
    Collect One. On export, Collect One writes each link as a
    `collectone:concept` attribute. On import, `collectone:concept` attributes
    (and legacy `ground:concept` attributes from forms exported by Ground) found
    among a binding's foreign attributes populate the survey-level links after
    validation against the survey's resolved library. Unknown concept IDs remain
    as foreign attributes and are reported by the form validator.
*   **Choices**: each `ChoiceItem` of a linked select question maps to a
    code-list value through `ChoiceItem.properties["collectone_code"]` (e.g., the
    choice labeled "Café" maps to `coffee`), the same generic extra-column
    mechanism used for choice colors (the legacy Ground `ground_code` column is
    also read on import). Choices without a mapping are reported by the form
    validator.
*   **`save_to` inheritance**: when a linked question saves to an entity
    property (`FieldBinding.entity_saveto`), the Survey Designer copies its
    concept to the matching `EntityPropertyDefinition.concept_ref`.
*   **Runtime**: form engines ignore concept links. They affect design-time
    validation, exports, and server-side aggregation only.

## XForms and XLSForm Serialization

Concept references round-trip as a namespaced bind attribute, carried by the
generic foreign-attribute preservation described above. ODK Collect, Enketo,
KoboToolbox, and ArcGIS Survey123 ignore unknown namespaced attributes, so forms
remain portable.

<!-- mdformat off -->

| Representation | Encoding |
| :--- | :--- |
| XForms | `<bind nodeset="/data/commodity" type="string" collectone:concept="eudr.commodity@1"/>` with `xmlns:collectone="http://openforis.org/collect-one/xforms"` on the root element |
| XForms choices | A `collectone_code` child element on each item of the choice list's secondary instance (`<item><name>cafe</name><label>Café</label><collectone_code>coffee</collectone_code></item>`), like any other extra choice column |
| XLSForm `survey` sheet | `bind::collectone:concept` column (e.g., `eudr.commodity@1`), with `collectone="http://openforis.org/collect-one/xforms"` in the `namespaces` column of the `settings` sheet |
| XLSForm `choices` sheet | `collectone_code` column (an underscore rather than a colon, because extra choice columns become XML element names) |

<!-- mdformat on -->

## Aggregation Scope

| Concept owner | Survey and organization dashboards | Global dashboard |
| :--- | :--- | :--- |
| Global ("All users") | Included | Included in the main goal totals |
| Organization, without suggested goals | Included | Not included |
| Organization, with suggested goals | Included | Reported separately under **Organization-suggested indicators**, grouped by suggested goal and organization; never added to the main goal totals |

Across all scopes, `PRIVACY_CLASS_SENSITIVE` concepts and organizations that have opted out
of platform-wide aggregation are excluded from cross-organization figures.
Plots are deduplicated by GeoID before aggregation.
