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

# Templates and Purpose Packs

Form templates and Purpose Packs let organizers start a survey from a purpose
instead of a blank form. Both live in organization libraries and resolve the
same way as concepts (see [Introduction](00-introduction.md#resolution)).

## Form Templates (`FormTemplateDef`)

A form template wraps a portable `FormDef` (whose questions may carry
`concept_ref` links) together with the defaults applied when it is added to a
survey.

```protobuf
message FormTemplateDef {
  // Global: "<name>"; organization: "org.<organization_id>.<name>".
  string id = 1;
  string organization_id = 2;

  LocalizedText title = 3;
  LocalizedText description = 4;

  // The form, including concept links and translations.
  openforis.collectone.v1.forms.FormDef form = 5;

  // Default backing map layer or data table created with the form.
  openforis.collectone.v1.survey.EntityDatasetDef default_dataset = 6;

  LibraryStatus status = 7;
  openforis.collectone.v1.common.AuditInfo audit_info = 8;
  int32 sort_order = 9;

  // Version of the template, increased when its form changes. Surveys record
  // the version their forms were copied from (`FormTemplateOrigin`).
  int32 version = 10;
}
```

When a survey form is created from a template, `SurveyDef.form_template_origins`
(field 39) records its provenance using `FormTemplateOrigin` (in
`shared/protos/survey/form_launch_config.proto`):

```protobuf
// openforis.collectone.v1.survey
message FormTemplateOrigin {
  string form_id = 1;
  string template_id = 2;
  int32 template_version = 3;
  bool modified = 4;
}
```

*   **Adding a form**: in the Survey editor, "+" offers **Blank form** or
    **From template**, listing templates from the survey's resolved library.
    The template is copied into the survey; later template edits do not change
    existing surveys.
*   **Linked dataset**: the copy's submissions add to a new dataset linked to
    it: a map layer when the form captures a geometry (its first geometry
    question gives each feature's geometry and the layer's point, line, or
    polygon kind), else a data table. The dataset gets one property per
    answer and is labeled by its most name-like answer. **Add map layer** and
    **Add data table** also offer **From template**, listing the templates
    whose form feeds that kind of dataset.
*   **Editing templates**: in the organization editor's **Templates** tab,
    **New template** and **Edit template** open the template's form in the
    same Form editor surveys use, in template mode: its Form properties hold
    the template's title, description, and Purpose Packs, and say which
    dataset surveys adding it get, while the survey-only submission
    settings, dataset-backed choice lists, and **Save as template** are
    hidden. Saving keeps the template's ID, Form ID, status, and other
    translations, and makes the form portable like **Save as template**.
*   **Save as template**: organization Managers can save any form, with its
    concept links, to their organization's library. "All users" Managers can
    also save to the global library. The template drops the form's
    survey-specific `save_to` target (a survey adding it gets its own default
    dataset), and global templates keep only links to global concepts, since
    global entries can't reference organization entries.

## Purpose Packs (`PurposePackDef`)

A Purpose Pack is one high-level choice in the survey-creation step **"What will
this data be used for?"** Purpose titles describe the real-world monitoring or
operational goal in plain language (for example, *Deforestation compliance*,
*Ecosystem restoration*, *Deforestation & land-use change (Activity Data)*,
*Forest carbon & biomass inventory (Emission Factors)*, *Timber
traceability*, *Protected area management*, *Community land & resource mapping*,
*Producer registration & market access*, and *Land cover & crop mapping*), while
individual regulations, registries, and standards are listed under **Reporting
programs & frameworks** (`program_ids`, such as `eudr`, `uk_frc`, `ferm`,
`gbf_target_2`, `bonn_challenge`, `gd_pame`, `mett`, `imet`, `smart`,
`gbf_target_3`, `pame`, `landmark`, `icca`, `vggt`, `redd_plus`, `tfff`,
`art_trees`, `vcs`, `fsc`, `pefc`, `flegt`, `rainforest_alliance`, `fairtrade`,
`organic`, `agstack`, `fdap`, `fao_lccs`, `fao_fra`, and `open_foris`).

```protobuf
message PurposePackDef {
  // Global: "<name>" (e.g., "eudr_due_diligence");
  // organization: "org.<organization_id>.<name>".
  string id = 1;
  string organization_id = 2;

  LocalizedText title = 3;
  LocalizedText description = 4;
  string icon = 5;

  // Templates added to a new survey that selects this pack.
  repeated string form_template_ids = 6;

  // Export profiles enabled by default for surveys with this purpose.
  repeated string export_profile_ids = 7;

  // Programs offered as an optional follow-up (e.g., "eudr", "uk_frc").
  repeated string program_ids = 8;

  // Goal mapping and MAP pillar. For organization packs these are
  // suggestions, reported separately in the global dashboard.
  repeated string goals = 9;
  Pillar pillar = 10;

  LibraryStatus status = 11;
  openforis.collectone.v1.common.AuditInfo audit_info = 12;
  int32 sort_order = 13;

  // Starter templates the organizer chooses from after picking this purpose
  // (e.g., EUDR or UK FRC), each with its own forms, export profiles, and
  // preset programs. When empty, the pack's own `form_template_ids` and
  // `export_profile_ids` are its only (default) template.
  repeated StarterTemplateDef starter_templates = 14;
}

message StarterTemplateDef {
  // Unique within the pack (e.g., "eudr", "uk_frc").
  string id = 1;
  LocalizedText title = 2;
  LocalizedText description = 3;
  repeated string form_template_ids = 4;
  repeated string export_profile_ids = 5;
  repeated string program_ids = 6;
}
```

*   **Survey creation**: the dialog lists the organization's packs first, then
    global packs, and refreshes when the selected organization changes. The step
    is skippable. Selecting one or more packs seeds the survey draft with their
    templates — or with a specific `StarterTemplateDef` chosen under a pack that
    defines multiple starter templates (such as `eudr` and `uk_frc` under
    *Deforestation compliance* in `shared/assets/library/eudr.textproto`).
*   **Validation presets**: a pack's templates carry their own constraints (for
    example, requiring a polygon for EUDR plots over 4 ha), so no separate
    preset object is needed.

### Survey Purposes

`SurveyDef` records the selected purposes, programs, optional free-text
`"other"` purpose description, and form template origins. Purposes and programs
remain editable in Survey details.

```protobuf
message SurveyDef {
  // ... fields 1–18 ...
  repeated string purpose_ids = 19;
  repeated string program_ids = 20;
  // ... fields 21–32 ...
  string other_purpose = 33;
  // ... fields 34–38 ...
  repeated FormTemplateOrigin form_template_origins = 39;
}
```

## Export Profiles (`ExportProfileDef`)

An export profile is a named export with a fixed output schema. Using a profile
records an impact event for the survey.

```protobuf
message ExportProfileDef {
  string id = 1;
  string organization_id = 2;
  LocalizedText title = 3;

  // Output format (e.g., "geojson", "csv", "shapefile").
  string format = 4;

  // Output field name to concept ID. Questions are located through their
  // concept links, so the profile works across differently worded forms.
  map<string, string> field_concepts = 5;

  LibraryStatus status = 6;
  int32 sort_order = 7;
}
```

Three global export profiles ship in `shared/assets/library/`:

*   **EUDR GeoJSON** (`eudr_geojson`, in `eudr.textproto`): geolocation files
    suitable for EU due diligence statements.
*   **ART-TREES Activity Data GeoJSON** (`art_trees_activity_data_geojson`, in
    `lulc.textproto`): GeoJSON export for ART-TREES deforestation and land-use
    change reporting.
*   **ART-TREES Biomass Inventory GeoJSON**
    (`art_trees_biomass_inventory_geojson`, in `lulc.textproto`): GeoJSON export
    for ART-TREES forest carbon and biomass inventory reporting.

## Hiding Global Entries

Organizations can hide global form templates, and the Purpose Packs built on
them, that they do not use. Hidden IDs are stored in the organization's library
settings:

```protobuf
message OrganizationLibrarySettings {
  string organization_id = 1;

  // Global template and Purpose Pack IDs hidden from this organization's
  // survey-creation and "From template" pickers.
  repeated string hidden_global_entry_ids = 2;
}
```

*   Hidden entries disappear from the organization's pickers. Surveys already
    created from them are unaffected.
*   Global concepts cannot be hidden, so standard fields always remain
    linkable.
*   In the organization editor, the **Templates** and **Purposes** tabs list
    global entries with a **Hide** toggle alongside the organization's own
    entries.
