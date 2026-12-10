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
 * A workflow status filter chip of the searchable list: one per distinct [status] label (the
 * author's status name, e.g. `"Completed"`) across every map layer and data table of the survey,
 * shown as text only.
 */
data class StatusFilterChip(val status: String, val isSelected: Boolean = false)

private val WhitespaceRun = Regex("\\s+")

/** [label] without surrounding whitespace and with each inner whitespace run as one space. */
private fun displayStatusLabel(label: String): String = label.trim().replace(WhitespaceRun, " ")

/**
 * The key two status labels share when they name the same status: labels are compared ignoring
 * case, leading and trailing whitespace, and the amount of whitespace between words, so
 * `"Completed"`, `" completed "`, and `"COMPLETED"` are one status, and so are `"In progress"` and
 * `"in progress"`. Marker symbols and colors are not part of the key.
 */
fun statusLabelKey(label: String): String = displayStatusLabel(label).lowercase()

/**
 * The status filter chips for [options] gathered from every dataset of a survey: one chip per
 * distinct status label ([statusLabelKey]), whatever symbol or color each dataset gives it, sorted
 * alphabetically (ignoring case). A chip shows the first spelling of its label in [options].
 *
 * The chip matching [selectedStatus] is selected; when no option matches a non-blank
 * [selectedStatus], a selected chip for it is added so the active filter can still be cleared.
 */
fun unionStatusFilterChips(
  options: Iterable<EntityStatusFilterOption>,
  selectedStatus: String? = null,
): List<StatusFilterChip> =
  unionStatusFilterChips(
    options = options,
    selectedStatuses = setOfNotNull(selectedStatus?.takeIf { it.isNotBlank() }),
  )

/**
 * The status filter chips for [options] gathered from every dataset of a survey: one chip per
 * distinct status label ([statusLabelKey]), whatever symbol or color each dataset gives it, sorted
 * alphabetically (ignoring case). Every chip matching an entry in [selectedStatuses] is selected;
 * any non-blank entry in [selectedStatuses] with no matching option is still included so it can be
 * toggled off.
 */
fun unionStatusFilterChips(
  options: Iterable<EntityStatusFilterOption>,
  selectedStatuses: Set<String>,
): List<StatusFilterChip> {
  val labelsByKey = LinkedHashMap<String, String>()
  options.forEach { option ->
    val label = displayStatusLabel(option.status)
    if (label.isNotEmpty()) labelsByKey.getOrPut(label.lowercase()) { label }
  }
  val selectedKeys = LinkedHashSet<String>()
  selectedStatuses.forEach { raw ->
    val label = displayStatusLabel(raw)
    if (label.isNotEmpty()) {
      val key = label.lowercase()
      selectedKeys += key
      labelsByKey.getOrPut(key) { label }
    }
  }
  return labelsByKey.entries.sortedWith(compareBy({ it.key }, { it.value })).map { (key, label) ->
    StatusFilterChip(status = label, isSelected = key in selectedKeys)
  }
}

/**
 * The status filter chips of a survey whose entities, across every dataset, are `this`: the union
 * ([unionStatusFilterChips]) of the [configuredOptions] of the forms targeting its datasets and of
 * the statuses its entities have.
 *
 * Returns an empty list when the survey does not use status (whatever [selectedStatus] is), or when
 * every entity has the same single status (with no other configured status and no active
 * [selectedStatus]), where a chip would filter nothing.
 */
fun List<GeospatialEntityItem>.surveyStatusFilterChips(
  configuredOptions: List<EntityStatusFilterOption> = emptyList(),
  selectedStatus: String? = null,
): List<StatusFilterChip> =
  surveyStatusFilterChips(
    configuredOptions = configuredOptions,
    selectedStatuses = setOfNotNull(selectedStatus?.takeIf { it.isNotBlank() }),
  )

/** Multi-select overload of [surveyStatusFilterChips]. */
fun List<GeospatialEntityItem>.surveyStatusFilterChips(
  configuredOptions: List<EntityStatusFilterOption> = emptyList(),
  selectedStatuses: Set<String>,
): List<StatusFilterChip> {
  if (configuredOptions.isEmpty() && !usesWorkflowStatus) return emptyList()
  val chips = unionStatusFilterChips(configuredOptions + statusFilterOptions(), selectedStatuses)
  val isFilterable =
    chips.size >= 2 ||
      (chips.size == 1 && any { !it.hasWorkflowStatus }) ||
      chips.any { it.isSelected }
  return if (isFilterable) chips else emptyList()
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
