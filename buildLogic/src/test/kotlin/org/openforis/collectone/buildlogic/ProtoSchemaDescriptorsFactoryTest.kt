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

import com.squareup.wire.schema.ClaimedDefinitions
import com.squareup.wire.schema.ClaimedPaths
import com.squareup.wire.schema.EmittingRules
import com.squareup.wire.schema.EmptyWireLogger
import com.squareup.wire.schema.ErrorCollector
import com.squareup.wire.schema.Location
import com.squareup.wire.schema.SchemaHandler
import com.squareup.wire.schema.SchemaLoader
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.jupiter.api.io.TempDir

/**
 * Runs [ProtoSchemaDescriptorsFactory] on small `.proto` files, the way the Wire Gradle plugin
 * does, and checks the Kotlin source it writes.
 */
class ProtoSchemaDescriptorsFactoryTest {

  @TempDir lateinit var tempDir: Path

  @Test
  fun create_rejectsAMissingOption() {
    for (missing in listOf("roots", "package", "name")) {
      val error = assertFailsWith<IllegalArgumentException>(missing) { create(OPTIONS - missing) }

      assertEquals("Missing option '$missing'", error.message)
    }
  }

  @Test
  fun create_rejectsABlankOption() {
    for (blank in listOf("roots", "package", "name")) {
      val error =
        assertFailsWith<IllegalArgumentException>(blank) { create(OPTIONS + (blank to "  ")) }

      assertEquals("Missing option '$blank'", error.message)
    }
  }

  @Test
  fun create_rejectsRootsThatNameNoMessage() {
    val error = assertFailsWith<IllegalArgumentException> { create(OPTIONS + ("roots" to " , ")) }

    assertEquals("Option 'roots' names no message", error.message)
  }

  @Test
  fun handle_writesOneFileNamedAfterTheValueInThePackageDirectory() {
    val source =
      generate(
        """
        message Root {
          string id = 1;
        }
        """,
        options =
          mapOf(
            "roots" to " test.Root ",
            "package" to " org.example.schema ",
            "name" to " TestSchema ",
          ),
      )

    assertEquals(listOf("org/example/schema/TestSchema.kt"), generatedFiles())
    assertContains(source, "\npackage org.example.schema\n")
    assertContains(source, "\ninternal val TestSchema: ProtoSchema by lazy {\n")
  }

  @Test
  fun handle_describesScalarsWithImplicitPresenceUnlessOptional() {
    val source =
      generate(
        """
        message Root {
          string id = 1;
          optional int32 count = 2;
          bytes payload = 3;
        }
        """
      )

    assertEquals(
      listOf(
        """ProtoFieldDescriptor("id", 1, ProtoFieldType.STRING, ProtoFieldLabel.IMPLICIT),""",
        """ProtoFieldDescriptor("count", 2, ProtoFieldType.INT32, ProtoFieldLabel.EXPLICIT),""",
        """ProtoFieldDescriptor("payload", 3, ProtoFieldType.BYTES, ProtoFieldLabel.IMPLICIT),""",
      ),
      fieldsOf(source, "test.Root"),
    )
  }

  @Test
  fun handle_describesMessagesAndEnumsWithTheirTypeNames() {
    val source =
      generate(
        """
        message Root {
          Child child = 1;
          Color color = 2;
          repeated Child children = 3;
          repeated string tags = 4;
        }
        message Child {
          bool done = 1;
        }
        enum Color {
          COLOR_UNSPECIFIED = 0;
          COLOR_RED = 5;
        }
        """
      )

    assertEquals(
      listOf(
        """ProtoFieldDescriptor("child", 1, ProtoFieldType.MESSAGE, ProtoFieldLabel.EXPLICIT, typeName = "test.Child"),""",
        """ProtoFieldDescriptor("color", 2, ProtoFieldType.ENUM, ProtoFieldLabel.IMPLICIT, typeName = "test.Color"),""",
        """ProtoFieldDescriptor("children", 3, ProtoFieldType.MESSAGE, ProtoFieldLabel.REPEATED, typeName = "test.Child"),""",
        """ProtoFieldDescriptor("tags", 4, ProtoFieldType.STRING, ProtoFieldLabel.REPEATED),""",
      ),
      fieldsOf(source, "test.Root"),
    )
    assertEquals(
      listOf(""""COLOR_UNSPECIFIED" to 0,""", """"COLOR_RED" to 5,"""),
      constantsOf(source, "test.Color"),
    )
  }

