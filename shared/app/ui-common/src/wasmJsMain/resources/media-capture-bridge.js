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

// Browser bridge used by the Collect One web clients to answer photo and file questions.
//
// Two entry points share one callback contract so Kotlin (JS or Wasm) can treat them alike:
//
// - `open()` uses the HTML Media Capture `capture` attribute on `<input type="file">`: on mobile
//   browsers this opens the camera directly; on desktop browsers the attribute is
//   ignored and it opens a file picker, so it is only appropriate when uploads are allowed or on
//   mobile browsers (`prefersFileInputCapture()`).
// - `openLive()` captures a photo in-page through `getUserMedia` with a full-screen overlay (live
//   preview, capture, switch camera, confirm). This is what enforces
//   "capture only" questions on desktop browsers, where a file input would silently degrade to a
//   file picker.
//
// Results are handed back as base64 plus metadata. Photos larger than `maxPixels` (XForms
// `orx:max-pixels`) are downscaled proportionally and re-encoded as JPEG.
window.AppMediaCaptureBridge = (function () {
  'use strict';

  /** Whether in-page live capture (`openLive`) can work in this browser at all. */
  function isLiveCaptureSupported() {
    return !!(
      typeof navigator !== 'undefined' &&
      navigator.mediaDevices &&
      navigator.mediaDevices.getUserMedia
    );
  }

  /**
   * Whether the HTML `capture` attribute is the better capture UX here: on phones and tablets it
   * opens the native camera app, which beats an in-page overlay.
   */
  function prefersFileInputCapture() {
    const ua = (typeof navigator !== 'undefined' && navigator.userAgent) || '';
    if (/Android|iPhone|iPad|iPod/i.test(ua)) return true;
    // iPadOS 13+ reports a desktop UA but is a touch device.
    if (/Macintosh/i.test(ua) && typeof navigator !== 'undefined' && navigator.maxTouchPoints > 1) {
      return true;
    }
    return !!(window.matchMedia && window.matchMedia('(pointer: coarse)').matches);
  }

  /**
   * @param {string} accept MIME pattern(s) for the input's `accept` attribute.
   * @param {string} capture "environment", "user", or "" to allow picking existing files.
   * @param {number} maxPixels Long-edge photo limit, or 0 for none.
   * @param {function(string, string, string, number, number, string)} callback
   *     (fileName, mimeType, base64, widthPx, heightPx, error). An empty fileName with an empty
   *     error means the user cancelled. An unknown pixel size is -1.
   */
  function open(accept, capture, maxPixels, callback) {
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = accept || '';
    if (capture) input.setAttribute('capture', capture);
    input.style.display = 'none';
    document.body.appendChild(input);

    let settled = false;
    const finish = (name, mime, b64, width, height, error) => {
      if (settled) return;
      settled = true;
      input.remove();
      callback(name, mime, b64, width, height, error);
    };
    const cancel = () => finish('', '', '', -1, -1, '');

    input.addEventListener('cancel', cancel);
    // Older browsers do not fire `cancel`; treat regaining focus without a selection as cancel.
    window.addEventListener(
      'focus',
      () =>
        setTimeout(() => {
          if (!settled && !(input.files && input.files.length)) cancel();
        }, 1500),
      { once: true },
    );

    input.addEventListener('change', () => {
      const file = input.files && input.files[0];
      if (!file) {
        cancel();
        return;
      }
      const mime = file.type || '';
      const url = URL.createObjectURL(file);

      const deliver = (blob, outMime, width, height) => {
        const reader = new FileReader();
        reader.onload = () => {
          URL.revokeObjectURL(url);
          const dataUrl = String(reader.result);
          finish(
            file.name,
            outMime,
            dataUrl.substring(dataUrl.indexOf(',') + 1),
            width,
            height,
            '',
          );
        };
        reader.onerror = () => {
          URL.revokeObjectURL(url);
          finish('', '', '', -1, -1, 'Could not read ' + file.name);
        };
        reader.readAsDataURL(blob);
      };

      if (mime.startsWith('image/')) {
        const img = new Image();
        img.onload = () => {
          const w = img.naturalWidth;
          const h = img.naturalHeight;
          const longEdge = Math.max(w, h);
          if (maxPixels > 0 && longEdge > maxPixels) {
            const scale = maxPixels / longEdge;
            const cw = Math.round(w * scale);
            const ch = Math.round(h * scale);
            const canvas = document.createElement('canvas');
            canvas.width = cw;
            canvas.height = ch;
            canvas.getContext('2d').drawImage(img, 0, 0, cw, ch);
            canvas.toBlob(
              (scaled) =>
                scaled ? deliver(scaled, 'image/jpeg', cw, ch) : deliver(file, mime, w, h),
              'image/jpeg',
              0.9,
            );
          } else {
            deliver(file, mime, w, h);
          }
        };
        img.onerror = () => deliver(file, mime, -1, -1);
        img.src = url;
      } else {
        deliver(file, mime || 'application/octet-stream', -1, -1);
      }
    });

    input.click();
  }

  // ---------------------------------------------------------------------------------------------
  // Live in-page photo capture (getUserMedia)
  // ---------------------------------------------------------------------------------------------

  const OVERLAY_ID = 'app-media-capture-overlay';

  function humanMediaError(err) {
    const name = (err && err.name) || '';
    if (['NotAllowedError', 'SecurityError', 'PermissionDeniedError'].includes(name)) {
      return 'Camera access was denied.';
    }
    if (['NotFoundError', 'DevicesNotFoundError', 'OverconstrainedError'].includes(name)) {
      return 'No camera was found on this device.';
    }
    if (['NotReadableError', 'TrackStartError', 'AbortError'].includes(name)) {
      return 'The camera is in use by another app.';
    }
    return 'Camera capture failed' + (err && err.message ? ': ' + err.message : '.');
  }

  function el(tag, styles, text) {
    const node = document.createElement(tag);
    if (styles) Object.assign(node.style, styles);
    if (text != null) node.textContent = text;
    return node;
  }

  // App Dark ColorScheme tokens (shared/ui/.../AppColorSchemes.kt):
  // primary #9CD49F, onPrimary #003914, onSurface #E0E4DB, surfaceContainer #1C211C,
  // outline #8B9389, error #FFB4AB, onError #690005, scrim #000000.
  const THEME = {
    primary: '#9CD49F',
    onPrimary: '#003914',
    onSurface: '#E0E4DB',
    surfaceContainer: '#1C211C',
    outline: '#8B9389',
    error: '#FFB4AB',
    onError: '#690005',
  };

  function button(label, variant) {
    const filled = variant === 'filled';
    const b = el(
      'button',
      {
        font: "500 15px/20px 'Google Sans Flex', system-ui, sans-serif",
        padding: '0 24px',
        height: '44px',
        borderRadius: '22px',
        border: filled ? 'none' : '1px solid ' + THEME.outline,
        background: filled ? THEME.primary : 'transparent',
        color: filled ? THEME.onPrimary : THEME.onSurface,
        cursor: 'pointer',
        minWidth: '96px',
      },
      label,
    );
    b.type = 'button';
    return b;
  }

  /**
   * Captures a photo in-page with a live camera preview overlay.
   *
   * @param {string} facing "environment" (rear camera) or "user" (front camera).
   * @param {number} maxPixels Long-edge photo limit, or 0 for none.
   * @param {function(string, string, string, number, number, string)} callback Same contract as
   *     `open()`: (fileName, mimeType, base64, widthPx, heightPx, error).
   */
  function openLive(facing, maxPixels, callback) {
    let settled = false;
    let stream = null;
    let previewUrl = null;
    const previous = document.getElementById(OVERLAY_ID);
    if (previous) previous.remove();

    const overlay = el('div', {
      position: 'fixed',
      inset: '0',
      zIndex: '2147483000',
      background: 'rgba(0,0,0,0.88)',
      display: 'flex',
      flexDirection: 'column',
      alignItems: 'center',
      justifyContent: 'center',
      gap: '16px',
      padding: '24px',
      boxSizing: 'border-box',
      color: THEME.onSurface,
      font: "400 14px/20px 'Google Sans Flex', system-ui, sans-serif",
    });
    overlay.id = OVERLAY_ID;
    overlay.setAttribute('role', 'dialog');
    overlay.setAttribute('aria-modal', 'true');

    const title = el('div', { font: "500 18px/24px 'Google Sans Flex', system-ui, sans-serif" });
    const stage = el('div', {
      width: 'min(90vw, 720px)',
      maxHeight: '60vh',
      borderRadius: '16px',
      overflow: 'hidden',
      background: THEME.surfaceContainer,
      display: 'flex',
      alignItems: 'center',
      justifyContent: 'center',
    });
    const status = el('div', { minHeight: '20px', opacity: '0.85' });
    const controls = el('div', {
      display: 'flex',
      flexWrap: 'wrap',
      gap: '12px',
      justifyContent: 'center',
    });
    overlay.append(title, stage, status, controls);
    document.body.appendChild(overlay);

    const cleanup = () => {
      if (stream) stream.getTracks().forEach((t) => t.stop());
      stream = null;
      if (previewUrl) URL.revokeObjectURL(previewUrl);
      previewUrl = null;
      document.removeEventListener('keydown', onKey);
      overlay.remove();
    };
    const finish = (name, mime, b64, width, height, error) => {
      if (settled) return;
      settled = true;
      cleanup();
      callback(name, mime, b64, width, height, error);
    };
    const cancel = () => finish('', '', '', -1, -1, '');
    const fail = (message) => finish('', '', '', -1, -1, message);
    const onKey = (e) => {
      if (e.key === 'Escape') cancel();
    };
    document.addEventListener('keydown', onKey);

    if (!isLiveCaptureSupported()) {
      fail(
        window.isSecureContext === false
          ? 'Live capture needs a secure (https) connection.'
          : "This browser can't capture media directly.",
      );
      return;
    }

    title.textContent = 'Take photo';

    const deliverBlob = (blob, fileName, width, height) => {
      const reader = new FileReader();
      reader.onload = () => {
        const dataUrl = String(reader.result);
        finish(
          fileName,
          blob.type || '',
          dataUrl.substring(dataUrl.indexOf(',') + 1),
          width,
          height,
          '',
        );
      };
      reader.onerror = () => fail('Could not read the captured photo.');
      reader.readAsDataURL(blob);
    };

    /** Confirm step: shows the still with Use / Retake. */
    const showConfirm = (blob, width, height, onRetake) => {
      stage.replaceChildren();
      controls.replaceChildren();
      status.textContent = '';
      previewUrl = URL.createObjectURL(blob);
      const media = el('img', { maxWidth: '100%', maxHeight: '60vh', display: 'block' });
      media.alt = 'Captured photo';
      media.src = previewUrl;
      stage.appendChild(media);
      const fileName = 'photo-' + Date.now() + '.jpg';
      const use = button('Use', 'filled');
      use.onclick = () => deliverBlob(blob, fileName, width, height);
      const retake = button('Retake', 'outlined');
      retake.onclick = () => {
        if (previewUrl) URL.revokeObjectURL(previewUrl);
        previewUrl = null;
        onRetake();
      };
      const cancelBtn = button('Cancel', 'outlined');
      cancelBtn.onclick = cancel;
      controls.append(retake, use, cancelBtn);
      use.focus();
    };

    const start = (useFacing) => {
      if (stream) stream.getTracks().forEach((t) => t.stop());
      stream = null;
      stage.replaceChildren();
      controls.replaceChildren();
      status.textContent = 'Starting camera…';

      navigator.mediaDevices
        .getUserMedia({ video: { facingMode: useFacing || 'environment' }, audio: false })
        .then((s) => {
          if (settled) {
            s.getTracks().forEach((t) => t.stop());
            return;
          }
          stream = s;
          status.textContent = '';
          setUpCameraStage(useFacing);
        })
        .catch((err) => fail(humanMediaError(err)));
    };

    const addSwitchCamera = (currentFacing) => {
      if (!navigator.mediaDevices.enumerateDevices) return;
      navigator.mediaDevices
        .enumerateDevices()
        .then((devices) => {
          if (settled) return;
          const cameras = devices.filter((d) => d.kind === 'videoinput');
          if (cameras.length < 2) return;
          const sw = button('Switch camera', 'outlined');
          sw.onclick = () => start(currentFacing === 'user' ? 'environment' : 'user');
          controls.insertBefore(sw, controls.firstChild);
        })
        .catch(() => {});
    };

    const setUpCameraStage = (currentFacing) => {
      const video = el('video', { maxWidth: '100%', maxHeight: '60vh', display: 'block' });
      video.autoplay = true;
      video.muted = true;
      video.playsInline = true;
      video.srcObject = stream;
      stage.appendChild(video);
      const cancelBtn = button('Cancel', 'outlined');
      cancelBtn.onclick = cancel;

      const shoot = button('Capture', 'filled');
      shoot.onclick = () => {
        let w = video.videoWidth;
        let h = video.videoHeight;
        if (!w || !h) {
          status.textContent = 'Camera is not ready yet.';
          return;
        }
        const longEdge = Math.max(w, h);
        if (maxPixels > 0 && longEdge > maxPixels) {
          const scale = maxPixels / longEdge;
          w = Math.round(w * scale);
          h = Math.round(h * scale);
        }
        const canvas = document.createElement('canvas');
        canvas.width = w;
        canvas.height = h;
        canvas.getContext('2d').drawImage(video, 0, 0, w, h);
        canvas.toBlob(
          (blob) => {
            if (!blob) {
              fail('Could not encode the photo.');
              return;
            }
            if (stream) stream.getTracks().forEach((t) => t.stop());
            stream = null;
            showConfirm(blob, w, h, () => start(currentFacing));
          },
          'image/jpeg',
          0.9,
        );
      };
      controls.append(shoot, cancelBtn);
      shoot.focus();
      addSwitchCamera(currentFacing);
    };

    start(facing === 'user' ? 'user' : 'environment');
  }

  return {
    open: open,
    openLive: openLive,
    isLiveCaptureSupported: isLiveCaptureSupported,
    prefersFileInputCapture: prefersFileInputCapture,
  };
})();
