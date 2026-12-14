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

# ProtoForms Compose Multiplatform UI Package (`org.openforis.collectone.ui`)

This package implements the **Compose Multiplatform** UI component library
(`:shared:ui`) for executing ProtoForms and XForms
surveys across **Android (`jvm`)**, **iOS (`iosArm64`, `iosSimulatorArm64`)**,
and **Web (`js`, `wasmJs`)**.

It is designed around a **single-question-per-screen** mobile experience while
remaining completely decoupled from platform-specific navigation frameworks so
that the same components can be rendered full-screen on a mobile device or
embedded inside web previews and the mobile workbench.


## Architectural Design

```
┌────────────────────────────────────────────────────────────────────────────┐
│                         :shared:core (shared/core)                         │
│   • FormDef, RecordInstance, ControlState, FormState, FormSession          │
│   • FormEngine (4-stage reactive pipeline: relevance, calc, choices, etc.) │
└──────────────────────────────────────▲─────────────────────────────────────┘
                                       │
┌──────────────────────────────────────┴─────────────────────────────────────┐
│                           :shared:ui (shared/ui)                           │
│                                                                            │
│  1. FormRunnerViewModel                                                   │
│     • Turns FormState.controls into List<FormWizardStep>                   │
│     • Anchors current step by stepKey across dynamic relevance changes     │
│     • Enforces per-screen required/constraint validation on Next           │
│     • Bridges typed UI mutations (updateString, updateDate, etc.)          │
│                                                                            │
│  2. MobileFormRunner                                                       │
│     • Top App Bar (Title, Progress Bar, Language Switcher, Step Drawer)    │
│     • Step Content Viewport (QuestionStep / Review)                        │
│     • Bottom Navigation Bar (← Back, Step Counter, Next → / Submit ✓)      │
│                                                                            │
│  3. QuestionControlCard & ControlWidget                                    │
│     • Renders localized label, hint, media indicators, validation banner   │
│     • Dispatches by ControlType + DataType to Material 3 input widgets     │
└────────────────────────────────────────────────────────────────────────────┘
```

### Key Design Principles

1.  **One Question per Screen (`FormWizardStep`)**: An XForms / ProtoForms
    `FormDef` lists its controls (`ControlState`), and a mobile
    field-collection UI presents one question screen at a time.
    `FormRunnerViewModel.buildSteps()` turns the active `FormState.controls`
    into a linear list of relevant steps:

    -   **`FormWizardStep.QuestionStep`**: A single relevant question
        (`ControlState`).
    -   **`FormWizardStep.SummaryStep`**: The final review screen listing all
        relevant questions and their current answers (with tap-to-edit jump
        links), evaluated XForms Entities (`EntityState`), and whole-form
        validation status. Each question is a card.

2.  **Anchor-Preserving Dynamic Relevance**: Whenever the user edits an answer,
    downstream `relevant` expressions are immediately
    re-evaluated by `FormSession`. Steps before or after the active screen may
    be inserted or removed. `FormRunnerViewModel` tracks the active step's
    canonical `stepKey` (e.g., `"/data/branch_length_m"`)
    and re-anchors `currentStepIndex` so the user never loses their place
    mid-entry.

3.  **Per-Screen Validation vs. Whole-Form Submission**:

    -   Tapping **`Next →`** validates only the controls on the current screen.
        If a required field is empty or a `constraint` fails, an inline error
        banner is displayed requiring the user to resolve the validation errors
        to continue. There is no Skip action: an optional question left empty
        has no error, so **`Next →`** moves past it (including an optional
        location question that was not captured).
    -   Tapping **`Submit`** on the `SummaryStep` invokes
        `FormSession.finalize()`, which updates `end` timestamp preloads
        (`RecordMetadata.end_time`), re-evaluates any dependent calculations,
        and performs whole-form validation across all relevant fields.

4.  **Control & DataType Dispatch Matrix (`ControlWidget`)**:

