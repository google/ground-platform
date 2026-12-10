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
import type { Response } from 'express';
import { StatusCodes } from 'http-status-codes';
import { sessionLogoutHandler } from './session-logout';

describe('sessionLogoutHandler', () => {
  let res: jasmine.SpyObj<Response>;

  beforeEach(() => {
    res = jasmine.createSpyObj<Response>('response', [
      'setHeader',
      'clearCookie',
      'status',
      'send',
      'end',
    ]);
    res.status.and.returnValue(res);
  });

  it('clears the session cookie with the options it was set with', async () => {
    await sessionLogoutHandler({ method: 'POST' } as Request, res);

    expect(res.clearCookie as jasmine.Spy).toHaveBeenCalledOnceWith(
      '__session',
      jasmine.objectContaining({ httpOnly: true, secure: true })
    );
    expect(res.status).toHaveBeenCalledWith(StatusCodes.NO_CONTENT);
  });

  it('rejects methods other than POST without clearing the cookie', async () => {
    await sessionLogoutHandler({ method: 'GET' } as Request, res);

    expect(res.clearCookie).not.toHaveBeenCalled();
    expect(res.status).toHaveBeenCalledWith(StatusCodes.METHOD_NOT_ALLOWED);
  });
});
