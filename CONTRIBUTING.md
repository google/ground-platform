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

# Contributing to Collect One

Thank you for your interest in contributing to **Open Foris Collect One** (in `google/ground-platform`). This repository is open source under the [Apache 2.0 License](LICENSE).

## Contributor License Agreement

Contributions to this project must be accompanied by a Contributor License Agreement (CLA). You (or your employer) retain copyright to your contribution; the CLA gives us permission to use and redistribute it as part of the project. Visit <https://cla.developers.google.com/> to review or sign an agreement (you only need to sign once per individual or organization).

## Code of Conduct

This project follows [Google's Open Source Community Guidelines](https://opensource.google.com/conduct/) (see also the organization-level `CODE_OF_CONDUCT.md` and `SECURITY.md` in `google/.github`).

## Finding Work & Opening Pull Requests

1. Check open issues tagged [`collect-one`](https://github.com/google/ground-platform/issues?q=is%3Aopen+label%3Acollect-one) or open a new issue to discuss larger changes before starting.
2. Fork the repository (or branch directly if you are a maintainer) and create a focused feature/fix branch from the target branch.
3. Keep pull requests small, self-contained, and behaviorally clear, with unit tests covering new behavior or bug fixes.
4. Keep commits strictly open source: never include API keys, Firebase configs, service account keys, credentials, proprietary code, or non-public URLs/identifiers. Local configuration belongs in the gitignored `local.properties` (see [`README.md`](README.md)).

## Architecture & Terminology

- Read [`docs/technical/onboarding.md`](docs/technical/onboarding.md) for local setup and architecture overview.
- Read [`docs/technical/client/modules.md`](docs/technical/client/modules.md) for Kotlin Multiplatform module boundaries (pure Kotlin domain modules, `shared/app` vs. `shared/web` vs. `shared/mobile`, thin platform hosts).
- Follow Collect One / XForms terminology in [`docs/product/terminology.md`](docs/product/terminology.md) (`Survey`, `Form`, `Map layer`, `Data table`, `Map feature`, `Question`, `Submission`).
- Every new source, build, schema, script, or documentation file must start with the Apache 2.0 license header using straight double quotes (`"License"`, `"AS IS"`) and `/*` (never `/**` KDoc blocks). Preserve existing copyright years when editing existing files.

## Checks to Run Before Submitting

Run checks from the repository root:

```bash
# Format Kotlin and check formatting (ktfmt, Google style, 2-space indent)
bash buildLogic/scripts/ktfmt.sh --fix
bash buildLogic/scripts/ktfmt.sh --check

# Format Protocol Buffers when editing shared/protos/
bash buildLogic/scripts/buf-format.sh --fix
bash buildLogic/scripts/buf-format.sh --check

# Verify Apache 2.0 license headers
bash buildLogic/scripts/license-check.sh --check

# Run static analysis and confirm detekt baselines did not grow
./gradlew detekt
bash buildLogic/scripts/detekt-baseline-guard.sh --check

# Verify there is no `!!` in production Kotlin sources
bash buildLogic/scripts/no-non-null-assert-check.sh --check

# Run JVM unit tests (or target specific modules, e.g. :shared:core:jvmTest)
./gradlew jvmTest :server:test
```

See the [Testing Guide](docs/technical/testing.md) for the other test suites (golden screenshots, the server's Spanner tests), test fixtures, and test coverage.

Fix new `detekt` findings rather than adding them to `detekt-baseline.xml`. If your change resolves baselined findings, regenerate or trim the baseline and lower the recorded counts with `bash buildLogic/scripts/detekt-baseline-guard.sh --update`.

## Code Reviews

All submissions, including those from project members, require review via GitHub pull request before merging.
