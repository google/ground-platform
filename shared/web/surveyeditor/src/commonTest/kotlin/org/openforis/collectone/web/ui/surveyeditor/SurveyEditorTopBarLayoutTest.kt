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
  fun wideDesktop_showsFloatingStatusFormSettingsAndCreateDatasetInline() {
    val layout =
      computeFormHeaderLayout(
        headerWidthDp = 1600f,
        isReadOnly = false,
        hasMultipleLanguages = true,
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
  fun standardDesktopCleanMultiLanguage_keepsFloatingStatusAndFormSettingsInline() {
    val layout =
      computeFormHeaderLayout(
        headerWidthDp = 1440f,
        isReadOnly = false,
        hasMultipleLanguages = true,
        hasCreateDataset = false,
        hasUnpublishedChanges = false,
        canReopen = false,
        hasIssues = false,
      )

    assertTrue(layout.showFloatingStatus)
    assertTrue(layout.showPreviewButton)
    assertTrue(layout.showFormSettingsButton)
    assertFalse(layout.showCreateDatasetButton)
  }

  @Test
  fun standardDesktopDirtyMultiLanguage_movesFormSettingsToOverflowWhileKeepingStatusVisible() {
    val layout =
      computeFormHeaderLayout(
        headerWidthDp = 1440f,
        isReadOnly = false,
        hasMultipleLanguages = true,
        hasCreateDataset = false,
        hasUnpublishedChanges = true,
        canReopen = false,
        hasIssues = false,
      )

    assertTrue(layout.showFloatingStatus)
    assertTrue(layout.showPreviewButton)
    assertFalse(layout.showFormSettingsButton)
  }

  @Test
  fun narrowDesktopDirtyMultiLanguage_preservesTitleSpaceByCollapsingSecondaryControls() {
    val at1280 =
      computeFormHeaderLayout(
        headerWidthDp = 1280f,
        isReadOnly = false,
        hasMultipleLanguages = true,
        hasCreateDataset = false,
        hasUnpublishedChanges = true,
        canReopen = false,
        hasIssues = false,
      )
    assertFalse(at1280.showFloatingStatus)
    assertTrue(at1280.showPreviewButton)
    assertFalse(at1280.showFormSettingsButton)

    val at1200 =
      computeFormHeaderLayout(
        headerWidthDp = 1200f,
        isReadOnly = false,
        hasMultipleLanguages = true,
        hasCreateDataset = false,
        hasUnpublishedChanges = true,
        canReopen = false,
        hasIssues = false,
      )
    assertFalse(at1200.showFloatingStatus)
    assertFalse(at1200.showPreviewButton)
    assertFalse(at1200.showFormSettingsButton)
  }

  @Test
  fun narrowDesktop_movesSecondaryControlsToOverflow_andKeepsIssueStatusVisible() {
    val cleanNarrow =
      computeFormHeaderLayout(
        headerWidthDp = 1024f,
        isReadOnly = false,
        hasMultipleLanguages = false,
        hasCreateDataset = true,
        hasUnpublishedChanges = false,
        canReopen = false,
        hasIssues = false,
      )
    assertFalse(cleanNarrow.showFloatingStatus)
    assertTrue(cleanNarrow.showPreviewButton)
    assertFalse(cleanNarrow.showFormSettingsButton)
    assertFalse(cleanNarrow.showCreateDatasetButton)

    val issuesNarrow =
      computeFormHeaderLayout(
        headerWidthDp = 1024f,
        isReadOnly = false,
        hasMultipleLanguages = true,
        hasCreateDataset = false,
        hasUnpublishedChanges = true,
        canReopen = false,
        hasIssues = true,
      )
    assertTrue(issuesNarrow.showFloatingStatus)
    assertFalse(issuesNarrow.showPreviewButton)
    assertFalse(issuesNarrow.showFormSettingsButton)
  }
}