| `ControlType` /           | Composable Widget      | Supported Features &    |
: `DataType`                :                        : Appearances             :
| :------------------------ | :--------------------- | :---------------------- |
| `isReadOnly == true`      | `ReadOnlyValueBox`     | Displays calculated     |
:                           :                        : (`calculate`) or        :
:                           :                        : read-only values with   :
:                           :                        : `CALC` / `READ-ONLY`    :
:                           :                        : badges                  :
| `CONTROL_INPUT` +         | `StringInputWidget`    | Single-line and         |
: `TYPE_STRING`             :                        : `multiline` text entry  :
:                           :                        : with a character count  :
:                           :                        : against the limit and   :
:                           :                        : quick clear             :
| `CONTROL_INPUT` +         | `IntegerInputWidget`   | Numeric validation with |
: `TYPE_INT32` /            :                        : `-1` / `+1` stepper     :
: `TYPE_INT64`              :                        : buttons                 :
| `CONTROL_INPUT` +         | `DecimalInputWidget`   | Floating-point          |
: `TYPE_DOUBLE`             :                        : validation with `-0.5`  :
:                           :                        : / `+0.5` stepper        :
:                           :                        : buttons                 :
| `CONTROL_INPUT` +         | `BooleanInputWidget`   | Two-card toggle (`Yes`  |
: `TYPE_BOOLEAN`            :                        : / `No`)                 :
| `CONTROL_INPUT` +         | `DateInputWidget`      | `YYYY-MM-DD` input with |
: `TYPE_DATE`               :                        : Material 3              :
:                           :                        : `DatePickerDialog`      :
:                           :                        : calendar widget         :
| `CONTROL_INPUT` +         | `TimeInputWidget`      | Material 3 time picker  |
: `TYPE_TIME`               :                        : (hours and minutes)     :
:                           :                        : with `Now` shortcut     :
| `CONTROL_INPUT` +         | `TimestampInputWidget` | ISO/Epoch timestamp     |
: `TYPE_DATETIME`           :                        : display with `Capture   :
:                           :                        : Timestamp` button       :
| `CONTROL_INPUT` +         | `GeoPointInputWidget`  | Interactive map         |
: `TYPE_GEOPOINT`           :                        : viewport, coordinates + :
:                           :                        : accuracy display, and   :
:                           :                        : `Capture location` /    :
:                           :                        : `Drop pin` trigger with :
:                           :                        : undo                    :
| `CONTROL_INPUT` +         | `GeoVertexListWidget`  | Vertex list editor for  |
: `TYPE_GEOTRACE` /         :                        : polylines (`GEOTRACE`)  :
: `TYPE_GEOSHAPE`           :                        : and closed polygons     :
:                           :                        : (`GEOSHAPE`)            :
| `CONTROL_SELECT_ONE`      | `SelectOneWidget`      | Single-choice radio     |
:                           :                        : cards, `likert`         :
:                           :                        : vertical ordinal scale, :
:                           :                        : and `quick`             :
:                           :                        : auto-advance            :
| `CONTROL_SELECT_MULTIPLE` | `SelectMultipleWidget` | Multi-choice checkbox   |
:                           :                        : cards backed by         :
:                           :                        : `TypedValueList`        :
| `CONTROL_RANGE`           | `RangeControlWidget`   | Slider + `- step` / `+  |
:                           :                        : step` buttons           :
:                           :                        : respecting              :
:                           :                        : `RangeConfig` (`start`, :
:                           :                        : `end`, `step`)          :
| `CONTROL_RANK`            | `RankControlWidget`    | Priority-ordered list   |
:                           :                        : with `↑` / `↓`          :
:                           :                        : reordering buttons      :
| `CONTROL_UPLOAD`          | `UploadControlWidget`  | Media attachment        |
:                           :                        : filename input &        :
:                           :                        : simulated capture       :
:                           :                        : (`image/*`, `audio/*`,  :
:                           :                        : `video/*`)              :
| `CONTROL_TRIGGER`         | `TriggerControlWidget` | Confirmation button     |
:                           :                        : toggling `"OK"` value   :


## Usage Guide

### A. Full-Screen Mobile Usage (Android / iOS / Web)

Create a [`FormRunnerViewModel`](FormRunnerViewModel.kt) for a `FormDef` (and
optional existing `RecordInstance`) and pass it to
[`MobileFormRunner`](MobileFormRunner.kt):

```kotlin
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import openforis.collectone.v1.forms.FormDef
import openforis.collectone.v1.forms.RecordInstance
import org.openforis.collectone.ui.FormRunnerViewModel
import org.openforis.collectone.ui.MobileFormRunner

@Composable
fun SurveyCollectionScreen(
  formDef: FormDef,
  existingRecord: RecordInstance? = null,
  onDraftSaved: (RecordInstance) -> Unit,
  onFormSubmitted: (RecordInstance) -> Unit,
  onClose: () -> Unit,
) {
  val controller = remember(formDef) {
    FormRunnerViewModel(
      formDef = formDef,
      existingRecord = existingRecord,
      onRecordUpdated = { record, _ ->
        // Called on every answer edit or calculation update
        onDraftSaved(record)
      },
    )
  }

  MobileFormRunner(
    controller = controller,
    modifier = Modifier.fillMaxSize(),
    onSubmitted = { finalizationSuccess ->
      onFormSubmitted(finalizationSuccess.recordInstance)
    },
    onClose = onClose,
  )
}
```

### B. Programmatic Navigation & Custom Host Controls

Host applications can also drive or inspect `FormRunnerViewModel` directly:

```kotlin
// Jump directly to a specific field path (e.g. from an external inspector or error list)
controller.jumpToField("/data/branch_length_m")

// Switch active form translation language
controller.setLanguage("fr")

// Trigger finalization and validation programmatically
val result = controller.finalizeForm()
```


## Building and Running Tests

From the repository root:

```bash
# Run JVM unit tests for FormRunnerViewModel and step navigation
./gradlew :shared:ui:jvmTest

# Compile JavaScript (IR) and WebAssembly (WasmJS) targets
./gradlew :shared:ui:compileKotlinJs :shared:ui:compileKotlinWasmJs
```
