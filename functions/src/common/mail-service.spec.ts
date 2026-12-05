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

import { MailService } from './mail-service';

describe('MailService', () => {
  const SERVER = {
    id: 'smtp',
    host: 'smtp.example.com',
    port: 587,
    username: 'ground@example.com',
  };

  /** Returns a service whose transport records mail instead of sending it. */
  function serviceWith(config: object = {}) {
    const service = new MailService({
      ...SERVER,
      password: 'secret',
      ...config,
    });
    const sendMail = spyOn(service['transporter_'], 'sendMail').and.resolveTo(
      {}
    );
    return { service, sendMail };
  }

  const email = (html: string) => ({
    to: 'user@example.com',
    subject: 'Welcome',
    html,
  });

  it('sends from the configured sender', async () => {
    const { service, sendMail } = serviceWith({
      sender: 'noreply@example.com',
    });

    await service.sendMail(email('Hello'));

    expect(sendMail).toHaveBeenCalledOnceWith({
      from: 'noreply@example.com',
      to: 'user@example.com',
      subject: 'Welcome',
      html: 'Hello',
    });
  });

  it('keeps only line breaks and links in the body', async () => {
    const { service, sendMail } = serviceWith();

    await service.sendMail(
      email(
        '<b>Hi</b><br><a href="https://example.com" onclick="x()">link</a>' +
          '<script>alert(1)</script><img src="x">'
      )
    );

    expect(sendMail.calls.mostRecent().args[0].html).toBe(
      'Hi<br /><a href="https://example.com">link</a>'
    );
  });

  it('logs failures instead of throwing', async () => {
    const { service, sendMail } = serviceWith();
    const error = new Error('SMTP down');
    sendMail.and.rejectWith(error);
    spyOn(console, 'error');

    await expectAsync(service.sendMail(email('Hello'))).toBeResolved();
    expect(console.error).toHaveBeenCalledWith(error);
  });
});
