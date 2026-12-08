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
@file:OptIn(ExperimentalEncodingApi::class, ExperimentalWasmJsInterop::class)

package org.openforis.collectone.web.ui.common

import kotlin.coroutines.resume
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.openforis.collectone.app.ui.text.toUiText
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.web_file_read_failed

private val filePickerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/**
 * Opens a hidden `<input type="file">` and returns the selected file's raw bytes as Base64.
 *
 * Calls back with `(fileName, base64, error)`; an empty `fileName` means the picker was cancelled,
 * and a non-empty `error` means the chosen file couldn't be read.
 */
@JsFun(
  """(accept, callback) => {
  const input = document.createElement('input');
  input.type = 'file';
  input.accept = accept;
  input.style.display = 'none';
  let done = false;
  const finish = (name, b64, error) => {
    if (done) return;
    done = true;
    input.remove();
    callback(name, b64, error);
  };
  const bytesToBase64 = (u8) => {
    let binary = '';
    const chunkSize = 0x8000;
    for (let i = 0; i < u8.length; i += chunkSize) {
      binary += String.fromCharCode.apply(null, u8.subarray(i, i + chunkSize));
    }
    return btoa(binary);
  };
  input.addEventListener('change', async () => {
    const file = input.files && input.files[0];
    if (!file) { finish('', '', ''); return; }
    try {
      const ab = await file.arrayBuffer();
      finish(file.name, bytesToBase64(new Uint8Array(ab)), '');
    } catch (e) {
      finish(file.name, '', 'read-failed');
    }
  });
  input.addEventListener('cancel', () => finish('', '', ''));
  document.body.appendChild(input);
  input.click();
}"""
)
private external fun jsPickFileBase64(accept: String, callback: (String, String, String) -> Unit)

/**
 * Decompresses raw-DEFLATE bytes (passed as Base64) using the browser's `DecompressionStream`.
 * Calls back with `(decompressedBase64, ok)`.
 */
@JsFun(
  """(base64, callback) => {
  if (typeof DecompressionStream === 'undefined') {
    callback('', false);
    return;
  }
  (async () => {
    try {
      const binary = atob(base64);
      const input = new Uint8Array(binary.length);
      for (let i = 0; i < binary.length; i++) input[i] = binary.charCodeAt(i);
      const ds = new DecompressionStream('deflate-raw');
      const writer = ds.writable.getWriter();
      writer.write(input);
      writer.close();
      const out = new Uint8Array(await new Response(ds.readable).arrayBuffer());
      let outBin = '';
      const chunkSize = 0x8000;
      for (let i = 0; i < out.length; i += chunkSize) {
        outBin += String.fromCharCode.apply(null, out.subarray(i, i + chunkSize));
      }
      callback(btoa(outBin), true);
    } catch (e) {
      callback('', false);
    }
  })();
}"""
)
private external fun jsInflateRawBase64(base64: String, callback: (String, Boolean) -> Unit)

private suspend fun inflateRawInBrowser(compressed: ByteArray): ByteArray? =
  suspendCancellableCoroutine { continuation ->
    jsInflateRawBase64(Base64.encode(compressed)) { decompressedBase64, ok ->
      val decoded =
        if (ok) {
          try {
            Base64.decode(decompressedBase64)
          } catch (_: IllegalArgumentException) {
            null
          }
        } else {
          null
        }
      if (continuation.isActive) continuation.resume(decoded)
    }
  }

internal actual val isPlatformTextFilePickerAvailable: Boolean = true

actual fun openPlatformTextFilePicker(
  accept: String,
  onResult: (TextFilePickResult) -> Unit,
) {
  jsPickFileBase64(accept) { fileName, base64, error ->
    when {
      error.isNotEmpty() ->
        onResult(TextFilePickResult.Failed(Res.string.web_file_read_failed.toUiText(fileName)))
      fileName.isEmpty() -> onResult(TextFilePickResult.Cancelled)
      else -> {
        val bytes =
          try {
            Base64.decode(base64)
          } catch (_: IllegalArgumentException) {
            onResult(TextFilePickResult.Failed(Res.string.web_file_read_failed.toUiText(fileName)))
            return@jsPickFileBase64
          }
        filePickerScope.launch {
          val text = ArchiveTextExtractor.extractText(fileName, bytes, ::inflateRawInBrowser)
          onResult(TextFilePickResult.Picked(fileName, text))
        }
      }
    }
  }
}
