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

import http from 'node:http';
import { spawn, execFile } from 'node:child_process';
import fs from 'node:fs';
import fsp from 'node:fs/promises';
import path from 'node:path';
import os from 'node:os';
import net from 'node:net';
import { fileURLToPath } from 'node:url';
import {
  DEFAULT_BIND_HOST,
  buildAllowedHosts,
  checkRequest,
  isLoopbackBindHost,
  parseBindHost,
  parsePort,
  validateServerUrl
} from './security.mjs';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const REPO_ROOT = path.resolve(__dirname, '../../');

// Command line argument and port parsing
const USAGE = `Usage: launchpad.sh [--port <port>] [--host <address>] [--allow-host <host[:port]>]...
                    [--start-all] [--kill-existing]

  --port <port>    Port for the launchpad page (default 8099, or $PORT).
  --host <address> Address to listen on (default 127.0.0.1, or $LAUNCHPAD_HOST):
                   this machine only. An address of another network interface,
                   or 0.0.0.0 for all of them, lets other machines reach the
                   launchpad, which has no sign-in: anyone who can connect can
                   start and stop services and read their logs. Unsafe on a
                   network you don't trust.
  --allow-host <host[:port]>
                   Also accept requests addressed to this hostname (in the
                   Host and Origin headers), such as this machine's hostname
                   or a proxy's. Repeatable; $LAUNCHPAD_ALLOWED_HOSTS takes a
                   comma-separated list. Requests to localhost and 127.0.0.1
                   are always accepted.
  --start-all      Start the Spanner emulator, server, web console, and mobile
                   app when the launchpad starts, skipping any that are already
                   running.
  --kill-existing  Before starting, stop any launchpad already using the port
                   and every service that's already running (wherever it was
                   started). With --start-all, gives a fresh start.`;

let port = 8099;
let startAllOnLaunch = false;
let killExistingOnLaunch = false;
let bindHost = DEFAULT_BIND_HOST;
const extraAllowedHosts = [];

function usageError(message) {
  console.error(`${message}\n\n${USAGE}`);
  process.exit(2);
}

function requirePort(value, source) {
  const p = parsePort(value);
  if (p === null) usageError(`Invalid port from ${source}: ${JSON.stringify(value)}`);
  return p;
}

function requireBindHost(value, source) {
  const host = parseBindHost(value);
  if (host === null) {
    usageError(`Invalid address from ${source} (expected localhost or an IP address): ${JSON.stringify(value)}`);
  }
  return host;
}

if (process.env.PORT) port = requirePort(process.env.PORT, '$PORT');
if (process.env.LAUNCHPAD_HOST) {
  bindHost = requireBindHost(process.env.LAUNCHPAD_HOST, '$LAUNCHPAD_HOST');
}
if (process.env.LAUNCHPAD_ALLOWED_HOSTS) {
  for (const host of process.env.LAUNCHPAD_ALLOWED_HOSTS.split(',')) {
    if (host.trim()) extraAllowedHosts.push(host.trim());
  }
}

const argv = process.argv.slice(2);
for (let i = 0; i < argv.length; i++) {
  if (argv[i] === '--port' && argv[i + 1]) {
    port = requirePort(argv[++i], '--port');
  } else if (argv[i].startsWith('--port=')) {
    port = requirePort(argv[i].slice('--port='.length), '--port');
  } else if (argv[i] === '--host' && argv[i + 1]) {
    bindHost = requireBindHost(argv[++i], '--host');
  } else if (argv[i].startsWith('--host=')) {
    bindHost = requireBindHost(argv[i].slice('--host='.length), '--host');
  } else if (argv[i] === '--allow-host' && argv[i + 1]) {
    extraAllowedHosts.push(argv[++i]);
  } else if (argv[i].startsWith('--allow-host=')) {
    extraAllowedHosts.push(argv[i].slice('--allow-host='.length));
  } else if (argv[i] === '--start-all') {
    startAllOnLaunch = true;
  } else if (argv[i] === '--kill-existing' || argv[i] === '--kill-all') {
    killExistingOnLaunch = true;
  } else if (argv[i] === '--help' || argv[i] === '-h') {
    console.log(USAGE);
    process.exit(0);
  } else {
    console.error(`Unknown argument: ${argv[i]}\n\n${USAGE}`);
    process.exit(2);
  }
}

/** Hosts that requests may be addressed to and come from; see security.mjs. */
let allowedHosts;
try {
  allowedHosts = buildAllowedHosts({ port, bindHost, extraHosts: extraAllowedHosts });
} catch (err) {
  usageError(`${err.message} (from --allow-host or $LAUNCHPAD_ALLOWED_HOSTS)`);
}

