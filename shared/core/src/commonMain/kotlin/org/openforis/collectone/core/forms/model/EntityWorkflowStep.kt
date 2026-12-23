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
package org.openforis.collectone.core.forms.model

/**
 * The workflow state a map feature moves to when a form is submitted against it: the values of its
 * `marker-symbol`, `marker-color`, and `status` properties.
 */
public data class EntityWorkflowStep(
  /** The `marker-symbol` property (`"◐"` or `"✓"`). */
  val markerSymbol: String,
  /** The `marker-color` property, as a `#RRGGBB` color. */
  val markerColor: String,
  /** The `status` property, stored in English. */
  val status: String,
) {
  public companion object {
    /** A first submission was made; more are expected. */
    public val IN_PROGRESS: EntityWorkflowStep = EntityWorkflowStep("◐", "#F9AB00", "In progress")

    /** Data collection for the map feature is complete. */
    public val COMPLETED: EntityWorkflowStep = EntityWorkflowStep("✓", "#1E8E3E", "Completed")

    private const val PENDING_MARKER_SYMBOL = "○"

    /**
     * The state that follows [previousMarkerSymbol] (`○` → `◐` → `✓`) when the form's `save_to`
     * columns don't set one: a pending (`"○"`) map feature becomes [IN_PROGRESS], and one in any
     * other state becomes [COMPLETED].
     */
    public fun after(previousMarkerSymbol: String): EntityWorkflowStep =
      if (previousMarkerSymbol == PENDING_MARKER_SYMBOL) IN_PROGRESS else COMPLETED
  }
}
