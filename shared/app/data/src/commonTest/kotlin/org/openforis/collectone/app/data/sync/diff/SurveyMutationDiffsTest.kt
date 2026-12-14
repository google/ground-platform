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
package org.openforis.collectone.app.data.sync.diff

import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.app.data.datasource.local.store.MutationPayload
import org.openforis.collectone.app.data.datasource.local.store.MutationTarget
import org.openforis.collectone.app.data.datasource.local.store.PendingMutation
import org.openforis.collectone.app.data.sync.OutboxCoalescer
import org.openforis.collectone.app.data.sync.Rebaser
import org.openforis.collectone.core.mutation.SurveyMutations
import org.openforis.collectone.proto.forms.LanguageTranslation
import org.openforis.collectone.proto.forms.LocalizedString
import org.openforis.collectone.proto.forms.TranslationCatalog
import org.openforis.collectone.proto.survey.EntityDatasetDef
import org.openforis.collectone.proto.survey.FormLaunchConfig
import org.openforis.collectone.proto.survey.PeerDataVisibility
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyMutation

/** Round-trip and coalescing tests for [SurveyMutationDiffs], including quotas and translations. */
class SurveyMutationDiffsTest {
  private val base = SurveyDef(survey_id = "s1", title = "Baseline")
  private var seq = 0L

  private fun SurveyDef.applying(mutations: List<SurveyMutation>): SurveyDef =
    mutations.fold(this) { def, m -> SurveyMutations.apply(def, m.delete, m.upsert) }

  private fun str(value: String, short: String = "") =
    LocalizedString(value_ = value, short_value = short)

  private fun pendingSurvey(mutation: SurveyMutation): PendingMutation =
    PendingMutation(
      mutationId = "m${++seq}",
      clientSeq = seq,
      target = MutationTarget.Survey("s1", workingCopy = false),
      recordKey = Rebaser.surveyKey("s1"),
      payload = MutationPayload.Survey(mutation),
    )

  private fun enqueue(vararg mutations: PendingMutation): List<PendingMutation> =
    mutations.fold(emptyList()) { outbox, m -> OutboxCoalescer.coalesce(outbox, m) }

  @Test
  fun unchangedSurvey_emitsNoMutations() {
    val populated =
      base.copy(
        translations =
          TranslationCatalog(
            languages =
              listOf(
                LanguageTranslation(
                  language = "en",
                  is_default = true,
                  strings = mapOf("title" to str("Baseline")),
                )
              )
          )
      )

    assertEquals(emptyList(), SurveyMutationDiffs.survey(populated, populated.copy()))
  }

  @Test
  fun translations_addFromNullAndClearToNull_roundTrip() {
    val emptyCatalog = base.copy(translations = TranslationCatalog())
    val addEmpty = SurveyMutationDiffs.survey(base, emptyCatalog)
    assertEquals(emptyCatalog, base.applying(addEmpty))

    val populated =
      base.copy(
        translations =
          TranslationCatalog(
            languages =
              listOf(
                LanguageTranslation(
                  language = "en",
                  is_default = true,
                  strings = mapOf("title" to str("Forests")),
                )
              )
          )
      )
    val added = SurveyMutationDiffs.survey(base, populated)
    assertEquals(populated, base.applying(added))

    val cleared = SurveyMutationDiffs.survey(populated, base)
    assertEquals(
      listOf(SurveyMutation(delete = SurveyDef(translations = TranslationCatalog()))),
      cleared,
    )
    assertEquals(base, populated.applying(cleared))
  }

