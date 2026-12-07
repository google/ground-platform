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
package org.openforis.collectone.app

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Who owns and changes UI state, checked over the `ui` packages of the common source sets of
 * `shared/app`, `shared/web`, and `shared/mobile`:
 * - **State types are immutable.** A `…UiState` class is a data class, and the constructor
 *   properties of `…UiState`, `…Session`, and `…Data` data classes are `val`s of read-only types.
 * - **UI state holds no ViewModels.** A `…UiState` class (and any `…State` data class it composes)
 *   has no constructor parameter or property typed as a `*ViewModel`.
 * - **Mutable flows stay private.** A `MutableStateFlow` or `MutableSharedFlow` is a private
 *   property of the class that owns it; others read a `StateFlow` and ask the owner to change it.
 * - **ViewModels hold no Compose state.** A `…ViewModel.kt` file publishes `StateFlow`s, not
 *   `mutableStateOf` and its relatives.
 * - **Views don't see wire types.** Nothing in a `ui` package imports a generated proto type: the
 *   data layer maps them to domain models, and what is left stops at the ViewModel.
 * - **Only ViewModels take repositories or use cases.** Outside `…ViewModel.kt` files, nothing in a
 *   `ui` package takes a `*Repository` or `*UseCase` as a constructor parameter.
 *
 * Each rule has an allowlist for the exceptions that exist today. The lists may only shrink: a test
 * also fails on entries that no longer match, so a fixed exception can't come back unnoticed.
 */
class StateOwnershipArchitectureTest {
  private fun stateTypeViolations(): Set<String> =
    uiFiles
      .flatMap { it.classes(includeNested = true) }
      .flatMap { declaration ->
        val name = declaration.name
        val notData =
          if (name.endsWith("UiState") && !declaration.hasDataModifier) {
            listOf("$name: not a data class")
          } else {
            emptyList()
          }
        val mutableProperties =
          if (declaration.hasDataModifier && STATE_TYPE_NAME.containsMatchIn(name)) {
            declaration.primaryConstructor?.parameters.orEmpty().mapNotNull { parameter ->
              when {
                parameter.isVar -> "$name.${parameter.name}: var"
                MUTABLE_TYPE.containsMatchIn(parameter.type.name) ->
                  "$name.${parameter.name}: ${parameter.type.name}"
                else -> null
              }
            }
          } else {
            emptyList()
          }
        notData + mutableProperties
      }
      .toSet()

  private fun uiStateViewModelViolations(): Set<String> =
    uiFiles
      .flatMap { it.classes(includeNested = true) }
      .filter { declaration ->
        declaration.name.endsWith("UiState") ||
          (declaration.hasDataModifier && declaration.name.endsWith("State"))
      }
      .flatMap { declaration ->
        val name = declaration.name
        val constructors =
          listOfNotNull(declaration.primaryConstructor) + declaration.secondaryConstructors
        val ctorHits =
          constructors
            .flatMap { it.parameters }
            .filter { VIEW_MODEL_TYPE.containsMatchIn(it.type.name) }
            .map { "$name.${it.name}: ${it.type.name}" }
        val bodyHits =
          declaration.properties(includeNested = false).mapNotNull { prop ->
            val typeName = prop.type?.name ?: return@mapNotNull null
            if (VIEW_MODEL_TYPE.containsMatchIn(typeName)) "$name.${prop.name}: $typeName" else null
          }
        ctorHits + bodyHits
      }
      .toSet()

  private fun exposedMutableFlows(): Set<String> =
    uiFiles
      .flatMap { file ->
        val owners = file.classes(includeNested = true) + file.objects(includeNested = true)
        val properties =
          owners
            .flatMap { it.properties(includeNested = false) }
            .filter { MUTABLE_FLOW.containsMatchIn(it.text) && !it.hasPrivateModifier }
            .map { it.name }
        val constructorProperties =
          file
            .classes(includeNested = true)
            .flatMap { it.primaryConstructor?.parameters.orEmpty() }
            .filter { (it.isVal || it.isVar) && !it.text.trimStart().startsWith("private ") }
            .filter { MUTABLE_FLOW.containsMatchIn(it.type.name) }
            .map { it.name }
        (properties + constructorProperties).map { "${file.nameWithExtension}: $it" }
      }
      .toSet()

