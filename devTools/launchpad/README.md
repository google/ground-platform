<!--
  Copyright 2026 The Collect One Authors.

  Licensed under the Apache License, Version 2.0 (the "License");
  you may not use this file except in compliance with the License.
  You may obtain a copy of the License at

      https://www.apache.org/licenses/LICENSE-2.0

  Unless required by applicable law or agreed to in writing, software
  distributed under the License is distributed on an "AS IS" BASIS,
  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
  See the License for the specific language governing permissions and
  limitations under the License.
-->

# Collect One Dev Launchpad

A browser page for starting, stopping, and watching the Collect One server and
clients during local development, styled after the LCARS interface from Star
Trek: The Next Generation. It's a Node.js script with no dependencies beyond
Node 22.

![Launchpad overview with the server, web console, mobile app, and Spanner emulator running](launchpad-overview.png)

## Running It

From the repository root:

```bash
bash devTools/launchpad.sh              # http://localhost:8099
bash devTools/launchpad.sh --port 9000  # Another port (or PORT=9000)
bash devTools/launchpad.sh --start-all  # Also start the emulator, server, and both clients
bash devTools/launchpad.sh --kill-existing --start-all  # Fresh start: stop what's running first
```

`--start-all` does what **Start all** does as soon as the launchpad is up:
it starts the server (which starts the Spanner emulator first), web console,
and mobile app, skipping any that are already running. Their logs appear on the Logs page.

`--kill-existing` first stops a launchpad already using the launchpad port and
every service that's running, wherever it was started (another workspace, a
terminal, or an earlier launchpad), and waits for their ports to be released.
Combined with `--start-all`, the launchpad then starts the server and clients
itself, so their logs appear on the Logs page.

Then open `http://localhost:8099`. Links to the other services follow whichever
host you opened the launchpad on.

## Network Access

The launchpad has no sign-in: whoever can send it requests can start and stop
services, read their logs, and change the server URL in `local.properties`. So
by default:

-   It listens on `127.0.0.1` only, so other machines can't connect.
-   It only answers requests addressed to `localhost`, `127.0.0.1`, or `[::1]`
    on its own port (the `Host` header), and refuses requests that a page on
    another origin sent (the `Origin` header). It sends no CORS headers.
-   Requests that change something (every `POST`) must also have
    `Content-Type: application/json`.

Together these keep a web page you happen to have open in another tab from
driving the launchpad, including through a domain name that resolves to your
machine (DNS rebinding).

To reach the launchpad from elsewhere, prefer forwarding the port, which keeps
it listening on `127.0.0.1`:

```bash
ssh -L 8099:localhost:8099 <workstation>   # then open http://localhost:8099
```

If you reach it through a hostname of its own instead (your workstation's
hostname, or an HTTPS proxy in front of the port), name that host with
`--allow-host` so requests addressed to it are accepted. And if the connection
doesn't arrive on the loopback interface, also choose the address to listen on
with `--host`:

```bash
# A proxy on this machine that forwards https://8099-ws.proxy.example.com to port 8099:
bash devTools/launchpad.sh --allow-host 8099-ws.proxy.example.com

# Directly from another machine or a phone, by hostname or by IP address:
bash devTools/launchpad.sh --host 0.0.0.0 --allow-host ws.example.com --allow-host 192.168.1.20
```

| Option | Environment variable | Does |
| :--- | :--- | :--- |
| `--host <address>` | `LAUNCHPAD_HOST` | Address to listen on: `localhost` or an IP address. Default `127.0.0.1`. `0.0.0.0` listens on every interface. |
| `--allow-host <host[:port]>` | `LAUNCHPAD_ALLOWED_HOSTS` (comma-separated) | Also accepts requests addressed to, and pages served from, this host. Without a port, any port. Repeatable. |

> **Warning:** With `--host` set to anything but a loopback address, every
> machine that can connect to that address can control your local services
> and read their logs. Do this only on a network you trust, never on shared or
> public Wi-Fi. The launchpad prints a warning when it starts this way.

Listening on a specific non-loopback address (`--host 192.168.1.20`) accepts
requests addressed to that address without `--allow-host`; `0.0.0.0` accepts
only the loopback names until you add hosts.

## Services

| Service | Port | Directory | Started with |
| :--- | :--- | :--- | :--- |
| Server | 8080 | `.` | `./gradlew :server:run` |
| Web console | 8092 | `.` | `./gradlew :webApp:wasmJsBrowserDevelopmentRun` |
| Mobile app | 8093 | `.` | `./gradlew :mobileWebApp:wasmJsBrowserDevelopmentRun` |
| Spanner emulator | 9010, 9020 | `.` | `server/scripts/spanner-emulator.sh` |