  @Test
  fun translations_sparseLanguageAndStringDiffs_roundTrip() {
    val before =
      base.copy(
        translations =
          TranslationCatalog(
            languages =
              listOf(
                LanguageTranslation(
                  language = "en",
                  is_default = true,
                  strings =
                    mapOf(
                      "title" to str("Old", short = "O"),
                      "keep" to str("Keep"),
                      "drop" to str("Drop"),
                    ),
                ),
                LanguageTranslation(language = "fr", strings = mapOf("title" to str("Ancien"))),
              )
          )
      )
    val after =
      base.copy(
        translations =
          TranslationCatalog(
            languages =
              listOf(
                LanguageTranslation(
                  language = "en",
                  is_default = false,
                  strings =
                    mapOf(
                      "title" to str("New"),
                      "keep" to str("Keep"),
                      "added" to str("Added"),
                    ),
                ),
                LanguageTranslation(
                  language = "es",
                  is_default = true,
                  strings = mapOf("title" to str("Nuevo")),
                ),
              )
          )
      )

    val mutations = SurveyMutationDiffs.survey(before, after)
    assertEquals(3, mutations.size)
    val enPatch = mutations.first()
    assertEquals(
      LanguageTranslation(
        language = "en",
        is_default = true,
        strings = mapOf("drop" to LocalizedString()),
      ),
      enPatch.delete?.translations?.languages?.single(),
    )
    assertEquals(
      LanguageTranslation(
        language = "en",
        strings = mapOf("title" to str("New"), "added" to str("Added")),
      ),
      enPatch.upsert?.translations?.languages?.single(),
    )
    assertEquals(after, before.applying(mutations))
  }

  @Test
  fun translations_sparsePatch_preservesConcurrentServerStrings() {
    val before =
      base.copy(
        translations =
          TranslationCatalog(
            languages =
              listOf(
                LanguageTranslation(
                  language = "en",
                  strings = mapOf("title" to str("Old"), "drop" to str("Drop")),
                )
              )
          )
      )
    val after =
      base.copy(
        translations =
          TranslationCatalog(
            languages =
              listOf(LanguageTranslation(language = "en", strings = mapOf("title" to str("New"))))
          )
      )
    val mutations = SurveyMutationDiffs.survey(before, after)

    val serverState =
      base.copy(
        translations =
          TranslationCatalog(
            languages =
              listOf(
                LanguageTranslation(
                  language = "en",
                  strings =
                    mapOf(
                      "title" to str("Old"),
                      "drop" to str("Drop"),
                      "concurrent" to str("Server"),
                    ),
                )
              )
          )
      )
    val mergedEn = serverState.applying(mutations).translations?.languages?.single()
    assertEquals(mapOf("title" to str("New"), "concurrent" to str("Server")), mergedEn?.strings)
  }

  @Test
  fun translations_removeAllLanguages_keepsNonNullEmptyCatalog() {
    val before =
      base.copy(
        translations = TranslationCatalog(languages = listOf(LanguageTranslation(language = "en")))
      )
    val after = base.copy(translations = TranslationCatalog())

    val mutations = SurveyMutationDiffs.survey(before, after)
    assertEquals(
      listOf(
        SurveyMutation(
          delete =
            SurveyDef(
              translations =
                TranslationCatalog(languages = listOf(LanguageTranslation(language = "en")))
            )
        )
      ),
      mutations,
    )
    assertEquals(after, before.applying(mutations))
  }

  @Test
  fun translations_sortOrderUpdatesClearsAndUnsortedReorder_roundTrip() {
    val before =
      base.copy(
        translations =
          TranslationCatalog(
            languages =
              listOf(
                LanguageTranslation(language = "en", sort_order = 1),
                LanguageTranslation(language = "fr", sort_order = 2),
              )
          )
      )
    val reorderedBySort =
      base.copy(
        translations =
          TranslationCatalog(
            languages =
              listOf(
                LanguageTranslation(language = "fr", sort_order = 1),
                LanguageTranslation(language = "en", sort_order = 2),
              )
          )
      )
    val sortMutations = SurveyMutationDiffs.survey(before, reorderedBySort)
    assertEquals(2, sortMutations.size)
    assertEquals(reorderedBySort, before.applying(sortMutations))

    // Resetting sort_order to 0 falls back to replacing the catalog cleanly.
    val clearedSort =
      base.copy(
        translations =
          TranslationCatalog(
            languages =
              listOf(
                LanguageTranslation(language = "en", sort_order = 0),
                LanguageTranslation(language = "fr", sort_order = 0),
              )
          )
      )
    val clearSortMutations = SurveyMutationDiffs.survey(reorderedBySort, clearedSort)
    assertEquals(clearedSort, reorderedBySort.applying(clearSortMutations))

    // Pure reorder with all sort_order == 0 also falls back to replacing the catalog.
    val swapped =
      base.copy(
        translations =
          TranslationCatalog(
            languages =
              listOf(
                LanguageTranslation(language = "fr", sort_order = 0),
                LanguageTranslation(language = "en", sort_order = 0),
              )
          )
      )
    val swapMutations = SurveyMutationDiffs.survey(clearedSort, swapped)
    assertEquals(swapped, clearedSort.applying(swapMutations))
  }

