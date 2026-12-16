/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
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

import org.openforis.collectone.core.forms.media.MediaAttachment
import org.openforis.collectone.core.forms.media.MediaAttachmentRejectedException
import org.openforis.collectone.core.forms.media.MediaCapture
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.core.forms.model.FormState
import org.openforis.collectone.core.forms.model.NodePath
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.proto.forms.RecordInstance
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.proto.forms.TypedValueList

/**
 * Stateful controller managing an active form entry session over [FormEngine].
 *
 * Holds the latest [FormState] snapshot, notifies registered state listeners on every mutation, and
 * provides typed convenience methods for updating field values, adding/removing repeat instances,
 * switching languages, and finalizing the record.
 *
 * Also holds the bytes of photo, video, and audio answers ([attachments]); the record itself stores
 * only each attachment's file name. Pass [existingAttachments] when resuming a saved draft.
 *
 * The form is compiled once, when the session is created, and the same [CompiledForm] is reused for
 * every edit, so XPath expressions are not re-parsed on each keystroke.
 */
public class FormSession
internal constructor(
  public val compiledForm: CompiledForm,
  existingRecord: RecordInstance? = null,
  isFirstLoad: Boolean = existingRecord == null,
  activeLanguage: String? = null,
  public var environment: FormEnvironment = FormEnvironment.DEFAULT,
  existingAttachments: Collection<MediaAttachment> = emptyList(),
) {
  public constructor(
    formDef: FormDef,
    existingRecord: RecordInstance? = null,
    isFirstLoad: Boolean = existingRecord == null,
    activeLanguage: String? = null,
    environment: FormEnvironment = FormEnvironment.DEFAULT,
    existingAttachments: Collection<MediaAttachment> = emptyList(),
  ) : this(
    compiledForm = FormEngine.compile(formDef),
    existingRecord = existingRecord,
    isFirstLoad = isFirstLoad,
    activeLanguage = activeLanguage,
    environment = environment,
    existingAttachments = existingAttachments,
  )

  public val formDef: FormDef
    get() = compiledForm.formDef

  private val listeners = mutableListOf<(FormState) -> Unit>()

  /** The latest evaluated [FormState] snapshot. */
  public var state: FormState =
    FormEngine.initialize(
      compiled = compiledForm,
      existingRecord = existingRecord,
      isFirstLoad = isFirstLoad,
      activeLanguage = activeLanguage,
      environment = environment,
    )
    private set

  /** Registers a listener invoked whenever [state] transitions to a new snapshot. */
  public fun addStateListener(listener: (FormState) -> Unit): () -> Unit {
    listeners.add(listener)
    return { listeners.remove(listener) }
  }

  /** Updates a field at [path] with a raw [FieldValue] (or `null` to clear). */
  public fun updateField(path: NodePath, value: FieldValue?): FormState =
    updateField(path.value, value)

  /** Updates a field at [path] with a raw [FieldValue] (or `null` to clear). */
  public fun updateField(path: String, value: FieldValue?): FormState {
    val next = FormEngine.updateFieldValue(compiledForm, state, path, value, environment)
    publish(next)
    return next
  }

  /** Updates a field at [path] with a string answer. */
  public fun updateString(path: NodePath, value: String): FormState =
    updateString(path.value, value)

  /** Updates a field at [path] with a string answer. */
  public fun updateString(path: String, value: String): FormState =
    updateField(path, FieldValue(scalar_value = TypedValue(string_value = value)))

  /** Updates a field at [path] with an integer answer. */
  public fun updateInt(path: String, value: Int): FormState =
    updateField(path, FieldValue(scalar_value = TypedValue(int32_value = value)))

  /** Updates a field at [path] with a 64-bit integer answer. */
  public fun updateLong(path: String, value: Long): FormState =
    updateField(path, FieldValue(scalar_value = TypedValue(int64_value = value)))

  /** Updates a field at [path] with a floating-point answer. */
  public fun updateDouble(path: String, value: Double): FormState =
    updateField(path, FieldValue(scalar_value = TypedValue(double_value = value)))

  /** Updates a field at [path] with a boolean answer. */
  public fun updateBoolean(path: String, value: Boolean): FormState =
    updateField(path, FieldValue(scalar_value = TypedValue(bool_value = value)))

  /** Updates a multi-select (`CONTROL_SELECT_MULTIPLE` or `CONTROL_RANK`) field at [path]. */
  public fun updateMultiSelect(path: String, choices: List<String>): FormState =
    updateField(
      path,
      FieldValue(
        list_value = TypedValueList(values = choices.map { TypedValue(string_value = it) })
      ),
    )

  /** Updates a geospatial point (`DATA_TYPE_GEOPOINT`) field at [path]. */
  public fun updateGeoPoint(
    path: String,
    latitude: Double,
    longitude: Double,
    altitudeMeters: Double? = null,
    accuracyMeters: Double? = null,
  ): FormState =
    updateField(
      path,
      FieldValue(
        scalar_value =
          TypedValue(
            geopoint_value =
              GeoPoint(
                latitude = latitude,
                longitude = longitude,
                altitude_meters = altitudeMeters,
                accuracy_meters = accuracyMeters,
              )
          )
      ),
    )

  /** Clears the answer of the field at [path]. */
  public fun clearField(path: NodePath): FormState = clearField(path.value)

  /** Clears the answer of the field at [path]. */
  public fun clearField(path: String): FormState = updateField(path, null)

  // ---------------------------------------------------------------------------
  // Photo / video / audio attachments
  // ---------------------------------------------------------------------------

  private val attachmentStore: MutableMap<String, MediaAttachment> =
    linkedMapOf<String, MediaAttachment>().apply {
      existingAttachments.forEach { put(it.fileName, it) }
    }

  /**
   * All media attachments held by this session, keyed by file name. May include attachments whose
   * question is currently non-relevant; use [referencedAttachments] for the submission set.
   */
  public val attachments: Map<String, MediaAttachment>
    get() = attachmentStore.toMap()

  /** Returns the attachment currently answering the media question at [path], if loaded. */
  public fun attachmentFor(path: String): MediaAttachment? {
    val fileName = MediaCapture.attachmentFileName(state.findFieldState(path)?.value) ?: return null
    return attachmentStore[fileName]
  }

  /**
   * Answers the photo / video / audio question at [path] with [attachment].
   *
   * The record stores only [MediaAttachment.fileName] (per the OpenRosa submission convention); the
   * content is retained by the session. Any attachment previously answering this question is
   * discarded, along with the storage its content owns, if no other question references it.
   *
   * @throws MediaAttachmentRejectedException if [path] is not a media question, or the attachment's
   *   MIME type is not accepted by the question's `mediatype`.
   */
  public fun attachMedia(path: String, attachment: MediaAttachment): FormState {
    val control =
      MediaCapture.findMediaControl(state, path)
        ?: throw MediaAttachmentRejectedException("No photo, video, or audio question at $path")
    val spec =
      checkNotNull(control.mediaCapture) {
        "findMediaControl returned a question without a media capture spec at $path"
      }
    val rejectionError =
      when {
        !spec.accepts(attachment.mimeType) ->
          "This question accepts ${spec.acceptedMediaType}, not ${attachment.mimeType}"
        attachment.fileName.isBlank() || attachment.fileName.contains('/') ->
          "Invalid attachment file name '${attachment.fileName}'"
        else -> null
      }
    if (rejectionError != null) {
      throw MediaAttachmentRejectedException(rejectionError)
    }
    val previous = MediaCapture.attachmentFileName(control.fieldState.rawValue)
    val replaced = attachmentStore.put(attachment.fileName, attachment)
    // The same name with other content: the old content is no longer reachable.
    if (replaced != null && replaced.content != attachment.content) replaced.content.discard()
    val next = updateString(control.canonicalPath, attachment.fileName)
    if (previous != null && previous != attachment.fileName) {
      dropIfUnreferenced(previous)
    }
    return next
  }

  /** Clears the media question at [path] and discards its attachment if no longer referenced. */
  public fun removeMedia(path: String): FormState {
    val previous = MediaCapture.attachmentFileName(state.findFieldState(path)?.rawValue)
    val next = clearField(path)
    if (previous != null) dropIfUnreferenced(previous)
    return next
  }

  /**
   * Attachments referenced by relevant, answered media questions in the current record: the files
   * that must be sent with a submission. File names with no loaded bytes (e.g. a draft restored
   * without its media) are omitted; see [missingAttachmentFileNames].
   */
  public fun referencedAttachments(): List<MediaAttachment> =
    MediaCapture.referencedFileNames(state).mapNotNull { attachmentStore[it] }

  /** File names referenced by relevant media questions whose bytes are not loaded. */
  public fun missingAttachmentFileNames(): Set<String> =
    MediaCapture.referencedFileNames(state).filterTo(linkedSetOf()) { it !in attachmentStore }

  /**
   * Discards every attachment the session holds, releasing the storage their content owns (the
   * files of captures). Call when the form is closed for good, submitted or not: attachments an
   * attachment store took over at submission no longer own their files and are left alone.
   */
  public fun discardAttachments() {
    attachmentStore.values.forEach { it.content.discard() }
    attachmentStore.clear()
  }

  private fun dropIfUnreferenced(fileName: String) {
    val stillReferenced =
      state.fieldStates.values.any { MediaCapture.attachmentFileName(it.rawValue) == fileName }
    if (!stillReferenced) attachmentStore.remove(fileName)?.content?.discard()
  }

  /** Appends a new repeat instance to the repeat group at [repeatPath]. */
  public fun addRepeatInstance(repeatPath: NodePath): FormState =
    addRepeatInstance(repeatPath.value)

  /** Appends a new repeat instance to the repeat group at [repeatPath]. */
  public fun addRepeatInstance(repeatPath: String): FormState {
    val next = FormEngine.addRepeatInstance(compiledForm, state, repeatPath, environment)
    publish(next)
    return next
  }

  /** Removes the 1-based [repeatIndex] instance from the repeat group at [repeatPath]. */
  public fun removeRepeatInstance(repeatPath: NodePath, repeatIndex: Int): FormState =
    removeRepeatInstance(repeatPath.value, repeatIndex)

  /** Removes the 1-based [repeatIndex] instance from the repeat group at [repeatPath]. */
  public fun removeRepeatInstance(repeatPath: String, repeatIndex: Int): FormState {
    val next =
      FormEngine.removeRepeatInstance(compiledForm, state, repeatPath, repeatIndex, environment)
    publish(next)
    return next
  }

  /** Switches the active translation language and re-evaluates all labels and choice options. */
  public fun setLanguage(language: String): FormState {
    val next = FormEngine.setLanguage(compiledForm, state, language, environment)
    publish(next)
    return next
  }

  /** Replaces [environment] and re-evaluates [state] against the updated environment. */
  public fun updateEnvironment(newEnvironment: FormEnvironment): FormState {
    if (environment == newEnvironment) return state
    environment = newEnvironment
    val next = FormEngine.setLanguage(compiledForm, state, state.activeLanguage, environment)
    publish(next)
    return next
  }

  /** Finalizes and validates the current record, updating `end` timestamp preloads. */
  public fun finalize(): FinalizationResult {
    val res = FormEngine.finalize(compiledForm, state, environment)
    when (res) {
      is FinalizationResult.Success -> publish(res.state)
      is FinalizationResult.ValidationFailure -> publish(res.state)
    }
    return res
  }

  private fun publish(next: FormState) {
    state = next
    for (listener in listeners.toList()) {
      listener(next)
    }
  }
}
