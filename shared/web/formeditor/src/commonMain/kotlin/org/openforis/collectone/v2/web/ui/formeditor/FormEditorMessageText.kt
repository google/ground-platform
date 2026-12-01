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
package org.openforis.collectone.v2.web.ui.formeditor

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_delete_warning_feeds_impact_report
import org.openforis.collectone.v2.web.resources.formeditor_delete_warning_linked_standard_field
import org.openforis.collectone.v2.web.resources.formeditor_list_and

/** Display text of a Form editor message. */
@Suppress("SpreadOperator") // stringResource takes its format arguments only as varargs.
@Composable
internal fun FormEditorMessage.text(): String =
  when (this) {
    is FormEditorMessage.Resource -> stringResource(resource, *args.toTypedArray())
    is FormEditorMessage.Text -> text
  }

/** Display text of why deleting a linked question matters. */
@Composable
internal fun LinkedQuestionDeleteWarning.text(): String =
  when (this) {
    is LinkedQuestionDeleteWarning.FeedsImpactReport -> {
      var purposeList = purposes.first()
      for (purpose in purposes.drop(1)) {
        purposeList = stringResource(Res.string.formeditor_list_and, purposeList, purpose)
      }
      stringResource(Res.string.formeditor_delete_warning_feeds_impact_report, purposeList)
    }
    is LinkedQuestionDeleteWarning.LinkedToStandardField ->
      stringResource(Res.string.formeditor_delete_warning_linked_standard_field, name)
  }