// Subsystem definitions
const SERVICE_DEFINITIONS = [
  {
    id: 'server',
    name: 'Server',
    code: 'SERVER',
    category: 'CORE',
    role: 'Collect One server (server/): gRPC API, invite emails, and FCM push notifications',
    port: 8080,
    healthCheck: { type: 'http', path: '/healthz', expectedStatus: 200 },
    cwdRel: '',
    sharesGradleBuild: true,
    command: ['./gradlew', ':server:run', '--console=plain'],
    readyRegex: /Collect One server listening on port/i,
    endpoints: [
      { label: 'RPC inspector', view: 'rpc' },
      { label: 'Spanner data', view: 'spanner' },
      { label: 'Messages', path: '/debug/messages', type: 'route' },
      { label: 'Health check', path: '/healthz', type: 'api' }
    ]
  },
  {
    id: 'web-console',
    name: 'Web console',
    code: 'WEB',
    category: 'CORE',
    role: 'Admin web app (webApp): surveys, organizations, data',
    port: 8092,
    healthCheck: { type: 'http', path: '/', expectedStatus: 500, comparison: '<' },
    cwdRel: '',
    sharesGradleBuild: true,
    command: ['./gradlew', ':webApp:wasmJsBrowserDevelopmentRun', '--console=plain'],
    readyRegex: /webpack \d+.*compiled/i,
    endpoints: [
      { label: 'Surveys', path: '#surveys', type: 'route' },
      { label: 'Dashboard', path: '#dashboard', type: 'route' },
      { label: 'Organizations', path: '#organizations', type: 'route' },
      { label: 'Impact', path: '#impact', type: 'route' }
    ]
  },
  {
    id: 'mobile-app',
    name: 'Mobile app',
    code: 'MOBILE',
    category: 'CORE',
    role: 'Field data collection app in a simulated device (mobileWebApp)',
    port: 8093,
    healthCheck: { type: 'http', path: '/', expectedStatus: 500, comparison: '<' },
    cwdRel: '',
    sharesGradleBuild: true,
    command: ['./gradlew', ':mobileWebApp:wasmJsBrowserDevelopmentRun', '--console=plain'],
    readyRegex: /webpack \d+.*compiled/i,
    endpoints: [
      { label: 'With device frame', path: '?chrome=1', type: 'route' },
      { label: 'App only', path: '?chrome=0', type: 'route' }
    ]
  },
  {
    id: 'spanner-emulator',
    name: 'Spanner emulator',
    code: 'SPANNER',
    category: 'AUX',
    role: 'Local Cloud Spanner database (gRPC :9010, REST :9020) where the server stores its data. Starting the server starts it',
    port: 9010,
    auxPort: 9020,
    healthCheck: { type: 'tcp', port: 9010, fallbackPort: 9020 },
    cwdRel: '',
    command: ['bash', 'server/scripts/spanner-emulator.sh'],
    readyRegex: /Cloud Spanner emulator running/i,
    endpoints: [
      { label: 'Browse data', view: 'spanner' },
      { label: 'REST API', path: ':9020/v1/projects', type: 'api' }
    ]
  }
];

// In-memory runtime state
const serviceStates = new Map();
const MAX_LOG_LINES = 1500;
let logSeq = 0;

for (const s of SERVICE_DEFINITIONS) {
  serviceStates.set(s.id, {
    ...s,
    cwd: path.resolve(REPO_ROOT, s.cwdRel),
    state: 'OFFLINE', // 'OFFLINE' | 'STARTING' | 'ONLINE' | 'FAULT'
    managed: false,
    child: null,
    pid: null,
    uptimeSeconds: 0,
    rssMb: 0,
    cpuPercent: 0,
    lastLogLine: '',
    compilePhase: '',
    logs: [],
    lastExitCode: null,
    lastExitSignal: null
  });
}

// SSE Subscriber Set
const sseClients = new Set();

function broadcastSse(eventType, data) {
  const payload = `event: ${eventType}\ndata: ${JSON.stringify(data)}\n\n`;
  for (const client of sseClients) {
    try {
      client.write(payload);
    } catch (_) {
      sseClients.delete(client);
    }
  }
}

function broadcastStatus() {
  const status = buildStatusSync();
  broadcastSse('status', status);
}

