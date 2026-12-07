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

import * as adminAuth from 'firebase-admin/auth';
import type { Auth, DecodedIdToken } from 'firebase-admin/auth';
import { Request } from 'firebase-functions/v2/https';
import type { Response } from 'express';
import { StatusCodes } from 'http-status-codes';
import {
  HttpsRequestCallback,
  onHttpsRequest,
  onHttpsRequestAsync,
} from './handlers';

/** What the wrapped function sent back, or `undefined` if it never replied. */
interface Reply {
  status: number;
  body: unknown;
}

/**
 * Sends a GET request through `fn` and resolves to the reply, or to
 * `undefined` if no reply arrives within `timeoutMs`.
 */
function send(
  fn: (req: Request, res: Response) => unknown,
  headers: Record<string, string> = {},
  timeoutMs = 500
): Promise<Reply | undefined> {
  return new Promise(resolve => {
    let status: number = StatusCodes.OK;
    const responseHeaders: Record<string, unknown> = {};
    const reply = (body: unknown) => {
      resolve({ status, body });
      return res;
    };
    const res = {
      status: (code: number) => {
        status = code;
        return res;
      },
      send: reply,
      end: reply,
      setHeader: (name: string, value: unknown) => {
        responseHeaders[name.toLowerCase()] = value;
      },
      getHeader: (name: string) => responseHeaders[name.toLowerCase()],
    };
    const req = { method: 'GET', url: '/', headers };
    fn(req as unknown as Request, res as unknown as Response);
    setTimeout(() => resolve(undefined), timeoutMs);
  });
}

/** Lets Node report any promise rejection left unhandled by the request. */
function settle(): Promise<void> {
  return new Promise(resolve => setTimeout(resolve, 10));
}

describe('handlers', () => {
  const user = { uid: 'user1', email: 'user1@test.it' } as DecodedIdToken;
  let verifyIdToken: jasmine.Spy;
  let verifySessionCookie: jasmine.Spy;

  beforeEach(() => {
    delete process.env.FUNCTIONS_EMULATOR;
    verifyIdToken = jasmine.createSpy('verifyIdToken').and.resolveTo(user);
    verifySessionCookie = jasmine
      .createSpy('verifySessionCookie')
      .and.resolveTo(user);
    spyOn(adminAuth, 'getAuth').and.returnValue({
      verifyIdToken,
      verifySessionCookie,
    } as unknown as Auth);
  });

  describe('onHttpsRequest()', () => {
    it('passes the verified bearer token to the handler', async () => {
      const handler = jasmine
        .createSpy('handler')
        .and.callFake(
          async (_req: Request, res: Response, token: DecodedIdToken) => {
            res.status(StatusCodes.OK).send(token.uid);
          }
        );

      const reply = await send(onHttpsRequest(handler), {
        authorization: 'Bearer id-token',
      });

      expect(verifyIdToken).toHaveBeenCalledOnceWith('id-token');
      expect(reply).toEqual({ status: StatusCodes.OK, body: 'user1' });
    });

    it('accepts a session cookie, checking whether it was revoked', async () => {
      const handler = jasmine
        .createSpy('handler')
        .and.callFake(async (_req: Request, res: Response) => {
          res.status(StatusCodes.OK).send('ok');
        });

      const reply = await send(onHttpsRequest(handler), {
        cookie: '__session=session-cookie',
      });

      expect(verifySessionCookie).toHaveBeenCalledOnceWith(
        'session-cookie',
        true
      );
      expect(reply?.status).toBe(StatusCodes.OK);
    });

    it('responds 401 without calling the handler when there are no credentials', async () => {
      const handler = jasmine.createSpy('handler');

      const reply = await send(onHttpsRequest(handler));

      expect(reply).toEqual({
        status: StatusCodes.UNAUTHORIZED,
        body: 'Unauthorized',
      });
      expect(handler).not.toHaveBeenCalled();
    });

    it('responds 401 when the token fails verification', async () => {
      spyOn(console, 'warn');
      verifyIdToken.and.rejectWith(new Error('Firebase ID token has expired'));
      const handler = jasmine.createSpy('handler');

      const reply = await send(onHttpsRequest(handler), {
        authorization: 'Bearer expired-token',
      });

      expect(reply).toEqual({
        status: StatusCodes.UNAUTHORIZED,
        body: 'Unauthorized',
      });
      expect(handler).not.toHaveBeenCalled();
    });

    it('responds 401 when the session cookie was revoked', async () => {
      spyOn(console, 'warn');
      verifySessionCookie.and.rejectWith(
        new Error('The Firebase session cookie has been revoked')
      );
      const handler = jasmine.createSpy('handler');

      const reply = await send(onHttpsRequest(handler), {
        cookie: '__session=revoked-cookie',
      });

      expect(reply?.status).toBe(StatusCodes.UNAUTHORIZED);
      expect(handler).not.toHaveBeenCalled();
    });

    it('responds 500 with the message when the handler throws', async () => {
      spyOn(console, 'error');
      const handler = jasmine
        .createSpy('handler')
        .and.rejectWith(new Error('boom'));

      const reply = await send(onHttpsRequest(handler), {
        authorization: 'Bearer id-token',
      });

      expect(reply).toEqual({
        status: StatusCodes.INTERNAL_SERVER_ERROR,
        body: 'Internal error: boom',
      });
    });
  });

  describe('onHttpsRequestAsync()', () => {
    const credentials = { authorization: 'Bearer id-token' };

    it('responds 200 when the callback calls done()', async () => {
      const callback: HttpsRequestCallback = (_req, _res, _user, done) =>
        done();

      const reply = await send(onHttpsRequestAsync(callback), credentials);

      expect(reply?.status).toBe(StatusCodes.OK);
    });

    it('responds with the status and message passed to error()', async () => {
      spyOn(console, 'warn');
      const callback: HttpsRequestCallback = (
        _req,
        _res,
        _user,
        _done,
        error
      ) => error(StatusCodes.BAD_REQUEST, 'Bad file');

      const reply = await send(onHttpsRequestAsync(callback), credentials);
      await settle();

      expect(reply).toEqual({
        status: StatusCodes.BAD_REQUEST,
        body: 'Bad file',
      });
    });

    it('responds 500 when the callback throws', async () => {
      spyOn(console, 'error');
      spyOn(console, 'warn');
      const callback: HttpsRequestCallback = () => {
        throw new Error('boom');
      };

      const reply = await send(onHttpsRequestAsync(callback), credentials);
      await settle();

      expect(reply).toEqual({
        status: StatusCodes.INTERNAL_SERVER_ERROR,
        body: 'Error: boom',
      });
    });

    it('responds 401 without calling the callback when there are no credentials', async () => {
      const callback = jasmine.createSpy('callback');

      const reply = await send(onHttpsRequestAsync(callback));

      expect(reply?.status).toBe(StatusCodes.UNAUTHORIZED);
      expect(callback).not.toHaveBeenCalled();
    });
  });
});
