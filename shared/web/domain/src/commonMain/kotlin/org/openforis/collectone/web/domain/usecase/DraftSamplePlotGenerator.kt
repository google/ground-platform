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
package org.openforis.collectone.web.domain.usecase

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.SampleAreaSource
import org.openforis.collectone.app.domain.model.editor.SampleDesignConfig
import org.openforis.collectone.app.domain.model.editor.withDataset
import org.openforis.collectone.app.domain.model.message
import org.openforis.collectone.app.domain.repository.OrganizationRepository
import org.openforis.collectone.web.domain.model.editor.DraftSampleGenerationResult
import org.openforis.collectone.web.domain.model.editor.SampleGenerationFailure
import org.openforis.collectone.web.domain.model.editor.SampleGenerationProgress
import org.openforis.collectone.web.domain.model.editor.SampleQuotaPolicy
import org.openforis.collectone.web.domain.model.editor.SamplingAreaResult
import org.openforis.collectone.web.domain.model.editor.SamplingAreas
import org.openforis.collectone.web.domain.model.editor.SamplingMessage
import org.openforis.collectone.web.domain.model.editor.withGeneratedPlots
import org.openforis.collectone.web.domain.repository.SurveyDraftEditingRepository

/**
 * Generates the sample plots of the layers of the survey draft being edited, for one web session.
 *
 * It reads the draft from [draftEditing] and writes the generated plots back into it; the progress
 * of the running generation and each layer's last failure are part of the draft's editing session.
 * The organizations (read from [organizationRepository] in [scope]) supply the quota limits a
 * generated sample must stay within. One generation runs at a time.
 *
 * Not thread-safe: use it from one thread (the ViewModels' dispatcher) only.
 */
