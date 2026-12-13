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

import app.cash.turbine.test
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.test.runTest
import org.openforis.collectone.app.data.datasource.local.store.InMemoryLocalStore
import org.openforis.collectone.app.data.datasource.local.store.runDirect
import org.openforis.collectone.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.app.data.seed.SurveyEditorSamples
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityProperty
import org.openforis.collectone.app.domain.model.editor.GenerationRecord
import org.openforis.collectone.app.domain.model.editor.PlotShapeOption
import org.openforis.collectone.app.domain.model.editor.SampleAreaSource
import org.openforis.collectone.app.domain.model.editor.SampleDesignConfig
import org.openforis.collectone.app.domain.model.editor.SamplePlotProperties
import org.openforis.collectone.app.domain.model.editor.SubPlotMode
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.toGeoCoord
import org.openforis.collectone.app.domain.repository.SurveyEditorRepository
import org.openforis.collectone.app.testing.FakeClock
import org.openforis.collectone.app.testing.testScope
import org.openforis.collectone.core.sampling.GeneratedPlot
import org.openforis.collectone.core.sampling.SampleDesign
import org.openforis.collectone.core.sampling.SampleEstimate
import org.openforis.collectone.core.sampling.SamplingArea
import org.openforis.collectone.core.sampling.SamplingEngine
import org.openforis.collectone.core.sampling.SamplingException
import org.openforis.collectone.core.sampling.SamplingResult
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.web.domain.model.editor.SampleDesignInputs
import org.openforis.collectone.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_regenerate_blocked
import org.openforis.collectone.web.resources.surveyeditor_sampling_area_missing
import org.openforis.collectone.web.ui.surveyeditor.sampling.SampleGenerationOutcome
import org.openforis.collectone.web.ui.text.EditorText

class SampleGenerationTest {
  private val now = "2026-01-02T03:04:05Z"

  private fun newState(
    engine: SamplingEngine? = null,
    submissions: StateFlow<Pair<String, Int>?> = MutableStateFlow(null),
    yieldBetweenChunks: suspend () -> Unit = {},
  ): SurveyEditorViewModels {
    val store = InMemoryLocalStore()
    // Submissions on the plots of (dataset ID, count), as seen through the survey repository.
    val entities =
      submissions
        .map {
          it?.let { (datasetId, count) -> listOf(fakeEntityWithSubmissions(datasetId, count)) }
            ?: emptyList()
        }
        .stateIn(testScope(), SharingStarted.Eagerly, emptyList())
    return surveyEditorViewModel(
      store = store,
      surveyRepository = EntitiesOverrideSurveyRepository(SurveyRepositoryImpl(store), entities),
      samplingEngine = engine,
      yieldBetweenChunks = yieldBetweenChunks,
      clock = FakeClock(Instant.parse(now)),
    )
  }

  /** Adds a sample plots layer with a coarse grid and 2×2 sub-plots over the seed survey area. */
  private fun SurveyEditorViewModels.addGridLayer(): String {
    val key = addSamplePlotsLayer()
    updateSampleDesign(key) {
      it.copy(gridSpacingM = 1000.0, subPlot = SubPlotMode.GRID, subPlotGridN = 2)
    }
    return key
  }

  private fun SurveyEditorViewModels.dataset(key: String) = ui.datasets.first { it.key == key }

  @Test
  fun addSamplePlotsLayer_usesSurveyAreaAndReservedSchema() {
    val state = newState()
    assertTrue(state.datasets.uiState.value.canGenerateSamplePlots)
    val key = state.addSamplePlotsLayer()
    val dataset = state.dataset(key)
    assertEquals(SurveyEditorSection.Dataset(key), state.ui.session.section)
    assertTrue(dataset.isGenerated)
    assertEquals(SampleAreaSource.SurveyArea, dataset.generator?.areaSource)
    assertEquals(SamplePlotProperties.PLOT_ID, dataset.keyProperty)
    assertEquals(SamplePlotProperties.all, dataset.properties.map { it.name }.toSet())
    assertTrue(dataset.rows.isEmpty())
  }

