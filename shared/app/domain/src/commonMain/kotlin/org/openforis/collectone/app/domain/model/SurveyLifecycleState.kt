/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
package org.openforis.collectone.app.domain.model

/** Lifecycle state of a survey (`openforis.collectone.v1.survey.SurveyState`). */
enum class SurveyLifecycleState {
  /** Under construction; editable by organizers and not yet live for field collection. */
  DRAFT,
  /** Collecting data. */
  PUBLISHED,
  /** Collection ended; the survey and its data are read-only. */
  CLOSED,
  /** Retired and kept for reference. */
  ARCHIVED,
}
