/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.app.domain.model

/** What happened when a collector completed a form submission. */
enum class SubmissionNotice : MessageKey {
  ENTITY_CREATED,
  STANDALONE_SUBMITTED,
  ENTITY_SUBMITTED,

  /** The submission's media couldn't be saved on the device, so nothing was submitted. */
  MEDIA_NOT_SAVED,
}
