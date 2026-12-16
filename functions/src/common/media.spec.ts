/**
 * Copyright 2026 The Ground Authors.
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

import { Request } from 'firebase-functions/v2/https';
import { getPublicBaseUrl } from './media';

describe('getPublicBaseUrl()', () => {
  const variables = ['PUBLIC_BASE_URL', 'FUNCTIONS_EMULATOR', 'GCLOUD_PROJECT'];
  let saved: Record<string, string | undefined>;

  function request(headers: Record<string, string>): Request {
    return { headers } as unknown as Request;
  }

  beforeEach(() => {
    saved = Object.fromEntries(variables.map(v => [v, process.env[v]]));
    variables.forEach(v => delete process.env[v]);
  });

  afterEach(() => {
    variables.forEach(v => {
      if (saved[v] === undefined) delete process.env[v];
      else process.env[v] = saved[v];
    });
  });

  it('uses the address of the project, not the one of the request', () => {
    process.env['GCLOUD_PROJECT'] = 'of-ground';

    expect(
      getPublicBaseUrl(
        request({
          host: 'exportcsv-abc-uc.a.run.app',
          'x-forwarded-host': 'evil.example',
        })
      )
    ).toBe('https://ground.openforis.org');
  });

  it('uses the default hosting domain of other projects', () => {
    process.env['GCLOUD_PROJECT'] = 'ground-dev-sig';

    expect(getPublicBaseUrl(request({ host: 'evil.example' }))).toBe(
      'https://ground-dev-sig.web.app'
    );
  });

  it('prefers the configured address', () => {
    process.env['GCLOUD_PROJECT'] = 'of-ground';
    process.env['PUBLIC_BASE_URL'] = 'https://ground.example.org/';

    expect(getPublicBaseUrl(request({ host: 'evil.example' }))).toBe(
      'https://ground.example.org'
    );
  });

  it('ignores a configured address that is not an origin', () => {
    process.env['GCLOUD_PROJECT'] = 'ground-dev-sig';
    process.env['PUBLIC_BASE_URL'] = 'javascript:alert(1)';

    expect(getPublicBaseUrl(request({ host: 'evil.example' }))).toBe(
      'https://ground-dev-sig.web.app'
    );
  });

  it('uses the request in the emulator', () => {
    process.env['FUNCTIONS_EMULATOR'] = 'true';
    process.env['GCLOUD_PROJECT'] = 'demo-local';

    expect(
      getPublicBaseUrl(
        request({ host: 'localhost:5001', 'x-forwarded-proto': 'http' })
      )
    ).toBe('http://localhost:5001');
  });

  it('uses the request outside of a project', () => {
    expect(getPublicBaseUrl(request({ host: 'ground.example.com' }))).toBe(
      'https://ground.example.com'
    );
  });
});
