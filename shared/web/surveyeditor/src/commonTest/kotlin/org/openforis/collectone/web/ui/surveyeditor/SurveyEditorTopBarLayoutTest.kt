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
package org.openforis.collectone.web.ui.surveyeditor

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Responsive width budget decisions for the consolidated Form editor top header bar. */
class SurveyEditorTopBarLayoutTest {

  @Test
  fun standardDesktopClean_showsFloatingStatusFormSettingsAndCreateDatasetInline() {
    val layout =
      computeFormHeaderLayout(
        headerWidthDp = 1440f,
        isReadOnly = false,
        hasCreateDataset = true,
        hasUnpublishedChanges = false,
        canReopen = false,
        hasIssues = false,
      )

    assertTrue(layout.showFloatingStatus)
    assertTrue(layout.showPreviewButton)
    assertTrue(layout.showFormSettingsButton)
    assertTrue(layout.showCreateDatasetButton)
  }

  @Test
  fun standardDesktopDirty_keepsFloatingStatusAndFormSettingsInline() {
    val layout =
      computeFormHeaderLayout(
        headerWidthDp = 1440f,
        isReadOnly = false,
        hasCreateDataset = false,
        hasUnpublishedChanges = true,
        canReopen = false,
        hasIssues = false,
      )

    assertTrue(layout.showFloatingStatus)
    assertTrue(layout.showPreviewButton)
    assertTrue(layout.showFormSettingsButton)
    assertFalse(layout.showCreateDatasetButton)
  }

  @Test
  fun narrowDesktopDirty_preservesTitleSpaceByCollapsingSecondaryControls() {
    val at1100 =
      computeFormHeaderLayout(
        headerWidthDp = 1100f,
        isReadOnly = false,
        hasCreateDataset = false,
        hasUnpublishedChanges = true,
        canReopen = false,
        hasIssues = false,
      )
    assertTrue(at1100.showFloatingStatus)
    assertTrue(at1100.showPreviewButton)
    assertFalse(at1100.showFormSettingsButton)

    val at960 =
      computeFormHeaderLayout(
        headerWidthDp = 960f,
        isReadOnly = false,
        hasCreateDataset = false,
        hasUnpublishedChanges = true,
        canReopen = false,
        hasIssues = false,
      )
    assertFalse(at960.showFloatingStatus)
    assertTrue(at960.showPreviewButton)
    assertFalse(at960.showFormSettingsButton)
  }

  @Test
  fun veryNarrowDesktop_movesPreviewToOverflow_andKeepsIssueStatusVisible() {
    val cleanTight =
      computeFormHeaderLayout(
        headerWidthDp = 900f,
        isReadOnly = false,
        hasCreateDataset = true,
        hasUnpublishedChanges = false,
        canReopen = false,
        hasIssues = false,
      )
    assertFalse(cleanTight.showFloatingStatus)
    assertTrue(cleanTight.showPreviewButton)
    assertFalse(cleanTight.showFormSettingsButton)
    assertFalse(cleanTight.showCreateDatasetButton)

    val issuesTight =
      computeFormHeaderLayout(
        headerWidthDp = 900f,
        isReadOnly = false,
        hasCreateDataset = false,
        hasUnpublishedChanges = true,
        canReopen = false,
        hasIssues = true,
      )
    assertTrue(issuesTight.showFloatingStatus)
    assertFalse(issuesTight.showPreviewButton)
    assertFalse(issuesTight.showFormSettingsButton)
  }
}