  @Test
  fun handle_listsOneofMembersInDeclarationOrderWithExplicitPresence() {
    val source =
      generate(
        """
        message Root {
          string before = 1;
          oneof choice {
            string text = 3;
            int64 number = 2;
          }
          string after = 4;
        }
        """
      )

    assertEquals(
      listOf(
        """ProtoFieldDescriptor("before", 1, ProtoFieldType.STRING, ProtoFieldLabel.IMPLICIT),""",
        """ProtoFieldDescriptor("text", 3, ProtoFieldType.STRING, ProtoFieldLabel.EXPLICIT, oneof = "choice"),""",
        """ProtoFieldDescriptor("number", 2, ProtoFieldType.INT64, ProtoFieldLabel.EXPLICIT, oneof = "choice"),""",
        """ProtoFieldDescriptor("after", 4, ProtoFieldType.STRING, ProtoFieldLabel.IMPLICIT),""",
      ),
      fieldsOf(source, "test.Root"),
    )
  }

  @Test
  fun handle_describesAMapAsRepeatedEntriesOfASyntheticMapEntryMessage() {
    val source =
      generate(
        """
        message Root {
          map<string, Child> children_by_id = 1;
        }
        message Child {
          bool done = 1;
        }
        """
      )

    assertEquals(
      listOf(
        """ProtoFieldDescriptor("children_by_id", 1, ProtoFieldType.MESSAGE, ProtoFieldLabel.REPEATED, typeName = "test.Root.ChildrenByIdEntry"),"""
      ),
      fieldsOf(source, "test.Root"),
    )
    assertEquals(
      listOf(
        """ProtoFieldDescriptor("key", 1, ProtoFieldType.STRING, ProtoFieldLabel.EXPLICIT),""",
        """ProtoFieldDescriptor("value", 2, ProtoFieldType.MESSAGE, ProtoFieldLabel.EXPLICIT, typeName = "test.Child"),""",
      ),
      fieldsOf(source, "test.Root.ChildrenByIdEntry"),
    )
    assertContains(descriptorOf(source, "test.Root.ChildrenByIdEntry"), "isMapEntry = true,")
    assertFalse("isMapEntry" in descriptorOf(source, "test.Root"))
    assertFalse("isMapEntry" in descriptorOf(source, "test.Child"))
  }

  @Test
  fun handle_describesOnlyTheTypesReachableFromTheRoots_eachOnce() {
    val source =
      generate(
        """
        message Root {
          Node first = 1;
          Node second = 2;
        }
        message Node {
          Node next = 1;
          Root owner = 2;
        }
        message OtherRoot {
          Leaf leaf = 1;
        }
        message Leaf {}
        message Unreachable {
          UnreachableKind kind = 1;
        }
        enum UnreachableKind {
          UNREACHABLE_KIND_UNSPECIFIED = 0;
        }
        """,
        options = OPTIONS + ("roots" to "test.Root, test.OtherRoot"),
      )

    assertEquals(
      listOf("test.Root", "test.Node", "test.OtherRoot", "test.Leaf"),
      messageNames(source),
    )
    assertEquals(emptyList(), enumNames(source))
    assertContains(
      source,
      "/** The messages and enums reachable from test.Root, test.OtherRoot. */",
    )
  }