  @Test
  fun outboxCoalescer_coalescesSurveyTranslationsGranularly() {
    val tTitle1 =
      pendingSurvey(
        SurveyMutation(
          upsert =
            SurveyDef(
              translations =
                TranslationCatalog(
                  listOf(LanguageTranslation(language = "en", strings = mapOf("title" to str("A"))))
                )
            )
        )
      )
    val tDesc =
      pendingSurvey(
        SurveyMutation(
          upsert =
            SurveyDef(
              translations =
                TranslationCatalog(
                  listOf(LanguageTranslation(language = "en", strings = mapOf("desc" to str("D"))))
                )
            )
        )
      )
    val tTitle2 =
      pendingSurvey(
        SurveyMutation(
          upsert =
            SurveyDef(
              translations =
                TranslationCatalog(
                  listOf(LanguageTranslation(language = "en", strings = mapOf("title" to str("B"))))
                )
            )
        )
      )
    assertEquals(listOf(tDesc, tTitle2), enqueue(tTitle1, tDesc, tTitle2))

    val delEn =
      pendingSurvey(
        SurveyMutation(
          delete =
            SurveyDef(
              translations = TranslationCatalog(listOf(LanguageTranslation(language = "en")))
            )
        )
      )
    assertEquals(listOf(delEn), enqueue(tDesc, tTitle2, delEn))

    // Empty catalog upsert does not drop an earlier whole-catalog delete.
    val delAll =
      pendingSurvey(SurveyMutation(delete = SurveyDef(translations = TranslationCatalog())))
    val initEmpty =
      pendingSurvey(SurveyMutation(upsert = SurveyDef(translations = TranslationCatalog())))
    assertEquals(listOf(delAll, initEmpty), enqueue(tDesc, delAll, initEmpty))
  }

  @Test
  fun keyedCollectionsAndAclFlags_roundTripThroughSurveyMutations() {
    val before =
      base.copy(
        supported_languages = listOf("en"),
        primary_form_id = "f1",
        thumbnail_theme = "SAVANNA",
        entity_datasets = listOf(EntityDatasetDef(id = "d1", display_name = "Plots")),
        form_launch_configs = listOf(FormLaunchConfig(form_id = "f1")),
      )
    val after =
      base.copy(
        supported_languages = listOf("en", "fr"),
        primary_form_id = "f2",
        thumbnail_theme = "",
        entity_datasets = listOf(EntityDatasetDef(id = "d2", display_name = "Trees")),
        form_launch_configs = listOf(FormLaunchConfig(form_id = "f2")),
      )

    val mutations = SurveyMutationDiffs.survey(before, after)
    assertEquals(after, before.applying(mutations))

    val aclBefore =
      SurveyAcl(
        survey_id = "s1",
        peer_data_visibility = PeerDataVisibility.ALL,
        collector_consent_required = true,
      )
    val aclAfter =
      SurveyAcl(
        survey_id = "s1",
        peer_data_visibility = PeerDataVisibility.PEER_DATA_VISIBILITY_UNSPECIFIED,
        collector_consent_required = false,
      )
    val aclMutations = SurveyMutationDiffs.acl(aclBefore, aclAfter)
    assertEquals(
      aclAfter,
      aclMutations.fold(aclBefore) { a, m ->
        SurveyMutations.applyAcl(a, m.acl_delete, m.acl_upsert)
      },
    )
  }
}
