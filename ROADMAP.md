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

# Roadmap

**TL;DR:** This branch ships a trimmed-down app, branded **Open Foris Ground**, that aims for parity with the current Ground. Features come back in three phases: Ground 1.9 (parity and migration), Ground 2.0 (new Ground features), then a rebrand to Collect One once desktop data collection lands.

Held-out features and their order are tracked in [#2768](https://github.com/google/ground-platform/issues/2768).

## Phase 1: Ground 1.9

Goal: parity with the current Ground, then migrate users and data.

- Ship the trimmed-down app under the name **Open Foris Ground**, so the change is a small step for existing users.
- Cover what Ground does today: create surveys on the web, collect data on Android and mobile web (including offline), view and export results.
- Migrate existing Ground users, surveys, and collected data.
- No held-out features return in this phase.

Done when existing Ground users can move over without losing data or core workflows.

## Phase 2: Ground 2.0

Goal: add new Ground features on top of 1.9, one at a time.

- Starts with **iOS support** and **cost controls**.
- Continues with the other Phase 2 items in #2768, in the priority order listed there.
- Each feature returns as its own change, so it can ship or wait independently.

## Phase 3: Collect One

Goal: rebrand and keep adding features incrementally.

- **Desktop (web) data collection** is the trigger: once it is added, the app is rebranded from Open Foris Ground to **Collect One**.
- After the rebrand, the remaining items in #2768 return incrementally: Collect Earth Online parity, XForms compatibility, and Collect Earth parity.

## How held-out features return

- Each feature was removed in a single commit, so its return starts from a revert of that commit plus any later changes on `wip/baobab`.
- Removed proto fields keep their numbers and names reserved; restore them with the same numbers.
- Removed database tables return as additive schema changes.
