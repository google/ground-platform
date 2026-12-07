/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.web.domain.usecase

import kotlin.math.roundToLong
import org.openforis.collectone.app.domain.model.library.ConceptAggregation
import org.openforis.collectone.app.domain.model.library.LibraryConcept
import org.openforis.collectone.core.impact.ImpactAggregateRow
import org.openforis.collectone.web.domain.model.ImpactBreakdownItem
import org.openforis.collectone.web.domain.model.ImpactCountedMessage
import org.openforis.collectone.web.domain.model.ImpactFormat
import org.openforis.collectone.web.domain.model.ImpactIndicator
import org.openforis.collectone.web.domain.model.ImpactMessage
import org.openforis.collectone.web.domain.model.ImpactText

/** Describes the aggregated rows of a concept as a plain-language indicator. */
internal object ImpactIndicators {
  /** A plain-language indicator for [conceptId]'s rows. */
  fun indicator(
    snapshot: ImpactSnapshot,
    conceptId: String,
    rows: List<ImpactAggregateRow>,
  ): ImpactIndicator? {
    val concept = snapshot.concepts[conceptId]
    val label = concept?.label?.text?.ifBlank { null } ?: conceptId
    val first = rows.firstOrNull() ?: return null
    val unit = concept?.unit.orEmpty().let(ImpactFormat::unit)
    fun withUnit(value: String) = ImpactText.Plain(if (unit.isBlank()) value else "$value $unit")
    return when (concept?.aggregation) {
      ConceptAggregation.COUNT_BY_CODE -> countByCodeIndicator(conceptId, label, concept, rows)
      ConceptAggregation.SHARE_BY_CODE ->
        shareByCodeIndicator(conceptId, label, concept, rows, first)
      ConceptAggregation.SUM ->
        ImpactIndicator(
          conceptId = conceptId,
          label = label,
          valueText = withUnit(ImpactFormat.number(first.value)),
          detail = ImpactText.of(ImpactMessage.DETAIL_TOTAL_FROM, features(first.featureCount)),
        )
      ConceptAggregation.MEAN ->
        ImpactIndicator(
          conceptId = conceptId,
          label = label,
          valueText = withUnit(ImpactFormat.number(first.value)),
          detail = ImpactText.of(ImpactMessage.DETAIL_AVERAGE_OF, features(first.featureCount)),
        )
      else -> defaultFeatureIndicator(conceptId, label, first)
    }
  }

  private fun countByCodeIndicator(
    conceptId: String,
    label: String,
    concept: LibraryConcept?,
    rows: List<ImpactAggregateRow>,
  ): ImpactIndicator {
    val total = rows.sumOf { it.featureCount }
    return ImpactIndicator(
      conceptId = conceptId,
      label = label,
      valueText = features(total),
      detail = ImpactText.of(ImpactMessage.DETAIL_BY, label.lowercase()),
      breakdown =
        rows
          .sortedByDescending { it.featureCount }
          .map { row ->
            ImpactBreakdownItem(
              label = codeLabel(concept, row.code),
              valueText =
                if (row.areaHa > 0) {
                  ImpactText.of(
                    ImpactMessage.VALUE_WITH_AREA,
                    features(row.featureCount),
                    ImpactText.Measured(ImpactFormat.hectares(row.areaHa)),
                  )
                } else {
                  features(row.featureCount)
                },
              fraction = if (total > 0) row.featureCount.toFloat() / total else 0f,
            )
          },
    )
  }

  private fun shareByCodeIndicator(
    conceptId: String,
    label: String,
    concept: LibraryConcept?,
    rows: List<ImpactAggregateRow>,
    first: ImpactAggregateRow,
  ): ImpactIndicator {
    val answered =
      rows.firstOrNull { it.value > 0 }?.let { (it.featureCount / it.value).roundToLong() } ?: 0
    val top = rows.maxByOrNull { it.value } ?: first
    return ImpactIndicator(
      conceptId = conceptId,
      label = label,
      valueText =
        ImpactText.of(
          ImpactMessage.SHARE_VALUE,
          ImpactFormat.percent(top.value),
          codeLabel(concept, top.code),
        ),
      detail = ImpactText.of(ImpactMessage.DETAIL_OF_ANSWERED, features(answered)),
      breakdown =
        rows
          .sortedByDescending { it.value }
          .map {
            ImpactBreakdownItem(
              label = codeLabel(concept, it.code),
              valueText = ImpactText.Plain(ImpactFormat.percent(it.value)),
              fraction = it.value.toFloat(),
            )
          },
    )
  }

  private fun defaultFeatureIndicator(
    conceptId: String,
    label: String,
    first: ImpactAggregateRow,
  ): ImpactIndicator =
    ImpactIndicator(
      conceptId = conceptId,
      label = label,
      valueText = features(first.featureCount),
      detail =
        if (first.areaHa > 0) {
          ImpactText.of(
            ImpactMessage.DETAIL_COVERING,
            ImpactText.Measured(ImpactFormat.hectares(first.areaHa)),
          )
        } else {
          ImpactText.EMPTY
        },
    )

  private fun features(n: Long) = ImpactText.count(ImpactCountedMessage.MAP_FEATURES, n)

  /** Display label for categorical [code] in [concept]'s code list, falling back to [code]. */
  private fun codeLabel(concept: LibraryConcept?, code: String): String =
    concept?.codeList?.firstOrNull { it.code == code }?.label?.text?.ifBlank { null } ?: code
}