  private fun viewModelsWithComposeState(): Set<String> =
    uiFiles
      .filter { it.name.endsWith("ViewModel") && COMPOSE_STATE.containsMatchIn(it.text) }
      .map { it.nameWithExtension }
      .toSet()

  private fun filesImportingProtos(): Set<String> =
    uiFiles
      .filter { file ->
        file.imports.any { import -> PROTO_PACKAGES.any { import.name.startsWith(it) } }
      }
      .map { it.nameWithExtension }
      .toSet()

  private fun nonViewModelDomainDependencies(): Set<String> =
    uiFiles
      .filter { !it.name.endsWith("ViewModel") }
      .flatMap { file ->
        file.classes(includeNested = true).flatMap { declaration ->
          val constructors =
            listOfNotNull(declaration.primaryConstructor) + declaration.secondaryConstructors
          constructors
            .flatMap { it.parameters }
            .filter { DOMAIN_DEPENDENCY.containsMatchIn(it.type.name) }
            .map { "${file.nameWithExtension}: ${declaration.name}" }
        }
      }
      .toSet()

  @Test
  fun scopeFindsViewModelsAndStateTypes() {
    SOURCE_ROOTS.forEach { root ->
      val files = uiFiles.filter { it.path.replace('\\', '/').contains("/$root/") }
      assertTrue(files.isNotEmpty(), "No ui files found in $root")
      assertTrue(files.any { it.name.endsWith("ViewModel") }, "No ViewModel found in $root")
      assertTrue(files.any { it.name.endsWith("UiState") }, "No UiState file found in $root")
    }
  }

  @Test
  fun stateTypesAreImmutable() {
    assertNoneBeyond(
      stateTypeAllowlist,
      stateTypeViolations(),
      "UI state must be an immutable data class (vals of read-only types)",
    )
  }

  @Test
  fun uiStatesHoldNoViewModels() {
    assertNoneBeyond(
      uiStateViewModelAllowlist,
      uiStateViewModelViolations(),
      "UI state must hold plain immutable values, not ViewModel instances",
    )
  }

  @Test
  fun mutableFlowsStayWithTheirOwner() {
    assertNoneBeyond(
      exposedMutableFlowAllowlist,
      exposedMutableFlows(),
      "A mutable flow must be private to its owner; expose a StateFlow and an update function",
    )
  }

  @Test
  fun viewModelsHoldNoComposeState() {
    assertNoneBeyond(
      composeStateViewModelAllowlist,
      viewModelsWithComposeState(),
      "A ViewModel publishes its state as a StateFlow, not as Compose mutable state",
    )
  }

  @Test
  fun uiDoesNotImportProtoTypes() {
    assertNoneBeyond(
      protoImportAllowlist,
      filesImportingProtos(),
      "ui/ imports generated proto types; map them to domain models in the data layer",
    )
  }

  @Test
  fun nonViewModelsDoNotTakeRepositoriesOrUseCases() {
    assertNoneBeyond(
      nonViewModelDomainDependencyAllowlist,
      nonViewModelDomainDependencies(),
      "ui/ classes outside ViewModels must not take repositories or use cases",
    )
  }

  @Test
  fun allowlistsHaveNoStaleEntries() {
    val stale =
      (stateTypeAllowlist - stateTypeViolations()) +
        (uiStateViewModelAllowlist - uiStateViewModelViolations()) +
        (exposedMutableFlowAllowlist - exposedMutableFlows()) +
        (composeStateViewModelAllowlist - viewModelsWithComposeState()) +
        (protoImportAllowlist - filesImportingProtos()) +
        (nonViewModelDomainDependencyAllowlist - nonViewModelDomainDependencies())
    assertEquals(emptyList(), stale.sorted(), "Remove these entries from the allowlists")
  }

  private fun assertNoneBeyond(allowlist: Set<String>, found: Set<String>, message: String) {
    val unexpected = (found - allowlist).sorted()
    assertEquals(emptyList(), unexpected, "$message:\n" + unexpected.joinToString("\n"))
  }

  /** State types that aren't immutable data classes yet. */
  private val stateTypeAllowlist: Set<String> = emptySet()

