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
package org.openforis.collectone.core.model

import kotlin.jvm.JvmInline
import org.openforis.collectone.core.ids.RecordIds

/**
 * Strongly typed identifier for a form definition (`FormDef.form_id`).
 *
 * The primary constructor is lightweight and accepts any string (including empty proto defaults) so
 * callers can wrap values without unexpected exceptions. Use [parseOrNull] or [requireNonBlank] at
 * validation boundaries.
 */
@JvmInline
public value class FormId(public val value: String) : Comparable<FormId> {
  /** True when [value] is empty. */
  public val isEmpty: Boolean
    get() = value.isEmpty()

  /** True when [value] is empty or contains only whitespace. */
  public val isBlank: Boolean
    get() = value.isBlank()

  override fun compareTo(other: FormId): Int = value.compareTo(other.value)

  override fun toString(): String = value

  public companion object {
    /** Parses [raw] after trimming, returning `null` if `null` or blank. */
    public fun parseOrNull(raw: String?): FormId? =
      raw?.trim()?.takeIf { it.isNotEmpty() }?.let(::FormId)

    /** Parses [raw] after trimming, throwing [IllegalArgumentException] if blank. */
    public fun requireNonBlank(raw: String): FormId {
      val trimmed = raw.trim()
      require(trimmed.isNotEmpty()) { "FormId must not be blank" }
      return FormId(trimmed)
    }
  }
}

/**
 * Strongly typed identifier for a survey (`Survey.id`).
 *
 * The primary constructor is lightweight and accepts any string (including empty proto defaults).
 * Use [parseOrNull], [requireNonBlank], or [generate] at creation and validation boundaries.
 */
@JvmInline
public value class SurveyId(public val value: String) : Comparable<SurveyId> {
  /** True when [value] is empty. */
  public val isEmpty: Boolean
    get() = value.isEmpty()

  /** True when [value] is empty or contains only whitespace. */
  public val isBlank: Boolean
    get() = value.isBlank()

  /** True when [value] is a canonical 36-character RFC 4122 UUID. */
  public val isUuid: Boolean
    get() = RecordIds.isUuid(value)

  override fun compareTo(other: SurveyId): Int = value.compareTo(other.value)

  override fun toString(): String = value

  public companion object {
    /** Generates a new random RFC 4122 UUID [SurveyId]. */
    public fun generate(): SurveyId = SurveyId(RecordIds.newId())

    /** Parses [raw] after trimming, returning `null` if `null` or blank. */
    public fun parseOrNull(raw: String?): SurveyId? =
      raw?.trim()?.takeIf { it.isNotEmpty() }?.let(::SurveyId)

    /** Parses [raw] after trimming, throwing [IllegalArgumentException] if blank. */
    public fun requireNonBlank(raw: String): SurveyId {
      val trimmed = raw.trim()
      require(trimmed.isNotEmpty()) { "SurveyId must not be blank" }
      return SurveyId(trimmed)
    }
  }
}

/**
 * Strongly typed identifier for a map feature / entity (`Entity.id` / `EntityRecord.id`).
 *
 * The primary constructor is lightweight and accepts any string (including empty proto defaults).
 * Use [parseOrNull], [requireNonBlank], or [generate] at creation and validation boundaries.
 */
@JvmInline
public value class EntityId(public val value: String) : Comparable<EntityId> {
  /** True when [value] is empty. */
  public val isEmpty: Boolean
    get() = value.isEmpty()

  /** True when [value] is empty or contains only whitespace. */
  public val isBlank: Boolean
    get() = value.isBlank()

  /** True when [value] is a canonical 36-character RFC 4122 UUID. */
  public val isUuid: Boolean
    get() = RecordIds.isUuid(value)

  override fun compareTo(other: EntityId): Int = value.compareTo(other.value)

  override fun toString(): String = value

  public companion object {
    /** Generates a new random RFC 4122 UUID [EntityId]. */
    public fun generate(): EntityId = EntityId(RecordIds.newId())

    /** Parses [raw] after trimming, returning `null` if `null` or blank. */
    public fun parseOrNull(raw: String?): EntityId? =
      raw?.trim()?.takeIf { it.isNotEmpty() }?.let(::EntityId)

    /** Parses [raw] after trimming, throwing [IllegalArgumentException] if blank. */
    public fun requireNonBlank(raw: String): EntityId {
      val trimmed = raw.trim()
      require(trimmed.isNotEmpty()) { "EntityId must not be blank" }
      return EntityId(trimmed)
    }
  }
}

/**
 * Strongly typed identifier for a form submission (`Submission.id` / `SubmissionRecord.id`).
 *
 * The primary constructor is lightweight and accepts any string (including empty proto defaults).
 * Use [parseOrNull], [requireNonBlank], or [generate] at creation and validation boundaries.
 */
@JvmInline
public value class SubmissionId(public val value: String) : Comparable<SubmissionId> {
  /** True when [value] is empty. */
  public val isEmpty: Boolean
    get() = value.isEmpty()

  /** True when [value] is empty or contains only whitespace. */
  public val isBlank: Boolean
    get() = value.isBlank()

  /** True when [value] is a canonical 36-character RFC 4122 UUID. */
  public val isUuid: Boolean
    get() = RecordIds.isUuid(value)

  override fun compareTo(other: SubmissionId): Int = value.compareTo(other.value)

  override fun toString(): String = value

  public companion object {
    /** Generates a new random RFC 4122 UUID [SubmissionId]. */
    public fun generate(): SubmissionId = SubmissionId(RecordIds.newId())

    /** Parses [raw] after trimming, returning `null` if `null` or blank. */
    public fun parseOrNull(raw: String?): SubmissionId? =
      raw?.trim()?.takeIf { it.isNotEmpty() }?.let(::SubmissionId)

    /** Parses [raw] after trimming, throwing [IllegalArgumentException] if blank. */
    public fun requireNonBlank(raw: String): SubmissionId {
      val trimmed = raw.trim()
      require(trimmed.isNotEmpty()) { "SubmissionId must not be blank" }
      return SubmissionId(trimmed)
    }
  }
}
