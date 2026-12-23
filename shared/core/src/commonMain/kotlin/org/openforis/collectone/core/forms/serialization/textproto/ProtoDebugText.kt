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
package org.openforis.collectone.core.forms.serialization.textproto

import com.squareup.wire.ProtoAdapter
import org.openforis.collectone.core.proto.schema.ProtoCodecRules
import org.openforis.collectone.core.proto.schema.StoredRecordsProtoSchema

/**
 * Formats messages as Protocol Buffer Text Format for debugging tools, such as the mobile app's
 * local database inspector: every set field by name, in declaration order, nested messages
 * indented.
 *
 * It covers the records the mobile app keeps in its local database and the messages they hold (the
 * `roots` of `StoredRecordsProtoSchema` in this module's `build.gradle.kts`), written as they are
 * stored, without the exceptions the form serializers make.
 */
public object ProtoDebugText {
  private val codec = TextProtoCodec(StoredRecordsProtoSchema, ProtoCodecRules())

  /**
   * The [message] as pretty-printed textproto.
   *
   * @throws IllegalArgumentException when the message's type isn't in the generated schema.
   */
  public fun <M : Any> format(adapter: ProtoAdapter<M>, message: M): String =
    TextProtoWriter().writeMessage(codec.write(adapter, message))
}
