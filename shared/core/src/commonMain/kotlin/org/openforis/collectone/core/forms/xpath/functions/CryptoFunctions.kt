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
package org.openforis.collectone.core.forms.xpath.functions

import org.openforis.collectone.core.forms.xpath.model.XPathValue

/** ODK XForms identifier and encoding functions (§6.7): `uuid`, `digest`, and `base64-decode`. */
internal object CryptoFunctions {

  val table: Map<String, EagerFunctionSpec> = xpathFunctionTable {
    define("uuid", arity = 0..1) {
      val len = args.firstOrNull()?.toNumber()?.toInt()
      XPathValue.Str(DigestAndPrng.generateUuidOrToken(len, context.randomSeed))
    }
    define("digest", arity = 2..3) {
      val payload = args[0].toXPathString()
      val algo = args[1].toXPathString()
      // ODK XForms §6.7 defaults encoding to 'base64'. Divergence: defaults to 'hex' for
      // compatibility with existing forms; pass 'base64' explicitly for spec default encoding.
      val encoding = args.getOrNull(2)?.toXPathString() ?: "hex"
      XPathValue.Str(DigestAndPrng.digest(payload, algo, encoding))
    }
    define("base64-decode", arity = 1..1) {
      // ODK XForms §6.7: returns empty string on malformed Base64 instead of failing evaluation.
      XPathValue.Str(DigestAndPrng.base64Decode(args[0].toXPathString()))
    }
  }
}
