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

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Guards the client technical docs in `docs/technical/client/` against stale backticked file paths
 * (`.kt`, `.proto`, `.md`, `.gradle.kts`) and PascalCase symbol names (types, composables, proto
 * messages/services/RPCs).
 *
 * External/stdlib/framework types and illustrative architecture role names live in
 * [SYMBOL_ALLOWLIST]. The allowlist is shrink-only: removing a reference from the docs without
 * removing its entry here also fails the test.
 */
class DocsSymbolGuardrailTest {
  private val repoRoot = File("../..").canonicalFile
  private val docsDir = File(repoRoot, "docs/technical/client")

  private data class BacktickRef(val doc: File, val line: Int, val token: String)

  private data class RepoIndex(
    val relativePaths: Set<String>,
    val basenames: Set<String>,
    val declaredSymbols: Set<String>,
  )

  private val docFiles: List<File> by lazy {
    docsDir.listFiles { file -> file.isFile && file.extension == "md" }.orEmpty().sorted()
  }

  private val repoIndex: RepoIndex by lazy { indexRepository() }

  private fun indexRepository(): RepoIndex {
    val relativePaths = mutableSetOf<String>()
    val basenames = mutableSetOf<String>()
    val symbols = mutableSetOf<String>()

    repoRoot
      .walkTopDown()
      .onEnter { dir -> dir.name !in IGNORED_DIRS }
      .filter { it.isFile }
      .forEach { file ->
        val rel = file.relativeTo(repoRoot).invariantSeparatorsPath
        relativePaths += rel
        basenames += file.name
        when (file.extension) {
          "kt" -> collectKotlinSymbols(file, symbols)
          "proto" -> collectProtoSymbols(file, symbols)
        }
      }

    return RepoIndex(relativePaths, basenames, symbols)
  }

  private fun collectKotlinSymbols(file: File, out: MutableSet<String>) {
    file.forEachLine { line ->
      KOTLIN_TYPE_DECL.find(line)?.let { match -> out += match.groupValues[1] }
      KOTLIN_MEMBER_DECL.find(line)?.let { match -> out += match.groupValues[1] }
    }
  }

  private fun collectProtoSymbols(file: File, out: MutableSet<String>) {
    file.forEachLine { line ->
      PROTO_DECL.find(line)?.let { match -> out += match.groupValues[1] }
      PROTO_SERVICE.find(line)?.let { match ->
        val name = match.groupValues[1]
        out += "${name}Client"
        out += "${name}Server"
      }
    }
  }

  private fun inlineBacktickRefs(): List<BacktickRef> = docFiles.flatMap { doc ->
    var inFence = false
    buildList {
      doc.readLines().forEachIndexed { idx, line ->
        if (line.trimStart().startsWith("```")) {
          inFence = !inFence
          return@forEachIndexed
        }
        if (inFence) return@forEachIndexed
        INLINE_BACKTICK.findAll(line).forEach { match ->
          val token = match.groupValues[1].trim()
          if (token.isNotEmpty()) add(BacktickRef(doc, idx + 1, token))
        }
      }
    }
  }

  private fun stripLocationSuffix(token: String): String =
    LINE_SUFFIX.replace(token.substringBefore('#'), "")

  private fun fileExists(doc: File, path: String): Boolean {
    if ('/' !in path) return path in repoIndex.basenames
    if (path in repoIndex.relativePaths) return true
    val suffix = "/$path"
    if (repoIndex.relativePaths.any { it.endsWith(suffix) }) return true
    val relativeToDoc = doc.parentFile.resolve(path).canonicalFile
    return relativeToDoc.startsWith(repoRoot) &&
      relativeToDoc.relativeTo(repoRoot).invariantSeparatorsPath in repoIndex.relativePaths
  }

