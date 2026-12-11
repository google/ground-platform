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
package org.openforis.collectone.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.ExternalModuleDependency
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.file.RegularFile
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.withType
import org.gradle.process.CommandLineArgumentProvider

/**
 * Writes the resolved Gradle project-to-project dependency graph for every included subproject to
 * [outputFile] so architecture guardrail tests (such as `ModuleGraphTest`) can inspect real Gradle
 * dependencies instead of regex-parsing `build.gradle.kts`.
 */
abstract class WriteModuleGraphTask : DefaultTask() {
  @get:Input abstract val moduleGraphText: Property<String>

  @get:OutputFile abstract val outputFile: RegularFileProperty

  @TaskAction
  fun writeGraph() {
    val file = outputFile.get().asFile
    file.parentFile.mkdirs()
    file.writeText(moduleGraphText.get())
  }
}

/**
 * Configuration-cache-safe argument provider that wires [WriteModuleGraphTask.outputFile] as an
 * input file and passes its path to JVM tests via `-Dcollectone.moduleGraphFile=...`.
 */
internal class ModuleGraphArgumentProvider(
  @get:InputFile @get:PathSensitive(PathSensitivity.RELATIVE) val graphFile: Provider<RegularFile>
) : CommandLineArgumentProvider {
  override fun asArguments(): Iterable<String> =
    listOf("-Dcollectone.moduleGraphFile=${graphFile.get().asFile.absolutePath}")
}

/**
 * `collectone.module.graph`: registers `writeModuleGraph`, which captures every included
 * subproject's direct project dependencies (split into production `main` vs `test` buckets) and
 * Compose plugin/dependency usage once all projects are evaluated, and passes the generated file to
 * this module's JVM `Test` tasks.
 */
class ModuleGraphConventionPlugin : Plugin<Project> {
  override fun apply(target: Project): Unit =
    with(target) {
      val graphOutput = layout.buildDirectory.file("generated/module-graph/module-graph.txt")
      val writeModuleGraph =
        tasks.register<WriteModuleGraphTask>("writeModuleGraph") { outputFile.set(graphOutput) }

      gradle.projectsEvaluated {
        val serialized = buildModuleGraphText(rootProject)
        writeModuleGraph.configure { moduleGraphText.set(serialized) }
      }

      tasks.withType<Test>().configureEach {
        jvmArgumentProviders.add(
          ModuleGraphArgumentProvider(writeModuleGraph.flatMap { it.outputFile })
        )
      }
    }

  private fun buildModuleGraphText(root: Project): String =
    root.subprojects
      .sortedBy { it.path }
      .joinToString("\n", postfix = "\n") { sub ->
        val mainDeps = sortedSetOf<String>()
        val testDeps = sortedSetOf<String>()
        var hasComposeDependency = false

        sub.configurations.forEach { cfg ->
          if (!isDependencyBucket(cfg.name)) return@forEach
          val targetSet = if (isTestConfiguration(cfg.name)) testDeps else mainDeps
          cfg.dependencies.withType(ProjectDependency::class.java).forEach { dep ->
            if (dep.path != sub.path) {
              targetSet += dep.path
            }
          }
          if (!hasComposeDependency) {
            hasComposeDependency =
              cfg.dependencies.withType(ExternalModuleDependency::class.java).any { dep ->
                val group = dep.group.orEmpty()
                group.startsWith("org.jetbrains.compose") || group.startsWith("androidx.compose")
              }
          }
        }

        val hasComposePlugin =
          sub.pluginManager.hasPlugin("collectone.kmp.compose") ||
            sub.pluginManager.hasPlugin("org.jetbrains.compose") ||
            sub.pluginManager.hasPlugin("org.jetbrains.kotlin.plugin.compose")
        val usesCompose = hasComposePlugin || hasComposeDependency
        "${sub.path}|compose=$usesCompose|main=${mainDeps.joinToString(",")}|test=${testDeps.joinToString(",")}"
      }

  private fun isDependencyBucket(name: String): Boolean {
    val lower = name.lowercase()
    return lower.endsWith("api") ||
      lower.endsWith("implementation") ||
      lower.endsWith("compileonly") ||
      lower.endsWith("runtimeonly")
  }

  private fun isTestConfiguration(name: String): Boolean =
    name.startsWith("test") || name.contains("Test")
}
