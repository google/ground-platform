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

/**
 * Minutes a collector is assumed to spend on one question, on average. The form editor's duration
 * estimate and the form selector's use the same rate.
 */
const val ESTIMATED_MINUTES_PER_QUESTION = 2

/**
 * Estimated minutes to fill in the form: [ESTIMATED_MINUTES_PER_QUESTION] for each of its
 * [FormPreviewItem.questionCount] questions (every question counts, as if no skip logic hid any).
 */
val FormPreviewItem.estimatedMinutes: Int
  get() = questionCount.coerceAtLeast(0) * ESTIMATED_MINUTES_PER_QUESTION
