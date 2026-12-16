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
package org.openforis.collectone.server.web

import com.google.type.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.core.proto.ProtoColors.toProtoColor
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.survey.GeometryStyle

class ProtoJsonTest {
  private val colors = protoJsonMoshi.adapter(Color::class.java)
  private val entities = protoJsonMoshi.adapter(EntityRecord::class.java)
  private val styles = protoJsonMoshi.adapter(GeometryStyle::class.java)

  @Test
  fun color_isWrittenAsAnObjectOfItsChannels() {
    val json = colors.toJson(Color(red = 0.25f, green = 0.5f, blue = 0.75f))

    assertEquals("""{"red":0.25,"green":0.5,"blue":0.75}""", json)
  }

  @Test
  fun color_writesAlphaAsABareNumberWhenSet() {
    val json = colors.toJson(Color(red = 1f, alpha = 0.5f))

    assertEquals("""{"red":1.0,"alpha":0.5}""", json)
  }

  @Test
  fun color_omitsZeroChannelsButKeepsAZeroAlpha() {
    assertEquals("{}", colors.toJson(Color()))
    assertEquals("""{"alpha":0.0}""", colors.toJson(Color(alpha = 0f)))
  }

  @Test
  fun color_isReadFromItsChannels() {
    val color = colors.fromJson("""{"red":0.25,"green":0.5,"blue":0.75,"alpha":0.5,"other":[1]}""")

    assertEquals(Color(red = 0.25f, green = 0.5f, blue = 0.75f, alpha = 0.5f), color)
  }

  @Test
  fun color_readsMissingAndNullChannelsAsUnset() {
    assertEquals(Color(), colors.fromJson("{}"))
    assertEquals(Color(green = 1f), colors.fromJson("""{"green":1,"alpha":null}"""))
  }

  @Test
  fun color_roundTripsEveryChannelValue() {
    for (value in 0L..0xFFL) {
      val color = ((value shl 24) or (value shl 16) or (value shl 8) or value).toProtoColor()

      assertEquals(color, colors.fromJson(colors.toJson(color)), "value $value")
    }
  }

  @Test
  fun colorFields_areNamedColorInTheirMessages() {
    val color = 0xFF2E7D32L.toProtoColor()
    val entity = EntityRecord(entity_id = "e1", color = color)
    val style = GeometryStyle(color = color, icon = "forest")

    assertEquals(
      """{"entityId":"e1","color":{"red":0.18039216,"green":0.49019608,"blue":0.19607843}}""",
      entities.toJson(entity),
    )
    assertEquals(entity, entities.fromJson(entities.toJson(entity)))
    assertEquals(style, styles.fromJson(styles.toJson(style)))
  }

  @Test
  fun anUnsetColorField_isOmitted() {
    assertEquals("""{"entityId":"e1"}""", entities.toJson(EntityRecord(entity_id = "e1")))
    assertEquals(null, entities.fromJson("""{"entityId":"e1"}""")?.color)
  }
}
