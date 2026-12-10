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

// Ensure the Skia/Compose WebGL framebuffer preserves alpha transparency when
// the AppMap web renderer clears the map viewport rectangle with BlendMode.Clear.
(function () {
  const origGetContext = HTMLCanvasElement.prototype.getContext;
  HTMLCanvasElement.prototype.getContext = function (type, attrs) {
    const isMapboxCanvas =
      this.classList && this.classList.contains('mapboxgl-canvas');
    if (
      !isMapboxCanvas &&
      (type === 'webgl' ||
        type === 'webgl2' ||
        type === 'experimental-webgl')
    ) {
      attrs = Object.assign({}, attrs || {}, {
        alpha: true,
        premultipliedAlpha: true,
        preserveDrawingBuffer: true,
      });
      const gl = origGetContext.call(this, type, attrs);
      if (gl && !gl.__collectOneAlphaPatched) {
        gl.__collectOneAlphaPatched = true;
        const origColorMask = gl.colorMask.bind(gl);
        gl.colorMask = function (r, g, b, a) {
          return origColorMask(r, g, b, r && g && b ? true : a);
        };
      }
      return gl;
    }
    return origGetContext.call(this, type, attrs);
  };
})();