  @Test
  fun generateSample_writesOneFeaturePerPlot() {
    val state = newState()
    val key = state.addGridLayer()
    assertNotNull(state.estimateSample(key))

    val outcome =
      assertIs<SampleGenerationOutcome.Generated>(runDirect { state.generateSample(key) })

    val dataset = state.dataset(key)
    assertTrue(outcome.plotCount > 5, "plots: ${outcome.plotCount}")
    assertEquals(outcome.plotCount, dataset.rows.size)
    assertEquals(GeometryType.POLYGON, dataset.geometryType)
    dataset.rows.forEach { row ->
      val plotId = assertNotNull(row.values[SamplePlotProperties.PLOT_ID])
      assertEquals("$key-$plotId", row.key)
      // Squares are stored open: 4 vertices, without repeating the first.
      assertEquals(4, row.geometry.size)
      assertEquals(4, SamplePlotProperties.geotraceSize(row.values[SamplePlotProperties.SAMPLES]!!))
      assertEquals("1 2 3 4", row.values[SamplePlotProperties.SAMPLE_IDS])
    }
    val orders = dataset.rows.map { it.values[SamplePlotProperties.SAMPLE_ORDER]!!.toInt() }
    assertEquals((1..dataset.rows.size).toList(), orders.sorted())

    val lastRun = assertNotNull(dataset.generator?.lastRun)
    assertEquals(now, lastRun.generatedAt)
    assertEquals(outcome.plotCount, lastRun.featureCount)
    assertEquals(state.datasets.currentInputHash(dataset), lastRun.inputHash)
    assertFalse(state.isDesignStale(dataset))
    assertNull(state.ui.sampling.generation)
    // No sample generation error is reported on top of the validation issues.
    assertEquals(state.ui.datasetIssues(dataset).size, state.ui.datasetIssueCount(dataset))
  }

  @Test
  fun generateSample_isDeterministicForTheSameSeed() {
    val a =
      newState().let { s ->
        s.addGridLayer().let {
          runDirect { s.generateSample(it) }
          s.dataset(it)
        }
      }
    val b =
      newState().let { s ->
        s.addGridLayer().let {
          runDirect { s.generateSample(it) }
          s.dataset(it)
        }
      }
    assertEquals(a.rows.map { it.geometry }, b.rows.map { it.geometry })
  }

  @Test
  fun pointPlots_useTheCenterAsGeometry() {
    val state = newState()
    val key = state.addGridLayer()
    state.updateSampleDesign(key) { it.copy(plotShape = PlotShapeOption.POINT) }
    runDirect { state.generateSample(key) }
    val dataset = state.dataset(key)
    assertEquals(GeometryType.POINT, dataset.geometryType)
    assertTrue(dataset.rows.all { it.geometry.size == 1 })
    assertTrue(dataset.rows.all { it.values[SamplePlotProperties.SAMPLE_IDS] == "" })
    assertTrue(
      dataset.rows.all {
        SamplePlotProperties.geotraceSize(it.values[SamplePlotProperties.SAMPLES]!!) == 0
      }
    )
  }

  @Test
  fun regenerate_keepsUserColumnsByPlotId() {
    val state = newState()
    val key = state.addGridLayer()
    state.updateDataset(key) {
      it.copy(properties = it.properties + EntityProperty("notes", "Notes"))
    }
    runDirect { state.generateSample(key) }
    val row = state.dataset(key).rows.first()
    state.updateCell(key, row.key, "notes", "Steep slope")

    assertIs<SampleGenerationOutcome.Generated>(runDirect { state.generateSample(key) })

    val regenerated = state.dataset(key).rows.first { it.key == row.key }
    assertEquals("Steep slope", regenerated.values["notes"])
  }

  @Test
  fun isDesignStale_tracksDesignAndSurveyAreaChanges() {
    val state = newState()
    val key = state.addGridLayer()
    assertFalse(state.isDesignStale(state.dataset(key)), "never generated")
    runDirect { state.generateSample(key) }
    assertFalse(state.isDesignStale(state.dataset(key)))

    state.updateSampleDesign(key) { it.copy(gridSpacingM = 900.0) }
    assertTrue(state.isDesignStale(state.dataset(key)))
    state.updateSampleDesign(key) { it.copy(gridSpacingM = 1000.0) }
    assertFalse(state.isDesignStale(state.dataset(key)))

    val area = assertNotNull(state.ui.details.surveyArea)
    state.setSurveyArea(
      area.copy(
        parts = listOf(area.parts.single().map { LatLng(it.latitude + 0.01, it.longitude) })
      )
    )
    assertTrue(state.isDesignStale(state.dataset(key)))
  }

  @Test
  fun generatedGeometry_isLocked() {
    val state = newState()
    val key = state.addGridLayer()
    runDirect { state.generateSample(key) }
    val row = state.dataset(key).rows.first()
    state.updateGeometry(key, row.key, listOf(LatLng(0.0, 0.0)))
    assertEquals(row.geometry, state.dataset(key).rows.first { it.key == row.key }.geometry)
  }

