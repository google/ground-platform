/**
 * Copyright 2023 The Ground Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the 'License');
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an 'AS IS' BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import cors from 'cors';
import { DecodedIdToken } from 'firebase-admin/auth';
import { HttpsOptions, Request, onRequest } from 'firebase-functions/v2/https';
import type { Response } from 'express';
import { StatusCodes } from 'http-status-codes';
import { getDecodedIdToken } from './common/auth';
import cookieParser from 'cookie-parser';

const corsOptions = { origin: true };
const corsMiddleware = cors(corsOptions);

/** Token to be used when running on local emulator for debugging. */
export class EmulatorIdToken implements DecodedIdToken {
  aud = '';
  auth_time = 0;
  exp = 0;
  firebase = { identities: {}, sign_in_provider: '' };
  iat = 0;
  iss = '';
  sub = '';
  uid = 'emu';
}

/**
 * Checks for and extracts the current user's details, passing them to the provided function if found.
 * Sends an UNAUTHORIZED HTTP response code if not present or invalid.
 */
async function requireIdToken(
  req: Request,
  res: Response,
  next: (decodedIdToken: DecodedIdToken) => Promise<any>
): Promise<any> {
  if (process.env.FUNCTIONS_EMULATOR === 'true') {
    console.warn('Local emulator detected. Bypassing authentication.');
    return next(new EmulatorIdToken());
  }
  let token: DecodedIdToken | undefined;
  try {
    token = await getDecodedIdToken(req);
  } catch (error) {
    // Invalid, expired or revoked credentials.
    console.warn(error);
  }
  if (token) {
    return next(token);
  } else {
    return res.status(StatusCodes.UNAUTHORIZED).send('Unauthorized');
  }
}

function onError(res: any, err: any) {
  console.error(err);
  res
    .status(StatusCodes.INTERNAL_SERVER_ERROR)
    .end(`Internal error: ${err.message}`);
}

export type HttpsRequestHandler = (
  req: Request,
  res: Response,
  idToken: DecodedIdToken
) => Promise<any>;

/**
 * A synchronous HTTPS request handler. The HTTPS request is closed as soon as the handler resolves.
 */
export function onHttpsRequest(
  handler: HttpsRequestHandler,
  options: HttpsOptions = {}
) {
  return onRequest(options, (req: Request, res: Response) =>
    corsMiddleware(req, res, () =>
      cookieParser()(
        req as any,
        res as any,
        async () =>
          await requireIdToken(req, res, async (idToken: DecodedIdToken) => {
            try {
              await handler(req, res, idToken);
            } catch (error) {
              onError(res, error);
            }
          })
      )
    )
  );
}

/**
 * An HTTPS request handler which requires no credentials. Only for endpoints
 * that must work for callers whose credentials are missing or invalid.
 */
export function onUnauthenticatedHttpsRequest(
  handler: (req: Request, res: Response) => Promise<any>,
  options: HttpsOptions = {}
) {
  return onRequest(options, (req: Request, res: Response) =>
    corsMiddleware(req, res, async () => {
      try {
        await handler(req, res);
      } catch (error) {
        onError(res, error);
      }
    })
  );
}

/** A function which is to be called by HTTPS callbacks on failure. */
export type ErrorHandler = (httpStatusCode: number, message: string) => void;

/**
 * A callback-based HTTPS request handler. Functions of this type are expected to call
 * `done()` on completion or `error()` on failure. The function itself may return before
 * work is completed, but the HTTPS request will not complete until one of those two
 * callbacks are invoked.
 */
export type HttpsRequestCallback = (
  req: Request,
  res: Response<any>,
  user: DecodedIdToken,
  done: () => void,
  error: ErrorHandler
) => void;

export async function invokeCallbackAsync(
  callback: HttpsRequestCallback,
  req: Request,
  res: Response<any>,
  user: DecodedIdToken
) {
  await new Promise((resolve, reject) =>
    invokeCallback(
      callback,
      req,
      res,
      user,
      () => {
        res.status(StatusCodes.OK).end();
        resolve(undefined);
      },
      (errorCode: number, message: string) => {
        res.status(errorCode).end(message);
        reject(`${message} (HTTP status ${errorCode})`);
      }
    )
  );
}

function invokeCallback(
  callback: HttpsRequestCallback,
  req: Request,
  res: Response<any>,
  user: DecodedIdToken,
  done: () => void,
  error: ErrorHandler
) {
  try {
    callback(req, res, user, done, error);
  } catch (e: any) {
    console.error('Unhandled exception', e);
    error(StatusCodes.INTERNAL_SERVER_ERROR, e.toString());
  }
}

/**
 * Call an asynchronous HTTPS request handler. Handlers of this type are expected to call
 * `done()` on completion or `error()` on failure. The handler itself may return before
 * work is completed, but the HTTPS request will not complete until one of those two
 * callbacks are invoked.
 */
export function onHttpsRequestAsync(
  callback: HttpsRequestCallback,
  options: HttpsOptions = {}
) {
  return onRequest(options, (req: Request, res: Response) =>
    corsMiddleware(req, res, () =>
      cookieParser()(
        req as any,
        res as any,
        async () =>
          await requireIdToken(req, res, async (idToken: DecodedIdToken) => {
            try {
              await invokeCallbackAsync(callback, req, res, idToken);
            } catch {
              // The error response has already been sent, and the failure
              // logged by invokeCallback or the callback itself.
            }
          })
      )
    )
  );
}