function cleanAnsi(str) {
  return str.replace(/\x1B(?:[@-Z\\-_]|\[[0-?]*[ -/]*[@-~])/g, '');
}

function appendLog(service, rawLine, stream = 'stdout') {
  if (rawLine === undefined || rawLine === null) return;
  const text = cleanAnsi(String(rawLine)).trimEnd();
  if (!text) return;

  const entry = {
    seq: ++logSeq,
    serviceId: service.id,
    serviceCode: service.code,
    timestamp: new Date().toISOString(),
    text,
    stream
  };

  service.logs.push(entry);
  if (service.logs.length > MAX_LOG_LINES) {
    service.logs.shift();
  }

  broadcastSse('log', entry);
}

// Port and Process Telemetry Utilities
function checkTcpPort(targetPort, host = '127.0.0.1', timeoutMs = 500) {
  return new Promise((resolve) => {
    const socket = new net.Socket();
    let resolved = false;

    socket.setTimeout(timeoutMs);
    socket.once('connect', () => {
      if (!resolved) {
        resolved = true;
        socket.destroy();
        resolve(true);
      }
    });

    socket.once('timeout', () => {
      if (!resolved) {
        resolved = true;
        socket.destroy();
        resolve(false);
      }
    });

    socket.once('error', () => {
      if (!resolved) {
        resolved = true;
        resolve(false);
      }
    });

    socket.connect(targetPort, host);
  });
}

function checkHttp(targetPort, targetPath = '/', host = '127.0.0.1', timeoutMs = 800) {
  return new Promise((resolve) => {
    const req = http.get(
      {
        host,
        port: targetPort,
        path: targetPath,
        timeout: timeoutMs
      },
      (res) => {
        res.resume();
        resolve(res.statusCode || null);
      }
    );

    req.once('timeout', () => {
      req.destroy();
      resolve(null);
    });

    req.once('error', () => {
      resolve(null);
    });
  });
}

function findPidForPort(targetPort) {
  return new Promise((resolve) => {
    // 1. Try ss -tlnp on Linux
    execFile('ss', ['-tlnp', `sport = :${targetPort}`], (err, stdout) => {
      if (!err && stdout) {
        const match = stdout.match(/pid=(\d+)/);
        if (match) {
          const pid = parseInt(match[1], 10);
          if (!isNaN(pid)) return resolve(pid);
        }
      }

      // 2. Fallback to lsof -iTCP:<port> -sTCP:LISTEN -t
      execFile('lsof', [`-iTCP:${targetPort}`, '-sTCP:LISTEN', '-t'], (err2, stdout2) => {
        if (!err2 && stdout2) {
          const lines = stdout2.trim().split('\n').filter(Boolean);
          if (lines.length > 0) {
            const pid = parseInt(lines[0].trim(), 10);
            if (!isNaN(pid)) return resolve(pid);
          }
        }
        resolve(null);
      });
    });
  });
}

function getProcessTelemetry(pid) {
  return new Promise((resolve) => {
    execFile('ps', ['-o', 'etimes=,rss=,pcpu=', '-p', String(pid)], (err, stdout) => {
      if (err || !stdout) return resolve(null);
      const parts = stdout.trim().split(/\s+/);
      if (parts.length >= 3) {
        const etimes = parseInt(parts[0], 10) || 0;
        const rssKb = parseInt(parts[1], 10) || 0;
        const pcpu = parseFloat(parts[2]) || 0;
        return resolve({
          uptimeSeconds: etimes,
          rssMb: Math.round(rssKb / 1024),
          cpuPercent: pcpu
        });
      }
      resolve(null);
    });
  });
}

async function readLocalProperties() {
  const localPropPath = path.join(REPO_ROOT, 'local.properties');
  try {
    const content = await fsp.readFile(localPropPath, 'utf-8');
    const match = content.match(/^USER_DATA_SERVICE_URL=(.*)$/m);
    return {
      userDataServiceUrl: match ? match[1].trim() : null
    };
  } catch (_) {
    return { userDataServiceUrl: null };
  }
}

/**
 * Sets `USER_DATA_SERVICE_URL` in `local.properties` to [url], which must come from
 * `validateServerUrl` (it's written as is).
 */
async function syncLocalProperties(url) {
  const localPropPath = path.join(REPO_ROOT, 'local.properties');
  let content = '';
  try {
    content = await fsp.readFile(localPropPath, 'utf-8');
  } catch (_) {
    content = '';
  }

  const linePattern = /^USER_DATA_SERVICE_URL=.*$/m;
  let newContent = '';
  if (linePattern.test(content)) {
    // A function, so that `$` sequences in the URL aren't read as replacement patterns.
    newContent = content.replace(linePattern, () => `USER_DATA_SERVICE_URL=${url}`);
  } else {
    newContent = content
      ? `${content.trimEnd()}\nUSER_DATA_SERVICE_URL=${url}\n`
      : `USER_DATA_SERVICE_URL=${url}\n`;
  }

  await fsp.writeFile(localPropPath, newContent, 'utf-8');
  return { success: true, url, path: localPropPath };
}

// Build Status JSON
let cachedLocalProps = { userDataServiceUrl: null };
readLocalProperties().then((props) => {
  cachedLocalProps = props;
});

function buildStatusSync() {
  const servicesObj = {};
  for (const [id, s] of serviceStates.entries()) {
    servicesObj[id] = {
      id: s.id,
      name: s.name,
      code: s.code,
      category: s.category,
      role: s.role,
      port: s.port,
      auxPort: s.auxPort || null,
      state: s.state,
      managed: s.managed,
      pid: s.pid,
      uptimeSeconds: s.uptimeSeconds,
      rssMb: s.rssMb,
      cpuPercent: s.cpuPercent,
      lastLogLine: s.lastLogLine,
      compilePhase: s.compilePhase,
      endpoints: s.endpoints
    };
  }
  return {
    services: servicesObj,
    host: {
      hostname: os.hostname(),
      platform: os.platform(),
      uptime: os.uptime(),
      loadavg: os.loadavg()
    },
    localProperties: cachedLocalProps,
    timestamp: new Date().toISOString()
  };
}

// Periodic Telemetry Probe Loop (1500ms)
async function probeAllServices() {
  readLocalProperties().then((p) => {
    cachedLocalProps = p;
  });

  for (const [id, s] of serviceStates.entries()) {
    // Not spawned yet: waiting for the Spanner emulator or another service's Gradle build.
    if (s.waitingToSpawn) continue;

    let portOpen = false;
    let healthy = false;

    if (s.id === 'spanner-emulator') {
      const p1 = await checkTcpPort(9010);
      const p2 = await checkTcpPort(9020);
      portOpen = p1 || p2;
      healthy = portOpen;
    } else {
      portOpen = await checkTcpPort(s.port);
      if (portOpen) {
        if (s.healthCheck.type === 'http') {
          const status = await checkHttp(s.port, s.healthCheck.path);
          if (status !== null) {
            if (s.healthCheck.comparison === '<') {
              healthy = status < s.healthCheck.expectedStatus;
            } else {
              healthy = status === s.healthCheck.expectedStatus;
            }
          }
        } else {
          healthy = true;
        }
      }
    }

    if (portOpen) {
      const pid = await findPidForPort(s.port) || (s.auxPort ? await findPidForPort(s.auxPort) : null);
      if (pid) {
        s.pid = pid;
        const telemetry = await getProcessTelemetry(pid);
        if (telemetry) {
          s.uptimeSeconds = telemetry.uptimeSeconds;
          s.rssMb = telemetry.rssMb;
          s.cpuPercent = telemetry.cpuPercent;
        }
      }

      if (s.child) {
        s.managed = true;
        s.state = healthy ? 'ONLINE' : 'STARTING';
        if (healthy) s.buildFinished = true;
      } else {
        s.managed = false;
        // Started elsewhere: the port can open before the app is ready (e.g. webpack still
        // compiling), so it's only running once its health check passes.
        s.state = healthy ? 'ONLINE' : 'STARTING';
      }
    } else {
      // Port is closed
      if (s.child) {
        s.managed = true;
        if (s.child.exitCode !== null) {
          s.state = s.lastExitCode === 0 ? 'OFFLINE' : 'FAULT';
          s.managed = false;
          s.child = null;
          s.pid = null;
        } else {
          s.state = 'STARTING';
        }
      } else {
        s.state = s.lastExitCode && s.lastExitCode !== 0 ? 'FAULT' : 'OFFLINE';
        s.managed = false;
        s.pid = null;
        s.uptimeSeconds = 0;
        s.rssMb = 0;
        s.cpuPercent = 0;
      }
    }
  }

  restartServerForSpannerIfNeeded();
  broadcastStatus();
}

let spannerRestartInFlight = false;

/**
 * The emulator keeps its data in memory, so when it restarts under a server the launchpad started,
 * the server's database is gone. Restarts the server then, which creates the database again and
 * loads the sample data. Servers started elsewhere are left alone.
 */
function restartServerForSpannerIfNeeded() {
  const emulator = serviceStates.get('spanner-emulator');
  const server = serviceStates.get('server');
  if (spannerRestartInFlight || emulator.state !== 'ONLINE' || !emulator.pid) return;
  if (!server.child || server.state !== 'ONLINE' || !server.emulatorPidAtStart) return;
  if (emulator.pid === server.emulatorPidAtStart) return;
  spannerRestartInFlight = true;
  checkTcpPort(9010).then((grpcOpen) => {
    // The REST port can open first; the server needs the gRPC one.
    if (!grpcOpen) {
      spannerRestartInFlight = false;
      return;
    }
    appendLog(
      server,
      '[LAUNCHPAD] Spanner emulator restarted, so restarting the server to set up its database again',
      'stdout'
    );
    restartService('server')
      .catch((err) => appendLog(server, `[LAUNCHPAD ERROR] Restart failed: ${err.message}`, 'stderr'))
      .finally(() => {
        spannerRestartInFlight = false;
      });
  });
}

// Start probing periodically
setInterval(probeAllServices, 1500);
// Run initial probe immediately
probeAllServices();

// Process Lifecycle Management

/** Longest a service waits for another's Gradle build before building anyway. */
const SHARED_GRADLE_BUILD_TIMEOUT_MS = 20 * 60 * 1000;

/**
 * Whether [s] is running (or about to run) a Gradle build that writes into shared/: from its start
 * until it logs that it's ready or passes its health check (buildFinished), or exits.
 */
function isBuildingShared(s) {
  return s.sharesGradleBuild && (s.gradleBuildClaimed || (s.child && !s.buildFinished));
}

/**
 * The server, web console, and mobile app are separate Gradle builds that each include the
 * shared/ builds, so building two at once makes them write the same shared/<module>/build outputs
 * while the other reads them (e.g. NoSuchFileException for a klib's linkdata). Waits until no other
 * such service is building, then claims the build for [service], until it spawns. Returns false if
 * the start was canceled by stopping the service while it waited.
 */
async function waitForSharedGradleBuilds(service) {
  const other = () =>
    [...serviceStates.values()].find((s) => s !== service && isBuildingShared(s));
  const deadline = Date.now() + SHARED_GRADLE_BUILD_TIMEOUT_MS;
  let waitingFor = other();
  if (waitingFor) {
    service.waitingToSpawn = true;
    service.cancelStartWait = false;
    service.state = 'STARTING';
    service.lastExitCode = null;
    while (waitingFor && Date.now() < deadline && !service.cancelStartWait) {
      const note = `Waiting for ${waitingFor.name} to finish building (they share Gradle outputs)`;
      if (service.compilePhase !== note) {
        service.compilePhase = note;
        service.lastLogLine = note;
        appendLog(service, `[LAUNCHPAD] ${note}`, 'stdout');
        broadcastStatus();
      }
      await new Promise((r) => setTimeout(r, 1000));
      waitingFor = other();
    }
    service.waitingToSpawn = false;
    if (service.cancelStartWait) {
      service.cancelStartWait = false;
      service.state = 'OFFLINE';
      service.compilePhase = '';
      service.lastLogLine = '';
      broadcastStatus();
      return false;
    }
  }
  // Claimed synchronously with the last check, so a concurrent start waits for this one.
  service.gradleBuildClaimed = true;
  return true;
}
async function startService(id, options = {}) {
  const service = serviceStates.get(id);
  if (!service) throw new Error(`Unknown service: ${id}`);

  if (service.state === 'ONLINE' || service.state === 'STARTING') {
    return { success: false, message: `Service ${id} is already ${service.state}` };
  }

  // Pre-flight check: ensure port is not occupied
  const existingPid = await findPidForPort(service.port);
  if (existingPid) {
    return {
      success: false,
      message: `Port ${service.port} is already bound by external PID ${existingPid}`
    };
  }

  const childEnv = { ...process.env };

  // The server has no default AUTH_MODE: the launchpad runs it for local development, in `dev`
  // mode, unless the launchpad's environment names another mode.
  if (id === 'server' && !childEnv.AUTH_MODE) {
    childEnv.AUTH_MODE = 'dev';
  }

  // The server stores its data in Spanner: the local emulator, unless the launchpad's environment
  // names another database (SPANNER_EMULATOR_HOST or SPANNER_INSTANCE_ID).
  service.emulatorPidAtStart = null;
  if (id === 'server' && !childEnv.SPANNER_EMULATOR_HOST && !childEnv.SPANNER_INSTANCE_ID) {
    const spanner = await ensureSpannerEmulator(service);
    if (spanner === 'canceled') {
      return { success: false, message: `Start of ${service.name} canceled` };
    }
    if (!spanner) {
      const message = "The Spanner emulator isn't accepting connections, so the server can't start";
      service.state = 'FAULT';
      service.compilePhase = '';
      service.lastLogLine = message;
      appendLog(service, `[LAUNCHPAD ERROR] ${message} (see the Spanner emulator's logs)`, 'stderr');
      broadcastStatus();
      return { success: false, message };
    }
    childEnv.SPANNER_EMULATOR_HOST = 'localhost:9010';
    service.emulatorPidAtStart = await findPidForPort(9010);
    appendLog(service, '[LAUNCHPAD] Starting the server with SPANNER_EMULATOR_HOST=localhost:9010', 'stdout');
  }

  // Ensure Node path and user bin in PATH
  const userBin = path.join(os.homedir(), 'bin');
  if (childEnv.PATH && !childEnv.PATH.includes(userBin)) {
    childEnv.PATH = `${userBin}:${childEnv.PATH}`;
  }

  if (service.sharesGradleBuild && !(await waitForSharedGradleBuilds(service))) {
    return { success: false, message: `Start of ${service.name} canceled` };
  }

  let child;
  try {
    child = spawn(service.command[0], service.command.slice(1), {
      cwd: service.cwd,
      env: childEnv,
      detached: true,
      stdio: ['ignore', 'pipe', 'pipe']
    });
  } catch (err) {
    service.gradleBuildClaimed = false;
    service.state = 'FAULT';
    appendLog(service, `[LAUNCHPAD ERROR] Failed to spawn: ${err.message}`, 'stderr');
    broadcastStatus();
    return { success: false, message: err.message };
  }

  service.gradleBuildClaimed = false;
  service.buildFinished = false;
  service.child = child;
  service.pid = child.pid;
  service.managed = true;
  service.state = 'STARTING';
  service.lastExitCode = null;
  service.lastExitSignal = null;
  service.compilePhase = 'Initializing...';

  appendLog(
    service,
    `[LAUNCHPAD] Process spawned (PID ${child.pid}) in ${service.cwdRel || '.'}`,
    'stdout'
  );

  let stdoutBuffer = '';
  child.stdout.on('data', (chunk) => {
    stdoutBuffer += chunk.toString('utf-8');
    const lines = stdoutBuffer.split('\n');
    stdoutBuffer = lines.pop();
    for (const l of lines) {
      appendLog(service, l, 'stdout');
      const clean = cleanAnsi(l).trim();
      service.lastLogLine = clean;

      const taskMatch = clean.match(/> Task :([^\s]+)/);
      if (taskMatch) service.compilePhase = taskMatch[1];
      if (/webpack \d+.*compil/i.test(clean)) {
        service.compilePhase = 'Webpack compiling...';
      }

      if (service.readyRegex && service.readyRegex.test(clean)) {
        service.buildFinished = true;
        service.state = 'ONLINE';
        service.compilePhase = 'Ready';
        broadcastStatus();
      }
    }
  });

  let stderrBuffer = '';
  child.stderr.on('data', (chunk) => {
    stderrBuffer += chunk.toString('utf-8');
    const lines = stderrBuffer.split('\n');
    stderrBuffer = lines.pop();
    for (const l of lines) {
      appendLog(service, l, 'stderr');
      const clean = cleanAnsi(l).trim();
      service.lastLogLine = clean;
    }
  });

  child.on('error', (err) => {
    appendLog(service, `[LAUNCHPAD ERROR] Process runtime error: ${err.message}`, 'stderr');
    service.state = 'FAULT';
    service.managed = false;
    service.child = null;
    broadcastStatus();
  });

  child.on('exit', (code, signal) => {
    service.lastExitCode = code;
    service.lastExitSignal = signal;
    appendLog(
      service,
      `[LAUNCHPAD] Process exited with code ${code ?? 'null'}, signal ${signal ?? 'none'}`,
      'stdout'
    );
    if (service.child === child) {
      service.child = null;
      service.managed = false;
      service.state = (code === 0 || signal === 'SIGTERM') ? 'OFFLINE' : 'FAULT';
      service.pid = null;
    }
    broadcastStatus();
  });

  broadcastStatus();
  return { success: true, message: `Started ${service.name}`, pid: child.pid };
}

async function stopService(id) {
  const service = serviceStates.get(id);
  if (!service) throw new Error(`Unknown service: ${id}`);

  appendLog(service, `[LAUNCHPAD] Stopping service ${service.name}...`, 'stdout');

  if (service.waitingToSpawn) {
    // Not spawned yet: its wait (for the emulator or a Gradle build) gives up and marks it stopped.
    service.cancelStartWait = true;
    return { success: true, message: `Canceled start of ${service.name}` };
  }

  // 1. If managed child process, kill process group
  if (service.child && service.child.pid) {
    try {
      process.kill(-service.child.pid, 'SIGTERM');
    } catch (_) {
      try {
        service.child.kill('SIGTERM');
      } catch (__) {}
    }
  }

  // 2. Terminate any process currently listening on service port(s)
  const portsToClean = [service.port];
  if (service.auxPort) portsToClean.push(service.auxPort);

  for (const p of portsToClean) {
    const pid = await findPidForPort(p);
    if (pid) {
      appendLog(service, `[LAUNCHPAD] Sending SIGTERM to port ${p} PID ${pid}...`, 'stdout');
      try {
        process.kill(pid, 'SIGTERM');
      } catch (_) {}

      // Escalate to SIGKILL after 2.5s if still listening
      setTimeout(async () => {
        const stillListeningPid = await findPidForPort(p);
        if (stillListeningPid === pid) {
          appendLog(
            service,
            `[LAUNCHPAD] Port ${p} PID ${pid} still active after 2.5s; sending SIGKILL...`,
            'stderr'
          );
          try {
            process.kill(pid, 'SIGKILL');
          } catch (_) {}
        }
      }, 2500);
    }
  }

  service.child = null;
  service.managed = false;
  return { success: true, message: `Stop initiated for ${service.name}` };
}

const CORE_SERVICE_IDS = ['server', 'web-console', 'mobile-app'];

/** How long the server waits for the Spanner emulator (which may download first) to start. */
const SPANNER_START_TIMEOUT_MS = 90000;

/**
 * Starts the Spanner emulator for [server] unless it's already accepting connections, and waits
 * for it. Returns whether it is, or 'canceled' if [server] was stopped while it waited.
 */
async function ensureSpannerEmulator(server) {
  if (await checkTcpPort(9010)) return true;
  const emulator = serviceStates.get('spanner-emulator');
  server.waitingToSpawn = true;
  server.cancelStartWait = false;
  server.state = 'STARTING';
  server.lastExitCode = null;
  const note = 'Waiting for the Spanner emulator to start';
  server.compilePhase = note;
  server.lastLogLine = note;
  appendLog(server, `[LAUNCHPAD] ${note}`, 'stdout');
  broadcastStatus();
  try {
    await startService('spanner-emulator');
    // Stops waiting early if the emulator exits (e.g. no Docker on this platform).
    const ready = await waitForTcpPort(
      9010,
      SPANNER_START_TIMEOUT_MS,
      () => server.cancelStartWait || (!emulator.child && emulator.state !== 'STARTING')
    );
    if (server.cancelStartWait) {
      server.cancelStartWait = false;
      server.state = 'OFFLINE';
      server.compilePhase = '';
      server.lastLogLine = '';
      broadcastStatus();
      return 'canceled';
    }
    return ready;
  } finally {
    server.waitingToSpawn = false;
  }
}

/**
 * Starts the server (which starts the Spanner emulator first), web console, and mobile app,
 * skipping any already running.
 */
async function startCore() {
  const results = {};
  for (const id of CORE_SERVICE_IDS) {
    try {
      results[id] = await startService(id);
    } catch (err) {
      results[id] = { success: false, message: err.message };
    }
  }
  return results;
}

/**
 * Waits until something listens on [targetPort], up to [timeoutMs] or until [giveUp] returns true.
 * Returns whether something listens.
 */
async function waitForTcpPort(targetPort, timeoutMs, giveUp = () => false) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    if (await checkTcpPort(targetPort)) return true;
    if (giveUp()) return false;
    await new Promise((r) => setTimeout(r, 500));
  }
  return false;
}

