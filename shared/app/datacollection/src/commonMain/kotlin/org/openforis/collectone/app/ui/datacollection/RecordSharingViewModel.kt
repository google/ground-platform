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
package org.openforis.collectone.app.ui.datacollection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.getString
import org.openforis.collectone.app.client.pdf.PdfExportClient
import org.openforis.collectone.app.client.pdf.PlatformPdfExportClient
import org.openforis.collectone.app.client.pdf.RecordPdfReportExporter
import org.openforis.collectone.app.domain.exporter.RecordReport
import org.openforis.collectone.app.domain.exporter.RecordReportExporter
import org.openforis.collectone.app.domain.exporter.ReportShareOutcome
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.ImpactCoverage
import org.openforis.collectone.app.domain.model.ImpactEventType
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.domain.model.updatedAtLabel
import org.openforis.collectone.app.domain.repository.AuthRepository
import org.openforis.collectone.app.domain.repository.ConnectivityRepository
import org.openforis.collectone.app.domain.repository.SettingsRepository
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.app.domain.usecase.GenerateRecordReportUseCase
import org.openforis.collectone.app.domain.usecase.RecordImpactEventUseCase
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_participant_identity_hidden
import org.openforis.collectone.app.resources.app_pdf_saved
import org.openforis.collectone.app.resources.app_pdf_saved_with_summary
import org.openforis.collectone.app.resources.app_pdf_share_failed
import org.openforis.collectone.app.resources.app_pdf_share_title_map_feature
import org.openforis.collectone.app.resources.app_pdf_share_title_submission
import org.openforis.collectone.app.resources.app_pdf_view_failed
import org.openforis.collectone.app.ui.text.UiText
import org.openforis.collectone.app.ui.text.typeText
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn

