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

# Collect One Web Console Module

`:shared:web` contains the Collect One web console: its pages
(surveys, organizations, the Impact page with organizations' published numbers,
dashboard, survey editor, form editor, and survey creation wizard), its session
state (`WebAppState`), and its root composable
(`WebConsoleApp()`). It's built on the domain, data, and shared UI in
[`../app/`](../app/), and hosted by [`../../webApp/`](../../webApp/).

The module targets WasmJS, plus JVM for the headless Compose UI tests. It has
no Android target: nothing that builds for Android depends on it.

The pages and their behavior are described in
[`docs/technical/client/web-console.md`](../../docs/technical/client/web-console.md).

## Modules and Packages (`org.openforis.collectone.web`)

The console is split into Gradle modules (see
[`docs/technical/client/modules.md`](../../docs/technical/client/modules.md#web-console-modules)
for the enforced dependency graph and boundary rationale). Packages keep their
names across modules:

| Module | Directory | Packages (`org.openforis.collectone.web.…`) & Contents |
| :--- | :--- | :--- |
| `:shared:web:domain` | [`domain/`](domain/) | `domain.*`: web-only editor models (including `DataTableImporter.kt` and `MapLayerImporter.kt` in `domain.model.editor`), use cases, and `SurveyDraftEditingRepository` / `OpenOrganizationRepository` contracts. Pure Kotlin (no Compose). |
| `:shared:web:resources` | [`resources/`](resources/) | Web console strings in all 9 locales and their generated `Res` accessors (`resources`); no Kotlin code. |
| `:shared:web:ui-common` | [`ui-common/`](ui-common/) | `ui.common` (shared composables and browser bridges), `ui.text` (web domain text mappers, including `ImpactText.resolve`), `ui.surveyoutcome` (survey outcome card). |
| `:shared:web:formeditor` | [`formeditor/`](formeditor/) | `ui.formeditor`: `FormEditorViewModels` (`FormEditorViewModel`, `FormQuestionsViewModel`, `FormChoicesViewModel`, `FormConceptLinkViewModel`, `FormSaveToViewModel`, `FormPreviewViewModel`), `FormEditorUiState`, and Form editor views (instantiated by Survey editor and Organization Templates tab; no Koin module). |
| `:shared:web:surveyeditor` | [`surveyeditor/`](surveyeditor/) | `ui.surveyeditor`: `SurveyEditorViewModels` (`SurveyEditorViewModel`, `SurveyDetailsViewModel`, `SurveyFormsViewModel`, `SurveyDatasetsViewModel`, `SurveySharingViewModel`), `SurveyAreaEditorViewModel`, `SurveyEditorUiState`, and Survey editor views; `data.repository`: `InMemorySurveyDraftEditingRepository`; `di.surveyEditorModule`. |
| `:shared:web:wizard` | [`wizard/`](wizard/) | `ui.wizard`: `CreateSurveyWizardViewModel`, `WizardSessionViewModel`, `WizardOverviewViewModel`, `WizardPurposeViewModel`, `WizardMapFeaturesViewModel`, `WizardSharingViewModel`, `CreateSurveyWizardUiState`, and wizard steps; `data.repository`: `WizardSessionRepository`, `WizardDraftSeeder`; `di.wizardModule`. |
| `:shared:web:surveys` | [`surveys/`](surveys/) | `ui.surveys`: Surveys page, survey cards, create-survey dialog, `SurveyOutcomePromptViewModel`; `di.surveysModule`. |
| `:shared:web:organization` | [`organization/`](organization/) | `ui.organization`: `OrganizationViewModel`, `OrganizationMembersViewModel`, `OrganizationImageryViewModel`, `OrganizationLibraryViewModel`, `OrganizationNoticeText.kt`, and Organizations, Organization, and Admin panel pages (Admin tabs: `MobileClientVersionPane`, `cost` with `CostControlsPane`/`CostTrackingPane`, `feedback` with `FeedbackReviewPane`/`FeedbackReportCard`/`GitHubFeedbackIssueUrl.kt`); `data.repository`: `InMemoryOpenOrganizationRepository`; `di.organizationModule`. |
| `:shared:web:impact` | [`impact/`](impact/) | `ui.impact`: `ImpactViewModel`, `ImpactUiState`, Impact page; `client.pdf`: `ImpactPdfReports`; `di.impactModule`. |
| `:shared:web:timeseries` | [`timeseries/`](timeseries/) | `ui.timeseries`: `TimeSeriesViewModel`, `TimeSeriesUiState`, Time series panel; `client.timeseries`: `PlotImageryRepository`; `di.timeSeriesModule`. |
| `:shared:web` | this directory | Console shell: `WebConsoleApp`, `destinations`, `navigation`, `ui.shell` (`WebAppState`, `WebShellViewModel`, session ViewModels), `ui.common` (`WebFeedbackHost`, `WebFeedbackDialog`), `ui.dashboard`, `ui.header`, `ui.onboarding`, `ui.datacollection`, and `di` (`webModules`, `webViewModelModule`). |
| `:shared:web:testing` | [`testing/`](testing/) | Test fixtures: Survey and Form editor ViewModel builders/fakes (`SurveyEditorTestSupport`, `SurveyLifecycleFixture`). |

`ModuleGraphTest` (in `jvmTest`) pins what each web module builds on.
`LayerDependencyArchitectureTest` checks every web module: no `app.data`
imports, a pure `domain/`, views that reach neither `app.client` nor importers,
each ViewModel and UI state in its feature's package, and no imports of the
mobile app or the workbench.

## Building and Testing

Run these from the repository root (the repository is a single Gradle build).

```bash
# JVM unit and Compose UI tests of the shell (a feature module's tests run with
# its own task, e.g. :shared:web:surveyeditor:jvmTest):
./gradlew :shared:web:jvmTest

# Compile the Wasm target:
./gradlew :shared:web:compileKotlinWasmJs
```

### Golden Screenshot Tests

The web console includes Compose golden-screenshot tests in `src/jvmTest/kotlin/org/openforis/collectone/web/ThemeScreenshotTest.kt` that render 15 key screens (plus component sheets) in both light and dark themes and compare them against checked-in golden images in [`src/jvmTest/resources/goldens/`](src/jvmTest/resources/goldens/).

To run and verify the goldens:

```bash
# Run all web tests including goldens:
./gradlew :shared:web:jvmTest

# Run only the golden screenshot test:
./gradlew :shared:web:jvmTest --tests org.openforis.collectone.web.ThemeScreenshotTest
```

When an intentional UI change alters how screens look, regenerate the golden images before committing:

```bash
# Regenerate all web golden images:
UPDATE_GOLDENS=true ./gradlew :shared:web:jvmTest --tests org.openforis.collectone.web.ThemeScreenshotTest
```

To export clean PNG copies to an arbitrary directory for visual inspection or design reviews:

```bash
THEME_SCREENSHOT_DIR=/tmp/web-screenshots ./gradlew :shared:web:jvmTest --tests org.openforis.collectone.web.ThemeScreenshotTest
```

## Dependencies

-   [`../app/`](../app/) (`:shared:app`)
-   [`../core/`](../core/), [`../ui/`](../ui/), and [`../map/`](../map/)