  /** UI state classes (or embedded `*State` data classes) that still hold a `*ViewModel`. */
  private val uiStateViewModelAllowlist: Set<String> =
    setOf(
      // Embedded form runner controller inside DataCollectionUiState.openForm; tracked for removal.
      "OpenFormState.activeFormRunnerViewModel: FormRunnerViewModel"
    )

  /** Mutable flows that another class can reach, keyed `File.kt: property`. */
  private val exposedMutableFlowAllowlist: Set<String> = emptySet()

  /** ViewModels that still hold Compose mutable state. */
  private val composeStateViewModelAllowlist: Set<String> = emptySet()

  /** `ui` files that still import generated proto types. */
  private val protoImportAllowlist: Set<String> =
    setOf(
      // The form being filled in: its definition, records, and field values are the form engine's
      // proto model.
      "DataCollectionActions.kt",
      "DataCollectionSession.kt",
      "DataCollectionUiState.kt",
      "DataCollectionViewModel.kt",
      "FormWizardLaunch.kt",
      "RecordDetailsState.kt",
      "WebMapDrawingHost.kt",
      "WizardFormRunner.kt",
    )

  /** `ui` classes outside ViewModels that still take a repository or use case in a constructor. */
  private val nonViewModelDomainDependencyAllowlist: Set<String> =
    setOf(
      // Session/state helpers intentionally kept outside ViewModels:
      "OverlayTileUrlRefresher.kt: OverlayTileUrlRefresher",
      "SessionCoordinator.kt: SessionCoordinator",
      "SurveyDirectorySearch.kt: SurveyDirectorySearch",
      "SurveyMapUiStateBuilder.kt: SurveyMapUiStateBuilder",
      "SurveyOutcomeActions.kt: SurveyOutcomeCardHolder",
    )

  private companion object {
    val SOURCE_ROOTS = listOf("shared/app", "shared/web", "shared/mobile")

    /** Test doubles (fake repositories and fixtures) expose what tests need to drive them. */
    val TEST_SUPPORT_MODULES = setOf("testing", "ui-testing")

    /** The repository root: the nearest directory above the working directory with the settings. */
    val projectRoot: File =
      generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }

    /**
     * The common source sets under [SOURCE_ROOTS], as paths from the repository root: each root's
     * own and those of the modules nested in it.
     */
    val commonSourceSets: List<String> = SOURCE_ROOTS.flatMap { root ->
      val nested =
        File(projectRoot, root).listFiles().orEmpty().filter {
          it.isDirectory && it.name !in TEST_SUPPORT_MODULES
        }
      (listOf(File(projectRoot, root)) + nested)
        .map { File(it, "src/commonMain/kotlin") }
        .filter { it.isDirectory }
        .map { it.relativeTo(projectRoot).invariantSeparatorsPath }
        .sorted()
    }

    /**
     * Kotlin files in `ui` packages of the common source sets. Parsed once for the class: the tests
     * share it, and parsing every module per test exhausts the test worker's memory.
     */
    val uiFiles: List<KoFileDeclaration> by lazy {
      commonSourceSets
        .flatMap { Konsist.scopeFromDirectory(it).files }
        .filter { file -> file.packagee?.name?.let { UI_PACKAGE.containsMatchIn(it) } == true }
    }

    /** A `ui` segment in the package name: `….app.ui.map`, `….web.ui`, `….mobile.ui.navigation`. */
    val UI_PACKAGE = Regex("""\.ui(\.|$)""")

    val STATE_TYPE_NAME = Regex("""(UiState|Session|Data)$""")

    val MUTABLE_TYPE = Regex("""\b(Mutable(List|Map|Set|Collection)|ArrayList|HashMap|HashSet)\b""")

    val MUTABLE_FLOW = Regex("""\bMutable(State|Shared)Flow\b""")

    val COMPOSE_STATE = Regex("""\bmutable(\w*StateOf|StateListOf|StateMapOf)\(""")

    val PROTO_PACKAGES = listOf("openforis.collectone.v1.")

    val DOMAIN_DEPENDENCY = Regex("""\b\w+(Repository|UseCase)\b""")

    val VIEW_MODEL_TYPE = Regex("""\b\w*ViewModels?\b""")
  }
}
