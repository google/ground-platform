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
 * Ensures seed JSON under `server/src/main/resources/seed/` and Kotlin test/seed source files only
 * use RFC 2606 / RFC 6761 reserved example domains (`example.org`, `example.com`, `example.net`,
 * `*.example`, `*.example.org`, `*.example.com`, `*.example.net`, `*.invalid`, `*.test`,
 * `localhost`) for email addresses, so real user or organization domains never leak into fixtures.
 *
 * For Kotlin files, only string literals (single-line and raw triple-quoted) are scanned so label
 * qualifiers like `this@MyTest.prop` and annotations are ignored.
 */
class ReservedDomainGuardrailTest {
  private val repoRoot = File("../..").canonicalFile
  private val seedDir = File(repoRoot, "server/src/main/resources/seed")

  private fun targetFiles(): List<File> {
    val files = mutableListOf<File>()
    repoRoot
      .walkTopDown()
      .onEnter { dir -> dir.name !in IGNORED_DIRS }
      .filter { it.isFile }
      .forEach { file ->
        val rel = file.relativeTo(repoRoot).invariantSeparatorsPath
        val isSeedResource = rel.startsWith("server/src/main/resources/seed/")
        val isTestOrSeedKotlin =
          file.extension == "kt" &&
            (TEST_SOURCE_SET.containsMatchIn(rel) ||
              "/testing/" in rel ||
              "/ui-testing/" in rel ||
              "/seed/" in rel ||
              "Seed" in file.name)
        if (isSeedResource || isTestOrSeedKotlin) {
          files += file
        }
      }
    return files.sortedBy { it.invariantSeparatorsPath }
  }

  private fun emailMatchesIn(file: File): List<Pair<String, String>> {
    val text = file.readText()
    val chunks =
      if (file.extension == "kt") {
        KOTLIN_STRING_LITERAL.findAll(text).map { it.value }
      } else {
        sequenceOf(text)
      }
    return chunks
      .flatMap { chunk ->
        EMAIL_PATTERN.findAll(chunk).map { match ->
          match.value to match.groupValues[2].lowercase()
        }
      }
      .filterNot { (_, domain) -> domain.startsWith('.') || ".." in domain }
      .toList()
  }

  private fun isReservedDomain(domain: String): Boolean =
    domain in RESERVED_EXACT_DOMAINS || RESERVED_SUFFIXES.any { domain.endsWith(it) }

  @Test
  fun scopeFindsSeedJsonAndTestEmails() {
    assertTrue(seedDir.isDirectory, "Missing seed dir $seedDir (run from shared/app)")
    val files = targetFiles()
    assertTrue(
      files.any { it.extension == "json" },
      "Expected seed JSON files under server/src/main/resources/seed/",
    )
    val totalEmails = files.sumOf { emailMatchesIn(it).size }
    assertTrue(totalEmails > 0, "Expected at least one email address across ${files.size} files")
  }

  @Test
  fun seedAndTestEmailsUseReservedDomains() {
    val offenders =
      targetFiles().flatMap { file ->
        val rel = file.relativeTo(repoRoot).invariantSeparatorsPath
        emailMatchesIn(file)
          .filterNot { (_, domain) -> isReservedDomain(domain) }
          .map { (email, domain) -> "$rel: $email ($domain)" }
      }
    assertEquals(
      emptyList(),
      offenders,
      "Non-reserved email domains found in seed/test files (use RFC 2606 reserved domains such " +
        "as example.org / *.example / *.test):\n${offenders.joinToString("\n")}",
    )
  }

  private companion object {
    val IGNORED_DIRS = setOf(".git", ".gradle", ".idea", ".kotlin", "build", "node_modules")
    val TEST_SOURCE_SET = Regex("""/src/[A-Za-z]*[Tt]est/""")
    val KOTLIN_STRING_LITERAL = Regex("\"\"\"[\\s\\S]*?\"\"\"|\"(?:[^\"\\\\\\n]|\\\\.)*\"")
    val EMAIL_PATTERN =
      Regex(
        """([A-Za-z0-9._%+\-$}{]+)@([A-Za-z0-9][A-Za-z0-9.\-]*\.[A-Za-z]{2,}|localhost)(?![A-Za-z0-9.\-])"""
      )

    val RESERVED_EXACT_DOMAINS = setOf("example.org", "example.com", "example.net", "localhost")
    val RESERVED_SUFFIXES =
      setOf(".example", ".example.org", ".example.com", ".example.net", ".invalid", ".test")
  }
}