  @Test
  fun handle_listsEveryDescribedMessageAndEnumInTheSchemaValue() {
    val source =
      generate(
        """
        message Root {
          Child child = 1;
          Color color = 2;
        }
        message Child {}
        enum Color {
          COLOR_UNSPECIFIED = 0;
        }
        """
      )

    assertContains(
      source,
      """
      |  ProtoSchema(
      |    messages =
      |      listOf(
      |        message0(),
      |        message1(),
      |      ),
      |    enums =
      |      listOf(
      |        enum0(),
      |      ),
      |  )
      """
        .trimMargin(),
    )
    assertContains(source, "private fun message1() =")
    assertFalse("private fun message2() =" in source)
    assertFalse("private fun enum1() =" in source)
  }

  @Test
  fun handle_takesTheLayoutOfAWellKnownTypeFromItsTable() {
    val source =
      generate(
        """
        import "google/protobuf/timestamp.proto";
        message Root {
          google.protobuf.Timestamp created = 1;
        }
        """
      )

    assertEquals(
      listOf(
        """ProtoFieldDescriptor("created", 1, ProtoFieldType.MESSAGE, ProtoFieldLabel.EXPLICIT, typeName = "google.protobuf.Timestamp"),"""
      ),
      fieldsOf(source, "test.Root"),
    )
    assertEquals(
      listOf(
        """ProtoFieldDescriptor("seconds", 1, ProtoFieldType.INT64, ProtoFieldLabel.IMPLICIT),""",
        """ProtoFieldDescriptor("nanos", 2, ProtoFieldType.INT32, ProtoFieldLabel.IMPLICIT),""",
      ),
      fieldsOf(source, "google.protobuf.Timestamp"),
    )
  }

  @Test
  fun handle_describesAFloatWrapperAsAMessageWithOneValueField() {
    val source =
      generate(
        """
        import "google/protobuf/wrappers.proto";
        message Color {
          float red = 1;
          google.protobuf.FloatValue alpha = 4;
        }
        message Root {
          Color color = 1;
        }
        """
      )

    assertEquals(
      listOf(
        """ProtoFieldDescriptor("red", 1, ProtoFieldType.FLOAT, ProtoFieldLabel.IMPLICIT),""",
        """ProtoFieldDescriptor("alpha", 4, ProtoFieldType.MESSAGE, ProtoFieldLabel.EXPLICIT, typeName = "google.protobuf.FloatValue"),""",
      ),
      fieldsOf(source, "test.Color"),
    )
    assertEquals(
      listOf(
        """ProtoFieldDescriptor("value", 1, ProtoFieldType.FLOAT, ProtoFieldLabel.IMPLICIT),"""
      ),
      fieldsOf(source, "google.protobuf.FloatValue"),
    )
  }

  @Test
  fun handle_addsEveryTypeAWellKnownStructRefersTo() {
    val source =
      generate(
        """
        import "google/protobuf/struct.proto";
        message Root {
          google.protobuf.Struct properties = 1;
        }
        """
      )

    assertEquals(
      listOf(
        "test.Root",
        "google.protobuf.Struct",
        "google.protobuf.Struct.FieldsEntry",
        "google.protobuf.Value",
        "google.protobuf.ListValue",
      ),
      messageNames(source),
    )
    assertEquals(listOf("google.protobuf.NullValue"), enumNames(source))
    assertContains(descriptorOf(source, "google.protobuf.Struct.FieldsEntry"), "isMapEntry = true,")
    assertEquals(listOf(""""NULL_VALUE" to 0,"""), constantsOf(source, "google.protobuf.NullValue"))
  }

  @Test
  fun handle_rejectsAWellKnownTypeWithoutATable() {
    val error =
      assertFailsWith<IllegalArgumentException> {
        generate(
          """
          import "google/protobuf/empty.proto";
          message Root {
            google.protobuf.Empty nothing = 1;
          }
          """
        )
      }

    assertEquals("Add the layout of google.protobuf.Empty to WELL_KNOWN_TYPES", error.message)
  }

