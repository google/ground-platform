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
package org.openforis.collectone.v2.web.ui.dashboard.datatable

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.openforis.collectone.v2.web.domain.model.GroupedColumnsLayout
import org.openforis.collectone.v2.web.domain.model.groupColumnsByCommonPrefix

internal class DashboardColumnGroupState(
  val groupedProperties: GroupedColumnsLayout<String>,
  val expandedGroupIds: Set<String>,
  val scrollToGroupId: String?,
  val toggle: (groupId: String, scrollOnExpand: Boolean) -> Unit,
  val clearScrollTarget: () -> Unit,
)

@Composable
internal fun rememberDashboardColumnGroupState(
  tabId: String,
  propertyColumns: List<String>,
): DashboardColumnGroupState {
  var expandedGroupIds by remember(tabId) { mutableStateOf(emptySet<String>()) }
  var scrollToGroupId by remember(tabId) { mutableStateOf<String?>(null) }
  val groupedProperties =
    remember(propertyColumns, expandedGroupIds) {
      groupColumnsByCommonPrefix(
        columns = propertyColumns,
        keyOf = { it },
        expandedGroupIds = expandedGroupIds,
      )
    }
  return DashboardColumnGroupState(
    groupedProperties = groupedProperties,
    expandedGroupIds = expandedGroupIds,
    scrollToGroupId = scrollToGroupId,
    toggle = { groupId, scrollOnExpand ->
      if (groupId in expandedGroupIds) {
        expandedGroupIds = expandedGroupIds - groupId
        scrollToGroupId = null
      } else {
        expandedGroupIds = expandedGroupIds + groupId
        if (scrollOnExpand) scrollToGroupId = groupId
      }
    },
    clearScrollTarget = { scrollToGroupId = null },
  )
}
