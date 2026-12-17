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

# Web Console Features

The pages of the Open Foris Collect One web console ([`shared/web`](../../../shared/web/),
hosted by [`webApp`](../../../webApp/)). Paths in this document are relative to
`org/openforis/collectone/web/` in the common source sets of the web modules (the
shell in `shared/web` and the feature modules under it, such as
`shared/web/surveyeditor`; see [modules.md](modules.md#web-console-modules)) for
web-only code and to `org/openforis/collectone/app/` in the common source sets of `shared/app`
(map, data collection), `shared/app/domain` (domain), and `shared/app/data` (data
and clients) for code both apps share.

## Navigation and URLs

Every page has its own URL, so a link to it can be shared, the browser's Back and
Forward buttons move between pages, and reloading keeps the page:

| Path | Page |
| --- | --- |
| `/surveys` (or `/`) | Web Surveys page |
| `/surveys/<id>/dashboard` (or `/surveys/<id>`) | Web Dashboard of survey `<id>` |
| `/surveys/<id>/editor[/purposes \| /imagery-sources \| /sharing \| /forms/<key> \| /datasets/<key>]` | Survey editor, on a section |
| `/surveys/new[/<step>]`, `/organizations/<id>/surveys/new[/<step>]` | Survey Creation Wizard |
| `/organizations` | Organizations directory |
| `/organizations/<id>[/<tab>]` | Organization page, on a tab |
| `/impact[/<organizationId>]` | Impact page, focused on an organization |
| `/admin[/<tab>]` | Admin panel |

Tabs, wizard steps, and editor sections are URL segments named after them
(`/organizations/<id>/imagery-sources`, `/surveys/new/survey-area`); a page's
default part has none. Switching tabs, steps, or sections updates the URL in
place; opening another page adds a browser history entry.

-   **Routes**: Each page is a `@Serializable` route (`navigation/WebRoute.kt`) and a
    destination of the type-safe Compose Multiplatform `NavHost` in
    `WebConsoleNavHost.kt`. `navigation/WebUrls.kt` maps routes to paths and back,
    and `navigation/RouteSegments.kt` names tabs, steps, and sections.
-   **Moving between pages**: Pages ask `WebPageNavigation` (`open`, `returnTo`,
    `update`) for page changes; `WebNavigator` applies them to the back stack.
    ViewModel outcomes (opening an organization, publishing or closing the Survey
    editor, finishing or canceling the wizard) become page changes in
    `navigation/NavigationRequest.kt`.
-   **Browser history**: `BrowserHistoryBinding` writes each page's URL and stores
    the whole back stack with its history entry, so Back, Forward, and reloading
    restore it. `webApp` binds it to the browser window (`WindowBrowserHistory`);
    tests use `MemoryBrowserHistory`.
-   **Access**: `navigation/WebRouteGuard.kt` decides whether the signed-in user
    can see a page. A link to a survey, organization, or page that doesn't exist,
    or to the admin panel for someone who isn't a platform administrator, opens
    the surveys list with a notice; an unlisted organization's page opens the
    organizations list for non-members, and the Survey editor of a survey the
    user can't manage opens its dashboard. Missing data only counts as missing
    once the initial sync finished.
-   **Invitations and earlier links**: Invitation emails link to
    `/#join/<surveyId>/<token>` and `/#org-join/<organizationId>/<token>`; the URL
    keeps the invitation until the user signs in and it's accepted, then the survey
    dashboard or organization page opens. Hashes of earlier console versions
    (`/#organizations`, `/#impact/<id>`, ...) still open their pages; their survey
    pages named no survey, so they open the surveys list.
-   **Hosting**: Firebase Hosting (`webApp/firebase.json`) and the dev server serve
    `index.html` for every page path, and its `<base href="/">` resolves the
    bundle's relative URLs against the site root.
-   **Header menu & in-app feedback**: `WebAppHeader` (`ui/header/WebAppHeader.kt`)
    places global navigation and tools inside its top-right **`⋮` overflow menu**
    (`WebHeaderOverflowMenu`): page-specific actions (such as **Manage survey**
    on the Web Dashboard), **Manage organizations**, **Admin panel** (platform
    administrators only), **Send feedback**, and **About** (whose dialog links to
    Live Metrics at `/impact`). The user avatar card holds only account info and
    **Sign out**. `WebFeedbackHost` (`ui/common/WebFeedbackHost.kt`) wraps the
    console and opens `WebFeedbackDialog` (`ui/common/WebFeedbackDialog.kt`) from
    either **Send feedback** in the overflow menu or an **extra-long press**
    anywhere on a console page, attaching a pre-dialog screenshot, the innermost
    static UI element ID, and platform/version metadata.

## Web Surveys Page (`/surveys`)

The web console's landing page (`/surveys`). Web pages are gated behind a simple
**Sign in with Google** card while the user is signed out, and then behind the
**Terms of Service** card (`WebTermsOfServicePage`) until the signed-in user
accepts them; the page's URL stays, so it opens once they sign in and accept.

-   **Terms after every sign-in**: the console asks for the terms after every
    sign-in, including signing in again after signing out, and as another
    account. **Decline** signs the user out and returns to the sign-in card.
    The acceptance lasts until signing out: it's kept in the browser's
    `localStorage` (`webConsoleSignedInSessionStore`), so reloading the page
    while Firebase keeps the session doesn't ask again. Invitation links are
    redeemed only after the terms are accepted. Asking only on a user's first
    sign-in (keeping the acceptance per user on the server) is a follow-up.

-   **Survey cards**: Every survey the signed-in user can open, grouped into a
    section per **Organization** (with its logo and the user's role: *You
    manage* or *Member*) followed by **Personal surveys**. Each card shows the
    map thumbnail, title, location, description, an access chip (*Owner*,
    *Organization manager*, *Organization member*, or *Shared with you*), and
    the feature count. Clicking a card opens it in the Web dashboard.
-   **Search and filters**: Free-text search over title, description,
    location, and organization name, plus filter chips for **All**, **My
    surveys**, and one chip per organization the user belongs to.
-   **Closed surveys**: Closed and archived surveys carry a *Closed* /
    *Archived* label; closed surveys sort last in each section, directly before
    the **Create survey** card. When one's outcome question is due again, people who
    manage it (its owner and its organization's Managers) see a gentle
    **Was this data used?** badge on its card, which opens the **What happened
    with this data?** card as a dialog (Save or Skip). The rule is
    `SurveyOutcomePrompt.isDue` (`domain/model/SurveyOutcomePrompt.kt`): the
    survey is closed or archived, its outcome is missing or *Not yet*, and 90
    days have passed since it was closed or since the last *Not yet* answer,
    whichever is later (so answering *Not yet* again restarts the wait;
    Skip changes nothing). Any other answer hides the badge for good. The
    badge is driven by `SurveyOutcomePromptViewModel` (`ui/surveys/`) with an
    injectable clock. The seeded **Household Panel Survey (Past Individuals)**
    was closed on 2026-05-29 without an answer, so its card shows the badge.
-   **Create survey**: Clicking any **Create survey** card (at the end of each
    member organization section and Personal surveys) or the empty-state
    **Create survey** button navigates to `CreateSurveyRoute` (`/surveys/new` or
    `/organizations/<id>/surveys/new`) and opens the 6-step **Survey Creation
    Wizard** (see [Survey Creation Wizard](#survey-creation-wizard-surveysnew)).
    `CreateSurveyDialog` (`ui/surveys/CreateSurveyDialog.kt`, backed by
    `CreateSurveyUseCase`) remains only as a fallback when
    `onOpenCreateSurveyWizard` is not supplied.
-   The Web dashboard and Survey editor redirect here when there is no survey
    to open, and **Sign out** from any web page returns here.

## Survey Creation Wizard (`/surveys/new`)

Opened from **Create survey** on the Web Surveys page (or deep-linked at
`/surveys/new[/<step>]` or `/organizations/<id>/surveys/new[/<step>]`). Built in
`:shared:web:wizard` (`CreateSurveyWizardPage.kt`), driven by
`CreateSurveyWizardViewModel` and its five step ViewModels
(`WizardSessionViewModel`, `WizardOverviewViewModel`, `WizardPurposeViewModel`,
`WizardMapFeaturesViewModel`, and `WizardSharingViewModel`) over the session's
shared `SurveyDraftEditingRepository`. `CreateSurveyWizardUiState` groups screen
state into `progress` plus one immutable sub-state per step (`overview`,
`purpose`, `area`, `mapFeatures`, `formQuestions`, and `sharing`). If an
unfinished wizard draft exists, the wizard prompts to continue editing or
discard it (`isPromptingUnsavedDraft`).

1.  **Overview** (`/surveys/new`): Title, description, organization (any
    organization the user belongs to, or personal), and start method: **From
    scratch**, **Copy existing survey**, or **Import XForms** / Collect Earth
    `.cep` project.
2.  **Mode & purpose** (`/surveys/new/mode-and-purpose`): Collection mode (Field survey vs.
    desk / interpretation modes), Purpose Packs from the organization and global
    libraries, starter templates (asking before replacing already-edited Forms),
    and optional program chips (such as **EU Deforestation Regulation (EUDR)**).
3.  **Survey area** (`/surveys/new/survey-area`): Search, draw, or upload the survey area
    boundary; optional and skippable when the chosen collection mode does not
    require a survey area.
4.  **Map features** (`/surveys/new/map-features`): Freeform field creation, importing a Map
    layer, or probabilistic sample plot generation—including the EUDR > 4 ha
    polygon guardrail and optional plot field-validation review setup.
5.  **Form questions** (`/surveys/new/form-questions`): Embedded Form editor with variant
    compatibility checks (mobile, web, and Open in Google Earth) and live impact
    & export readiness feedback.
6.  **Sharing** (`/surveys/new/sharing`): General access permissions, collector consent,
    CARE conformity analysis and automatic defaults, and live impact & export
    readiness summary. Finishing opens either the Web Dashboard or the full
    **Survey editor**.

## Organizations Pages (`/organizations`, `/organizations/<id>`)

Open from **Manage organizations** in the top-right header **`⋮`** overflow menu
(`WebHeaderOverflowMenu`), or deep-link to `/organizations`. Organizations
are the Open Foris Collect One counterpart of Collect Earth Online institutions: a survey
can optionally belong to one, and the organization's **Managers** inherit
Survey organizer access to all of its surveys while **Members** can create
surveys in it and find them in their list.

-   **Organizations list**: *Your organizations* (Managers first, with member,
    survey, and pending-request counts) and *Other organizations* (listed ones
    you can **Request to join**; unlisted organizations are invite-only), with
    search and a **Create organization** dialog (name, description, optional
    **Type** and **Country**, directory listing; the creator becomes its first
    Manager, subject to the platform's organization creation policy).
-   **Organization page**: Laid out like the survey editor, with a resizable
    left panel (`OrganizationNavigation.kt`) that switches between
    **Organization details**, **Surveys** (cards like the Surveys page; surveys
    are created from the Surveys page), **Members**, **Imagery sources**,
    **Purposes**, **Templates**, **Dictionary**, and—for Managers, under
    *Governance*—**Cost controls**. Impact numbers live on the standalone
    `/impact` page rather than a tab here. Each pane opens with a heading that
    explains what it is for, and the header labels the page as an *Organization*.
    -   **Organization details**: Logo upload, name, description, website, type,
        country, and directory listing. **Type** is an exposed dropdown
        (government agency, cooperative, Indigenous Peoples or local community
        organization, NGO, company, research institution, other, or *Not
        specified*); **Country** is a searchable dropdown over the ISO 3166-1
        alpha-2 list (`domain/model/Countries.kt`) that filters by name or code
        and shows plain text like *Kenya (KE)*. Managers edit them in place with
        **Save** / **Discard** and can **Delete organization** (its surveys
        become personal surveys of their owners; no data is deleted); everyone
        else sees them read-only. Two impact cards appear here:
        `PublishedNumbersCard` explains the anonymous totals published for the
        organization and links straight to `/impact/<id>`, and
        `PlatformNumbersCard` has the **Keep our data out of platform totals**
        switch (`Organization.exclude_from_platform_aggregates`, off by default):
        Managers flip it, everyone else sees it disabled, and the organization's
        own Impact numbers are unaffected (the sample Open Foris Community has it
        on).
    -   **Members**: Managers see *Requests to join* (**Approve** / **Decline**),
        can invite people by email as Member or Manager (each invite gets an
        invite link row via `PendingInviteLinkRow` with **Copy link** and **New
        link**), change roles, and remove people. Anyone can **Leave
        organization**. The last Manager can't be demoted, removed, or leave;
        the page says why.
    -   **Imagery sources**: Configure organization-level XYZ and Earth Engine
        imagery overlays (`OrganizationImageryViewModel`,
        `ManageImagerySourcesUseCase`).
    -   **Dictionary**: A search field (accent- and case-insensitive; labels,
        keywords, and list values in every language, with typo tolerance) over
        the organization's concepts, then the global concepts. Managers **Add
        concept** and edit or delete their organization's concepts in a dialog
        (name, English label and description, data type, unit, list values,
        aggregation, privacy, goals, pillar, and Draft / Stable / Deprecated
        status). Only drafts can be deleted, list values can't be removed, and
        a stable concept's type, unit, or aggregation can't change. Global
        concepts open read-only.
    -   **Templates** and **Purposes**: The organization's Form templates and
        Purpose Packs (Managers can rename, edit templates in the shared Form
        editor in portable template mode, or delete them; templates are created
        with the Form editor's **Save as template**), then the global ones, which
        Managers can **Hide** from the organization's pickers. A global purpose
        whose templates are all hidden is hidden too.
    -   **Cost controls** (Managers only, under *Governance*): Configure the
        organization's quota tier and survey/collector limits
        (`cost/CostControlsPane.kt`).
    -   **Synthetic `"All users"` organization**: Rendered as the platform
        [Admin Panel](#admin-panel-admin) at `/admin` rather than a regular
        organization page.

Code lives in `ui/organization/` (`OrganizationsPage.kt`, `OrganizationPage.kt`,
the `directory` subpackage for the directory's cards and its create dialog, `details` for the
Details tab, `library` for the library tabs, `cost` for the cost tabs,
`feedback` for the Admin panel's `FeedbackReviewPane.kt`, `FeedbackReportCard.kt`,
and `GitHubFeedbackIssueUrl.kt`, `MobileClientVersionPane.kt` for mobile version
policy, `OrganizationImagerySourcesPane.kt` for the imagery tab,
`OrganizationProfileFields.kt` for the Type and Country pickers, and
`OrganizationTab.kt` for the page's tabs). Both pages are stateless `(uiState, actions)` screens
driven by `OrganizationViewModel` (`ui/organization/`: the directory, and the
organization page's details and surveys) and `OrganizationMembersViewModel` (members, roles, and invitations); the page's Imagery tab is driven by
`OrganizationImageryViewModel` and its library tabs by
`OrganizationLibraryViewModel`, which follows the open organization through
`OpenOrganizationRepository`. The directory, relation,
and member-grouping rules live in `domain/model/OrganizationDirectory.kt`.

The library model (`domain/model/library/`: concepts, Form templates,
Purpose Packs, export profiles, library settings, and ID rules) is stored per
organization through `LibraryRepository` (`data/repository/LibraryRepositoryImpl.kt`
on the `LocalStore`). `ResolveLibraryUseCase` combines a survey's organization
library with the global one, `SearchConceptsUseCase` searches it, and
`ManageLibraryUseCase` validates and applies edits. The global library is
seeded from
`shared/app/testing/src/commonMain/kotlin/org/openforis/collectone/app/data/seed/GlobalLibrarySeedData.kt`,
a Kotlin copy of the canonical `shared/assets/library/<vocabulary>.textproto`
files; `GlobalLibrarySeedTest` (`shared/app/data` `jvmTest`) fails when they
differ, and running `./gradlew :shared:app:data:jvmTest -PregenerateLibrarySeed`
from the repository root rewrites the files from the Kotlin copy.

## Admin Panel (`/admin`)

Open from **Admin panel** in the header **`⋮`** overflow menu (shown only to
platform administrators, enforced by `WebRouteGuard`), or deep-link to
`/admin[/<tab>]`. Backed by `OrganizationPage` over the synthetic `"All users"`
organization (`Organization.ALL_USERS_ID`, `isSynthetic = true`; never listed in
the directory, and invites are for platform administrators only).

-   **Platform admins** (`MEMBERS`, default tab): Manage platform administrator
    memberships and invitations.
-   **Imagery sources**: Manage the global imagery catalog available to all
    surveys.
-   **Global library** (**Purposes**, **Templates**, **Dictionary**): Edit global
    Purpose Packs, Form templates (using the shared Form editor), and standard
    concepts.
-   **Cost controls** (`cost/CostControlsPane.kt`): Platform-wide quota tier,
    survey and collector limits, and **Organization creation policy**
    (`OrganizationCreationPolicy`: Anyone, Sponsored members, Admins only).
-   **Cost tracking** (`cost/CostTrackingPane.kt`): Platform cost and usage
    reports and quota violation tracking.
-   **Mobile app** (`MobileClientVersionPane.kt`): View and update the server's
    `MobileClientVersionPolicy` (`latestVersion`, `minRequiredVersion`, and
    `updateUrl`) via `ClientVersionRepository`.
-   **User feedback** (`feedback/FeedbackReviewPane.kt`,
    `FeedbackReportCard.kt`, `GitHubFeedbackIssueUrl.kt`): List submitted
    in-app feedback reports via `FeedbackRepository`, filter by date range (All,
    Last 7 days, Last 30 days, or Custom) and triage status (Pending, Accepted,
    Rejected), record admin notes and priority (P0–P2) on accepted items, and
    open sanitized, pre-filled GitHub issues (`buildGitHubFeedbackIssueUrl`).

## Impact Views

Standalone console page at **`/impact[/<organizationId>]`**
(`ImpactDashboardPage`, in `:shared:web:impact`), open to all signed-in users
(reached via **About** → Live Metrics in the header **`⋮`** menu, from
`PublishedNumbersCard` on an Organization's Details tab, or directly by URL).
Neither the Web Dashboard nor the Organization page has an inline Impact tab.

What survey data adds up to is computed in the browser by the shared impact
aggregation job (`shared/core` `org.openforis.collectone.core.impact`, see
`docs/technical/backend/impact-aggregation.md`), so the web console and the
backend agree. `ComputeImpactUseCase` (`domain/usecase/`) maps every survey's
map features, editor draft (layer columns and form questions linked to
concepts), purposes, outcome, impact events, libraries, and organizations onto
the job's inputs, and describes the rows in plain language (`ImpactSummary`,
`domain/model/ImpactSummaryModels.kt`). `ImpactViewModel` recomputes 300 ms
after the data stops changing, so exporting, creating a receipt, closing a
survey, linking a column, or opting out updates the numbers right away.

-   **Resizable left panel & views**:
    -   **Overview** (`ImpactOverviewPane`): Summary across the organizations
        the user follows.
    -   **All of Collect One**: Platform-wide published anonymous totals for
        every signed-in user (platform administrators see the full view).
    -   **Organizations you follow** (plus **More organizations**, opening
        `ChooseOrganizationsDialog` to pick which organizations appear in the
        sidebar): Organization members see full numbers with a toggle to preview
        the published view and a link back to the organization page; non-members
        see published anonymous totals. Organization views support **Survey**
        and **Country** filters and **Download PDF summary**.
-   **Cards**: Unique hectares mapped and plots (plots that share a GeoID count
    once, with the duplicates called out), producers registered (distinct
    producer IDs or names), then one section per goal in plain language (e.g.
    *Deforestation-free supply chains*) with a card per linked global concept:
    counts by code with bars (e.g. commodity), shares (e.g. 67% deforestation
    free), sums, and averages. **Your indicators** lists the organization's own
    concepts; the platform view shows them only under
    **Organization-suggested indicators** (by suggested goal and organization),
    never in the main totals, and leaves out sensitive concepts and opted-out
    organizations.
-   **How the data was used**: Downloads, receipts created and shared (plus
    partner pushes and DOIs when there are any), answers to *What happened with
    this data?* ("Not yet" apart from closed surveys nobody answered), and how
    directly the data contributed (1–5, with a one-line explanation; a
    distribution for organizations and the platform, where only surveys with a
    global purpose count).
-   **Platform view extras**: Countries (fewer than 10 map features shows as
    *Fewer than 10*), how many map areas are kept private (S2 cells below 10 map
    features from 2 organizations), and how many organizations opted out.
-   **Diagnostics and empty states**: A discreet *N linked fields couldn't be
    counted · Why?* line explains skipped links and values that aren't numbers
    or use an unsupported unit; empty states say how to get numbers (collect
    data, pick a purpose, link fields to standard fields).
-   **PDF summary**: **Download PDF summary** saves the same numbers as a PDF
    (`client/pdf/ImpactPdfReports.kt`, using the PDF writer of
    [PDF Reports](../../../shared/app/README.md#pdf-reports)), including the organization filter.
-   **Sample data**: The Kenya coffee parcels link *Commodity*,
    *Deforestation-free*, and the owner to global concepts and *Shade trees*
    (suggests *Ecosystem restoration*) and *Cherry delivered (kg)* to Kenya
    Forest Service concepts (one parcel's *Not weighed* shows a diagnostic). The
    Mekong survey maps the same five plots, so the platform view counts them
    once, and the Open Foris Community is opted out.

The sample map shapes are illustrative, so features pass their recorded
area and a representative point instead of their drawn outline.

## Web Dashboard Page (`/surveys/<id>/dashboard`)

Open a survey from the **Surveys** page, or deep-link to `/surveys/<id>/dashboard`.

-   **Top toolbar** (`ui/header/WebTopToolbar.kt`): Displays Collect One
    branding, the active survey title as a **survey switcher** dropdown (other
    surveys grouped by organization, plus **All surveys…**) with its
    organization, location, and read-only `SurveyStatusBadge` pill, and the
    right-hand controls. For users who can manage the survey, **Manage survey**
    (which opens the **Survey editor**) lives inside the top-right **`⋮`**
    overflow menu alongside **Manage organizations**, **Admin panel**, **Send
    feedback**, and **About**.
-   **Left panel**: The searchable list of map features and places. Each map
    feature is a single line: a geometry icon (point, line, polygon, or none
    for data table records), its label, and its marker circle (filled
    with the `marker-color`, holding the `marker-symbol`). Hover a row to see its status text. A small
    chevron tab centered on the panel's right edge collapses it; when collapsed,
    the same tab at the map's left edge expands it. Drag the panel's right
    separator (8 dp, with a drag handle beside the tab) to resize it (240–560 dp,
    300 dp by default).
-   **Map**: The live survey map fills the main area. Selecting a map feature
    (in the list, on the map, or in a table) fits the whole feature into the
    uncovered part of the map (points stop at about 16z); records
    without geometry don't move the map. Click empty map to clear the
    selection. A `BasemapPreviewCard` sits in the upper-left corner and opens
    the `LayersControlDialog` modal (basemap type, organization/survey imagery
    overlays, and map layer visibility); the scale bar stays in the lower-left.
-   **Details card**: The selected feature's details float in the upper-right
    corner (`WebEntityDetailsCard`) in two tabs. **Data** shows a compact
    status chip (`marker-symbol` and status text on the `marker-color`), the
    feature's **Collect data** buttons (one per form linked to its dataset,
    disabled once completed), then its properties arranged vertically, with
    references to other records shown as links and media properties rendered
    inline via `MediaFieldPreview` and `SubmissionMediaLoader`. **Show in table**
    opens the bottom table on the feature's row (and docks the right-hand card
    into a compact top-right pill), and **Analyze imagery** (for points and
    polygons) opens a dedicated **Time series & imagery** bottom sheet
    (`DashboardTimeSeriesSheet`) alongside the right-hand panel. **History**
    lists its submissions grouped by form; opening one
    (`SubmissionFullDetailsCard`) shows it in the tab in a document-style view
    with media previews (upright EXIF-oriented photo thumbnails with a lightbox,
    video thumbnails and playback, and audio playback cards via
    `MediaFieldPreview`). Opening the bottom data table docks the right-hand
    panel (details card or open form) into its top-right pill, and expanding
    the right-hand panel docks the bottom data table, so only one of the two
    is visible at a time. The docked data table bar, the time series bottom
    sheet, the pinned-scene banner, and the other map overlays stay left of
    the card and follow its edge as it opens and closes, so the card (or an
    open form) can run the map's full height.
-   **Data collection on web** (`ui/datacollection/WebDataCollectionCard.kt`): The mobile entry
    points are adapted to the web paradigm. **Collect data**
    (`WebCollectDataMenuButton`, the counterpart of the mobile `+` FAB) floats
    at the bottom-center of the map (above the bottom sheet) and lists the
    survey's forms; a feature's card has the same **Collect data** buttons as
    the mobile sheet.
    Either opens the form in the right-hand panel, in place of the details
    card, using the compact layout (`shared/ui` `CompactFormRunner`): every
    question is a collapsible card stacked vertically, with an icon at the left
    showing whether it is answered (✓), skipped (⊘), pending (○), or needs
    attention (!). The cards render at the compact density
    (`FormDensity.COMPACT`), which keeps the mobile widgets as they are except
    that numeric questions and range sliders have no stepper buttons and text
    fields are slightly shorter. All cards start expanded; a card collapses on its own once
    its question is answered (once focus leaves it, for typed answers) or
    skipped, and can be re-opened at any time. Optional questions have a
    **Skip** action, the header shows `n of m answered` with **Expand all** /
    **Collapse all**, and **Submit** in the footer runs the same validation and
    submission flow as mobile; the mobile wizard's "Review & Submit" step is
    not shown as a card and is not counted in the progress. A form opened from
    the toolbar that needs a target feature first shows a picker: click a
    matching feature on the map, in the left-hand list, or in the picker's own
    searchable list; the questions then appear and the target step is left out
    of the stack. There is no field GPS in a browser, so every geometry question
    (`geopoint`, `geotrace`, `geoshape`, "GPS only" or not) is answered by
    drawing on the main map (`shared/web`'s `ui/datacollection/WebMapDrawingHost.kt`
    and `WebDataCollectionMapController.kt`): **Draw on map**
    in the question's card routes map clicks to it
    (`WebDataCollectionMapController.drawingHost`, the `CompactMapDrawingHost`), the
    card shows the instruction and the progress with **Done**, **Undo**, and
    **Cancel** (which puts back what the question held before), the map shows a
    crosshair cursor, and the in-progress vertices, line, or polygon are drawn above
    the map features in the draft style (`SurveyMapContent.draftGeometry`).
    One click places a point; lines and polygons collect vertices until
    **Done**. **Submit** is held back while a drawing is unfinished (an open
    polygon, or too few vertices): nothing is submitted or discarded, drawing
    goes on, and the question's card scrolls into view with a message asking to
    finish or cancel the drawing (`unfinishedMapDrawing` in `shared/ui`); a
    finished drawing is submitted as if **Done** had been clicked. While drawing, clicks on features add vertices instead of
    selecting them. Every geometry answer the open form already holds stays on
    the map in a settled "in-flow" style (`WebDataCollectionMapController.formGeometries`:
    same amber hue as the draft but solid outlines, light fill, white vertex
    discs, and a chip with the question title); clicking one of them, or its
    chip, scrolls the panel to that question and highlights its card for a
    moment (`WebFormMapActions.focusFormQuestion` → the runner's
    `focusRequest`). Each geometry card also has a **Zoom to fit** button (any
    kind: point, line, or polygon) that centres that question's geometry in the
    visible part of the map, clear of the form panel and the table
    (`WebFormMapUiState.framingRequest`).
-   **Media capture on web** (`ui/common/MediaCapture.kt`,
    `shared/app/ui-common/src/wasmJsMain/resources/media-capture-bridge.js`): Photo, video, and
    audio questions use the shared `MediaCaptureWidget` with
    `PlatformMediaCaptureHandler`, which honours the organizer's per-question
    source mode (**Capture only** vs **Capture or upload**, the ODK `new`
    appearance). A **capture** request is served by, in order: the native
    camera / recorder app via HTML Media Capture (`<input type="file" capture>`)
    on mobile browsers (`prefersFileInputCapture()`: coarse pointer
    or Android / iOS user agent); otherwise an in-page live capture overlay
    (`openLive()`: `getUserMedia` + `MediaRecorder`) on desktop browsers, with
    a live camera preview, **Capture** / **Start recording** → **Stop**,
    **Switch camera** when several cameras exist, an audio level meter and
    elapsed time for recordings, and a **Use** / **Retake** confirm step
    (photos are JPEG, downscaled to `orx:max-pixels`; clips are `webm`, or
    whatever `MediaRecorder.isTypeSupported` allows); otherwise the request
    fails with "This browser can't capture a photo directly." A capture
    request is never degraded to a file picker, so **Capture only** holds on
    desktop browsers where the `capture` attribute is ignored. The plain file
    picker (`open()` without `capture`) is used only for **Choose from device**
    on questions that allow uploads. `chooseCapturePath` is the pure decision
    function. The Android and iOS apps use the same handler over their native
    bridges (system camera, in-app audio recorder, system pickers; see
    `androidApp/README.md` and `iosApp/README.md`). Only the JVM (tests,
    previews) and a page without the bridge script fall back to the shared
    `SimulatedMediaCaptureHandler`; the apps never attach simulated media.
-   **Data tables**: A collapsible panel docks to the bottom of the map with
    the same gutter on either side, clear of the left panel's collapse tab, with
    one tab per entity dataset (map layers and data tables) and the selected
    record highlighted. The first column is a compact status chip. It never
    opens on its own: expand it with its arrow button, a tab, or the card's
    **Show in table** button; expanding it docks the right-hand panel into a
    top-right pill so the table gets the full map width, and expanding the
    right-hand panel (or selecting a record, layer, or form) docks the table.
    Click a row to select that record. Submissions are never shown in tables,
    since their data can be hierarchical. **Time series & imagery** lives in its
    own dedicated bottom sheet rather than a tab of this table, and appears only
    when triggered from a map feature's details card.
-   **Export & Open in Google Earth** (download button in the table header,
    `ui/dashboard/DashboardExportMenu.kt`):
    -   **All layers** (for geospatial surveys): **Download survey KML** and—when
        the survey is link-shared or public—**Open in Google Earth** (also
        offered in the dashboard side panel when eligible).
    -   **Selected layer**: **Download CSV**, plus **Download GeoJSON** and
        **Download KML** for Map layers, and the export profiles enabled by the
        survey's purposes (their Purpose Packs' `exportProfileIds`), such as
        **EUDR GeoJSON** for surveys with the EUDR due diligence purpose
        (`ExportSurveyDataUseCase`). When lazy-loaded entity properties are
        enabled, exports run asynchronously through `EntityTableRepository`.
    A profile's output fields are found
    through concept links: a property that inherited the field's concept, or
    the property a linked question saves to; geometry concepts use the feature
    geometry. EUDR GeoJSON writes WGS84 coordinates with 6 decimal places,
    boundaries as polygons and point plots as points, and select answers as
    their standard codes. When fields aren't linked, a dialog lists them (and
    point plots over 4 ha) before **Export anyway**; an unlinked area falls
    back to each plot's mapped area. The seeded Kenya coffee survey links its
    parcels' owner to **Producer name**, so its EUDR export shows the warning
    for **Commodity** and **Country**. Every download records an `IMPACT_EVENT_TYPE_EXPORT`
    impact event (profile ID when used, feature count, and area, counting
    plots that share a GeoID once; see
    `docs/technical/model/data/04-impact-events.md`).

Code lives in `ui/dashboard`: `WebDashboardPage.kt` is the entry point, `DashboardMapArea.kt` lays out
the map and its floating cards, and the `datatable` subpackage holds the data tables panel.

## Survey Editor Page (`/surveys/<id>/editor`)

Open the survey editor from **Manage survey** in the web dashboard header's
**`⋮`** overflow menu, or deep-link directly to `/surveys/<id>/editor`
(`/surveys/<id>/editor/purposes`, `/surveys/<id>/editor/imagery-sources`,
`/surveys/<id>/editor/sharing`, `/surveys/<id>/editor/forms/<key>`, or
`/surveys/<id>/editor/datasets/<key>`). `SurveyEditorTopBar` has no back arrow in
the header's navigation icon slot; leave the editor via **Close**, **Discard**,
**Save changes** / **Republish**, or the Collect One logo. Reopening a survey
with a saved working copy prompts **Continue editing** or **Discard**
(`isPromptingWorkingCopy`). The left-hand navigation (`SurveyNavigation.kt`)
lists:

-   **Survey details**: Title, description, survey ID, organization, languages,
    survey area, read-only **Activity** list of impact events, **Delete survey**
    (moves the survey to Trash and emits `SurveyEditorEvent.Deleted`), and
    summary cards that link to each section.
    -   **Organization** moves the survey into one of the organizations the
        signed-in user belongs to, or keeps it personal. The owner stays the
        owner; Managers of the organization inherit Survey organizer access.
        Clearing the organization while general access is "Anyone in the
        organization" falls back to Restricted and says so.
-   **Purposes** (`/surveys/<id>/editor/purposes`): Edits the survey's Purpose Packs and programs
    with the same cards and chips as the Survey Creation Wizard. Changing them
    doesn't add or remove Forms; their templates' standard fields rank first in
    the Form editor's label suggestions (`FormLibraryContext.purposeConceptIds`).
-   **Imagery sources** (`/surveys/<id>/editor/imagery-sources`): Selects and manages the imagery
    overlays available to collectors on this survey's map.
-   **Sharing** (`/surveys/<id>/editor/sharing`,
    `sharing/SurveySharingPane.kt`,
    `sharing/SurveyAccessPermissions.kt`, `sharing/SurveyShareLinkCard.kt`):
    -   **CARE conformity**: `CareConformityCard` (with a sticky
        `CareStickyChip` that stays visible while scrolling) scores the survey's
        sharing settings against CARE principles and offers one-click **Apply
        CARE defaults**.
    -   **General access sliders**: `GeneralAccessPermissionSliders` provides
        Google Groups-style stepped sliders for **Who can view data** and **Who
        can collect data** across *Contributors & organizers*, *Invited people*,
        *Anyone in the organization* (shown only when the survey belongs to an
        organization; an organization-only policy without one is flagged as a
        publish-blocking issue), and *Anyone*. These mirror `acl.proto`.
    -   **Discovery, share link, and QR code**: When open to *Anyone*, a **Who
        can find this survey** selector switches between *Public* and *Unlisted*
        (anyone with the link), and `SurveyShareLinkAndQrCard` displays the
        share link (`<origin>/surveys/<id>`), **Copy link**, and a **Show QR
        code** dialog. On phones, `survey-link-redirect.js` redirects
        `/surveys/<id>` to `open-survey.html`, which hands off to
        `collectone://surveys/<id>` in the native mobile app or falls back to
        install / mobile web.
    -   **Collector consent**: `CollectorConsentCard` toggles informed consent
        and edits the custom consent text shown to collectors before collecting
        data.
    -   **People & invitations**: Invite people by email with a role (Viewer,
        Data collector, Survey organizer), change or remove roles, and view the
        read-only **Organization managers** card for organization surveys. Who
        may open the editor is resolved by `domain/model/editor/SurveyAccess.kt`
        (owner → accepted access list → organization Manager → organization
        member under the organization policy → anyone under link/public), and
        the dashboard only shows **Manage survey** to people who can manage the
        active survey. Each pending invite gets a link
        (`<origin>/#join/<surveyId>/<token>`) via `PendingInviteLinkRow` with
        **Copy link** and **New link** actions; until accepted, the person is
        listed by email with an **Invited** badge. The sample data draws
        placeholder portraits (`avatar:<n>`) instead of loading real photo URLs.
-   **Forms**, **Map layers**, **Data tables**: Headings list the survey's
    items. Use **+** to add a new one, and drag items to reorder them within
    their heading (screen readers get **Move up** / **Move down** actions).
    -   **+** next to **Forms** offers **Empty form**, **From template…**, and
        **Import from XML**. **From template…** lists the templates of the
        survey's resolved library (organization first, then global ones not
        hidden) with their source and linked-field counts; choosing one copies
        it into the survey (`SurveyFormTemplates.addTemplate`: new Form ID,
        unique title, its own linked dataset), so later template edits don't
        change it. Each template lists where its submissions go ("Adds to a
        new map layer · Polygons" or "Adds to a new data table").
    -   **+** next to **Map layers** / **Data tables** also offers **From
        template**, listing only the templates whose Form adds map features
        (it captures a geometry) or table rows (it doesn't). Choosing one adds
        the template's Form and opens its new linked dataset.
    -   A dataset linked to a Form (`FormDatasetLinks.newLinkedDataset`) has
        an `id` key, one property per answer, and the Form's kind of
        geometry. A Map layer's primary geometry question becomes each
        feature's geometry, so it gets no property of its own. Features are
        labeled by the first name-like free-text answer, else an identifier
        (`*_id`, `*_code`), else the first single choice or free text, else the
        key (`FormDatasetLinks.labelPropertyFor`).
    -   **Save as template** in the Form editor toolbar (also in its **⋮**
        menu, where it's disabled with the reason for non-Managers and
        personal surveys) saves a copy of the Form, with its standard field
        links and choice codes, to the survey organization's library as a
        Draft template `org.<organizationId>.<name>` (unique; `_2`, `_3`, …
        when taken). "All users" Managers can save to the global library
        instead, which drops links to organization fields. The template then
        appears in the organization's **Templates** tab and in **From
        template…**.
    -   Each **Map layer** opens an entity editor with:
        -   An interactive map with a live Satellite / Terrain basemap (web
            builds). Drag to pan; scroll, double-click, or use **+ / −** to
            zoom; **Fit** frames all features. Click a feature to select it
            (synced with the table). Drag the selected feature's vertices to
            reshape it, drag its ○ midpoint handles to insert a vertex, or drag
            inside it to move it. **Add point / line / polygon** draws a new
            feature by clicking on the map; double-click (or click the first
            polygon vertex) to finish.
        -   An editable feature table, including geometry as `lat, lng; …`.
        -   Style controls for color, stroke, fill, and default visibility.
    -   Each **Data table** opens a spreadsheet-style entity editor.
    -   Both share the dataset settings (ID, key and label properties, adding
        in the field) and property schema editing. They mirror
        `EntityDatasetDef` / `EntityRecord`.

**Survey lifecycle (`SURVEY_STATE_DRAFT`, `SURVEY_STATE_PUBLISHED`, `SURVEY_STATE_CLOSED`, `SURVEY_STATE_ARCHIVED`) and delete**
(`SurveyLifecycleUseCase`, `details/SurveyLifecycleMenu.kt`, mirroring
`SurveyDef.state`): people who can manage the survey click the
**`SurveyStatusBadgeMenu`** pill next to the survey title in the top bar (also
shown in Survey details) to transition between states—publishing a Draft,
switching back to Draft, closing a Published survey, archiving, or reopening
(destructive transitions ask for confirmation and note that unpublished changes
are discarded). The primary header button (`SurveyEditorUiState.saveActionLabel`)
reads **Save changes** for `SURVEY_STATE_DRAFT` surveys and **Republish** for `SURVEY_STATE_PUBLISHED`
surveys. Closed and archived surveys are read-only: a banner explains why with a
**Reopen** button (also in the top bar), edits are ignored, saving/republishing
stays disabled, and the dashboard's **Collect data** button and the mobile `+`
FAB are hidden. **Delete survey** in **Survey details** moves the survey to
Trash and emits `SurveyEditorEvent.Deleted`. Leaving the published state stamps
the survey's closed time, records a `IMPACT_EVENT_TYPE_SURVEY_CLOSED` impact event covering its
map features (counting plots that share a GeoID once), and then shows the inline
**What happened with this data?** card (`ui/surveyoutcome/SurveyOutcomeCard.kt`):
multi-select chips for the outcomes (*Not yet* can't be combined with the
others), an optional "Compared with your previous method, this took…" choice
(less, about the same, or more time and cost), **Save**, and **Skip**. The
survey is closed before the card appears, so closing never waits on it. Saving
stores a `SurveyOutcome` (answer time and the signed-in user) on the survey.
Archiving a closed survey keeps its closed time and doesn't ask again; reopening
clears the closed time but keeps the answer. Survey details ends with a
read-only **Activity** list of the survey's impact events (what happened, date,
map features, area, and export profile).

The editor edits the same survey the rest of the app runs on. The Forms, Map
layers, and map features it shows are **derived** from the survey's runtime data
(`domain/model/editor/derivation/SurveyEditorDerivation.kt`): each `FormPreviewItem` is
imported back from its published XForms XML (`domain/importer/FormImport.kt`), each
`MapLayerItem` becomes a Map layer dataset whose rows are the layer's map
features (row key = map feature ID, with `id` and `label` properties plus the
feature's other properties). Surveys never edited before therefore open with
all their Forms and layers. Saving **projects** the draft back
(`SurveyEditorProjection.kt`): Forms, Map layer styles, and map features are
written to the store in one transaction, keeping each map feature's Submissions
and removing only the rows the editor deleted since the draft was opened. The
saved draft is stored per survey for what the runtime does not hold (sharing
people, survey area, languages, Data tables); when it is reopened its Map layer
rows are refreshed from the current map features so field edits show up too.

The editor's models are pure Kotlin in `shared/app/domain`'s
`domain/model/editor/` (`SurveyEditorDraft.kt`, `SurveyEditorModels.kt`,
`SampleDesignModels.kt`, `SurveyAreaGeometry.kt`,
`derivation/SurveyEditorDerivation.kt`, `SurveyEditorProjection.kt`,
`SurveyAccess.kt`, `FormDatasetLinks.kt`) and `shared/web/domain`'s
`domain/model/editor/` (`SampleGeneration.kt`, `MapLayerImporter.kt`,
`DataTableImporter.kt`), so repositories and the local data store depend only on
the domain. The page is driven by the decomposed `SurveyEditorViewModels` bundle
(`ui/surveyeditor/`: `SurveyEditorViewModel`, `SurveyDetailsViewModel`,
`SurveySharingViewModel`, `SurveyDatasetsViewModel`, and `SurveyFormsViewModel`,
plus `SurveyAreaEditorViewModel`), exposing a `StateFlow` of
`SurveyEditorUiState`—grouped into four immutable sub-states (`survey`,
`context`, `session`, and `sampling`)—and implementing `SurveyEditorActions`;
the Compose screens in `ui/surveyeditor/` (`SurveyEditorPage.kt`, and in its
subpackages `dataset/EntityDatasetEditor.kt`, `sampling/SamplingDesignPanel.kt`,
`area/SurveyAreaEditor.kt` (`SurveyAreaEditorViewModel`), `layermap/InteractiveLayerMap.kt`, and
`layermap/LayerEditorGeometry.kt`) take `(uiState, actions)`
and hold only transient UI state such as dialogs and the selected table row.
`SurveyEditorDestination` (`destinations/SurveyDestinations.kt`) is the thin shell that
collects the view model and renders the shared `WebAppHeader`. Drag-to-reorder for the
navigation and the flow canvas shares `ui/formeditor/canvas/DragReorder.kt`.

The draft being edited lives outside the view models, in the web session's
`SurveyDraftEditingRepository` (`shared/web/domain`, kept in memory by
`InMemorySurveyDraftEditingRepository`; one per session, from
`surveyEditorModule`). It observes the active survey's draft through
`SurveyEditorRepository` and shows it live until the first edit, after which its
editing session holds the working copy (`isDirty`), so edits made elsewhere do
not overwrite in-progress work; it applies every edit as one update, keeps the
datasets' undo history, and autosaves the working copy. The view models read and
change the draft through it. **Save changes** / **Republish** saves the working
copy with `saveDraft(surveyId, draft, previous = opened)` and emits
`SurveyEditorEvent.Published`; **Discard** / **Close** throws it away and emits
`SurveyEditorEvent.Closed`; **Delete survey** emits `SurveyEditorEvent.Deleted`;
the app shell returns to the dashboard (or surveys list on delete).
Switching the active survey resets the session. Sample plot generation runs
through `DraftSamplePlotGenerator` and `GenerateSamplePlotsUseCase` (progress and
per-layer errors are part of `SampleGenerationState`; map features with
Submissions block regenerating, counted from `SurveyRepository`), invites go
through `InviteCollaboratorUseCase`, and place search for the survey area uses
`PlaceRepository` directly. The map inside the Map layer editor and the survey
area **Draw** tab only need `MapFeatureEditor` (add a feature, replace its
vertices), which `SurveyEditorActions` extends and the Draw tab backs with a
scratch `SurveyAreaEditorViewModel.drawEditor`.

The layer editor map and the survey area thumbnail are `AppMap`s from
`shared/map`, like the survey map. Features are drawn as map style layers;
vertex and midpoint handles, labels, and the in-progress drawing are a draw-only
Compose overlay placed with `MapCameraState.project`. Vertex and feature drags
are claimed through a `MapDragHandler`; all other drags pan the map. Click
hit-testing stays in the editor (`hitTestFeature`) so polygons select by
containment and lines and points by a 12 dp tolerance. Without a Mapbox renderer
(JVM desktop) the map module's `PreviewMap` draws a grid instead of imagery.

### Form Editor

Selecting a Form opens the visual Form editor in `ui/formeditor/`
(`FormEditorPage.kt`, which composes `FormEditorToolbar.kt`, the flow canvas in
`canvas/`, the question, section, and Form properties in `properties/`, the
choices editor in `choices/`, `FormPreviewOverlay.kt`, the save-to logic in
`saveto/`, the Web layout in `webpreview/`, and concept linking in `concepts/`); its models
are pure Kotlin in `domain/model/editor/` (`EditorForm.kt`, `EditorQuestion.kt`, `FormIds.kt`), its validation
rules in `domain/validation/rules/` (`ValidationRules.kt`), and its XForms generator in
`domain/exporter/xforms/` (`EditorXFormsGenerator.kt`). The screens take `(uiState: FormEditorUiState, actions: FormEditorActions)` (plus
`FormPreviewUiState`), provided by a decomposed `FormEditorViewModels` bundle
per Form (`FormEditorViewModel`, `FormQuestionsViewModel`,
`FormChoicesViewModel`, `FormConceptLinkViewModel`, `FormSaveToViewModel`, and
`FormPreviewViewModel`) that `SurveyEditorViewModel.formEditor(key)` creates
over the survey draft (and caches until the survey changes). Edits to a Form's
questions are written back into the draft, and the ViewModels keep the Form's
linked Map layer or Data table in step with its questions (`FormDatasetLinks`).
`FormEditorUiState` holds only plain immutable values—selection, active
language, preview target, undo/redo stacks, and XML viewer / Advanced-section
toggles (enforced by `StateOwnershipArchitectureTest.uiStatesHoldNoViewModels`);
the live preview runner is kept separately on
`FormPreviewViewModel.previewController` (`StateFlow<FormRunnerViewModel?>`).
`FormEditorViewModels.standalone(initialForm, datasets)` builds one over a plain
Form for tests, and `FormEditorViewModels.forTemplate(initialForm, library)`
opens a portable library template for an organization's **Templates** tab:

-   **Flow canvas**: Shows a mini preview of every question screen, from
    `Start` to `Review & submit`, grouped inside visual section frames
    (`FlowSectionFrames`) when sections or repeatable groups are used. Arrows
    show each possible transition. Solid arrows mean the next screen is always
    shown, dashed arrows lead to a conditional screen, and arcs show where
    screens get skipped when their display logic is false. The canvas chrome
    shows the potential path count, estimated completion time
    (`estimatedCompletionMinutes`), and a respondent fatigue warning
    (`isFatigueWarning`) when the longest path exceeds 10 questions.
-   **Sections, repeats, and undo/redo**: Authors can group questions into
    regular or repeatable sections (`selectedSectionId`,
    `properties/SectionPropertiesPanel.kt`) with section-level display logic,
    and rewind or replay edits with **Undo** / **Redo** (`undoStack`,
    `redoStack`).
-   **Multilingual editing**: Switch `selectedLanguage` across
    `supportedLanguages` to translate question labels, hints, and choice labels
    per language (`activeLanguage` stays synced with `FormPreviewViewModel`).
-   **Dataset choices, cascading selects, and CSV import**: Select questions
    support `ChoiceSource` (manual choices, a Map layer, or a Data table),
    cascading choice filters driven by earlier answers, and bulk CSV choice
    import (`ImportChoicesDialog`).
-   **Properties panel**: Edits the selected question's type, label, hint,
    name, required flag, choices, and display logic (`relevant`).
-   **Geometry questions**: **Point**, **Line**, and **Polygon** question types
    (`EditorQuestionType.isGeometry`) bind to XForms `geopoint`, `geotrace`,
    and `geoshape`. The first geometry question becomes a new map feature's
    geometry, and its type sets the linked Map layer's point / line / polygon
    kind. Each geometry question has a **Capture** setting
    (`GeometryCapture`): **GPS only** (the default; no body `appearance`, so
    the shared form runner locks the answer to the device's GPS fix or walk)
    or **GPS or draw on map** (`appearance="placement-map"`, letting
    collectors place or draw the geometry on the map as well). The web
    dashboard can only draw on the map, so a Form that is **Available on web**
    with a GPS-only geometry question is invalid: the validator emits a
    per-question error, the question's Capture field and the **Available on
    web** row in Form settings explain it, and the web canvas shows an error
    banner. **Fix all** (`makeGeometryQuestionsWebCompatible`) switches every
    GPS-only question to **GPS or draw on map**. Like other issues, this blocks
    publishing until it's resolved.
-   **Media questions**: **Photo**, **Video**, and **Audio** question types
    (`EditorQuestionType.isMedia`) bind to XForms `binary` and render as an
    `<upload mediatype="image/*" | "video/*" | "audio/*">` control. Each media
    question has a **Media source** setting (`MediaSource`): **Capture or
    upload** (the ODK default; no body `appearance`, so the shared form runner
    offers the camera / microphone and "Choose from device") or **Capture
    only** (`appearance="new"`, so collectors must take a fresh photo, video,
    or recording and can't upload an existing file). Switching between media
    types keeps the setting; switching to any other type resets it.
-   **Add / delete / duplicate / reorder**: Use **Add question**, which inserts
    after the selected screen, plus the actions in the panel. Drag a screen
    card along the canvas to reorder it: other screens slide aside to show
    where it lands, and the canvas scrolls at its edges. The `←` / `→`
    buttons on the selected card also move it one step.
-   **XForms XML**: Shows the generated ODK-compatible XForms and confirms it
    parses with the Collect One form engine.
-   **Mobile / Web toggle**: The toolbar's segmented toggle switches the
    canvas between the mobile flow above and the **Web** layout
    (`webpreview/WebLayoutCanvasPanel.kt`): the Form as collectors see it in the web dashboard's
    right-hand panel, i.e. a read-only stack of the compact question cards at
    the same compact density as the live web form (no numeric steppers,
    slightly shorter text fields), rebuilt from the generated XForms on every
    edit. Geometry questions render
    as the dashboard's "draw on the map" request cards
    (`CompactGeometryInput.MapDrawing`). Clicking a card selects
    that question in the properties panel (the selected card is outlined);
    clicking the empty canvas selects the Form.
-   **Preview flow**: Runs the generated Form in a device frame with the shared
    `MobileFormRunner`, or, with **Web** selected, in a browser-like frame with
    the interactive compact layout in the right-hand panel. The side panel
    lists the current path, which updates as display logic changes.
-   **Form properties**: Click `Start`, `Review & submit`, or empty canvas
    (or **Form settings** in the toolbar) to edit the Form itself.
    **Availability** has two switches, **Available on mobile** and **Available
    on web**, for where collectors can open the Form from that platform's data
    collection entry points; each row's caption spells out the effect
    ("Collectors can open this form in the web dashboard" / "Hidden from
    collectors in the mobile app"). New Forms start mobile-only
    (`FormAvailability.MOBILE` in `domain/model/FormModels.kt`); turn on
    **Available on web** to offer the Form in the web dashboard too. Forms with
    web collection enabled that update an existing Map layer by map selection
    can also toggle **Open in Google Earth** (`canOpenInGoogleEarth`,
    `isGoogleEarthEnabled`), embedding `balloonFormApp` in exported KML
    placemark balloons while disabling and flagging unsupported geometry and
    media question types. Turning both availability switches off is allowed and
    shows a warning.
    When a Form originated from a library template that has newer updates,
    `TemplateUpdateReviewCard` (`templateUpdateDiff`) lets the author review and
    apply the diff; library templates opened from an organization's
    **Templates** tab run in portable mode (`isTemplate`), hiding
    survey-specific submission datasets and template actions. While the Form is
    off for the platform the canvas is previewing, a
    **Not available on …** banner appears above the canvas with an **Enable**
    action, and the preview area is greyed out and non-interactive.
    On the dashboard, the **Collect data** menu and the feature cards' buttons
    only list forms available on web; the mobile `+` FAB sheet and bottom-sheet
    buttons only list forms available on mobile
    (`DataCollectionUiState.webForms` / `mobileForms`). The choice is applied to
    the running survey's forms by form ID from the saved editor draft, like Map
    layer styles. The **Advanced**
    section at the bottom holds the Form's save-to logic
    (`domain/model/editor/FormSaveToModels.kt`, `saveto/FormSaveToEditor.kt`). Advanced sections start
    collapsed (or open when customized or invalid). Expanding or collapsing one
    does the same to all of them for the rest of the session.
-   **Save-to logic**: By default each submission adds a new map feature (if
    the Form has a Point, Line, or Polygon question) or table row to the Form's linked Map
    layer or Data table. Choose **Update existing map feature / table row** to
    pick another Map layer or Data table, how the feature is found (the feature
    the Form was opened from, via `/data/target_entity`, or a question's answer
    matched against a property), and which questions update which properties.
    Switching to updates deletes the Form's linked dataset if it has no
    features yet, otherwise it's kept and unlinked. The generator emits an ODK
    XForms Entities declaration (`entities:entity` with `create="1"` or
    `update="1"`, plus `entities:saveto` binds). Previews and published Forms
    embed the target's features in its secondary instance; the exported XML
    references `jr://file-csv/<dataset>.csv` instead.
-   **Standard fields (concept links)**: Questions can be linked to concepts of
    the survey's dictionary, the resolved library of its organization
    (`FormLibraryContext`, built by `SurveyEditorViewModel` from
    `ResolveLibraryUseCase`; see
    `docs/technical/model/library/01-concepts.md`, "Linking Form Fields").
    When typing in a **Label** pauses (after at least 3 characters), up to 5
    suggestions appear under the field (type-compatible ones first, each with its
    type icon, an organization or vocabulary badge, and description). The list
    never takes focus or links by itself; Esc or clicking elsewhere closes it.
    Choosing one links the question (`ConceptLinking.link`): a question still
    in its default state (`ConceptLinking.isDefaultState`: default name, no
    hint, not required, default choices, no validation or display logic) also
    gets the concept's type, a name from its ID, its code list as choices
    (labels in the survey's default language), a unit hint, and a `≥ 0`
    minimum for numbers. The label is always kept; **Use standard label**
    replaces it. A linked question shows a `<Source> · <Label>` chip (its
    tooltip has the definition, unit, and references) with **Unlink**, and a
    link icon on its canvas card. **Link to standard field…** in the Advanced
    section searches the dictionary explicitly. Managers of the survey's
    organization also get **Add "<label>" to <Org> dictionary**, which saves a
    draft organization concept (`ManageLibraryUseCase`) and links it. Manual
    choices of a linked select question each get a **Standard value**
    dropdown mapping them to code-list values
    (`ChoiceItem.properties["collectone_code"]`, a `collectone_code` column in the
    choice instance). The
    validator's concept warnings (`ConceptLinkValidator`: type mismatch,
    unmatched choices, one concept on several questions, deprecated or
    unknown concepts) show in amber and never block publishing. Deleting a
    linked question asks for confirmation, naming the impact reports it feeds.
    After **Import Form**, `collectone:concept` links to concepts in the
    dictionary stay linked (others are kept as foreign attributes and
    reported), and a "We found N fields that match standard definitions" card
    offers links for unlinked questions, with exact and prefix matches
    pre-checked. On publish, links are stored per survey in
    `SurveyConfig.formConceptLinks` (the client's mirror of
    `SurveyDef.form_concept_links`, keyed by field path `/data/<name>`;
    authoritative) and written into the published XForms as
    `collectone:concept="<id>@<version>"` bind attributes
    (`FieldBinding.foreign_attributes`). Properties that linked questions save
    to inherit their concepts (`SaveToRules.inheritConcepts`,
    `EntityProperty.conceptLink`). Code is in
    `domain/model/editor/FormConceptLinks.kt` and
    `ui/formeditor/concepts/`.
