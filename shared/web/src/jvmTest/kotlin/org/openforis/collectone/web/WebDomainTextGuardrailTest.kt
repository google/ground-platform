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
package org.openforis.collectone.web

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoClassDeclaration
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Guardrails keeping user-visible text out of `:shared:web:domain` (matching
 * `DomainTextGuardrailTest` in `:shared:app`, plus function return-type and sentence checks):
 * - Domain types expose no `String` property named like display text (`label`, `message`,
 *   `description`, `reason`, `summary`, or `noun`), except user-authored data in
 *   [displayTextAllowlist] (shrink-only).
 * - Domain code writes no unit symbols after a number (`"$meters m"`, `"4 ha"`).
 * - Domain validation/diagnostic functions named like `*Error`, `*Reason`, `*Message`, `*Warning`,
 *   or `*Notice` return typed domain models (`DomainMessage`, sealed interfaces, or enums), never
 *   `String` or `String?`.
 * - Non-comment code in `:shared:web:domain` contains no hardcoded multi-word sentence literals
 *   (ending in `.`, `?`, or `!`), except starter user-editable draft templates in
 *   [sentenceLiteralAllowlist] (shrink-only).
 */
class WebDomainTextGuardrailTest {
  private val webDomainSource = "shared/web/domain/src/commonMain/kotlin"
  private val displayTextName = Regex("""(?i)(label|message|description|reason|summary|noun)$""")
  private val errorFunctionName = Regex("""(?i)(error|reason|message|warning|notice)$""")
  private val unitAfterNumber =
    Regex("""(\d|\$\{[^}"]*}|\$\w+)\s?(m|km|ft|mi|ha|acres?|km²|m²)(?![\p{L}\d²])""")
  private val stringLiteral = Regex(""""(?:[^"\\\n]|\\.)*"""")
  private val blockComment = Regex("""/\*[\s\S]*?\*/""")
  private val lineComment = Regex("""(?m)//.*$""")

  /** User-authored or derived data properties in `:shared:web:domain`, keyed `Class.property`. */
  private val displayTextAllowlist: Set<String> =
    setOf(
      "ColumnPrefixGroup.wildcardLabel",
      "ImpactBreakdownItem.label",
      "ImpactIndicator.label",
      "LinkedColumn.label",
      "Single.groupLabel",
    )

  /** Starter user-editable draft content literals (not UI chrome/errors); shrink-only. */
  private val sentenceLiteralAllowlist: Set<String> =
    setOf(
      "ConfigureWizardSurveyDraftUseCase.kt: Sample plots generated from a statistical sample design.",
      "SamplePlotLayers.kt: Sample plots generated from a statistical sample design.",
      "SurveyWizardModels.kt: the organizing institution under its data governance policy.",
      "SurveyWizardModels.kt: restrict, or withdraw consent at any time.",
      "WizardStarterContent.kt: Sample plots generated from a statistical sample design.",
      "WizardStarterContent.kt: What is the primary land cover?",
    )

  /**
   * Functions matching [errorFunctionName] that return user-editable draft text rather than a UI
   * error/notice; shrink-only.
   */
  private val errorFunctionAllowlist: Set<String> =
    setOf("SurveyWizardModels.kt:collectorConsentNotice")

  private fun webDomainFiles(): List<KoFileDeclaration> =
    Konsist.scopeFromDirectory(webDomainSource).files

  private fun KoClassDeclaration.stringProperties(): List<String> {
    val constructorProperties =
      primaryConstructor
        ?.parameters
        .orEmpty()
        .filter { it.isVal || it.isVar }
        .filter { it.type.name.removeSuffix("?") == "String" }
        .map { it.name }
    val bodyProperties =
      properties(includeNested = false)
        .filter { it.type?.name?.removeSuffix("?") == "String" }
        .map { it.name }
    return (constructorProperties + bodyProperties).distinct()
  }

  private fun displayTextProperties(): Set<String> =
    Konsist.scopeFromDirectory(webDomainSource)
      .classes(includeNested = true)
      .flatMap { declaration ->
        declaration
          .stringProperties()
          .filter { displayTextName.containsMatchIn(it) }
          .map { "${declaration.name}.$it" }
      }
      .toSet()

  private fun unitTexts(): Set<String> =
    webDomainFiles()
      .flatMap { file ->
        stringLiteral.findAll(file.codeWithoutComments()).flatMap { literal ->
          Regex("""(?:\S+\s)?\S*?""" + unitAfterNumber.pattern).findAll(literal.value).map {
            "${file.nameWithExtension}: ${it.value.trim()}"
          }
        }
      }
      .toSet()

  private fun stringReturningErrorFunctions(): List<String> =
    Konsist.scopeFromDirectory(webDomainSource)
      .functions(includeNested = true)
      .filter { errorFunctionName.containsMatchIn(it.name) }
      .filter { it.returnType?.name?.removeSuffix("?") == "String" }
      .map { "${it.containingFile.nameWithExtension}:${it.name}" }
      .sorted()

  private fun sentenceLiterals(): Set<String> =
    webDomainFiles()
      .flatMap { file ->
        stringLiteral.findAll(file.codeWithoutComments()).mapNotNull { match ->
          val content = match.value.substring(1, match.value.length - 1).trim()
          val words = content.split(Regex("""\s+""")).filter { it.isNotEmpty() }
          val endsLikeSentence =
            content.endsWith('.') || content.endsWith('?') || content.endsWith('!')
          if (words.size >= 3 && endsLikeSentence && !content.startsWith('^')) {
            "${file.nameWithExtension}: $content"
          } else {
            null
          }
        }
      }
      .toSet()

  private fun KoFileDeclaration.codeWithoutComments(): String =
    text.replace(blockComment, "").replace(lineComment, "")

  @Test
  fun scopeFindsWebDomainClasses() {
    assertTrue(
      Konsist.scopeFromDirectory(webDomainSource).classes().isNotEmpty(),
      "No classes found in $webDomainSource",
    )
  }

  @Test
  fun webDomainTypesExposeNoDisplayText() {
    val unexpected = (displayTextProperties() - displayTextAllowlist).sorted()
    assertEquals(
      emptyList(),
      unexpected,
      "Web domain types expose display text; return semantic data (an enum or DomainMessage) " +
        "and localize it in shared/web/ui-common ui/text instead:\n" +
        unexpected.joinToString("\n"),
    )
  }

  @Test
  fun displayTextAllowlistHasNoStaleEntries() {
    val stale = (displayTextAllowlist - displayTextProperties()).sorted()
    assertEquals(emptyList(), stale, "Remove these entries from displayTextAllowlist")
  }

  @Test
  fun webDomainWritesNoUnitSymbols() {
    val unexpected = unitTexts().sorted()
    assertEquals(
      emptyList(),
      unexpected,
      "Web domain writes unit symbols; return a Measurement and name its unit in ui/text instead:\n" +
        unexpected.joinToString("\n"),
    )
  }

  @Test
  fun webDomainErrorFunctionsDoNotReturnStrings() {
    val unexpected = (stringReturningErrorFunctions().toSet() - errorFunctionAllowlist).sorted()
    assertEquals(
      emptyList(),
      unexpected,
      "Web domain validation/error functions must return typed errors or DomainMessage, " +
        "not raw String values:\n" +
        unexpected.joinToString("\n"),
    )
  }

  @Test
  fun errorFunctionAllowlistHasNoStaleEntries() {
    val stale = (errorFunctionAllowlist - stringReturningErrorFunctions().toSet()).sorted()
    assertEquals(emptyList(), stale, "Remove these entries from errorFunctionAllowlist")
  }

  @Test
  fun webDomainHasNoHardcodedSentenceLiterals() {
    val unexpected = (sentenceLiterals() - sentenceLiteralAllowlist).sorted()
    assertEquals(
      emptyList(),
      unexpected,
      "Web domain contains hardcoded sentence literals; return a typed error or DomainMessage " +
        "and resolve display text in shared/web/ui-common ui/text instead:\n" +
        unexpected.joinToString("\n"),
    )
  }

  @Test
  fun sentenceLiteralAllowlistHasNoStaleEntries() {
    val stale = (sentenceLiteralAllowlist - sentenceLiterals()).sorted()
    assertEquals(emptyList(), stale, "Remove these entries from sentenceLiteralAllowlist")
  }
}
