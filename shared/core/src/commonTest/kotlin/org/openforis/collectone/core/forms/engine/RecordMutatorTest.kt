/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.core.forms.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.buildRecordNode
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.PrimaryInstance
import org.openforis.collectone.proto.forms.RecordMetadata
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.RecordSchema
import org.openforis.collectone.proto.forms.TypedValue

class RecordMutatorTest {

  private val rootAliases = setOf("household", "data")

  private fun stringValue(value: String) =
    FieldValue(scalar_value = TypedValue(string_value = value))

  @Test
  fun resolveRootName_usesRecordSchemaName() {
    val formDef =
      FormDef(
        form_id = "form_id",
        model =
          ModelDef(
            primary_instance = PrimaryInstance(record_schema = RecordSchema(name = "household"))
          ),
      )

    assertEquals("household", RecordPaths.resolveRootName(formDef))
  }

  @Test
  fun resolveRootName_withoutSchemaName_usesFormId() {
    assertEquals("census", RecordPaths.resolveRootName(FormDef(form_id = "census")))
  }

  @Test
  fun resolveRootName_withoutSchemaNameOrFormId_usesData() {
    assertEquals("data", RecordPaths.resolveRootName(FormDef()))
  }

  @Test
  fun normalizeSchemaPath_stripsRootAndPredicates() {
    assertEquals(
      "person/age",
      RecordPaths.normalizeSchemaPath("/household/person[2]/age", rootAliases),
    )
  }

  @Test
  fun normalizeSchemaPath_mapsOrxMetaToMeta() {
    assertEquals(
      "meta/instanceID",
      RecordPaths.normalizeSchemaPath("orx:meta/instanceID", rootAliases),
    )
  }

  @Test
  fun resolveCanonicalPath_absolutePathWithRootAlias_isRootedAtRootName() {
    assertEquals(
      "/household/person/age",
      RecordPaths.resolveCanonicalPath("/data/person/age", "household", rootAliases),
    )
  }

  @Test
  fun resolveCanonicalPath_siblingOfNestedChild_resolvesAgainstItsParent() {
    assertEquals(
      "/household/person/name",
      RecordPaths.resolveCanonicalPath(
        rawPath = "../name",
        rootName = "household",
        rootAliases = rootAliases,
        contextCanonicalPath = "/household/person/age",
      ),
    )
  }

  @Test
  fun parseSegments_stripsPredicates() {
    assertEquals(listOf("person", "age"), RecordPaths.parseSegments("person[3]/age"))
  }

  @Test
  fun isFieldValueEmpty_blankString_isEmpty() {
    assertTrue(RecordMutator.isFieldValueEmpty(stringValue("")))
  }

  @Test
  fun isFieldValueEmpty_answeredString_isNotEmpty() {
    assertFalse(RecordMutator.isFieldValueEmpty(stringValue("Amina")))
  }

  @Test
  fun buildInitialRecordNode_addsSchemaGroupsAndDefaults() {
    val schema =
      RecordSchema(
        name = "household",
        fields =
          listOf(
            FieldDefinition(name = "country", type = DataType.DATA_TYPE_STRING),
            FieldDefinition(
              name = "address",
              type = DataType.DATA_TYPE_MESSAGE,
              fields = listOf(FieldDefinition(name = "city", type = DataType.DATA_TYPE_STRING)),
            ),
          ),
      )

    val node =
      RecordTemplates.buildInitialRecordNode(
        schema = schema,
        defaultValues = buildRecordNode { string("country", "Kenya") },
      )

    assertEquals(stringValue("Kenya"), node.fields["country"])
    assertEquals(RecordNode(), node.fields["address"]?.node_value)
  }

  @Test
  fun buildInitialRecordNode_existingAnswersOverrideDefaults() {
    val schema =
      RecordSchema(
        name = "household",
        fields = listOf(FieldDefinition(name = "country", type = DataType.DATA_TYPE_STRING)),
      )

    val node =
      RecordTemplates.buildInitialRecordNode(
        schema = schema,
        defaultValues = buildRecordNode { string("country", "Kenya") },
        existingNode = buildRecordNode { string("country", "Ghana") },
      )

    assertEquals(stringValue("Ghana"), node.fields["country"])
  }

  @Test
  fun setFieldValue_nestedGroupPath_canBeReadBack() {
    val update =
      RecordMutator.setFieldValue(
        rootNode = RecordNode(),
        metadata = null,
        rootAliases = rootAliases,
        canonicalPath = "/household/address/city",
        newValue = stringValue("Accra"),
      )

    assertEquals(
      stringValue("Accra"),
      RecordMutator.getFieldValue(update.node, null, rootAliases, "/household/address/city"),
    )
  }

  @Test
  fun setFieldValue_metaInstanceId_updatesMetadata() {
    val update =
      RecordMutator.setFieldValue(
        rootNode = RecordNode(),
        metadata = RecordMetadata(),
        rootAliases = rootAliases,
        canonicalPath = "/household/meta/instanceID",
        newValue = stringValue("uuid:1234"),
      )

    assertEquals("uuid:1234", update.metadata?.instance_id)
  }

  @Test
  fun getFieldValue_metaDeviceId_readsMetadata() {
    val value =
      RecordMutator.getFieldValue(
        rootNode = RecordNode(),
        metadata = RecordMetadata(device_id = "pixel-9"),
        rootAliases = rootAliases,
        canonicalPath = "/household/meta/deviceID",
      )

    assertEquals(stringValue("pixel-9"), value)
  }

  @Test
  fun getFieldValue_missingField_returnsNull() {
    assertNull(RecordMutator.getFieldValue(RecordNode(), null, rootAliases, "/household/absent"))
  }

  @Test
  fun pruneNonRelevantNodes_dropsNonRelevantField() {
    val node = buildRecordNode {
      string("has_farm", "no")
      string("crop", "coffee")
    }

    val pruned =
      RecordMutator.pruneNonRelevantNodes(
        node = node,
        currentPathPrefix = "/household",
        relevancyMap = mapOf("/household/crop" to false),
      )

    assertEquals(buildRecordNode { string("has_farm", "no") }, pruned)
  }
}
