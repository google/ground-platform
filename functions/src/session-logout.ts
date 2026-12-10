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
import { clearSessionCookie } from './common/auth';

/**
 * Removes the session cookie set by `sessionLogin`, so that links which rely on
 * it (exported CSVs, photo links) stop working in this browser after sign out.
 *
 * No credentials are required: the cookie may already be expired or revoked,
 * and it must be removable regardless.
 */
export async function sessionLogoutHandler(req: Request, res: Response) {
  if (req.method !== 'POST') {
    res.status(StatusCodes.METHOD_NOT_ALLOWED).send('Method not allowed');
    return;
  }
  // Required for CDN, as in `sessionLogin`.
  res.setHeader('Cache-Control', 'private');
  clearSessionCookie(res);
  res.status(StatusCodes.NO_CONTENT).end();
}