The server stores its data in Spanner. Starting the server starts the Spanner
emulator first if it isn't running, then runs the server with
`SPANNER_EMULATOR_HOST=localhost:9010` and `AUTH_MODE=dev` (the development
auth mode, unless the launchpad's environment sets `AUTH_MODE`); the server loads the sample data into
the empty database, and the **Spanner data** page shows what the apps read. The
emulator keeps data in memory, so restarting it starts over from the sample
data (the launchpad restarts the server to set up the database again);
restarting only the server keeps it. To use another database, set
`SPANNER_EMULATOR_HOST` or `SPANNER_INSTANCE_ID` when starting the launchpad.

The server, web console, and mobile app are modules of the same Gradle build
and depend on the same `shared/` modules, so two Gradle runs building at once
would compete for the same `shared/*/build` outputs. The launchpad builds them one at a
time: a service started while another is building shows **Starting** and
waits for it to finish.

## Pages

- **Overview**: A card per service. The coloured bracket on its left and the
  badge show its state (green running, gold starting, red crashed, grey
  stopped). Running cards show the process ID, uptime, memory, and CPU. Each
  card has links to the service's pages, a **Start** or **Stop** button,
  **Restart**, and **Logs**, which opens the Logs page filtered to that
  service.
- **RPC inspector** and **Spanner data**: The server's debug pages
  (`/debug` and `/debug/spanner`), shown inside the launchpad. They load from
  the server URL below (**Clients talk to server at**), or from port 8080 on
  the launchpad's host when it isn't set.
- **Logs**: All captured output, filterable by service and text.

The current page is kept in the URL (`#overview`, `#rpc`, `#spanner`,
`#logs`), so reloading or bookmarking returns to it.

The web console and mobile app always open in their own tabs,
from the links on their cards (marked ↗) or the **Web console ↗** and
**Mobile app ↗** buttons in the left column.

The page loads the Antonio font from Google Fonts and falls back to a local
condensed font when offline.

## Services Started Elsewhere

The launchpad finds services that are already running by checking their ports,
and marks them **started elsewhere**. It can stop them, but it can't show
their output. **Restart** stops one and starts it again from the launchpad,
after which its logs appear.

**Stop** stops the process the launchpad started and anything still listening
on the service's port (the Gradle dev servers leave a webpack process behind
otherwise), escalating from `SIGTERM` to `SIGKILL` after 2.5 seconds.

## Server URL

The web console and mobile app dev servers proxy gRPC-Web calls to
`USER_DATA_SERVICE_URL` from `local.properties`. The overview shows it
as **Clients talk to server at**; **Change** edits that line, and the change
takes effect on the next page reload.

The URL must be an `http://` or `https://` URL with a host, an optional port,
and an optional path (no user info, query, fragment, spaces, or backslashes);
anything else is refused and `local.properties` is left unchanged.

## API

The page uses this HTTP API, which you can also call directly from this
machine. `POST` requests need `Content-Type: application/json` (the body can
be empty or `{}`), and requests carrying an `Origin` header from another site
are refused (see [Network Access](#network-access)):

```bash
curl -X POST -H 'Content-Type: application/json' http://localhost:8099/api/service/server/restart
```

| Method and path | Does |
| :--- | :--- |
| `GET /api/status` | Status of every service, host info, and the server URL |
| `GET /api/events` | Server-Sent Events: `status` and `log` |
| `GET /api/logs?service=<id>&limit=<n>` | Captured log lines (default 500) |
| `POST /api/logs/<id or all>/clear` | Clears captured logs |
| `POST /api/service/<id>/start` | Starts a service |
| `POST /api/service/<id>/stop` | Stops a service |
| `POST /api/service/<id>/restart` | Restarts a service from the launchpad |
| `POST /api/fleet/start-core` | Starts the server (and the Spanner emulator it needs), web console, and mobile app |
| `POST /api/fleet/stop-all` | Stops every service |
| `POST /api/config/sync-local-properties` | Sets `USER_DATA_SERVICE_URL`; body `{"url": "..."}` |

Service IDs: `server`, `web-console`, `mobile-app`,
`spanner-emulator`.

Refused requests get `403` (host or origin not allowed), `415` (content type),
or `400` (invalid body or URL), with `{"error": "..."}`.

## Tests

The request and input checks live in [`security.mjs`](security.mjs) and have
unit tests that run on Node's built-in test runner:

```bash
node --test devTools/launchpad/security.test.mjs
```