/** Waits until nothing listens on [ports], up to [timeoutMs]. Returns whether they were released. */
async function waitForPortsReleased(ports, timeoutMs = 7000) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    const open = await Promise.all(ports.map((p) => checkTcpPort(p)));
    if (!open.some(Boolean)) return true;
    await new Promise((r) => setTimeout(r, 200));
  }
  return false;
}

/** Sends SIGTERM to whatever listens on [targetPort], then SIGKILL if it's still there after 2.5s. */
async function killPortListener(targetPort) {
  const pid = await findPidForPort(targetPort);
  if (!pid || pid === process.pid) return null;
  try {
    process.kill(pid, 'SIGTERM');
  } catch (_) {}
  if (!(await waitForPortsReleased([targetPort], 2500))) {
    try {
      process.kill(pid, 'SIGKILL');
    } catch (_) {}
    await waitForPortsReleased([targetPort], 2000);
  }
  return pid;
}

/**
 * For --kill-existing: stops a launchpad already listening on [launchpadPort], then every service
 * that's running (including ones started elsewhere), and waits for their ports to be released.
 */
async function killExisting(launchpadPort) {
  const launchpadPid = await killPortListener(launchpadPort);
  if (launchpadPid) {
    console.log(`--kill-existing: stopped the launchpad on port ${launchpadPort} (PID ${launchpadPid})`);
  }
  await probeAllServices();
  for (const [id, service] of serviceStates.entries()) {
    const ports = [service.port, ...(service.auxPort ? [service.auxPort] : [])];
    const open = await Promise.all(ports.map((p) => checkTcpPort(p)));
    if (!open.some(Boolean)) continue;
    await stopService(id);
    const released = await waitForPortsReleased(ports);
    console.log(
      `--kill-existing: ${id}: ${released ? 'stopped' : `still listening on ${ports.join(', ')}`}`
    );
  }
  await probeAllServices();
}

