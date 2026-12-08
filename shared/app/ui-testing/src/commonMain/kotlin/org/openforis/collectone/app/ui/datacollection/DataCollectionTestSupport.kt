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

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import org.koin.core.parameter.parametersOf
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.openforis.collectone.app.client.auth.FakeAuthClient
import org.openforis.collectone.app.client.pdf.PdfExportClient
import org.openforis.collectone.app.client.pdf.PdfExportResult
import org.openforis.collectone.app.data.datasource.device.AuthDataSource
import org.openforis.collectone.app.data.datasource.local.store.InMemoryLocalStore
import org.openforis.collectone.app.data.datasource.local.store.seededStore
import org.openforis.collectone.app.data.repository.AuthRepositoryImpl
import org.openforis.collectone.app.data.repository.ImpactEventRepositoryImpl
import org.openforis.collectone.app.data.repository.InMemorySelectionRepository
import org.openforis.collectone.app.data.repository.LocalStoreTransactionRunner
import org.openforis.collectone.app.data.repository.LocationRepositoryImpl
import org.openforis.collectone.app.data.repository.MutationRepositoryImpl
import org.openforis.collectone.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.app.data.repository.SettingsRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyEditorRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.app.data.seed.backend.SampleFallbackForms
import org.openforis.collectone.app.di.dataCollectionModule
import org.openforis.collectone.app.domain.repository.AuthRepository
import org.openforis.collectone.app.domain.repository.ConnectivityRepository
import org.openforis.collectone.app.domain.repository.LocationRepository
import org.openforis.collectone.app.domain.repository.OrganizationRepository
import org.openforis.collectone.app.domain.repository.SelectionRepository
import org.openforis.collectone.app.domain.repository.SettingsRepository
import org.openforis.collectone.app.domain.repository.SubmissionAttachmentRepository
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.app.domain.usecase.LaunchFormUseCase
import org.openforis.collectone.app.domain.usecase.RecordImpactEventUseCase
import org.openforis.collectone.app.domain.usecase.ResolveFormDefForLaunchUseCase
import org.openforis.collectone.app.domain.usecase.submission.CompleteFormSubmissionUseCase
import org.openforis.collectone.app.testing.FakeClock
import org.openforis.collectone.app.testing.awaitItemMatching
import org.openforis.collectone.app.ui.text.UiText

/**
 * [PdfExportClient] that records every call instead of touching the platform. [share] answers with
 * [nextShareResult] straight away, and [preview] with [nextPreviewOpens].
 */
class RecordingPdfExportClient(override val canShareFiles: Boolean = true) : PdfExportClient {
  val saved = mutableListOf<String>()
  /** The bytes of each file in [saved], in the same order. */
  val savedBytes = mutableListOf<ByteArray>()
  val previewed = mutableListOf<String>()
  val shared = mutableListOf<Pair<String, String>>()
  var nextShareResult: PdfExportResult = PdfExportResult.SHARED

  /** Whether the next [preview] finds a viewer to open the file in. */
  var nextPreviewOpens: Boolean = true

  override fun save(fileName: String, bytes: ByteArray) {
    saved += fileName
    savedBytes += bytes
  }

  override fun preview(fileName: String, bytes: ByteArray): Boolean {
    previewed += fileName
    return nextPreviewOpens
  }

  override fun share(
    fileName: String,
    title: String,
    bytes: ByteArray,
    onResult: (PdfExportResult) -> Unit,
  ) {
    shared += fileName to title
    onResult(nextShareResult)
  }
}

/**
 * A [DataCollectionViewModel] and a [RecordSharingViewModel] over the seeded sample data, with a
 * [RecordingPdfExportClient], a [RecordImpactEventUseCase] writing to the same store, and a fixed
 * [FakeClock]. Tests collect the events with Turbine. Build it outside `runNow`, like other
 * ViewModel fixtures.
 */
