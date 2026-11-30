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
package org.openforis.collectone.v2.app.domain.usecase

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.openforis.collectone.v2.app.data.datasource.local.store.runNow
import org.openforis.collectone.v2.app.domain.exporter.RecordReport
import org.openforis.collectone.v2.app.domain.exporter.RecordReportExporter
import org.openforis.collectone.v2.app.domain.exporter.ReportShareOutcome
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.MeasurementUnitSystem
import org.openforis.collectone.v2.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.v2.app.domain.repository.ConnectivityRepository

/** Whose submissions a record's report lists, online and offline. */
class GenerateRecordReportUseCaseTest {
  private val exporter = RecordingExporter()
  private val connectivity = ConnectivityRepository()
  private val generate = GenerateRecordReportUseCase(exporter, connectivity)

  private fun submission(id: String, entityId: String, collectorEmail: String) =
    SubmissionPreviewItem(
      id = id,
      entityId = entityId,
      formId = "visit",
      formTitle = "Visit",
      formVersion = "1",
      collectorName = collectorEmail,
      collectorEmail = collectorEmail,
      fields = emptyList(),
    )

  private val mine = submission("s-mine", "parcel-1", "Ana@example.org")
  private val theirs = submission("s-theirs", "parcel-1", "ben@example.org")

  private fun entity(id: String, submissions: List<SubmissionPreviewItem> = emptyList()) =
    GeospatialEntityItem(
      id = id,
      label = "Label of $id",
      datasetId = "parcels",
      datasetName = "parcels",
      layerId = "layer-parcels",
      geoId = "",
      geometry = null,
      areaHectares = 0.0,
      perimeterMeters = 0,
      colorHex = 0,
      properties = emptyMap(),
      submissions = submissions,
    )

  private val parcel = entity("parcel-1", listOf(mine, theirs))
  private val entities = listOf(parcel, entity("parcel-2"))

  private fun entityReport(
    entityId: String = parcel.id,
    collectorEmail: String = "ana@example.org",
    ignoreOffline: Boolean = false,
  ) = runNow {
    generate.entityReport(
      entityId = entityId,
      entities = entities,
      collectorEmail = collectorEmail,
      surveyTitle = "Survey",
      unitSystem = MeasurementUnitSystem.METRIC,
      ignoreOffline = ignoreOffline,
    )
  }

  @Test
  fun entityForReport_keepsEverySubmission_whenOthersAreIncluded() {
    assertSame(parcel, entityForReport(entities, parcel.id, "", includeOthersSubmissions = true))
  }

  @Test
  fun entityForReport_keepsOnlyTheCollectorsSubmissions_ignoringCase() {
    val reported = entityForReport(entities, parcel.id, "ana@example.org", false)

    assertEquals(listOf(mine), reported?.submissions)
  }

  @Test
  fun entityForReport_withoutACollector_keepsNoSubmissions() {
    val reported = entityForReport(entities, parcel.id, " ", includeOthersSubmissions = false)

    assertEquals(emptyList(), reported?.submissions)
  }

  @Test
  fun entityForReport_forAnUnknownFeature_isNull() {
    assertNull(entityForReport(entities, "missing", "ana@example.org", true))
    assertNull(entityForReport(entities, "missing", "ana@example.org", false))
  }

  @Test
  fun entityReport_online_listsEverySubmission() {
    val report = entityReport()

    assertSame(exporter.report, report)
    assertEquals(listOf(mine, theirs), exporter.entities.single()?.submissions)
    assertEquals("Survey", exporter.surveyTitles.single())
  }

  @Test
  fun entityReport_offline_listsOnlyTheCollectorsSubmissions_unlessOfflineIsIgnored() {
    connectivity.setOnline(false)

    entityReport()
    entityReport(ignoreOffline = true)

    assertEquals(
      listOf(listOf(mine), listOf(mine, theirs)),
      exporter.entities.map { it?.submissions },
    )
  }

  @Test
  fun entityReport_forAnUnknownFeature_buildsNothing() {
    assertNull(entityReport(entityId = "missing"))
    assertTrue(exporter.entities.isEmpty())
  }

  @Test
  fun submissionReport_comesWithItsFeature_andIsNotFilteredOffline() {
    connectivity.setOnline(false)

    val report = runNow { generate.submissionReport(theirs, "Survey", entities) }

    assertSame(exporter.report, report)
    assertEquals(listOf(theirs), exporter.submissions)
    assertSame(parcel, exporter.entities.single())
  }

  @Test
  fun submissionReport_ofAStandaloneSubmission_hasNoFeature() {
    runNow { generate.submissionReport(submission("s", "", "ana@example.org"), "Survey", entities) }

    assertEquals(listOf<GeospatialEntityItem?>(null), exporter.entities)
  }

  /** Records what each report was asked for and answers with the same empty [report]. */
  private class RecordingExporter : RecordReportExporter {
    val report = RecordReport("report.pdf", ByteArray(0), pageCount = 1)
    val entities = mutableListOf<GeospatialEntityItem?>()
    val submissions = mutableListOf<SubmissionPreviewItem>()
    val surveyTitles = mutableListOf<String>()

    override val canShareFiles: Boolean = false

    override suspend fun entityReport(
      entity: GeospatialEntityItem,
      surveyTitle: String,
      unitSystem: MeasurementUnitSystem,
      relatedLabelFor: (String) -> String?,
    ): RecordReport {
      entities += entity
      surveyTitles += surveyTitle
      return report
    }

    override suspend fun submissionReport(
      submission: SubmissionPreviewItem,
      surveyTitle: String,
      entity: GeospatialEntityItem?,
    ): RecordReport {
      submissions += submission
      entities += entity
      surveyTitles += surveyTitle
      return report
    }

    override fun save(report: RecordReport) = Unit

    override fun preview(report: RecordReport) = Unit

    override fun share(
      report: RecordReport,
      title: String,
      onOutcome: (ReportShareOutcome) -> Unit,
    ) = Unit
  }
}
