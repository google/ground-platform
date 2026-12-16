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

# Open Foris Collect One Terminology & Cross-Platform Parity

Authors: [Gino Miceli](https://github.com/gino-m) \
Last modified: 2026-12-13

## Overview & Mental Model

**Open Foris Collect One** (referred to as **Collect One** for short) is the natural evolution of **Open Foris Ground** and **Collect Earth Online (CEO)**—co-maintained by **FAO** and **SIG** with engineering and cloud/AI support from **Google**. It unifies offline-first mobile field data collection with desk-based satellite visual classification on top of the industry-standard **XForms / XLSForm** architecture. To make the platform intuitive across diverse user groups—conservation coordinators, agricultural extension agents, remote sensing analysts, and software developers—Collect One establishes a clean separation between **User-Facing Terminology** and **Internal Engine Primitives**:

```mermaid
flowchart TD
    subgraph UI_Console["Organizer Web Console"]
        U_Surv["Survey"]
        U_Lay["Map layers (Spatial Data)"]
        U_Tab["Data tables (Non-Spatial Data)"]
        U_Form["Forms & Groups"]
    end

    subgraph UI_Mobile["Mobile App (Android & iOS)"]
        M_Surv["Survey"]
        M_Lay["Map layers"]
        M_Form["Form Runner (Wizard / Cards)"]
    end

    subgraph Internal_Model["Internal Protocol Buffer & XForms Architecture"]
        P_Surv["SurveyDef & SurveyAcl"]
        P_Ent["EntityDatasetDef (ENTITY_TYPE_GEOSPATIAL vs. ENTITY_TYPE_TABULAR)"]
        P_Rec["EntityRecord & simplestyle Properties"]
        P_Form["FormDef (XLSForm / ProtoForms)"]
        P_Sub["SubmissionRecord (1:N Submissions)"]
    end

    U_Surv <--> P_Surv
    M_Surv <--> P_Surv
    U_Lay <--> P_Ent
    M_Lay <--> P_Rec
    U_Tab <--> P_Ent
    U_Form <--> P_Form
    M_Form <--> P_Sub
```

### Core User-Facing Principles

1. **"Map layers" and "Data tables" Replace Bespoke Entities & Sites**:
   * **Map layers** represent spatial datasets rendered directly on the map (e.g., preloaded sample plots, boundary polygons, or deforestation alert layers). In the Organizer Console, clicking a Map layer displays the map viewport, layer styling controls (marker symbols, stroke width, fill opacity), and feature attribute tables. On the Mobile App, users view, filter, and toggle **Map layers** in the map drawer and tap items on the map. We use **Map layers** consistently when referring to geospatial entities (while the layer and basemap selection sheet in the mobile app is referred to simply as the **"Layers"** dialog).
   * **Data tables** (or Lookup Data tables) represent non-spatial tabular datasets (e.g., farmer rosters, cooperative membership directories, species taxonomies). In the Organizer Console, clicking a Data table opens a clean spreadsheet view without map controls.
   * **"Data Collection Site" is completely retired**: Real-world geographical objects may be boundaries, rivers, assets, or sample plots—not all of which are "collection sites".
2. **Sub-Plot Samples via Plot Properties & XForms Repeats**:
   * In statistical remote sensing (Collect Earth Online workflows), a campaign often evaluates **Plots** (e.g., 100m × 100m squares) containing a grid of **Sub-Plot Sample Points** (e.g., 25 internal points).
   * Rather than introducing specialized "SubPlot" primitives or multiplying entity counts by 25× with a separate sample table, Collect One encodes pre-defined sample points on the plot entity (`samples` and `sample_ids` properties) and expands them in the interpretation form as an XForms `begin repeat` loop (`/data/sample`), where each repeat instance holds its own `sample_id`, `location`, and sample-level answers.
3. **User-Defined Workflow Progression via `save_to`**:
   * Collect One does **not** hardcode a fixed enum of entity lifecycle states.
   * Instead, surveys track progress dynamically by storing `simplestyle-spec` properties (`marker-symbol`, `marker-color`, `stroke`, `fill`) and custom status properties (e.g., `status = "Needs Field Validation"`) on the entity, updated via XForms `save_to` bindings upon form submission.
   * Typical field defaults: `○` (Pending) → `◐` (In Progress) → `✓` (Completed).
   * Typical desk-to-field defaults: `○` (Unanalyzed) → `✓` (Consensus Reached) → `!` (Flagged for Field Validation) → `?` (Disputed / Needs SME Review).


## Cross-Platform Terminology Parity Matrix

The following matrix maps Open Foris Collect One terminology against industry-standard data collection tools, Open Foris Arena, and legacy Collect Earth Online (CEO) and Ground 1.0:

| Concept | Open Foris Collect One (User-Facing) | Collect Earth Online (CEO) | ODK Central / Collect | KoboToolbox | XLSForm Sheet / Syntax | ArcGIS Survey123 | Open Foris Arena | Ground 1.0 (Legacy) | Internal Proto Schema |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Top-Level Project Container** | **Survey** | **Project** | **Project** | **Project** | *(Workbook)* | **Survey** | **Survey** | **Survey** | `openforis.collectone.v1.survey.SurveyDef` |
| **Organizational Tenant** | **Organization** | **Institution** | *(Server Instance)* | *(Account / Team)* | *(N/A)* | **Organization (AGOL)** | *(N/A)* | *(N/A)* | `SurveyDef.organization_id` |
| **Questionnaire** | **Form** | **Survey** / **Survey Questions** | **Form** | **Form** | `survey` sheet | **Form** | **Survey Definition** | **Job** | `openforis.collectone.v1.forms.FormDef` |
| **Question Section / Card** | **Group** *(rendered as **Card** in web/desktop)* | **Survey Card** | **Group** (`field-list`) | **Group** | `begin group` / `end group` | **Group** / **Page** | **Form Section** | *(N/A)* | `openforis.collectone.v1.forms.GroupDef` |
| **Individual Entry** | **Question** | **Question** | **Question** | **Question** | Row in `survey` sheet | **Question** | **Node Definition (Attribute)** | **Task** | `openforis.collectone.v1.forms.FieldBinding` & control |
| **Fixed Guidance / Note** | **Note** *(form-level) / **Survey Guide** (survey-level)* | **Interpretation Key** / **Learning Material** | **Note** | **Note** | `note` question type | **Note** | **Description / Instructions** | **Instructions** | `openforis.collectone.v1.forms.ControlDef` (read-only `CONTROL_TYPE_INPUT` with `FieldBinding.read_only = true`, or `CONTROL_TYPE_TRIGGER`) & `SurveyDef` docs |
| **Data Record** | **Submission** | **Plot Interpretation** / **Sample Labels** | **Submission** | **Submission** / **Record** | Submission XML / Instance | **Response** / **Feature** | **Record** | **Submission** | `openforis.collectone.v1.data.SubmissionRecord` |
| **Spatial Master Dataset** | **Map layer** | **Plots** (with Sub-Plot Samples) | **Entity List** (Spatial) | **Dynamic Data Attachment** (Spatial) | `entities` sheet + CSV / GeoJSON | **Hosted Feature Layer** | **Sampling Design** (Spatial) | **Data collection site** (LOI) | `EntityDatasetDef (type = ENTITY_TYPE_GEOSPATIAL)` |
| **Non-Spatial Master Dataset** | **Data table** | *(N/A)* | **Entity List** (Tabular) | **Dynamic Data Attachment** (CSV) | `entities` sheet / `select_one_from_file` | **Table** | **Code List** / **Taxonomy** | *(N/A)* | `EntityDatasetDef (type = ENTITY_TYPE_TABULAR)` |
| **Individual Spatial Item** | **Item in a Map layer** *(or Plot / Polygon)* | **Sample Plot** | **Entity** | **Record / Item** | Row in external CSV | **Feature** | **Sampling Point / Plot** | **Site** / **LOI** | `openforis.collectone.v1.data.EntityRecord` |
| **Within-Plot Sampling Unit** | **Sub-Plot Sample** *(Sample Point / Drawn Feature)* | **Sample** (**Sample Point** or **User-Drawn Sample**) | **Repeat Item** | **Repeat Item** | `begin repeat` | **Repeat** | **Sub-plot Node** | *(N/A)* | `RepeatDef` seeded from plot `samples` property |
| **Conditional Follow-up** | **Conditional Question (Skip Logic)** | **Parent / Child Question** | **Skip Logic** (`relevant`) | **Skip Logic** | `relevant` expression | **Skip Logic** | **Applicable Condition** | *(N/A)* | `FieldBinding.relevant_expression` |
| **Data Quality Rules** | **Validation Rules** | **Survey Rules** *(Sum, Matching Sums, Incompatible, Range, Regex)* | **Constraints** (`constraint`) | **Validation Criteria** | `constraint` + `constraint_message` | **Constraint** | **Validation Rule** | *(N/A)* | `FieldBinding.constraint_expression` |
| **Choice Map Color** | **Option Color** | **Answer Color Swatch** | *(Styled via external SVG/CSS)* | *(N/A)* | `color` property | *(N/A)* | *(N/A)* | *(N/A)* | `ChoiceItem.properties["color"]` |
| **Survey Geography** | **Survey Area** *(place name & bounds; AOI in sample designer)* | **Area of Interest (AOI)** | *(N/A)* | *(N/A)* | *(N/A)* | **Study Area** | **Boundary (AOI)** | *(N/A)* | `MapConfig.survey_area` (summarized on `SurveyOverview.survey_area`) & `SamplingDesign.area_ref` |
| **Historical Image Analysis** | **Time Series & Imagery** | **Geo-Dash** | *(N/A)* | *(N/A)* | *(N/A)* | *(N/A)* | **Collect Earth / TimeSync** | *(N/A)* | `GeoDataService` (`GetPlotStatistics`, `GetPlotTimeSeries`, `GetSceneTileUrl`) |
| **Multi-Analyst Quality Control** | **Consensus & Disagreement Review** | **Convergence of Evidence** (Peer Consensus & SoT) | *(External analysis)* | *(N/A)* | *(N/A)* | *(N/A)* | **Data Quality Assessment** | *(N/A)* | Multi-`SubmissionRecord` consensus evaluation |
| **Concurrent Disconnected Edits** | **Offline Sync Conflict Queue** | *(N/A — Web only)* | **Server Conflict Resolution** | *(N/A)* | *(N/A)* | *(N/A)* | *(N/A)* | *(N/A)* | Operational write-collision queue |


## Detailed Clarifications of Common Misalignments

### "Survey" vs. "Project" vs. "Form"
* **The Confusion**: In Collect Earth Online (CEO) and KoboToolbox, the root container is called a **Project**, and the questionnaire inside is called a **Survey**. In Open Foris Collect One (and Open Foris Arena / ArcGIS Survey123), the root container is a **Survey**, and the questionnaire inside is a **Form** (`FormDef`).
* **Resolution**: Collect One maintains **Survey** as the container and **Form** as the questionnaire. Migration tools and UI onboarding from CEO will explicitly label this: *"Import CEO Project as a Collect One Survey"*, where CEO's "Survey Questions" become a Form within the survey.

### "Map layers" and "Data tables"
* **The Confusion**: Ground 1.0 used "Data collection sites", and early drafts used "Tables" or "Entities" interchangeably for both non-spatial rosters and map polygons.
* **Resolution**:
  * We use **"Map layers"** consistently across both the Organizer Survey Designer and the Mobile UI. In the designer, **Map layers** configure map display and symbology, while **Data tables** manage non-spatial lookup registries.
  * In the mobile app's expandable search list, content is organized into three clean sections:
    1. **Map layers**: Spatial datasets grouped by layer, with entity records elevated to direct list items (eliminating nested card-in-card hierarchy).
    2. **Data tables**: Tabular master datasets and registries.
    3. **Places**: Regional geographic places and landmarks.
  * Headings omit trailing type chips or badges (e.g., no trailing "Layer", "Table", or "Mapbox" labels), and category filter chips are omitted from the search bar to keep multi-layer search direct and uncluttered. Sections without entries (such as "Data tables" when none are configured or no matches exist) are omitted from the list view rather than rendering empty placeholders. On mobile, data collectors toggle map layer visibility in the map drawer and search across all datasets seamlessly.

### "Organization" vs. "Institution"
* **The Confusion**: CEO groups projects under an **Institution** whose **Admins** control every project and whose **Members** can see them; there is no per-project access list. Ground 1.0 had no tenant at all, only per-survey sharing.
* **Resolution**: Collect One calls the tenant an **Organization** and keeps per-survey sharing. A survey optionally *belongs to* an organization; it still has an **owner** and its own access list. Organization roles are **Manager** (CEO *Admin*: edits the organization, manages members, and inherits **Survey organizer** access to all of its surveys) and **Member** (CEO *Member*: sees the organization's surveys, can create new ones, and can collect data in surveys shared with **Anyone in the organization**). People join by invite link or by **requesting to join** a *listed* organization; there is no domain auto-join. UI copy says *"You stay the owner. Managers of <organization> can also edit this survey, manage sharing, and export data."* rather than implying a transfer of ownership.

### Survey Area
* Collect One surveys use **"Survey Area"** everywhere to describe the geographic scope (place name and bounding coordinates, e.g. "Nandi County, Kenya"), ensuring collectors are not artificially boxed into hard polygon perimeters. The term **Area of Interest (AOI)** is reserved strictly for the mathematical polygon bounding the probabilistic sample design generator.

### Time Series & Imagery
* Instead of proprietary branding like "Geo-Dash", the historical satellite and spectral index analysis panel is simply called **"Time Series & Imagery"**.

### Sub-Plot Samples: Plot `samples` Property & XForms Repeats
* **The Confusion**: CEO uses a two-tier spatial hierarchy (Plot → Sample points) where fractional land cover (e.g. 70% Forest, 30% Agriculture) is calculated from sample points.
* **Resolution**: Collect One avoids adding specialized "SubPlot" primitives to Protocol Buffers or creating a separate entity record for every sample point. Instead, the Sample Designer stores sub-plot coordinates in the plot entity's `samples` geotrace property (`SampleEncoding`), and the interpretation form expands them into an XForms `begin repeat` loop (`/data/sample`). The map renders and colors each repeat instance directly from `FormSession` using the currently focused question's `ChoiceItem.properties["color"]` swatch, while plot-level percentages are aggregated over `/data/sample`.

### Multi-Interpreter Disagreement vs. Offline Sync Conflict
* **The Confusion**: Early concept briefs suggested reusing the "Conflict Review Queue" for photo-interpretation disagreement.
* **Resolution**:
  * **Offline Sync Conflicts**: Accidental concurrent writes when two offline field devices edit the same entity's attributes. Resolved operationally by picking an authoritative edit.
  * **Consensus & Disagreement Review**: An intentional statistical workflow where multiple analysts independently evaluate the same plot. The 1:N relationship between an entity and submissions naturally stores every analyst's submission independently. The backend calculates agreement metrics (Peer Consensus and Source-of-Truth comparison) and routes disputed plots to a supervisor adjudication queue.

### "Anyone" Access: "Who can view data" vs. "Who can collect data"
* **The Confusion**: Using the word "Public" to describe both *who can participate in a survey* and *who can view the collected data* obscures whether a participant's submissions are private to the organizing team or visible to the world.
* **Resolution**:
  * Collect One presents **General access** as two Google Groups-style stepped permission sliders (**Who can view data** and **Who can collect data**) across four audience stops (**Contributors & organizers**, **Invited people**, **Anyone in your organization**, and **Anyone**), plus a **Hide from survey directory** option when open to **Anyone**:
    * **Contributor identity privacy across all tiers**: Across all surveys, contributor names and email addresses on submissions are visible **only to survey organizers** (and to each contributor on their own submissions). Non-organizer viewers and data collectors see `"Participant (identity hidden)"` on other people's submissions. The server applies the rule to every submission it returns, and it covers each personal field a submission carries: the contributor's name and email address (`collector_name`, `collector_email`, and the contributor name on the submission's polygons), the device identifiers in the submission's metadata (`device_id`, `subscriber_id`, `sim_serial`, `phone_number`), the record of the contributor's session (the record's `audit_log`, with its question timings, old and new values, and location breadcrumbs, and the `audit_file_uri` reference to an attached audit file, as well as the stored audit file itself), the submission's `raw_payload` (opaque bytes that can hold any of these fields), and the actor name on the submission's activity log entries. A caller cannot change a field the rule hides from it: when a non-organizer changes a submission whose contributor it does not see, the server keeps the stored values of these fields whatever the change carries, so an app that sends back a record it received without them does not erase them. The `created_by` and `last_modified_by` user IDs stay, because apps use them to tell which records are the viewer's own, but a non-organizer never receives an email address in them. The rule does not cover answers: a form whose designer copies a device property (such as the device ID or phone number) into a question with an XForms preload stores it as an ordinary answer, which everyone who can view the survey's data sees. Photos and other media of a submission can be downloaded only by people who can view that submission.
    * **Private submissions** (**Who can view data** set to `Contributors & organizers`): Data collectors only see their own submissions. Survey organizers can view all submissions and contributor identities.
    * **Shared with invited people or organization** (**Who can view data** set to `Invited people` or `Anyone in your organization`): Invited people or organization members can view all map features, answers, and photos, while only survey organizers can view contributor identities.
    * **Public data** (**Who can view data** set to `Anyone`): Anyone can view all map features, answers, and photos, while only survey organizers can view contributor identities. Participants must accept a just-in-time informed consent notice before collecting data, and open forms show a persistent reminder banner.
    * **Hide from survey directory**: Controls whether an `Anyone` survey is listed in the survey directory (`SHARING_POLICY_PUBLIC` when unchecked) or requires a link or QR code to access (`SHARING_POLICY_ANYONE_WITH_LINK` when checked). Unlisted and listed `Anyone` surveys behave identically with respect to data visibility, contributor anonymity, and informed consent.

### Survey Lifecycle States
To align with both CEO and enterprise field governance, Open Foris Collect One adopts a 5-stage lifecycle:
1. **`SURVEY_STATE_DRAFT`**: Authoring, logic testing in live preview, not visible for field synchronization.
2. **`SURVEY_STATE_PUBLISHED`**: Active and live for data collection (mobile sync and web interpretation).
3. **`SURVEY_STATE_CLOSED`**: Data collection concluded; read-only; visible on active lists and reporting dashboards, but rejecting new submissions.
4. **`SURVEY_STATE_ARCHIVED`**: Hidden from default active lists; permanently preserved for long-term historical records and auditability.
5. **`SURVEY_STATE_DELETED`**: Soft-deleted; stored in 30-day recovery trash before purge (`SURVEY_STATE_DELETED` is a server-only tombstone on `SurveyOverview.state`, while clients move surveys to Trash via `SurveyDef.trash_time`).