  @Test
  fun handle_rejectsARootThatIsNotInTheSchema() {
    val error =
      assertFailsWith<IllegalArgumentException> {
        generate(
          """
          message Root {}
          """,
          options = OPTIONS + ("roots" to "test.Missing"),
        )
      }

    assertEquals(
      "Proto type test.Missing is not in the schema; check the imports and the source paths",
      error.message,
    )
  }

  private fun create(options: Map<String, String>): SchemaHandler =
    ProtoSchemaDescriptorsFactory()
      .create(
        includes = emptyList(),
        excludes = emptyList(),
        exclusive = false,
        outDirectory = outDirectory().toString(),
        options = options,
      )

  /**
   * Runs the handler on a proto3 file of package `test` with these [declarations], and returns the
   * source of the one file it writes.
   */
  private fun generate(declarations: String, options: Map<String, String> = OPTIONS): String {
    val protoDirectory = Files.createDirectories(tempDir.resolve("protos"))
    Files.writeString(
      protoDirectory.resolve("test.proto"),
      "syntax = \"proto3\";\npackage test;\n" + declarations.trimIndent(),
    )
    val loader = SchemaLoader(FileSystem.SYSTEM)
    loader.initRoots(sourcePath = listOf(Location.get(protoDirectory.toString())))
    val schema = loader.loadSchema()
    val context =
      SchemaHandler.Context(
        fileSystem = FileSystem.SYSTEM,
        outDirectory = outDirectory().toOkioPath(),
        logger = EmptyWireLogger(),
        errorCollector = ErrorCollector(),
        emittingRules = EmittingRules(),
        claimedDefinitions = ClaimedDefinitions(),
        claimedPaths = ClaimedPaths(),
        sourcePathPaths = emptySet(),
        profileLoader = loader,
        fullSchema = schema,
      )

    create(options).handle(schema, context)

    return Files.readString(outDirectory().resolve(generatedFiles().single()))
  }

  private fun outDirectory(): Path = tempDir.resolve("out")

  /** The files under the output directory, relative to it. */
  private fun generatedFiles(): List<String> =
    Files.walk(outDirectory()).use { paths ->
      paths
        .filter(Files::isRegularFile)
        .map { outDirectory().relativize(it).joinToString("/") }
        .sorted()
        .toList()
    }

  /** The full names of the described messages, in the order of the generated file. */
  private fun messageNames(source: String): List<String> =
    descriptorNames(source, "ProtoMessageDescriptor")

  private fun enumNames(source: String): List<String> =
    descriptorNames(source, "ProtoEnumDescriptor")

  private fun descriptorNames(source: String, descriptorType: String): List<String> =
    Regex("""  $descriptorType\(\n    "([^"]+)",""")
      .findAll(source)
      .map { it.groupValues[1] }
      .toList()

  /** The generated `ProtoFieldDescriptor(…),` lines of message [fullName]. */
  private fun fieldsOf(source: String, fullName: String): List<String> =
    listItems(descriptorOf(source, fullName))

  /** The generated `"NAME" to number,` lines of enum [fullName]. */
  private fun constantsOf(source: String, fullName: String): List<String> =
    listItems(descriptorOf(source, fullName))

  /** The generated descriptor of the message or enum [fullName], from its name to its end. */
  private fun descriptorOf(source: String, fullName: String): String {
    val descriptors = source.split("\n\nprivate fun ").filter { "\n    \"$fullName\",\n" in it }
    assertEquals(1, descriptors.size, "descriptors of $fullName in:\n$source")
    return descriptors.single()
  }

  private fun listItems(descriptor: String): List<String> =
    descriptor.substringAfter("    listOf(\n").substringBefore("\n    ),").lines().map(String::trim)

  private companion object {
    val OPTIONS = mapOf("roots" to "test.Root", "package" to "org.example", "name" to "TestSchema")
  }
}