/**
 * ViewModel of sharing records: a map feature's GeoID QR code dialog, and the PDF reports of map
 * features and submissions, which it generates and hands to the platform to view, save, or share
 * ([RecordSharingUiState]).
 *
 * It observes what reports are built from: the surveys, the active survey's records, the
 * measurement units, and the signed-in collector. Reports are generated one at a time, in the order
 * they were asked for, from the snapshot of the moment each one starts. Every generated report is
 * recorded as a receipt through [recordImpactEvent], and again when it is shared or saved.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RecordSharingViewModel(
  surveyRepository: SurveyRepository,
  settingsRepository: SettingsRepository,
  authRepository: AuthRepository,
  connectivityRepository: ConnectivityRepository,
  pdfExportClient: PdfExportClient = PlatformPdfExportClient(),
  clock: Clock = Clock.System,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
  /** Records receipt activity (PDF reports generated and shared); `null` records nothing. */
  private val recordImpactEvent: RecordImpactEventUseCase? = null,
) : ViewModel(viewModelScopeOn(dispatcher)), RecordShareActions {
  /** Builds and delivers the reports of records. */
  private val exporter: RecordReportExporter = RecordPdfReportExporter(pdfExportClient, clock)

  /** Builds the reports, deciding whose submissions each lists. */
  private val generateRecordReport = GenerateRecordReportUseCase(exporter, connectivityRepository)

  /**
   * What reports are built from, as one snapshot. The organizations stay empty: reports don't
   * depend on them.
   */
  private val data: StateFlow<DataCollectionData> =
    combine(
        surveyRepository.observeSurveys(),
        surveyRepository.observeActiveSurveyId().flatMapLatest { id ->
          surveyRepository.observeSurveyContent(id).map { id to it }
        },
        settingsRepository.observeUserSettings(),
        authRepository.observeSession(),
      ) { surveys, (activeId, content), settings, auth ->
        DataCollectionData(
          surveys = surveys,
          activeSurveyId = activeId,
          content = content,
          unitSystem = settings.measurementUnits,
          profile = auth.profile,
        )
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, DataCollectionData())

  private val session = MutableStateFlow(RecordSharingSession())

  val uiState: StateFlow<RecordSharingUiState> =
    combine(data, session) { data, session ->
        buildRecordSharingUiState(data.content.entities, session, exporter.canShareFiles)
      }
      .stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        buildRecordSharingUiState(emptyList(), RecordSharingSession(), exporter.canShareFiles),
      )

  /** The active survey's map features, as of now. */
  private val entities: List<GeospatialEntityItem>
    get() = data.value.content.entities

  /** All submissions (both entity-attached and standalone) in the active survey, as of now. */
  private val submissions: List<SubmissionPreviewItem>
    get() = entities.flatMap { it.submissions } + data.value.content.standaloneSubmissions

  /** Serializes exports; see [exportPdf]. */
  private val pdfExports = Mutex()

  /**
   * Closes the QR code dialog and the Share PDF sheet and drops the export message (used by the
   * workbench's Reset).
   */
  fun reset() {
    session.value = RecordSharingSession()
  }

  override fun openEntityQrCode(entityId: String) {
    session.update { it.copy(activeQrCodeEntityId = entityId) }
  }

  override fun closeEntityQrCode() {
    session.update { it.copy(activeQrCodeEntityId = null) }
  }

  /**
   * Runs [export] once the PDF exports asked for before it are done. Reports load their text
   * asynchronously (string resources), so without the lock a later, shorter report could finish
   * first; this way exports finish in the order they were asked for.
   */
  private fun exportPdf(export: suspend () -> Unit) {
    viewModelScope.launch { pdfExports.withLock { export() } }
  }

  /**
   * Generates a PDF report for the map feature [entityId] in the language selected when called, or
   * returns `null` for unknown IDs. Offline, unless [ignoreOffline], only the signed-in collector's
   * own submissions are included; see [entityForReport].
   */
  suspend fun generateEntityPdf(entityId: String, ignoreOffline: Boolean = false): RecordReport? {
    val current = data.value
    return generateRecordReport.entityReport(
      entityId = entityId,
      entities = current.content.entities,
      collectorEmail = current.profile.email,
      surveyTitle = current.activeSurvey?.title.orEmpty(),
      unitSystem = current.unitSystem,
      ignoreOffline = ignoreOffline,
    )
  }

  /** Generates the submission [submissionId]'s PDF report, or `null` for unknown IDs. */
  suspend fun generateSubmissionPdf(submissionId: String): RecordReport? {
    val current = data.value
    val submission = submissions.firstOrNull { it.id == submissionId } ?: return null
    return generateRecordReport.submissionReport(
      submission = submission,
      surveyTitle = current.activeSurvey?.title.orEmpty(),
      entities = current.content.entities,
    )
  }

  override fun shareEntityPdf(entityId: String) {
    val entity = entities.firstOrNull { it.id == entityId } ?: return
    exportPdf {
      val pdf = generateEntityPdf(entityId, ignoreOffline = false) ?: return@exportPdf
      val receipt = recordReceiptGenerated(entity)
      openPdfSheet(
        pdf,
        receipt,
        SharedPdfSheetState(
          targetId = entity.id,
          shareTitle =
            UiText.Resource(
              Res.string.app_pdf_share_title_map_feature,
              listOf(entity.typeText),
            ),
          subtitle = "${entity.label} • GeoID ${entity.geoId}",
          pdfFileName = pdf.fileName,
          pageCount = pdf.pageCount,
          fileSizeLabel = pdf.sizeLabel,
        ),
      )
    }
  }

  override fun shareSubmissionPdf(submissionId: String) {
    val sub = submissions.firstOrNull { it.id == submissionId } ?: return
    exportPdf {
      val pdf = generateSubmissionPdf(submissionId) ?: return@exportPdf
      val receipt = recordReceiptGenerated(entities.firstOrNull { it.id == sub.entityId })
      openPdfSheet(
        pdf,
        receipt,
        SharedPdfSheetState(
          targetId = sub.id,
          shareTitle =
            UiText.Resource(Res.string.app_pdf_share_title_submission, listOf(sub.formTitle)),
          subtitle = "${collectorNameOf(sub)} • ${sub.updatedAtLabel}",
          pdfFileName = pdf.fileName,
          pageCount = pdf.pageCount,
          fileSizeLabel = pdf.sizeLabel,
        ),
      )
    }
  }

  /**
   * The name of [submission]'s data collector, or the text that stands for it when the submission
   * came without the collector's identity.
   */
  private suspend fun collectorNameOf(submission: SubmissionPreviewItem): String =
    submission.collectorName.ifBlank { getString(Res.string.app_participant_identity_hidden) }

  override fun viewEntityPdf(entityId: String) {
    val entity = entities.firstOrNull { it.id == entityId } ?: return
    exportPdf {
      val pdf = generateEntityPdf(entityId, ignoreOffline = false) ?: return@exportPdf
      recordReceiptGenerated(entity)
      viewPdf(pdf)
    }
  }

  override fun viewSubmissionPdf(submissionId: String) {
    val sub = submissions.firstOrNull { it.id == submissionId } ?: return
    exportPdf {
      val pdf = generateSubmissionPdf(submissionId) ?: return@exportPdf
      recordReceiptGenerated(entities.firstOrNull { it.id == sub.entityId })
      viewPdf(pdf)
    }
  }

  /** Opens [pdf] in the device's PDF viewer, or says so when the device has none. */
  private fun viewPdf(pdf: RecordReport) {
    if (!exporter.preview(pdf)) {
      session.update {
        it.copy(
          pdfExportMessage = UiText.Resource(Res.string.app_pdf_view_failed, listOf(pdf.fileName))
        )
      }
    }
  }

  override fun downloadEntityPdf(entityId: String) =
    downloadEntityPdf(entityId, ignoreOffline = false)

  /**
   * Like [downloadEntityPdf], but with [ignoreOffline] (the web console) the report lists every
   * submission and the receipt is recorded as if online.
   */
  fun downloadEntityPdf(entityId: String, ignoreOffline: Boolean) {
    if (entities.none { it.id == entityId }) return
    exportPdf {
      val pdf = generateEntityPdf(entityId, ignoreOffline = ignoreOffline) ?: return@exportPdf
      savePdf(
        pdf = pdf,
        receipt =
          recordReceiptGenerated(
            entity = entities.firstOrNull { it.id == entityId },
            ignoreOffline = ignoreOffline,
          ),
        ignoreOffline = ignoreOffline,
      )
    }
  }

  override fun downloadSubmissionPdf(submissionId: String) =
    downloadSubmissionPdf(submissionId, ignoreOffline = false)

  /** Like [downloadSubmissionPdf], recording the receipt as if online with [ignoreOffline]. */
  fun downloadSubmissionPdf(submissionId: String, ignoreOffline: Boolean) {
    val entityId = (submissions.firstOrNull { it.id == submissionId } ?: return).entityId
    exportPdf {
      val pdf = generateSubmissionPdf(submissionId) ?: return@exportPdf
      savePdf(
        pdf = pdf,
        receipt =
          recordReceiptGenerated(
            entity = entities.firstOrNull { it.id == entityId },
            ignoreOffline = ignoreOffline,
          ),
        ignoreOffline = ignoreOffline,
      )
    }
  }

  /**
   * Shares the PDF in the Share PDF sheet. Platforms without a share target may save the file
   * instead ([ReportShareOutcome.SAVED]); both count as the receipt being shared and close the
   * sheet. A cancelled share keeps the sheet open so the collector can pick another target.
   */
  override fun shareActivePdf(title: String) {
    val pdf = session.value.activePdf ?: return
    val receipt = session.value.activeReceipt
    exporter.share(pdf, title) { outcome ->
      when (outcome) {
        ReportShareOutcome.SHARED -> {
          recordReceiptShared(receipt)
          closeSharePdfSheet()
        }
        ReportShareOutcome.SAVED -> {
          recordReceiptShared(receipt)
          closeSharePdfSheet()
          session.update {
            it.copy(
              pdfExportMessage = UiText.Resource(Res.string.app_pdf_saved, listOf(pdf.fileName))
            )
          }
        }
        ReportShareOutcome.CANCELLED -> Unit
        ReportShareOutcome.FAILED ->
          session.update {
            it.copy(
              pdfExportMessage =
                UiText.Resource(Res.string.app_pdf_share_failed, listOf(pdf.fileName))
            )
          }
      }
    }
  }

  override fun saveActivePdf() {
    val pdf = session.value.activePdf ?: return
    savePdf(pdf, session.value.activeReceipt)
    closeSharePdfSheet()
  }

  override fun previewActivePdf() {
    val pdf = session.value.activePdf ?: return
    exporter.preview(pdf)
  }

  override fun closeSharePdfSheet() {
    session.update { it.copy(activeSharedPdfSheet = null, activePdf = null, activeReceipt = null) }
  }

  override fun dismissPdfExportMessage() {
    session.update { it.copy(pdfExportMessage = null) }
  }

  private fun openPdfSheet(pdf: RecordReport, receipt: PdfReceipt, sheet: SharedPdfSheetState) {
    session.update {
      it.copy(activePdf = pdf, activeReceipt = receipt, activeSharedPdfSheet = sheet)
    }
  }

  /** Saves [pdf] to the device, recording it as a shared [receipt]. */
  private fun savePdf(pdf: RecordReport, receipt: PdfReceipt?, ignoreOffline: Boolean = false) {
    exporter.save(pdf)
    recordReceiptShared(receipt, ignoreOffline = ignoreOffline)
    session.update {
      it.copy(
        pdfExportMessage =
          UiText.Resource(
            Res.string.app_pdf_saved_with_summary,
            listOf(pdf.fileName, pdf.summaryText),
          )
      )
    }
  }

  // --- Receipt activity ---

  /**
   * Records that a PDF report was generated for [entity] (a map feature's report, or the feature of
   * a submission's report; `null` for a standalone submission) in the active survey, and returns
   * the receipt to record again when it's shared. Only counts and area are recorded, no geometry or
   * personal details. Recorded offline, it uploads on the next sync.
   */
  private fun recordReceiptGenerated(
    entity: GeospatialEntityItem?,
    ignoreOffline: Boolean = false,
  ): PdfReceipt {
    val receipt = PdfReceipt(data.value.activeSurveyId, ImpactCoverage.of(listOfNotNull(entity)))
    recordReceiptEvent(ImpactEventType.RECEIPT_GENERATED, receipt, ignoreOffline = ignoreOffline)
    return receipt
  }

  /** Records that the PDF report [receipt] was shared or saved to the device. */
  private fun recordReceiptShared(receipt: PdfReceipt?, ignoreOffline: Boolean = false) {
    receipt?.let {
      recordReceiptEvent(ImpactEventType.RECEIPT_SHARED, it, ignoreOffline = ignoreOffline)
    }
  }

  /** Records [type] for [receipt], skipping receipts outside any survey (no active survey yet). */
  private fun recordReceiptEvent(
    type: ImpactEventType,
    receipt: PdfReceipt,
    ignoreOffline: Boolean = false,
  ) {
    val record = recordImpactEvent ?: return
    if (receipt.surveyId.isBlank()) return
    viewModelScope.launch {
      record(type, receipt.surveyId, receipt.coverage, ignoreOffline = ignoreOffline)
    }
  }
}
