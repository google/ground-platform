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
package org.openforis.collectone.v2.app.domain.model

/**
 * A workflow status filter option derived from a survey's entities, shown as a filter chip when the
 * survey uses entity status.
 */
data class EntityStatusFilterOption(
  val status: String,
  val symbol: String = "",
  val count: Int = 0,
) {
  /** Display badge text combining [symbol] and [status] (e.g. `"○ Pending"` or `"Completed"`). */
  val badgeText: String
    get() = listOf(symbol, status).filter { it.isNotEmpty() }.distinct().joinToString(" ")
}

/**
 * True when at least one entity in this survey uses a workflow status
 * ([GeospatialEntityItem.hasWorkflowStatus]).
 */
val List<GeospatialEntityItem>.usesWorkflowStatus: Boolean
  get() = any { it.hasWorkflowStatus }

/**
 * Distinct workflow status filter options for this survey's entities, ordered by canonical workflow
 * stage (`Pending` -> `In progress` -> `Completed`, followed by any custom statuses in order of
 * appearance), or an empty list when status is not used on this survey.
 *
 * When [selectedStatus] is non-blank on a survey that uses status and no entity currently has that
 * status (e.g. after updating the last matching entity), [selectedStatus] is kept in the returned
 * options with `count = 0` so the active filter chip can still be deselected.
 */
fun List<GeospatialEntityItem>.statusFilterOptions(
  selectedStatus: String? = null
): List<EntityStatusFilterOption> {
  val withStatus = filter { it.hasWorkflowStatus }
  if (withStatus.isEmpty()) return emptyList()
  val grouped =
    withStatus
      .groupBy { it.statusFilterKey.lowercase() }
      .values
      .mapIndexed { index, group ->
        val first = group.first()
        val symbol =
          group.firstNotNullOfOrNull { it.markerSymbol.takeIf(String::isNotEmpty) }.orEmpty()
        index to
          EntityStatusFilterOption(
            status = first.statusFilterKey,
            symbol = symbol,
            count = group.size,
          )
      }
      .sortedWith(
        compareBy<Pair<Int, EntityStatusFilterOption>> { (_, option) ->
            canonicalStatusOrder(option.status, option.symbol)
          }
          .thenBy { (index, _) -> index }
      )
      .map { (_, option) -> option }
  val selected = selectedStatus?.trim().orEmpty()
  if (
    selected.isEmpty() ||
      grouped.any {
        it.status.equals(selected, ignoreCase = true) ||
          it.badgeText.equals(selected, ignoreCase = true)
      }
  ) {
    return grouped
  }
  return grouped +
    EntityStatusFilterOption(
      status = selected,
      symbol = canonicalSymbolForStatus(selected),
      count = 0,
    )
}

/**
 * Workflow status filter options for a single entity dataset (map layer or data table), merging any
 * [configuredOptions] from forms targeting the dataset with statuses present on `this` dataset's
 * entities.
 *
 * Returns an empty list when the dataset does not use status, or when only a single homogeneous
 * status exists across every entity in the dataset (with no other configured status and no active
 * [selectedStatus] filter) so single-status datasets do not render a no-op filter chip.
 */
fun List<GeospatialEntityItem>.datasetStatusFilterOptions(
  selectedStatus: String? = null,
  configuredOptions: List<EntityStatusFilterOption> = emptyList(),
): List<EntityStatusFilterOption> {
  val presentByKey = statusFilterOptions().associateBy { it.status.lowercase() }
  val mergedByKey = LinkedHashMap<String, EntityStatusFilterOption>()
  configuredOptions.forEach { configured ->
    val key = configured.status.lowercase()
    val present = presentByKey[key]
    mergedByKey[key] =
      EntityStatusFilterOption(
        status = present?.status ?: configured.status,
        symbol = configured.symbol.ifEmpty { present?.symbol.orEmpty() },
        count = present?.count ?: 0,
      )
  }
  presentByKey.forEach { (key, present) ->
    if (key !in mergedByKey) {
      mergedByKey[key] = present
    }
  }
  if (mergedByKey.isEmpty()) return emptyList()
  val selected = selectedStatus?.trim().orEmpty()
  if (
    selected.isNotEmpty() &&
      mergedByKey.values.none {
        it.status.equals(selected, ignoreCase = true) ||
          it.badgeText.equals(selected, ignoreCase = true)
      }
  ) {
    mergedByKey[selected.lowercase()] =
      EntityStatusFilterOption(
        status = selected,
        symbol = canonicalSymbolForStatus(selected),
        count = 0,
      )
  }
  val sorted =
    mergedByKey.values
      .mapIndexed { index, option -> index to option }
      .sortedWith(
        compareBy<Pair<Int, EntityStatusFilterOption>> { (_, option) ->
            canonicalStatusOrder(option.status, option.symbol)
          }
          .thenBy { (index, _) -> index }
      )
      .map { (_, option) -> option }
  val isFilterable =
    sorted.size >= 2 || (sorted.size == 1 && any { !it.hasWorkflowStatus }) || selected.isNotEmpty()
  return if (isFilterable) sorted else emptyList()
}

private fun canonicalStatusOrder(status: String, symbol: String): Int =
  when {
    status.equals("Pending", ignoreCase = true) || symbol == "○" -> 0
    status.equals("In progress", ignoreCase = true) || symbol == "◐" -> 1
    status.equals("Needs review", ignoreCase = true) || symbol == "!" -> 2
    status.equals("Flagged", ignoreCase = true) || symbol == "✕" -> 3
    status.equals("Completed", ignoreCase = true) ||
      status.equals("Surveyed", ignoreCase = true) ||
      symbol == "✓" -> 4
    else -> 5
  }

private fun canonicalSymbolForStatus(status: String): String =
  when {
    status.equals("Pending", ignoreCase = true) -> "○"
    status.equals("In progress", ignoreCase = true) -> "◐"
    status.equals("Needs review", ignoreCase = true) -> "!"
    status.equals("Flagged", ignoreCase = true) -> "✕"
    status.equals("Completed", ignoreCase = true) || status.equals("Surveyed", ignoreCase = true) ->
      "✓"
    else -> ""
  }