  @Test
  fun regenerate_isBlockedOnceSubmissionsReferenceThePlots() {
    val submissions = MutableStateFlow<Pair<String, Int>?>(null)
    val state = newState(submissions = submissions)
    val key = state.addGridLayer()
    runDirect { state.generateSample(key) }
    val before = state.dataset(key).rows
    submissions.value = state.dataset(key).id to 2

    assertNotNull(state.datasets.uiState.value.regenerateBlockedReason(state.dataset(key)))
    val outcome = runDirect { state.generateSample(key) }

    assertIs<SampleGenerationOutcome.Blocked>(outcome)
    assertEquals(EditorText.Plural(Res.plurals.surveyeditor_regenerate_blocked, 2), outcome.message)
    assertEquals(before, state.dataset(key).rows)
  }

  @Test
  fun cancelGeneration_keepsPreviousPlots() {
    lateinit var state: SurveyEditorViewModels
    state = newState(yieldBetweenChunks = { state.cancelGeneration() })
    val key = state.addGridLayer()

    val outcome = runDirect { state.generateSample(key) }

    assertEquals(SampleGenerationOutcome.Cancelled, outcome)
    assertTrue(state.dataset(key).rows.isEmpty())
    assertNull(state.dataset(key).generator?.lastRun)
    assertNull(state.ui.sampling.generation)
  }

  @Test
  fun engineFailure_isReportedAsDatasetIssue() {
    val state = newState(engine = FailingEngine("Can't fit 50 plots 900 m apart"))
    val key = state.addGridLayer()

    val outcome = runDirect { state.generateSample(key) }

    val error = EditorText.Verbatim("Can't fit 50 plots 900 m apart.")
    assertEquals(SampleGenerationOutcome.Failed(error), outcome)
    assertEquals(error, state.datasets.uiState.value.generationError(key))
    assertEquals(
      state.ui.datasetIssues(state.dataset(key)).size + 1,
      state.ui.datasetIssueCount(state.dataset(key)),
    )
    assertTrue(state.dataset(key).rows.isEmpty())
    assertNull(state.ui.sampling.generation)
  }

  @Test
  fun generateSample_failsWithoutSurveyArea() {
    val state = newState()
    val key = state.addGridLayer()
    state.setSurveyArea(null)
    val outcome = assertIs<SampleGenerationOutcome.Failed>(runDirect { state.generateSample(key) })
    assertEquals(
      EditorText.Resource(Res.string.surveyeditor_sampling_area_missing),
      outcome.message,
    )
  }

  @Test
  fun inputHash_changesWithDesignOnly() {
    val area =
      SamplingArea.fromSurveyArea(
        listOf(listOf(LatLng(0.0, 0.0), LatLng(0.0, 0.1), LatLng(0.1, 0.1)).map { it.toGeoCoord() })
      )
    val config = SampleDesignConfig()
    assertEquals(SampleDesignInputs.hash(area, config), SampleDesignInputs.hash(area, config))
    assertEquals(
      SampleDesignInputs.hash(area, config),
      SampleDesignInputs.hash(area, config.copy(lastRun = GenerationRecord(now, "x", 1))),
    )
    assertNotEquals(
      SampleDesignInputs.hash(area, config),
      SampleDesignInputs.hash(area, config.copy(seed = config.seed + 1)),
    )
  }

  @Test
  fun importMapLayer_createsLayerFromGeoJson() {
    val state = newState()
    val geojson =
      """
      {"type": "FeatureCollection", "features": [
        {"type": "Feature", "properties": {"name": "North", "zone": 1},
         "geometry": {"type": "Polygon", "coordinates": [[[36.92,-0.40],[36.95,-0.40],[36.95,-0.42],[36.92,-0.40]]]}},
        {"type": "Feature", "properties": {"name": "South", "zone": 2},
         "geometry": {"type": "Polygon", "coordinates": [[[36.92,-0.43],[36.95,-0.43],[36.95,-0.44],[36.92,-0.43]]]}},
        {"type": "Feature", "properties": {"name": "Well"},
         "geometry": {"type": "Point", "coordinates": [36.93, -0.41]}}
      ]}
      """
        .trimIndent()
    val preview = state.previewMapLayerImport("zones.geojson", geojson)
    val plan = assertNotNull(preview.plan)
    assertEquals(GeometryType.POLYGON, plan.geometryType)
    assertEquals(1, plan.skippedFeatures)

    val key = state.importMapLayer(plan)

    val dataset = state.dataset(key)
    assertEquals(DatasetKind.MAP_LAYER, dataset.kind)
    assertEquals(2, dataset.rows.size)
    assertEquals(3, dataset.rows.first().geometry.size)
    assertEquals(SurveyEditorSection.Dataset(key), state.ui.session.section)
    // The imported polygons can now provide strata.
    assertTrue(state.datasets.uiState.value.strataLayers.any { it.key == key })
  }