async function restartService(id, options = {}) {
  const service = serviceStates.get(id);
  if (!service) throw new Error(`Unknown service: ${id}`);

  await stopService(id);

  // Poll until target port is fully released (up to 7 seconds)
  await waitForPortsReleased([service.port]);

  return await startService(id, options);
}

/** An error whose message is sent to the client with [statusCode]. */
function httpError(statusCode, message) {
  const err = new Error(message);
  err.statusCode = statusCode;
  return err;
}

// Request Body Parser: resolves to the JSON object in the body ({} when the body is empty).
function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    let body = '';
    req.on('data', (chunk) => {
      body += chunk;
      if (body.length > 2e6) {
        req.destroy();
        reject(httpError(413, 'Payload too large'));
      }
    });
    req.on('end', () => {
      if (!body) return resolve({});
      let parsed;
      try {
        parsed = JSON.parse(body);
      } catch (_) {
        return reject(httpError(400, 'The request body is not valid JSON'));
      }
      if (parsed === null || typeof parsed !== 'object' || Array.isArray(parsed)) {
        return reject(httpError(400, 'The request body must be a JSON object'));
      }
      resolve(parsed);
    });
    req.on('error', reject);
  });
}

// HTTP Server
const server = http.createServer(async (req, res) => {
  const method = req.method.toUpperCase();

  // Only the launchpad's own page may call this server: requests addressed to another host, sent
  // by a page on another origin, or (when they change something) without a JSON content type are
  // refused. No CORS headers are sent, so other origins can't read responses or pass a preflight.
  const verdict = checkRequest({ method, headers: req.headers }, allowedHosts);
  if (!verdict.ok) {
    res.writeHead(verdict.status, { 'Content-Type': 'application/json' });
    res.end(JSON.stringify({ error: verdict.error }));
    return;
  }

  try {
    // The path and query only; the base isn't taken from the request.
    const parsedUrl = new URL(req.url, 'http://localhost');
    const pathname = parsedUrl.pathname;

    // 1. Static Root / Dashboard UI
    if (pathname === '/' || pathname === '/index.html') {
      const htmlPath = path.join(__dirname, 'index.html');
      try {
        const html = await fsp.readFile(htmlPath, 'utf-8');
        res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
        res.end(html);
        return;
      } catch (err) {
        res.writeHead(500, { 'Content-Type': 'text/plain' });
        res.end(`Failed to read index.html: ${err.message}`);
        return;
      }
    }

    // 2. Status API
    if (pathname === '/api/status' && method === 'GET') {
      const status = buildStatusSync();
      res.writeHead(200, { 'Content-Type': 'application/json; charset=utf-8' });
      res.end(JSON.stringify(status, null, 2));
      return;
    }

    // 3. SSE Stream
    if (pathname === '/api/events' && method === 'GET') {
      res.writeHead(200, {
        'Content-Type': 'text/event-stream',
        'Cache-Control': 'no-cache',
        'Connection': 'keep-alive'
      });
      res.write(`event: status\ndata: ${JSON.stringify(buildStatusSync())}\n\n`);

      sseClients.add(res);

      const heartbeat = setInterval(() => {
        try {
          res.write(': heartbeat\n\n');
        } catch (_) {
          clearInterval(heartbeat);
          sseClients.delete(res);
        }
      }, 15000);

      req.on('close', () => {
        clearInterval(heartbeat);
        sseClients.delete(res);
      });
      return;
    }

    // 4. Logs Query API
    if (pathname === '/api/logs' && method === 'GET') {
      const serviceId = parsedUrl.searchParams.get('service');
      const limit = parseInt(parsedUrl.searchParams.get('limit') || '500', 10);

      let logList = [];
      if (serviceId && serviceStates.has(serviceId)) {
        logList = [...serviceStates.get(serviceId).logs];
      } else {
        for (const s of serviceStates.values()) {
          logList.push(...s.logs);
        }
        logList.sort((a, b) => a.seq - b.seq);
      }

      if (logList.length > limit) {
        logList = logList.slice(-limit);
      }

      res.writeHead(200, { 'Content-Type': 'application/json; charset=utf-8' });
      res.end(JSON.stringify({ logs: logList }));
      return;
    }

    // 5. Clear Logs API
    const clearLogsMatch = pathname.match(/^\/api\/logs\/([^/]+)\/clear$/);
    if (clearLogsMatch && method === 'POST') {
      const target = clearLogsMatch[1];
      if (target === 'all') {
        for (const s of serviceStates.values()) {
          s.logs = [];
        }
      } else if (serviceStates.has(target)) {
        serviceStates.get(target).logs = [];
      } else {
        res.writeHead(404, { 'Content-Type': 'application/json' });
        res.end(JSON.stringify({ error: `Service ${target} not found` }));
        return;
      }
      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({ success: true, message: `Logs cleared for ${target}` }));
      return;
    }

    // 6. Service Lifecycle Control: Start, Stop, Restart
    const serviceControlMatch = pathname.match(/^\/api\/service\/([^/]+)\/(start|stop|restart)$/);
    if (serviceControlMatch && method === 'POST') {
      const serviceId = serviceControlMatch[1];
      const action = serviceControlMatch[2];
      // No options are taken from the request; the body only has to be valid JSON.
      await readJsonBody(req);

      if (!serviceStates.has(serviceId)) {
        res.writeHead(404, { 'Content-Type': 'application/json' });
        res.end(JSON.stringify({ error: `Unknown service ${serviceId}` }));
        return;
      }

      let result;
      if (action === 'start') {
        result = await startService(serviceId);
      } else if (action === 'stop') {
        result = await stopService(serviceId);
      } else if (action === 'restart') {
        result = await restartService(serviceId);
      }

      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify(result));
      return;
    }

    // 7. Fleet Operations
    if (pathname === '/api/fleet/start-core' && method === 'POST') {
      const results = await startCore();
      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({ success: true, results }));
      return;
    }

    if (pathname === '/api/fleet/stop-all' && method === 'POST') {
      const results = {};
      for (const [id] of serviceStates.entries()) {
        try {
          results[id] = await stopService(id);
        } catch (err) {
          results[id] = { success: false, message: err.message };
        }
      }
      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({ success: true, results }));
      return;
    }

    // 8. Config Sync: local.properties
    if (pathname === '/api/config/sync-local-properties' && method === 'POST') {
      const body = await readJsonBody(req);
      const validation = validateServerUrl(body.url === undefined ? 'http://localhost:8080' : body.url);
      if (!validation.ok) throw httpError(400, validation.error);
      const result = await syncLocalProperties(validation.url);
      cachedLocalProps = await readLocalProperties();
      broadcastStatus();
      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify(result));
      return;
    }

    // Fallthrough 404
    res.writeHead(404, { 'Content-Type': 'application/json' });
    res.end(JSON.stringify({ error: 'Not Found', path: pathname }));
  } catch (err) {
    if (res.headersSent) {
      res.end();
      return;
    }
    res.writeHead(err.statusCode || 500, { 'Content-Type': 'application/json' });
    res.end(JSON.stringify({ error: err.message || 'Internal Server Error' }));
  }
});

