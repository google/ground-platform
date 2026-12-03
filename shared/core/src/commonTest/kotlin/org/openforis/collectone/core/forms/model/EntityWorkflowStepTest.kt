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

import kotlin.test.Test
import kotlin.test.assertEquals

class EntityWorkflowStepTest {
  @Test
  fun after_pending_isInProgress() {
    assertEquals(EntityWorkflowStep("◐", "#F9AB00", "In progress"), EntityWorkflowStep.after("○"))
  }

  @Test
  fun after_inProgress_isCompleted() {
    assertEquals(EntityWorkflowStep("✓", "#1E8E3E", "Completed"), EntityWorkflowStep.after("◐"))
  }

  @Test
  fun after_anyOtherSymbol_isCompleted() {
    for (symbol in listOf("", "✓", "!", "✕", " ○", "pending")) {
      assertEquals(
        EntityWorkflowStep.COMPLETED,
        EntityWorkflowStep.after(symbol),
        "after '$symbol'",
      )
    }
  }
}
