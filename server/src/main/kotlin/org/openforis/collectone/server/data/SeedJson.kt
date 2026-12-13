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
package org.openforis.collectone.server.data

import com.squareup.moshi.JsonAdapter
import org.openforis.collectone.proto.userdata.UserDataSeed
import org.openforis.collectone.server.web.protoJsonMoshi

/** Reads and writes [UserDataSeed] as proto JSON, the format of the bundled sample seed. */
val userDataSeedJsonAdapter: JsonAdapter<UserDataSeed> =
  protoJsonMoshi.adapter(UserDataSeed::class.java)