if (killExistingOnLaunch) {
  // Frees the launchpad port and the service ports before listening, so this launchpad starts the
  // services itself and captures their logs.
  await killExisting(port);
}

/**
 * Fully qualified host and domain name of this machine (e.g. `name.example.com`), from
 * `hostname -f`, falling back to `os.hostname()` when that fails or returns a bare name.
 */
function fullyQualifiedHostname() {
  return new Promise((resolve) => {
    execFile('hostname', ['-f'], { timeout: 2000 }, (err, stdout) => {
      const fqdn = !err && stdout ? stdout.trim() : '';
      resolve(fqdn.includes('.') ? fqdn : os.hostname());
    });
  });
}

server.listen(port, bindHost, async () => {
  console.log(`Collect One dev launchpad running at http://localhost:${port}`);
  if (isLoopbackBindHost(bindHost)) {
    console.log(`  Listening on ${bindHost}: reachable from this machine only.`);
  } else {
    const host = await fullyQualifiedHostname();
    console.log(`  WARNING: listening on ${bindHost}, so other machines can connect. The launchpad has`);
    console.log('  no sign-in; anyone who can reach it can start and stop services and read their logs.');
    console.log('  Use this only on a network you trust.');
    if (extraAllowedHosts.length === 0) {
      console.log(`  To open it by hostname, add --allow-host (for example --allow-host ${host}).`);
    }
  }
  if (extraAllowedHosts.length > 0) {
    console.log(`  Also accepting requests addressed to: ${extraAllowedHosts.join(', ')}`);
  }
  console.log(`Monitoring ${serviceStates.size} services in ${REPO_ROOT}`);

  if (startAllOnLaunch) {
    // Probe first so services that are already running are skipped and the server picks up a
    // running Spanner emulator.
    await probeAllServices();
    for (const [id, result] of Object.entries(await startCore())) {
      console.log(`--start-all: ${id}: ${result.message}`);
    }
  }
});