class DataCollectionFixture(
  val store: InMemoryLocalStore = seededStore(),
  val pdfExportClient: RecordingPdfExportClient = RecordingPdfExportClient(),
  val authClient: FakeAuthClient = FakeAuthClient(),
  /** Keeps the media of submissions, as the mobile apps do; null keeps none, as on the web. */
  submissionAttachments: SubmissionAttachmentRepository? = null,
) {
  val surveyRepository = SurveyRepositoryImpl(store)
  val locationRepository = LocationRepositoryImpl()
  val connectivity = ConnectivityRepository()
  val authRepository = AuthRepositoryImpl(AuthDataSource(client = authClient))
  val impactEventRepository = ImpactEventRepositoryImpl(store)
  private var nextImpactEventId = 0
  val recordImpactEvent =
    RecordImpactEventUseCase(
      impactEventRepository = impactEventRepository,
      surveyRepository = surveyRepository,
      surveyEditorRepository = SurveyEditorRepositoryImpl(store),
      authRepository = authRepository,
      connectivityRepository = connectivity,
      clock = FakeClock(Instant.parse("2026-10-01T09:00:00Z")),
      newId = { "impact-${++nextImpactEventId}" },
    )
  private val resolveFormDef = ResolveFormDefForLaunchUseCase(SampleFallbackForms)

  val selectionRepository = InMemorySelectionRepository()

  /** The device clock new submissions record as their `clientUpdatedAt`. */
  val submissionClock = FakeClock(Instant.parse("2026-10-01T09:30:00Z"))
  private val koin = koinApplication {
    modules(
      module {
        single<SurveyRepository> { surveyRepository }
        single<SettingsRepository> { SettingsRepositoryImpl(store) }
        single<AuthRepository> { authRepository }
        single<LocationRepository> { locationRepository }
        single<ConnectivityRepository> { connectivity }
        single<OrganizationRepository> { OrganizationRepositoryImpl(store) }
        single<SelectionRepository> { selectionRepository }
        single<PdfExportClient> { pdfExportClient }
        single<Clock> { FakeClock(Instant.fromEpochMilliseconds(1_700_000_000_000L)) }
        factory { recordImpactEvent }
        factory { resolveFormDef }
        factory { LaunchFormUseCase(get()) }
        factory {
          CompleteFormSubmissionUseCase(
            surveyRepository = get(),
            mutationRepository = MutationRepositoryImpl(store),
            transactionRunner = LocalStoreTransactionRunner(store),
            answerDisplay = WizardAnswerDisplay,
            clock = submissionClock,
            resolveFormDefForLaunchUseCase = get(),
            attachmentRepository = submissionAttachments,
          )
        }
      },
      dataCollectionModule,
    )
  }
    .koin
  val viewModel: DataCollectionViewModel = koin.get { parametersOf(SavedStateHandle()) }
  val uiState
    get() = viewModel.uiState.value

  /** Record sharing over the same store, with [pdfExportClient] and [recordImpactEvent]. */
  val sharing: RecordSharingViewModel = koin.get()
  val sharingUiState
    get() = sharing.uiState.value
}

/**
 * This ViewModel's state once [predicate] holds. A PDF export loads the report's text (string
 * resources) on other threads, so tests wait for its outcome instead of reading the state right
 * after asking for it. Call from `runTest`.
 */
suspend fun RecordSharingViewModel.awaitUiState(
  predicate: (RecordSharingUiState) -> Boolean
): RecordSharingUiState {
  lateinit var matching: RecordSharingUiState
  uiState.test(timeout = 10.seconds) {
    matching = awaitItemMatching(predicate)
    cancelAndIgnoreRemainingEvents()
  }
  return matching
}

/** The Share PDF sheet, once the PDF asked for with `share…Pdf` is generated. */
suspend fun RecordSharingViewModel.awaitSharedPdfSheet(): SharedPdfSheetState =
  checkNotNull(awaitUiState { it.activeSharedPdfSheet != null }.activeSharedPdfSheet)

/** The PDF export message, once a PDF asked for with `download…Pdf` is saved. */
suspend fun RecordSharingViewModel.awaitPdfExportMessage(): UiText =
  checkNotNull(awaitUiState { it.pdfExportMessage != null }.pdfExportMessage)