  private fun pascalSymbolsOf(token: String): List<String> {
    if (hasNonSymbolExtension(token)) return emptyList()
    val withoutCall = TRAILING_CALL.replace(TRAILING_GENERICS.replace(token, ""), "")
    val rawNames =
      when {
        PASCAL_CHAIN.matches(withoutCall) -> withoutCall.split('.')
        QUALIFIED_MEMBER.matches(withoutCall) -> listOf(withoutCall.substringBefore('.'))
        else -> emptyList()
      }
    return rawNames.filter { name -> name.length > 2 && name.any { it.isLowerCase() } }
  }

  private fun hasNonSymbolExtension(token: String): Boolean = NON_SYMBOL_EXTENSIONS.any { ext ->
    stripLocationSuffix(token).endsWith(ext)
  }

  private fun referencedUnresolvedSymbols(): Map<String, List<String>> {
    val unresolved = linkedMapOf<String, MutableList<String>>()
    for (ref in inlineBacktickRefs()) {
      for (symbol in pascalSymbolsOf(ref.token)) {
        if (symbol !in repoIndex.declaredSymbols) {
          unresolved
            .getOrPut(symbol) { mutableListOf() }
            .add("${ref.doc.name}:${ref.line} (`${ref.token}`)")
        }
      }
    }
    return unresolved
  }

  @Test
  fun clientDocsDirectoryHasMarkdownFiles() {
    assertTrue(docFiles.isNotEmpty(), "No markdown files found in $docsDir (run from shared/app)")
    assertTrue(repoIndex.declaredSymbols.isNotEmpty(), "No Kotlin/proto symbols indexed")
  }

  @Test
  fun backtickedFilePathsExistInRepository() {
    val missing =
      inlineBacktickRefs()
        .mapNotNull { ref ->
          val clean = stripLocationSuffix(ref.token)
          val isTrackedFile =
            TRACKED_FILE_REF.matches(clean) && clean.none { it in PLACEHOLDER_CHARS }
          if (isTrackedFile && !fileExists(ref.doc, clean)) {
            "${ref.doc.name}:${ref.line}: `${ref.token}`"
          } else {
            null
          }
        }
        .sorted()
    assertEquals(
      emptyList(),
      missing,
      "Stale file paths in docs/technical/client/*.md:\n${missing.joinToString("\n")}",
    )
  }

  @Test
  fun backtickedPascalCaseSymbolsResolveInRepository() {
    val unresolved = referencedUnresolvedSymbols()
    val unexpected =
      (unresolved.keys - SYMBOL_ALLOWLIST).sorted().map { symbol ->
        val sample = unresolved.getValue(symbol).take(3).joinToString(", ")
        "$symbol -> $sample"
      }
    assertEquals(
      emptyList(),
      unexpected,
      "Unresolved PascalCase symbols in docs/technical/client/*.md (fix the doc or add an " +
        "external/illustrative entry to SYMBOL_ALLOWLIST):\n${unexpected.joinToString("\n")}",
    )
  }

  @Test
  fun symbolAllowlistHasNoStaleEntries() {
    val unresolved = referencedUnresolvedSymbols().keys
    val stale = (SYMBOL_ALLOWLIST - unresolved).sorted()
    assertEquals(emptyList(), stale, "Remove stale entries from SYMBOL_ALLOWLIST")
  }