class DraftSamplePlotGenerator(
  private val draftEditing: SurveyDraftEditingRepository,
  private val generateSamplePlots: GenerateSamplePlotsUseCase,
  organizationRepository: OrganizationRepository,
  private val scope: CoroutineScope,
) : AutoCloseable {
  private val organizations: StateFlow<List<Organization>> =
    organizationRepository
      .observeOrganizations()
      .stateIn(scope, SharingStarted.Eagerly, emptyList())

  /** The running sample generation, which [cancel] cancels. */
  private var generationJob: Job? = null

  private class HashCacheEntry(
    val areaRef: Any?,
    val property: String?,
    val design: SampleDesignConfig,
    val hash: String?,
  )

  /** Per-dataset cache so the hash is only recomputed when its inputs change (by identity). */
  private val hashCache = mutableMapOf<String, HashCacheEntry>()

  /** The area [config] draws plots from in the draft, if it's available. */
  fun samplingArea(config: SampleDesignConfig): SamplingAreaResult {
    val draft = draftEditing.draft
    return SamplingAreas.samplingArea(config, draft.details.surveyArea, draft.datasets)
  }

  /**
   * Fingerprint of generated layer [dataset]'s current inputs (area and design), or `null` if the
   * area isn't available. Cached, so calling it on every recomposition is cheap.
   */
  fun currentInputHash(dataset: EntityDataset): String? {
    val config = dataset.generator ?: return null
    val design = config.withoutProvenance()
    val current = draftEditing.draft
    val (areaRef, property) =
      when (val source = config.areaSource) {
        SampleAreaSource.SurveyArea -> current.details.surveyArea?.parts to null
        is SampleAreaSource.StrataLayer ->
          current.datasets.firstOrNull { it.key == source.datasetKey }?.rows to
            source.stratumProperty
      }
    hashCache[dataset.key]?.let { c ->
      if (c.areaRef === areaRef && c.property == property && c.design == design) return c.hash
    }
    val hash = generateSamplePlots.inputHash(dataset, current.details.surveyArea, current.datasets)
    hashCache[dataset.key] = HashCacheEntry(areaRef, property, design, hash)
    return hash
  }

  /** Whether [dataset]'s area or design changed since its plots were last generated. */
  fun isDesignStale(dataset: EntityDataset): Boolean {
    val lastRun = dataset.generator?.lastRun ?: return false
    return currentInputHash(dataset) != lastRun.inputHash
  }

  /**
   * The number of submissions that keep [dataset]'s sample plots from being regenerated, or `null`
   * if they can be: the plots were never generated, or no submission references them.
   */
  fun submissionsBlockingRegeneration(dataset: EntityDataset): Int? {
    if (dataset.generator?.lastRun == null) return null
    val submissions =
      draftEditing.session.value.submissionsReferencing(draftEditing.activeSurvey.value, dataset.id)
    return submissions.takeIf { it != 0 }
  }

  /**
   * Whether generated layer [dataset] should be (re)generated before its design is saved: it has no
   * plots or no recorded run, or its area or design changed since the last run. Layers whose
   * regeneration is blocked (e.g. plots already have submissions) or whose sampling area isn't
   * available are left alone.
   */
  fun needsGeneration(dataset: EntityDataset): Boolean {
    val config = dataset.generator ?: return false
    if (submissionsBlockingRegeneration(dataset) != null) return false
    if (samplingArea(config) !is SamplingAreaResult.Ready) return false
    return dataset.rows.isEmpty() || config.lastRun == null || isDesignStale(dataset)
  }

  /**
   * Generates, one layer after another, every layer of the draft that [needsGeneration]; run when
   * saving so a published survey never carries stale plots.
   */
  suspend fun generatePending() {
    val keys = draftEditing.draft.datasets.filter(::needsGeneration).map { it.key }
    for (key in keys) {
      generate(key)
    }
  }

  /**
   * Generates the sample plots of layer [datasetKey] from its design, replacing its features.
   *
   * Plots are produced in chunks; between chunks progress is published in the editing session.
   * Features are only replaced once generation succeeds, so cancelling ([cancel]) or a failure
   * leaves the previous plots untouched. Failures of the design are also kept in the editing
   * session, by dataset key, until the next attempt.
   */
  suspend fun generate(datasetKey: String): DraftSampleGenerationResult {
    val prepared = prepareGeneration(datasetKey)
    if (prepared !is PreparedGeneration.Ready) {
      return (prepared as PreparedGeneration.Rejected).result
    }
    setError(datasetKey, null)
    val job = Job(currentCoroutineContext()[Job])
    generationJob = job
    val result =
      try {
        withContext(job) {
          generateSamplePlots(
            dataset = prepared.dataset,
            surveyArea = prepared.draft.details.surveyArea,
            datasets = prepared.draft.datasets,
            onProgress = { plotsSoFar, expected ->
              setProgress(SampleGenerationProgress(datasetKey, plotsSoFar, expected))
            },
          )
        }
      } catch (e: CancellationException) {
        // Only [cancel] is reported as an outcome; a cancelled caller stops here too.
        if (!job.isCancelled || !currentCoroutineContext().isActive) throw e
        return DraftSampleGenerationResult.Cancelled
      } finally {
        job.complete()
        generationJob = null
        setProgress(null)
      }
    return applyGenerationResult(datasetKey, prepared.draft, prepared.config, result)
  }

  private sealed interface PreparedGeneration {
    data class Ready(
      val draft: org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft,
      val dataset: EntityDataset,
      val config: SampleDesignConfig,
    ) : PreparedGeneration

    data class Rejected(val result: DraftSampleGenerationResult) : PreparedGeneration
  }

  private fun prepareGeneration(datasetKey: String): PreparedGeneration {
    val session = draftEditing.session.value
    val readOnly = session.readOnlyState(draftEditing.activeSurvey.value)
    val current = draftEditing.draft
    val dataset = current.datasets.firstOrNull { it.key == datasetKey }
    val config = dataset?.generator
    val blocked = dataset?.let(::submissionsBlockingRegeneration)
    val areaError = config?.let(::samplingArea) as? SamplingAreaResult.Unavailable
    return when {
      session.generation != null ->
        PreparedGeneration.Rejected(failed(SampleGenerationFailure.AlreadyGenerating))
      readOnly != null ->
        PreparedGeneration.Rejected(failed(SampleGenerationFailure.SurveyReadOnly(readOnly)))
      dataset == null -> PreparedGeneration.Rejected(failed(SampleGenerationFailure.LayerMissing))
      config == null ->
        PreparedGeneration.Rejected(
          failed(SampleGenerationFailure.Message(SamplingMessage.NO_DESIGN.message()))
        )
      blocked != null -> PreparedGeneration.Rejected(DraftSampleGenerationResult.Blocked(blocked))
      areaError != null ->
        PreparedGeneration.Rejected(
          fail(datasetKey, SampleGenerationFailure.Message(areaError.message))
        )
      else -> PreparedGeneration.Ready(current, dataset, config)
    }
  }

  private fun applyGenerationResult(
    datasetKey: String,
    current: org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft,
    config: SampleDesignConfig,
    result: GenerateSamplePlotsUseCase.Result,
  ): DraftSampleGenerationResult =
    when (result) {
      is GenerateSamplePlotsUseCase.Result.Failed ->
        fail(datasetKey, SampleGenerationFailure.Message(result.message))
      is GenerateSamplePlotsUseCase.Result.DesignRejected ->
        fail(datasetKey, SampleGenerationFailure.DesignRejected(result.explanation))
      is GenerateSamplePlotsUseCase.Result.Generated -> {
        val quota =
          SampleQuotaPolicy.check(current, datasetKey, result.plotCount, organizations.value)
        if (quota is SampleQuotaPolicy.Result.Exceeded) {
          fail(
            datasetKey,
            SampleGenerationFailure.QuotaExceeded(quota.totalPlots, quota.limit),
          )
        } else {
          draftEditing.editForDataset(datasetKey) { edit ->
            edit.copy(
              draft =
                edit.draft.withDataset(datasetKey) { it.withGeneratedPlots(result.dataset, config) }
            )
          }
          DraftSampleGenerationResult.Generated(result.plotCount)
        }
      }
    }

  /** Stops the running generation, if any; its layer keeps the plots it had. */
  fun cancel() {
    generationJob?.cancel()
  }

  /** Cancels any running generation and the scope observing organizations. */
  override fun close() {
    cancel()
    scope.cancel()
  }

  /** Forgets the cached design fingerprints, as when a new editing session starts. */
  fun resetInputHashes() {
    hashCache.clear()
  }

  private fun failed(failure: SampleGenerationFailure) = DraftSampleGenerationResult.Failed(failure)

  /** Keeps [failure] as layer [datasetKey]'s generation failure and returns it as the result. */
  private fun fail(
    datasetKey: String,
    failure: SampleGenerationFailure,
  ): DraftSampleGenerationResult.Failed {
    setError(datasetKey, failure)
    return failed(failure)
  }

  private fun setProgress(progress: SampleGenerationProgress?) = draftEditing.update {
    it.copy(generation = progress)
  }

  private fun setError(datasetKey: String, failure: SampleGenerationFailure?) =
    draftEditing.update {
      it.copy(
        generationErrors =
          if (failure == null) it.generationErrors - datasetKey
          else it.generationErrors + (datasetKey to failure)
      )
    }
}