  @Test
  fun importPreview_withoutFeaturesHasNoPlan() {
    val preview =
      newState()
        .previewMapLayerImport("empty.geojson", """{"type":"FeatureCollection","features":[]}""")
    assertNull(preview.plan)
  }

  @Test
  fun publish_generatesDeferredAndStaleSamplePlots() {
    val state = newState()
    val key = state.addGridLayer()

    assertTrue(state.dataset(key).rows.isEmpty())
    assertNull(state.dataset(key).generator?.lastRun)

    state.publish()

    val initialCount = state.dataset(key).rows.size
    assertTrue(initialCount > 0)
    assertNotNull(state.dataset(key).generator?.lastRun)
    assertFalse(state.isDesignStale(state.dataset(key)))

    // Changing the design marks it stale without regenerating until the draft is saved/published.
    state.updateSampleDesign(key) { it.copy(gridSpacingM = 1500.0) }
    assertEquals(initialCount, state.dataset(key).rows.size)
    assertTrue(state.isDesignStale(state.dataset(key)))

    state.publish()

    val updatedCount = state.dataset(key).rows.size
    assertTrue(updatedCount in 1..<initialCount)
    assertFalse(state.isDesignStale(state.dataset(key)))
  }

  @Test
  fun discardChanges_withGenerationErrors_emitsUiStateOnce() = runTest {
    val state = newState()
    val key = state.addGridLayer()
    state.setSurveyArea(null)
    assertIs<SampleGenerationOutcome.Failed>(state.generateSample(key))
    assertTrue(state.ui.sampling.generationErrors.containsKey(key))

    state.uiState.test {
      assertTrue(awaitItem().sampling.generationErrors.containsKey(key))
      state.discardChanges()
      val cleared = awaitItem()
      assertTrue(cleared.sampling.generationErrors.isEmpty())
      assertFalse(cleared.session.isDirty)
      expectNoEvents()
    }
  }

  @Test
  fun publish_withGenerationErrors_emitsUiStateOnceWhenSavingFinishes() = runTest {
    val draft = SurveyEditorSamples.draft()
    val fakeRepo = FakeSurveyEditorRepository(draft)
    val gate = CompletableDeferred<Unit>()
    val gatedRepo =
      object : SurveyEditorRepository by fakeRepo {
        override suspend fun saveDraft(
          surveyId: String,
          draft: SurveyEditorDraft,
          previous: SurveyEditorDraft?,
        ) {
          gate.await()
          fakeRepo.saveDraft(surveyId, draft, previous)
        }
      }
    val state =
      surveyEditorViewModel(
        draft,
        editorRepository = gatedRepo,
        samplingEngine = FailingEngine("boom"),
        clock = FakeClock(Instant.parse(now)),
      )
    val key = state.addGridLayer()

    state.uiState.test {
      awaitItem()
      state.publish()
      // Drain emissions until saving is parked at the repository gate with the error recorded.
      var saving = awaitItem()
      while (!saving.session.isSaving || !saving.sampling.generationErrors.containsKey(key)) {
        saving = awaitItem()
      }
      expectNoEvents()

      gate.complete(Unit)
      // Clearing saving, draft, and generationErrors happens in one session update, so the very
      // first emission after saving finishes already has generationErrors empty (never an
      // intermediate state with isSaving=false and stale errors).
      val finished = awaitItem()
      assertFalse(finished.session.isSaving)
      assertTrue(finished.sampling.generationErrors.isEmpty())
      assertFalse(finished.session.isDirty)
      cancelAndIgnoreRemainingEvents()
    }
  }

  private class FailingEngine(private val message: String) : SamplingEngine {
    override fun estimate(area: SamplingArea, design: SampleDesign) = SampleEstimate(1.0, 50)

    override fun generate(
      area: SamplingArea,
      design: SampleDesign,
      onProgress: (Double) -> Unit,
      isCancelled: () -> Boolean,
    ): SamplingResult = SamplingResult.Failure(message)

    override fun generateChunks(
      area: SamplingArea,
      design: SampleDesign,
      chunkSize: Int,
    ): Sequence<List<GeneratedPlot>> = sequence { throw SamplingException(message) }
  }
}
