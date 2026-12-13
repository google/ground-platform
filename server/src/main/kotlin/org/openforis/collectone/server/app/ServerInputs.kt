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
package org.openforis.collectone.server.app

import java.io.File
import java.util.Properties
import org.openforis.collectone.proto.userdata.UserDataSeed
import org.openforis.collectone.server.auth.EmailPasslist
import org.openforis.collectone.server.data.SpannerSettings
import org.openforis.collectone.server.data.userDataSeedJsonAdapter
import org.openforis.collectone.server.geo.ServerBuildConfig
import org.openforis.collectone.server.service.CollectOneBackend

/**
 * What the server is started with: its settings, the seed, the sign-in passlist, and the database
 * the environment names.
 */
internal class ServerInputs(
  val config: ServerConfig,
  val seed: UserDataSeed,
  val passlist: EmailPasslist,
  /** The Cloud Spanner database, or `null` when the environment names none. */
  val spanner: SpannerSettings?,
) {
  /** [spanner], or an error that says how to configure it. */
  fun requireSpanner(): SpannerSettings =
    requireNotNull(spanner) {
      "The Collect One server stores its data in Cloud Spanner: set SPANNER_EMULATOR_HOST (e.g. " +
        "localhost:9010, after starting server/scripts/spanner-emulator.sh) or SPANNER_INSTANCE_ID"
    }

  companion object {
    /**
     * Reads the inputs from the command line [args], the environment [env], and the repository's
     * [localProperties] (see `main` for the settings).
     */
    fun load(
      args: Array<String>,
      env: Map<String, String> = System.getenv(),
      localProperties: Properties = loadLocalProperties(),
      builtInAdminEmails: String = ServerBuildConfig.adminEmails,
    ): ServerInputs {
      val config = ServerConfig.from(env::get, localProperties, builtInAdminEmails)
      return ServerInputs(
        config = config,
        seed = loadSeed(config.seedPath),
        passlist = parsePasslistArg(args, env["PASSLIST"]),
        spanner = SpannerSettings.fromEnv(env),
      )
    }
  }
}

/** Classpath location of the sample seed generated from the app's test fixtures. */
const val SAMPLE_SEED_RESOURCE = "/seed/user_data_seed.json"

internal fun loadLocalProperties(): Properties =
  Properties().apply {
    listOf(File("../local.properties"), File("local.properties"))
      .filter { it.isFile }
      .forEach { file -> runCatching { file.inputStream().use(::load) } }
  }

/** Loads the seed at [path], or the bundled sample seed when [path] is null or blank. */
fun loadSeed(path: String?): UserDataSeed {
  val json =
    if (!path.isNullOrBlank()) {
      File(path).readText()
    } else {
      CollectOneBackend::class.java.getResourceAsStream(SAMPLE_SEED_RESOURCE)?.use {
        it.readBytes().decodeToString()
      } ?: return UserDataSeed()
    }
  return requireNotNull(userDataSeedJsonAdapter.fromJson(json)) { "Empty user data seed" }
}

/**
 * Extracts `--passlist=<list>` or `--passlist <list>` CLI arguments combined with `PASSLIST` from
 * the environment.
 */
internal fun parsePasslistArg(
  args: Array<String>,
  envPasslist: String? = System.getenv("PASSLIST"),
): EmailPasslist {
  val rawValues = mutableListOf<String>()
  if (!envPasslist.isNullOrBlank()) rawValues += envPasslist
  var i = 0
  while (i < args.size) {
    val arg = args[i]
    when {
      arg.startsWith("--passlist=") -> rawValues += arg.removePrefix("--passlist=")
      arg == "--passlist" && i + 1 < args.size -> {
        rawValues += args[i + 1]
        i++
      }
    }
    i++
  }
  return EmailPasslist.parse(rawValues.joinToString(","))
}