  private companion object {
    val IGNORED_DIRS = setOf(".git", ".gradle", ".idea", ".kotlin", "build", "node_modules")
    val PLACEHOLDER_CHARS = setOf('*', '<', '>', '{', '}')
    val INLINE_BACKTICK = Regex("""`([^`\n]+)`""")
    val LINE_SUFFIX = Regex(""":\d+(?:-\d+)?$""")
    val TRACKED_FILE_REF = Regex("""^[A-Za-z0-9_./*\-<>]+\.(?:kt|proto|md|gradle\.kts)$""")
    val TRAILING_GENERICS = Regex("""<[^<>]*>$""")
    val TRAILING_CALL = Regex("""\([^)]*\)$""")
    val PASCAL_CHAIN = Regex("""^[A-Z][A-Za-z0-9]*(?:\.[A-Z][A-Za-z0-9]*)*$""")
    val QUALIFIED_MEMBER = Regex("""^[A-Z][A-Za-z0-9]+(?:\.[A-Za-z_][A-Za-z0-9_]*)+$""")

    val NON_SYMBOL_EXTENSIONS =
      listOf(
        ".kt",
        ".proto",
        ".md",
        ".gradle.kts",
        ".json",
        ".sql",
        ".sq",
        ".xml",
        ".js",
        ".ts",
        ".mjs",
        ".yml",
        ".yaml",
        ".properties",
        ".toml",
        ".sh",
        ".svg",
        ".png",
        ".html",
        ".css",
        ".txt",
      )

    private const val KOTLIN_PREFIX =
      """^\s*(?:@[A-Za-z0-9_.]+(?:\([^)]*\))?\s+)*""" +
        """(?:(?:public|internal|private|protected|sealed|data|value|inline|open|abstract|""" +
        """final|enum|annotation|expect|actual|fun|companion|inner|suspend|override|operator|""" +
        """infix|tailrec|external|const)\s+)*"""

    /** Matches Kotlin class, interface, object, and typealias declarations. */
    val KOTLIN_TYPE_DECL =
      Regex("""$KOTLIN_PREFIX(?:class|interface|object|typealias)\s+([A-Z][A-Za-z0-9_]*)\b""")

    /**
     * Matches PascalCase `fun`/`val`/`var` declarations (such as `@Composable` functions and
     * `CompositionLocal`s) while excluding extension receiver types like `fun String.foo()`.
     */
    val KOTLIN_MEMBER_DECL =
      Regex(
        """$KOTLIN_PREFIX(?:fun|val|var)\s+(?:<[^>]+>\s+)?""" +
          """(?:[A-Za-z0-9_.*<>?,]+\.)?([A-Z][A-Za-z0-9_]*)(?=\s*(?:[(:=,{]|by\b|where\b|$))"""
      )

    val PROTO_DECL = Regex("""^\s*(?:message|enum|service|rpc)\s+([A-Z][A-Za-z0-9_]*)\b""")
    val PROTO_SERVICE = Regex("""^\s*service\s+([A-Z][A-Za-z0-9_]*)\b""")

    /**
     * External/stdlib/framework types, generated descriptors, UI labels, and illustrative role
     * names that appear in backticks inside `docs/technical/client/` Markdown files. Shrink-only.
     */
    val SYMBOL_ALLOWLIST =
      setOf(
        // Kotlin stdlib, coroutines, datetime, and JVM types.
        "CancellationException",
        "Clock",
        "Flow",
        "Job",
        "LocalDate",
        "LocalDateTime",
        "MutableSharedFlow",
        "MutableStateFlow",
        "StateFlow",
        "String",
        "System",
        "Throwable",
        "TimeZone",
        "Timestamp",
        // Compose, AndroidX Navigation, Lifecycle, and Material 3 types.
        "DatePicker",
        "NavController",
        "NavHost",
        "NavigationBackHandler",
        "NavigationEventDispatcher",
        "SavedStateHandle",
        "ViewModel",
        "ViewModelStore",
        "ViewModelStoreOwner",
        // SQLDelight drivers.
        "AndroidSqliteDriver",
        "JdbcSqliteDriver",
        "NativeSqliteDriver",
        "WebWorkerDriver",
        // Platform / browser APIs.
        "CLLocation",
        "Collator",
        "Intl",
        "LocationManager",
        "MediaRecorder",
        // Generated resources and build-time schemas (not checked-in .kt files).
        "Res",
        "StoredRecordsProtoSchema",
        // Kermit severity names and backticked UI/screen labels.
        "Debug",
        "Info",
        "Start",
        // Generic architecture role names and illustrative examples in architecture.md.
        "Client",
        "DataSource",
        "DeviceClient",
        "HapticFeedbackClient",
        "Interactor",
        "LocationFix",
        "LocationProvider",
        "Provider",
        "Repository",
        "RepositoryImpl",
        "Screen",
        "UiPlatformLauncher",
        "UiState",
        "UseCase",
        "View",
        "Widget",
      )
  }
}
