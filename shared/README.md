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

# Collect One Shared Multiplatform Modules (`shared/`)

This directory contains all shared Protocol Buffer schemas and Kotlin
Multiplatform (KMP) / Compose Multiplatform (CMP) modules used across the
Collect One platform applications (`androidApp`, `iosApp`, `webApp`,
`mobileWebApp`, and `balloonFormApp`).

## Submodules

| Directory | Gradle project | Targets | Description |
| :--- | :--- | :--- | :--- |
| [`protos/`](protos/) | *(Proto3 Schemas)* | All Platforms | Canonical `.proto` definitions for forms (`openforis.collectone.v1.forms`), survey configuration (`openforis.collectone.v1.survey`), and operational records (`openforis.collectone.v1.data`). |
| [`core/`](core/) | `:shared:core` | JVM, iOS, JS, WasmJS | Pure KMP domain, serialization (XForms XML, TextProto, Proto3 JSON), XPath 1.0 + XForms evaluator, and 5-stage reactive `FormEngine` (no UI/Compose or Android dependencies; Android consumes the JVM target). |
| [`ui/`](ui/) | `:shared:ui` | Android/JVM, iOS, JS, WasmJS | Shared Compose Multiplatform theme (`AppTheme`), design tokens, and form rendering library (`MobileFormRunner`, `FormRunnerViewModel`, `QuestionControlCard`, and `ControlWidget`). |
| [`map/`](map/) | `:shared:map` | Android/JVM, iOS, WasmJS | Compose Multiplatform map (`AppMap`): immutable `MapContent`, hoisted `MapCameraState`, typed `MapEvent`s, and per-platform native renderers behind a single `expect`. No domain dependencies. |
| [`map/geometry/`](map/geometry/) | `:shared:map:geometry` | Android/JVM, iOS, WasmJS | The map's geometry types (`LatLng`, `LngLatBounds`, `Geometry`) in pure Kotlin, without Compose, so `:shared:app:domain` can use them. `:shared:map` re-exports them. |
| [`app/`](app/) | `:shared:app` (+ subprojects) | Android/JVM, WasmJS, iOS (opt-in) | Shared application core split by layer (`domain`, `data`, `resources`, `ui-common`, feature modules, and session shell/composition root) used by both mobile and web apps. |
| [`web/`](web/) | `:shared:web` (+ subprojects) | JVM (tests), WasmJS | Web console domain, resources, feature modules, `WebAppState`, and `WebConsoleApp()` root hosted by `webApp`. |
| [`mobile/`](mobile/) | `:shared:mobile` | Android/JVM, WasmJS, iOS (opt-in) | Shared mobile application module containing mobile-specific services (`services/`) and mobile Compose screens/ViewModels (`ui/`) shared across `androidApp`, `iosApp`, and `mobileWebApp` (local storage and sync live in `shared/app/data`). Exports the unified `AppMobile` XCFramework for Xcode. |

## Dependency Layering

```text
           ┌──────────────────────────────────────┐
           │            shared/protos             │
           └──────────────────▲───────────────────┘
                              │ (Wire codegen)
           ┌──────────────────┴───────────────────┐
           │             shared/core              │
           │        (JVM, iOS, JS, Wasm)          │
           └─────────▲──────────────────▲─────────┘
                     │                  │
     ┌───────────────┴──────┐   ┌───────┴────────────────┐
     │      shared/ui       │   │   shared/map (+geom)   │
     │ (Android/JVM/iOS/Wasm)│   │  (Android/JVM/iOS/Wasm)│
     └───────▲──────────▲───┘   └──────────▲─────────────┘
             │          │                  │
  ┌──────────┴────┐     └────────┬─────────┘
  │balloonFormApp │              │
  │   (WasmJS)    │  ┌───────────┴──────────────┐
  └───────────────┘  │        shared/app        │
                     │ (domain, data, features) │
                     └──────▲────────────▲──────┘
                            │            │
             ┌──────────────┴───┐    ┌───┴──────────────┐
             │  shared/mobile   │    │    shared/web    │
             │(Android/iOS/Wasm)│    │ (JVM tests/Wasm) │
             └─▲──────▲──────▲──┘    └────────▲─────────┘
               │      │      │                │
       ┌───────┴─┐ ┌──┴───┐ ┌┴────────────┐ ┌─┴──────────┐
       │androidApp│ │iosApp│ │mobileWebApp │ │   webApp   │
       └─────────┘ └──────┘ └─────────────┘ └────────────┘
```
