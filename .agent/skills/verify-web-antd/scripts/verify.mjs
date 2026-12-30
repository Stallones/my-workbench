#!/usr/bin/env node

import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { spawn, spawnSync } from 'node:child_process';

import {
  APP_DIR,
  BACKEND_DIR,
  BACKEND_JAR,
  BASELINE_SQL,
  DB_NAME,
  DB_USER,
  EVIDENCE_ROOT,
  FIXTURE,
  FRONTEND_DIR,
  OWNER_LABEL,
  OWNER_VALUE,
  PG_IMAGE,
  QUARTZ_SQL,
  RAW_ROOT,
  REDIS_IMAGE,
  REPO_ROOT,
  REQUIRED_PERMISSIONS,
  SEED_SQL,
  VITE_CONFIG,
  apiGet,
  apiLogin,
  captureScreenshot,
  createRunId,
  dbPasswordPathFor,
  ensureDir,
  evidenceDirFor,
  fetchJson,
  fileExistsNonEmpty,
  findChromiumExecutable,
  getFreePort,
  getTools,
  hasPermission,
  isPidAlive,
  isProcessGroupAlive,
  latestMigrationFile,
  launchBrowser,
  listProcessGroupPids,
  loadRunManifest,
  loginViaUi,
  manifestPathFor,
  newBrowserContext,
  rawDirFor,
  readCredentials,
  readDbPassword,
  readJson,
  readProcInfo,
  requireCommandSuccess,
  runCommand,
  runKey,
  sanitizeLog,
  sleep,
  stripSecrets,
  tcpReachable,
  validateRunId,
  waitFor,
  writeEvidenceJson,
  writeJson,
} from './lib.mjs';

const TOOLS = getTools();

function logStep(message) {
  process.stderr.write(`[verify-web-antd] ${message}\n`);
}

function resolveExecutablePath(command) {
  if (!command || !path.isAbsolute(command)) {
    return null;
  }
  try {
    return fs.realpathSync(command);
  } catch {
    return command;
  }
}

function inferJavaHome(javaCommand) {
  const executable = resolveExecutablePath(javaCommand);
  if (!executable || path.basename(path.dirname(executable)) !== 'bin') {
    return null;
  }
  return path.dirname(path.dirname(executable));
}

function pathWithTools(...commands) {
  const directories = commands
    .map(resolveExecutablePath)
    .filter(Boolean)
    .map((command) => path.dirname(command));
  return [...new Set([...directories, process.env.PATH].filter(Boolean))].join(
    path.delimiter,
  );
}

function parseCli(argv) {
  const [command = 'help', ...rest] = argv;
  const options = { _: [] };
  for (let index = 0; index < rest.length; index += 1) {
    const token = rest[index];
    if (!token.startsWith('--')) {
      options._.push(token);
      continue;
    }
    const equals = token.indexOf('=');
    if (equals > 0) {
      options[token.slice(2, equals)] = token.slice(equals + 1);
      continue;
    }
    const key = token.slice(2);
    const next = rest[index + 1];
    if (next && !next.startsWith('--')) {
      options[key] = next;
      index += 1;
    } else {
      options[key] = true;
    }
  }
  return { command, options };
}

function printUsage() {
  process.stdout.write(
    [
      'Usage: verify.mjs <command> [options]',
      '',
      'Commands:',
      '  launch [--run-id <id>] [--skip-build]',
      '  seed --run-id <id>',
      '  doctor --run-id <id>',
      '  drive --run-id <id> [--feature <name|all>]',
      '  cleanup --run-id <id>',
      '  prove [--run-id <id>] [--feature <name|all>] [--skip-build]',
      '',
      'Supported feature drivers: erp-home, attendance-meal-matrix, meal-record, daily-record, work-log-detail, finance-account, purchase-proof, ai-backup',
      '',
    ].join('\n'),
  );
}

function requireRunId(options) {
  if (!options['run-id'] || options['run-id'] === true) {
    throw new Error('--run-id <id> is required.');
  }
  return validateRunId(String(options['run-id']));
}

async function docker(
  args,
  { allowFailure = false, env, timeoutMs = 60000 } = {},
) {
  const result = await runCommand(TOOLS.docker, args, {
    env,
    timeoutMs,
  });
  if (!allowFailure) {
    requireCommandSuccess(result, `docker ${args[0] ?? ''}`.trim());
  }
  return result;
}

function runLoggedCommand(
  command,
  args,
  { cwd, env, logPath, timeoutMs = 120000 },
) {
  const fd = fs.openSync(logPath, 'a');
  const startedAt = Date.now();
  let result;
  try {
    result = spawnSync(command, args, {
      cwd,
      env: { ...process.env, ...env },
      stdio: ['ignore', fd, fd],
      timeout: timeoutMs,
    });
  } finally {
    fs.closeSync(fd);
  }
  return {
    code: result.status ?? 1,
    durationMs: Date.now() - startedAt,
    error: result.error,
    signal: result.signal,
  };
}

async function spawnDetachedLogged(command, args, { cwd, env, logPath }) {
  ensureDir(path.dirname(logPath));
  const fd = fs.openSync(logPath, 'a');
  let child;
  try {
    child = spawn(command, args, {
      cwd,
      detached: true,
      env: { ...process.env, ...env },
      stdio: ['ignore', fd, fd],
    });
    await new Promise((resolve, reject) => {
      child.once('spawn', resolve);
      child.once('error', reject);
    });
  } finally {
    fs.closeSync(fd);
  }
  const pid = child.pid;
  const info = readProcInfo(pid);
  child.unref();
  if (!pid || !info) {
    throw new Error(`Failed to capture process metadata for ${command}`);
  }
  return {
    log: logPath,
    pgid: info.pgrp,
    pid,
    startTime: info.startTime,
  };
}

function readLogTail(logPath, maxLines = 80, secrets = []) {
  try {
    if (!fs.existsSync(logPath)) {
      return '';
    }
    return sanitizeLog(fs.readFileSync(logPath, 'utf8'), secrets, {
      maxLines,
    });
  } catch {
    return '';
  }
}

async function inspectContainer(name) {
  const result = await docker(['inspect', name], { allowFailure: true });
  if (result.code !== 0) {
    return null;
  }
  const parsed = JSON.parse(result.stdout);
  const data = parsed[0];
  if (!data) {
    return null;
  }
  return {
    health: data.State?.Health?.Status ?? null,
    id: data.Id,
    labels: data.Config?.Labels ?? {},
    name: String(data.Name ?? '').replace(/^\//, ''),
    running: Boolean(data.State?.Running),
  };
}

async function getContainerHostPort(name, containerPort) {
  const result = await docker(['port', name, `${containerPort}/tcp`]);
  const firstLine = result.stdout.trim().split(/\r?\n/)[0] ?? '';
  const match = /:(\d+)$/.exec(firstLine);
  if (!match) {
    throw new Error(
      `Could not determine published host port for ${name}:${containerPort} (${firstLine}).`,
    );
  }
  return Number(match[1]);
}

function psqlBaseArgs(containerName) {
  return [
    'exec',
    '-i',
    '-e',
    'PGPASSWORD',
    containerName,
    'psql',
    '-h',
    '127.0.0.1',
    '-U',
    DB_USER,
    '-d',
    DB_NAME,
    '-v',
    'ON_ERROR_STOP=1',
    '-X',
    '-q',
  ];
}

async function dbQuery(runId, manifest, sql, timeoutMs = 15000) {
  const dbPassword = readDbPassword(runId);
  const args = [
    ...psqlBaseArgs(manifest.containers.postgres.name),
    '-At',
    '-c',
    sql,
  ];
  const result = await runCommand(TOOLS.docker, args, {
    env: { PGPASSWORD: dbPassword },
    timeoutMs,
  });
  requireCommandSuccess(result, 'psql query');
  return result.stdout.trim();
}

async function psqlFile(runId, manifest, filePath, timeoutMs = 180000) {
  const dbPassword = readDbPassword(runId);
  const args = psqlBaseArgs(manifest.containers.postgres.name);
  const result = await runCommand(TOOLS.docker, args, {
    env: { PGPASSWORD: dbPassword },
    inputFile: filePath,
    timeoutMs,
  });
  requireCommandSuccess(result, `psql import ${path.basename(filePath)}`);
  return result;
}

function saveManifest(manifest) {
  writeJson(manifestPathFor(manifest.runId), manifest);
}

function writeFailureEvidence(evidenceDir, fileName, error, secrets) {
  writeEvidenceJson(evidenceDir, fileName, {
    error: stripSecrets(error?.message ?? String(error), secrets),
    failedAt: new Date().toISOString(),
    stack:
      process.env.VERIFY_DEBUG === '1'
        ? stripSecrets(error?.stack ?? '', secrets)
        : undefined,
  });
}

async function buildBackend(runId) {
  const rawDir = rawDirFor(runId);
  const logPath = path.join(rawDir, 'build.log');
  const startedAt = Date.now();
  const javaHome = process.env.JAVA_HOME || inferJavaHome(TOOLS.java);
  const buildEnv = {
    PATH: pathWithTools(TOOLS.java, TOOLS.mvn),
  };
  if (javaHome) {
    buildEnv.JAVA_HOME = javaHome;
  }

  logStep('building backend jar from current source');
  const result = runLoggedCommand(
    TOOLS.mvn,
    [
      '-B',
      '-pl',
      'yudao-server',
      '-am',
      '-Dmaven.test.skip=true',
      '-Dmaven.compiler.release=17',
      'package',
    ],
    {
      cwd: BACKEND_DIR,
      env: buildEnv,
      logPath,
      timeoutMs: 600000,
    },
  );

  if (result.code !== 0) {
    const tail = readLogTail(logPath, 80);
    throw new Error(
      `Maven build failed (exit ${result.code})${result.error ? `: ${result.error.message}` : ''}.\n${tail}`,
    );
  }
  if (!fs.existsSync(BACKEND_JAR)) {
    throw new Error(`Backend jar missing after build: ${BACKEND_JAR}`);
  }
  const stat = fs.statSync(BACKEND_JAR);
  return {
    command:
      'mvn -B -pl yudao-server -am -Dmaven.test.skip=true -Dmaven.compiler.release=17 package',
    durationMs: Date.now() - startedAt,
    jarBytes: stat.size,
    jarMtime: stat.mtime.toISOString(),
    skipped: false,
  };
}

function createInitialManifest(runId, key, rawDir, evidenceDir) {
  return {
    build: null,
    containers: {
      postgres: {
        name: key.postgres,
        port: null,
        role: 'postgres',
        running: false,
        volume: key.postgresVolume,
      },
      redis: {
        name: key.redis,
        port: null,
        role: 'redis',
        running: false,
      },
    },
    createdAt: new Date().toISOString(),
    database: { name: DB_NAME, user: DB_USER },
    evidenceDir,
    processes: {},
    rawDir,
    repoRoot: REPO_ROOT,
    runId,
    schemaVersion: 1,
    status: 'initializing',
    urls: {},
  };
}

async function launchPostgres(runId, manifest, dbPassword) {
  const key = runKey(runId);
  const volume = key.postgresVolume;
  await docker([
    'volume',
    'create',
    '--label',
    OWNER_LABEL,
    '--label',
    `verify-web-antd.run-id=${runId}`,
    '--label',
    'verify-web-antd.role=postgres-data',
    volume,
  ]);

  const result = await docker(
    [
      'run',
      '-d',
      '--name',
      key.postgres,
      '--label',
      OWNER_LABEL,
      '--label',
      `verify-web-antd.run-id=${runId}`,
      '--label',
      'verify-web-antd.role=postgres',
      '--publish',
      '127.0.0.1::5432',
      '--mount',
      `type=volume,source=${volume},target=/var/lib/postgresql/data`,
      '-e',
      'POSTGRES_DB',
      '-e',
      'POSTGRES_USER',
      '-e',
      'POSTGRES_PASSWORD',
      PG_IMAGE,
    ],
    {
      env: {
        POSTGRES_DB: DB_NAME,
        POSTGRES_PASSWORD: dbPassword,
        POSTGRES_USER: DB_USER,
      },
    },
  );
  manifest.containers.postgres.id = result.stdout.trim();
  saveManifest(manifest);

  logStep('waiting for isolated PostgreSQL');
  await waitFor(
    'PostgreSQL readiness',
    async () => {
      const check = await docker(
        [
          'exec',
          key.postgres,
          'pg_isready',
          '-h',
          '127.0.0.1',
          '-U',
          DB_USER,
          '-d',
          DB_NAME,
        ],
        { allowFailure: true },
      );
      return check.code === 0;
    },
    { intervalMs: 1000, timeoutMs: 90000 },
  );
  manifest.containers.postgres.port = await getContainerHostPort(
    key.postgres,
    5432,
  );
  manifest.containers.postgres.running = true;
  saveManifest(manifest);
}

async function launchRedis(runId, manifest) {
  const key = runKey(runId);
  const result = await docker([
    'run',
    '-d',
    '--name',
    key.redis,
    '--label',
    OWNER_LABEL,
    '--label',
    `verify-web-antd.run-id=${runId}`,
    '--label',
    'verify-web-antd.role=redis',
    '--publish',
    '127.0.0.1::6379',
    REDIS_IMAGE,
    'redis-server',
    '--save',
    '',
    '--appendonly',
    'no',
  ]);
  manifest.containers.redis.id = result.stdout.trim();
  saveManifest(manifest);

  logStep('waiting for isolated Redis');
  await waitFor(
    'Redis readiness',
    async () => {
      const check = await docker(['exec', key.redis, 'redis-cli', 'ping'], {
        allowFailure: true,
      });
      return check.code === 0 && check.stdout.toLowerCase().includes('pong');
    },
    { intervalMs: 500, timeoutMs: 30000 },
  );
  manifest.containers.redis.port = await getContainerHostPort(key.redis, 6379);
  manifest.containers.redis.running = true;
  saveManifest(manifest);
}

async function startBackend(runId, manifest) {
  const rawDir = rawDirFor(runId);
  const dbPassword = readDbPassword(runId);
  const port = await getFreePort();
  const backendUrl = `http://127.0.0.1:${port}`;
  const homeDir = path.join(rawDir, 'home');
  const tmpDir = path.join(rawDir, 'tmp');
  ensureDir(homeDir, 0o700);
  ensureDir(tmpDir, 0o700);
  const logPath = path.join(rawDir, 'backend-console.log');
  const pgUrl = `jdbc:postgresql://127.0.0.1:${manifest.containers.postgres.port}/${DB_NAME}`;

  const args = [
    `-Duser.home=${homeDir}`,
    `-Djava.io.tmpdir=${tmpDir}`,
    `-Dverify.run.id=${runId}`,
    '-jar',
    BACKEND_JAR,
    '--spring.profiles.active=local',
    '--spring.main.banner-mode=off',
    '--server.address=127.0.0.1',
    `--server.port=${port}`,
    `--spring.datasource.dynamic.datasource.master.url=${pgUrl}`,
    `--spring.datasource.dynamic.datasource.slave.url=${pgUrl}`,
    '--spring.data.redis.host=127.0.0.1',
    `--spring.data.redis.port=${manifest.containers.redis.port}`,
    '--spring.quartz.auto-startup=false',
    '--spring.boot.admin.client.enabled=false',
    '--yudao.security.mock-enable=false',
    '--yudao.backup.runner-base-url=http://127.0.0.1:1',
    `--logging.file.name=${path.join(rawDir, 'backend-app.log')}`,
  ];

  logStep(`starting backend on 127.0.0.1:${port}`);
  const processInfo = await spawnDetachedLogged(TOOLS.java, args, {
    cwd: BACKEND_DIR,
    env: {
      DB_PASSWORD: dbPassword,
      DB_USERNAME: DB_USER,
      HOME: homeDir,
      LANG: 'C.UTF-8',
      PATH: pathWithTools(TOOLS.java),
      TMPDIR: tmpDir,
      TZ: 'Asia/Shanghai',
    },
    logPath,
  });
  manifest.processes.backend = { ...processInfo, port };
  manifest.urls.backend = backendUrl;
  saveManifest(manifest);

  try {
    await waitFor(
      'backend auth readiness',
      async () => {
        if (!isPidAlive(processInfo.pid)) {
          return false;
        }
        const result = await fetchJson(
          `${backendUrl}/admin-api/system/auth/get-permission-info`,
          {
            timeoutMs: 5000,
          },
        );
        return result.json?.code === 401;
      },
      {
        intervalMs: 2000,
        shouldAbort: () => !isPidAlive(processInfo.pid),
        timeoutMs: 180000,
      },
    );
  } catch (error) {
    const tail = readLogTail(logPath, 100, [dbPassword]);
    throw new Error(`${error.message}\n${tail}`);
  }
  return { backendUrl, port, processInfo };
}

async function startFrontend(runId, manifest) {
  const rawDir = rawDirFor(runId);
  const port = await getFreePort();
  const frontendUrl = `http://127.0.0.1:${port}`;
  const viteEntry = fs.realpathSync(
    path.join(FRONTEND_DIR, 'node_modules', 'vite', 'bin', 'vite.js'),
  );
  const homeDir = path.join(rawDir, 'home');
  const cacheDir = path.join(rawDir, 'cache');
  ensureDir(homeDir, 0o700);
  ensureDir(cacheDir, 0o700);
  const logPath = path.join(rawDir, 'vite.log');

  const args = [
    viteEntry,
    '--config',
    VITE_CONFIG,
    '--mode',
    'development',
    '--host',
    '127.0.0.1',
    '--port',
    String(port),
    '--strictPort',
  ];

  logStep(`starting Vite on 127.0.0.1:${port}`);
  const processInfo = await spawnDetachedLogged(TOOLS.node, args, {
    cwd: APP_DIR,
    env: {
      HOME: homeDir,
      PATH: pathWithTools(TOOLS.node),
      VITE_APP_CAPTCHA_ENABLE: 'false',
      VITE_BASE_URL: manifest.urls.backend,
      VITE_DEVTOOLS: 'false',
      VITE_GLOB_API_URL: '/admin-api',
      VITE_PORT: String(port),
      VITE_PROXY_TARGET: manifest.urls.backend,
      XDG_CACHE_HOME: cacheDir,
      VERIFY_RUN_ID: runId,
      VERIFY_VITE_CACHE_DIR: path.join(rawDir, 'vite-cache'),
    },
    logPath,
  });
  manifest.processes.frontend = { ...processInfo, port };
  manifest.urls.frontend = frontendUrl;
  saveManifest(manifest);

  try {
    await waitFor(
      'Vite HTTP readiness',
      async () => {
        if (!isPidAlive(processInfo.pid)) {
          return false;
        }
        const response = await fetch(`${frontendUrl}/`, {
          signal: AbortSignal.timeout(5000),
        });
        return response.status === 200;
      },
      {
        intervalMs: 1000,
        shouldAbort: () => !isPidAlive(processInfo.pid),
        timeoutMs: 120000,
      },
    );
  } catch (error) {
    const tail = readLogTail(logPath, 100);
    throw new Error(`${error.message}\n${tail}`);
  }
  return { frontendUrl, port, processInfo };
}

async function probeLoginPage(frontendUrl) {
  const browser = await launchBrowser();
  try {
    const context = await newBrowserContext(browser);
    const page = await context.newPage();
    await page.goto(`${frontendUrl}/auth/login`, {
      waitUntil: 'domcontentloaded',
    });
    const usernameInput = page.locator('input[placeholder="请输入用户名"]');
    const passwordInput = page.locator('input[placeholder="请输入密码"]');
    const loginButton = page.locator('button[aria-label="login"]');
    await usernameInput.waitFor({ state: 'visible', timeout: 60000 });
    await passwordInput.waitFor({ state: 'visible', timeout: 60000 });
    await loginButton.waitFor({ state: 'visible', timeout: 60000 });
    return {
      loginButtonVisible: true,
      passwordInputVisible: true,
      usernameInputVisible: true,
    };
  } finally {
    await browser.close();
  }
}

async function checkAuthPermissions(backendUrl, credentials) {
  const token = await apiLogin(backendUrl, credentials);
  const permissionInfo = await apiGet(
    backendUrl,
    '/admin-api/system/auth/get-permission-info',
    token,
  );
  const permissions = permissionInfo?.permissions ?? [];
  const missing = REQUIRED_PERMISSIONS.filter(
    (code) => !hasPermission(permissions, code),
  );
  return {
    loginVerified: true,
    missing,
    permissionsOk: missing.length === 0,
  };
}

async function launchRun(options) {
  const runId = validateRunId(
    options['run-id'] ? String(options['run-id']) : createRunId(),
  );
  const manifestPath = manifestPathFor(runId);
  if (fs.existsSync(manifestPath)) {
    throw new Error(
      `Run ${runId} already exists at ${manifestPath}. Use a new --run-id or clean it up first.`,
    );
  }

  const credentials = readCredentials();
  findChromiumExecutable();

  const rawDir = rawDirFor(runId);
  const evidenceDir = evidenceDirFor(runId);
  const key = runKey(runId);
  ensureDir(RAW_ROOT, 0o700);
  ensureDir(rawDir, 0o700);
  fs.chmodSync(rawDir, 0o700);
  ensureDir(evidenceDir, 0o755);

  const dbPassword = crypto.randomBytes(24).toString('base64url');
  const dbPasswordPath = dbPasswordPathFor(runId);
  fs.writeFileSync(dbPasswordPath, `${dbPassword}\n`, { mode: 0o600 });

  const manifest = createInitialManifest(runId, key, rawDir, evidenceDir);
  saveManifest(manifest);
  const secrets = [credentials.password, dbPassword];

  try {
    if (options['skip-build']) {
      if (!fs.existsSync(BACKEND_JAR)) {
        throw new Error(
          `--skip-build was requested but ${BACKEND_JAR} does not exist.`,
        );
      }
      manifest.build = {
        jarBytes: fs.statSync(BACKEND_JAR).size,
        jarMtime: fs.statSync(BACKEND_JAR).mtime.toISOString(),
        skipped: true,
      };
    } else {
      manifest.build = await buildBackend(runId);
    }
    saveManifest(manifest);
    writeEvidenceJson(evidenceDir, 'build.json', {
      ...manifest.build,
      latestMigrationFile: latestMigrationFile(),
      recordedAt: new Date().toISOString(),
    });

    logStep('starting isolated PostgreSQL and Redis containers');
    await launchPostgres(runId, manifest, dbPassword);
    await launchRedis(runId, manifest);

    logStep('importing RuoYi PostgreSQL baseline and Quartz schema');
    await psqlFile(runId, manifest, BASELINE_SQL, 180000);
    await psqlFile(runId, manifest, QUARTZ_SQL, 60000);

    const backend = await startBackend(runId, manifest);
    const auth = await checkAuthPermissions(backend.backendUrl, credentials);
    if (!auth.permissionsOk) {
      throw new Error(
        `Required permissions missing for verification user: ${auth.missing.join(', ')}`,
      );
    }

    const frontend = await startFrontend(runId, manifest);
    logStep('probing rendered login page in headless Chromium');
    const browserProbe = await probeLoginPage(frontend.frontendUrl);
    const migration = await dbQuery(
      runId,
      manifest,
      "SELECT COALESCE(MAX(version::int),0) || '|' || COUNT(*) FROM flyway_schema_history WHERE success = true",
    );
    const [appliedMigration, appliedCount] = migration.split('|').map(Number);
    const expectedMigration = latestMigrationFile();
    if (appliedMigration !== expectedMigration.number) {
      throw new Error(
        `Latest Flyway migration mismatch: expected V${expectedMigration.number}, applied V${appliedMigration}.`,
      );
    }

    logStep('seeding deterministic verification fixtures');
    const seedSummary = await runSeed(runId);
    manifest.seed = {
      counts: seedSummary.counts,
      seededAt: seedSummary.seededAt,
    };

    manifest.status = 'ready';
    manifest.readyAt = new Date().toISOString();
    manifest.auth = auth;
    manifest.migration = {
      appliedCount,
      appliedVersion: appliedMigration,
      expectedVersion: expectedMigration.number,
    };
    saveManifest(manifest);

    const summary = {
      backendUrl: backend.backendUrl,
      browserProbe,
      build: manifest.build,
      command: 'launch',
      containers: {
        postgres: {
          name: key.postgres,
          port: manifest.containers.postgres.port,
        },
        redis: { name: key.redis, port: manifest.containers.redis.port },
      },
      evidenceDir,
      frontendUrl: frontend.frontendUrl,
      migration: manifest.migration,
      runId,
      seed: manifest.seed,
      status: manifest.status,
    };
    writeEvidenceJson(evidenceDir, 'launch.json', summary);
    logStep(`ready: ${frontend.frontendUrl}`);
    return summary;
  } catch (error) {
    writeFailureEvidence(evidenceDir, 'launch-failure.json', error, secrets);
    try {
      await cleanupRunInternal(runId, {
        failureStatus: 'failed',
        manifest,
        secrets,
      });
    } catch (cleanupError) {
      logStep(
        `automatic cleanup after launch failure failed: ${stripSecrets(
          cleanupError.message,
          secrets,
        )}`,
      );
    }
    throw error;
  }
}

async function runSeed(runId) {
  const manifest = loadRunManifest(runId);
  const dbPassword = readDbPassword(runId);
  const secrets = [dbPassword];
  const pg = await inspectContainer(manifest.containers.postgres.name);
  if (!pg?.running) {
    throw new Error(
      `Isolated PostgreSQL container is not running: ${manifest.containers.postgres.name}`,
    );
  }

  logStep('seeding deterministic attendance and meal fixtures');
  await psqlFile(runId, manifest, SEED_SQL, 60000);
  const { actual, dbFileConfigMaster, defaultProjectCount } =
    await readSeedState(runId, manifest);
  if (JSON.stringify(actual) !== JSON.stringify(EXPECTED_SEED_COUNTS)) {
    throw new Error(
      `Seed row-count mismatch: expected ${JSON.stringify(EXPECTED_SEED_COUNTS)}, got ${JSON.stringify(actual)}.`,
    );
  }
  if (defaultProjectCount !== 1) {
    throw new Error(
      `Expected exactly one default project after seeding, found ${defaultProjectCount}.`,
    );
  }
  if (dbFileConfigMaster !== 1) {
    throw new Error(
      `Expected DB file storage config (id=4) to be master after seeding, found ${dbFileConfigMaster}.`,
    );
  }

  const summary = {
    command: 'seed',
    counts: actual,
    dbFileConfigMaster,
    defaultProjectCount,
    fixture: FIXTURE,
    runId,
    seededAt: new Date().toISOString(),
  };
  manifest.seed = {
    counts: actual,
    seededAt: summary.seededAt,
  };
  saveManifest(manifest);
  writeEvidenceJson(manifest.evidenceDir, 'seed.json', summary);
  return summary;
}

const EXPECTED_SEED_COUNTS = Object.freeze({
  accounts: 1,
  mealItems: 6,
  mealRecords: 4,
  projectWarehouses: 1,
  projects: 3,
  suppliers: 1,
  warehouses: 1,
  workers: 6,
  workLogItems: 5,
  workLogs: 4,
});

async function readSeedState(runId, manifest) {
  const counts = await dbQuery(
    runId,
    manifest,
    [
      'SELECT',
      '  (SELECT COUNT(*) FROM erp_project WHERE id IN (900001, 900002, 900003)) ||',
      "  '|' || (SELECT COUNT(*) FROM erp_worker WHERE id BETWEEN 900101 AND 900106) ||",
      "  '|' || (SELECT COUNT(*) FROM erp_work_log WHERE id BETWEEN 9001001 AND 9001004) ||",
      "  '|' || (SELECT COUNT(*) FROM erp_work_log_item WHERE id BETWEEN 9002001 AND 9002005) ||",
      "  '|' || (SELECT COUNT(*) FROM erp_meal_record WHERE id BETWEEN 9003001 AND 9003004) ||",
      "  '|' || (SELECT COUNT(*) FROM erp_meal_record_item WHERE id BETWEEN 9004001 AND 9004006) ||",
      "  '|' || (SELECT COUNT(*) FROM erp_warehouse WHERE id = 900001 AND deleted = 0) ||",
      "  '|' || (SELECT COUNT(*) FROM erp_project_warehouse WHERE id = 900001 AND deleted = 0) ||",
      "  '|' || (SELECT COUNT(*) FROM erp_supplier WHERE id = 900001 AND deleted = 0) ||",
      "  '|' || (SELECT COUNT(*) FROM erp_account WHERE id = 900001 AND deleted = 0)",
    ].join('\n'),
  );
  const [
    projects,
    workers,
    workLogs,
    workLogItems,
    mealRecords,
    mealItems,
    warehouses,
    projectWarehouses,
    suppliers,
    accounts,
  ] = counts.split('|').map(Number);
  const actual = {
    accounts,
    mealItems,
    mealRecords,
    projectWarehouses,
    projects,
    suppliers,
    warehouses,
    workers,
    workLogItems,
    workLogs,
  };
  const defaultProjectCount = Number(
    await dbQuery(
      runId,
      manifest,
      'SELECT COUNT(*) FROM erp_project WHERE default_status = true AND deleted = 0',
    ),
  );
  const dbFileConfigMaster = Number(
    await dbQuery(
      runId,
      manifest,
      'SELECT COUNT(*) FROM infra_file_config WHERE id = 4 AND master = true AND deleted = 0',
    ),
  );
  return { actual, dbFileConfigMaster, defaultProjectCount };
}

function checkProcessRecord(record, runId, role) {
  if (!record?.pid) {
    throw new Error(`No ${role} process recorded in manifest.`);
  }
  if (!isPidAlive(record.pid)) {
    throw new Error(`${role} process ${record.pid} is not running.`);
  }
  const info = readProcInfo(record.pid);
  if (!info) {
    throw new Error(
      `Cannot read process metadata for ${role} pid ${record.pid}.`,
    );
  }
  if (record.startTime && info.startTime !== record.startTime) {
    throw new Error(
      `${role} pid ${record.pid} start time changed; the recorded process is gone.`,
    );
  }
  if (record.pgid && info.pgrp !== record.pgid) {
    throw new Error(
      `${role} pid ${record.pid} is no longer in the recorded process group.`,
    );
  }
  if (
    role === 'backend' &&
    !info.cmdline.includes(`-Dverify.run.id=${runId}`)
  ) {
    throw new Error('Backend process is missing the run-id command marker.');
  }
  if (role === 'frontend') {
    const env = info.environ.split('\0');
    if (!env.includes(`VERIFY_RUN_ID=${runId}`)) {
      throw new Error(
        'Frontend process is missing the run-id environment marker.',
      );
    }
  }
  return {
    pgid: info.pgrp,
    pid: record.pid,
    startTime: info.startTime,
  };
}

async function portOwnedByPid(port, pid) {
  const result = await runCommand('ss', ['-ltnpH'], { timeoutMs: 10000 });
  if (result.code !== 0) {
    throw new Error(`ss failed: ${result.stderr.trim()}`);
  }
  const endpoints = [
    `127.0.0.1:${port}`,
    `[::ffff:127.0.0.1]:${port}`,
    `[::1]:${port}`,
  ];
  const line = result.stdout
    .split(/\r?\n/)
    .find(
      (candidate) =>
        endpoints.some((endpoint) => candidate.includes(endpoint)) &&
        candidate.includes(`pid=${pid}`),
    );
  if (!line) {
    throw new Error(
      `Port ${port} is not owned by recorded pid ${pid}. Listening lines: ${result.stdout
        .split(/\r?\n/)
        .filter((item) => item.includes(`:${port}`))
        .join(' | ')}`,
    );
  }
  return { line: line.trim(), pid, port };
}

async function runDoctor(runId) {
  const manifest = loadRunManifest(runId);
  const credentials = readCredentials();
  const dbPassword = readDbPassword(runId);
  const secrets = [credentials.password, dbPassword];
  const checks = {};
  const failures = [];

  async function record(name, fn) {
    try {
      const detail = (await fn()) ?? {};
      checks[name] = { ok: true, ...detail };
      return true;
    } catch (error) {
      const message = stripSecrets(error.message, secrets);
      checks[name] = { ok: false, error: message };
      failures.push({ error: message, name });
      return false;
    }
  }

  await record('postgresContainer', async () => {
    const info = await inspectContainer(manifest.containers.postgres.name);
    if (!info) {
      throw new Error('Container not found.');
    }
    if (!info.running) {
      throw new Error('Container is not running.');
    }
    if (
      info.labels[OWNER_LABEL.split('=')[0]] !== OWNER_VALUE ||
      info.labels['verify-web-antd.run-id'] !== runId
    ) {
      throw new Error('Container labels do not belong to this run.');
    }
    return { name: info.name, running: info.running };
  });

  await record('redisContainer', async () => {
    const info = await inspectContainer(manifest.containers.redis.name);
    if (!info) {
      throw new Error('Container not found.');
    }
    if (!info.running) {
      throw new Error('Container is not running.');
    }
    if (
      info.labels[OWNER_LABEL.split('=')[0]] !== OWNER_VALUE ||
      info.labels['verify-web-antd.run-id'] !== runId
    ) {
      throw new Error('Container labels do not belong to this run.');
    }
    return { name: info.name, running: info.running };
  });

  await record('postgres', async () => {
    const one = await dbQuery(runId, manifest, 'SELECT 1');
    if (one !== '1') {
      throw new Error(`SELECT 1 returned ${one}`);
    }
    return { queryOk: true };
  });

  await record('migration', async () => {
    const value = await dbQuery(
      runId,
      manifest,
      "SELECT COALESCE(MAX(version::int),0) || '|' || COUNT(*) FROM flyway_schema_history WHERE success = true",
    );
    const [appliedVersion, appliedCount] = value.split('|').map(Number);
    const expected = latestMigrationFile();
    if (appliedVersion !== expected.number) {
      throw new Error(
        `Applied V${appliedVersion}, expected V${expected.number} (${expected.file}).`,
      );
    }
    return { appliedCount, appliedVersion, expectedVersion: expected.number };
  });

  await record('fixtureSeed', async () => {
    const { actual, dbFileConfigMaster, defaultProjectCount } =
      await readSeedState(runId, manifest);
    if (JSON.stringify(actual) !== JSON.stringify(EXPECTED_SEED_COUNTS)) {
      throw new Error(
        `Fixture row counts ${JSON.stringify(actual)} do not match ${JSON.stringify(EXPECTED_SEED_COUNTS)}. Run seed or launch a fresh run.`,
      );
    }
    if (defaultProjectCount !== 1) {
      throw new Error(
        `Expected one default project, found ${defaultProjectCount}.`,
      );
    }
    if (dbFileConfigMaster !== 1) {
      throw new Error(
        `Expected DB file storage config (id=4) to be master, found ${dbFileConfigMaster}.`,
      );
    }
    return { counts: actual, dbFileConfigMaster, defaultProjectCount };
  });

  await record('redis', async () => {
    const result = await docker(
      ['exec', manifest.containers.redis.name, 'redis-cli', 'ping'],
      {
        allowFailure: true,
      },
    );
    if (result.code !== 0 || !result.stdout.toLowerCase().includes('pong')) {
      throw new Error('Redis did not answer PONG.');
    }
    return { pong: true };
  });

  await record('backendProcess', async () =>
    checkProcessRecord(manifest.processes.backend, runId, 'backend'),
  );
  await record('frontendProcess', async () =>
    checkProcessRecord(manifest.processes.frontend, runId, 'frontend'),
  );

  await record('backendPort', async () =>
    portOwnedByPid(
      manifest.processes.backend.port,
      manifest.processes.backend.pid,
    ),
  );
  await record('frontendPort', async () =>
    portOwnedByPid(
      manifest.processes.frontend.port,
      manifest.processes.frontend.pid,
    ),
  );

  await record('publishedContainerPorts', async () => {
    const pgPort = await getContainerHostPort(
      manifest.containers.postgres.name,
      5432,
    );
    const redisPort = await getContainerHostPort(
      manifest.containers.redis.name,
      6379,
    );
    if (
      pgPort !== manifest.containers.postgres.port ||
      redisPort !== manifest.containers.redis.port
    ) {
      throw new Error('Published container port changed.');
    }
    const pgReachable = await tcpReachable('127.0.0.1', pgPort);
    const redisReachable = await tcpReachable('127.0.0.1', redisPort);
    if (!pgReachable || !redisReachable) {
      throw new Error('Published container port is not reachable.');
    }
    return { postgres: pgPort, redis: redisPort };
  });

  await record('authReadiness', async () => {
    const unauthenticated = await fetchJson(
      `${manifest.urls.backend}/admin-api/system/auth/get-permission-info`,
      { timeoutMs: 5000 },
    );
    if (unauthenticated.json?.code !== 401) {
      throw new Error(
        `Expected unauthenticated get-permission-info code 401, got ${
          unauthenticated.json?.code ?? 'unknown'
        }.`,
      );
    }
    const mockToken = await fetchJson(
      `${manifest.urls.backend}/admin-api/system/auth/get-permission-info`,
      {
        headers: { Authorization: 'Bearer test1' },
        timeoutMs: 5000,
      },
    );
    if (mockToken.json?.code === 0) {
      throw new Error(
        'Mock authentication is still enabled (Bearer test1 was accepted).',
      );
    }
    return {
      httpStatus: unauthenticated.response.status,
      mockTokenCode: mockToken.json?.code ?? null,
      unauthenticatedCode: 401,
    };
  });

  await record('realLoginAndPermissions', async () => {
    const result = await checkAuthPermissions(
      manifest.urls.backend,
      credentials,
    );
    if (!result.permissionsOk) {
      throw new Error(`Missing permissions: ${result.missing.join(', ')}`);
    }
    return { requiredPermissionsOk: true };
  });

  await record('frontendHttp', async () => {
    const response = await fetch(`${manifest.urls.frontend}/`, {
      signal: AbortSignal.timeout(10000),
    });
    const body = await response.text();
    if (response.status !== 200 || !body.includes('id="app"')) {
      throw new Error(
        `Unexpected frontend response (HTTP ${response.status}).`,
      );
    }
    return { httpStatus: response.status };
  });

  await record('browserLoginProbe', async () =>
    probeLoginPage(manifest.urls.frontend),
  );

  await record('aiOperatorRedline', async () => {
    const count = Number(
      await dbQuery(
        runId,
        manifest,
        [
          'SELECT COUNT(*)',
          'FROM system_role_menu rm',
          'JOIN system_role r ON r.id = rm.role_id',
          'JOIN system_menu m ON m.id = rm.menu_id',
          "WHERE r.code = 'ai_operator'",
          '  AND r.deleted = 0',
          '  AND m.deleted = 0',
          '  AND rm.deleted = 0',
          '  AND m.permission IN (',
          "    'erp:meal-record:confirm',",
          "    'erp:meal-record:unconfirm',",
          "    'erp:meal-record:delete',",
          "    'erp:construction-log:delete',",
          "    'erp:purchase-order:update-status',",
          "    'erp:purchase-in:update-status'",
          '  )',
        ].join('\n'),
      ),
    );
    if (!Number.isInteger(count) || count !== 0) {
      throw new Error(
        `Expected 0 active forbidden ai_operator grants (V78 redline), found ${count}.`,
      );
    }
    return { forbiddenGrants: 0 };
  });

  const summary = {
    checkedAt: new Date().toISOString(),
    checks,
    command: 'doctor',
    failures,
    ok: failures.length === 0,
    runId,
  };
  writeEvidenceJson(manifest.evidenceDir, 'doctor.json', summary);
  if (!summary.ok) {
    throw new Error(
      `Doctor found ${failures.length} failed check(s): ${failures
        .map((item) => `${item.name}: ${item.error}`)
        .join('; ')}`,
    );
  }
  return summary;
}

async function stopProcessRecord(record, label) {
  if (!record?.pid) {
    return { label, stopped: true, wasRunning: false };
  }
  const info = readProcInfo(record.pid);
  if (!info || info.state === 'Z') {
    return { label, stopped: true, wasRunning: false };
  }
  if (record.startTime && info.startTime !== record.startTime) {
    return {
      label,
      reason: 'pid-start-time-mismatch',
      skipped: true,
      stopped: false,
      wasRunning: true,
    };
  }
  const pgid = record.pgid ?? info.pgrp;
  if (!pgid || pgid !== record.pid) {
    throw new Error(
      `${label} process group ${pgid} does not match its detached pid ${record.pid}; refusing unsafe kill.`,
    );
  }
  if (!listProcessGroupPids(pgid).includes(record.pid)) {
    return { label, stopped: true, wasRunning: false };
  }
  try {
    process.kill(-pgid, 'SIGTERM');
  } catch (error) {
    if (error?.code !== 'ESRCH') {
      throw error;
    }
  }
  for (let attempt = 0; attempt < 20; attempt += 1) {
    if (!isProcessGroupAlive(pgid)) {
      break;
    }
    await sleep(400);
  }
  if (isProcessGroupAlive(pgid)) {
    try {
      process.kill(-pgid, 'SIGKILL');
    } catch (error) {
      if (error?.code !== 'ESRCH') {
        throw error;
      }
    }
    for (let attempt = 0; attempt < 10; attempt += 1) {
      if (!isProcessGroupAlive(pgid)) {
        break;
      }
      await sleep(300);
    }
  }
  return {
    label,
    stopped: !isProcessGroupAlive(pgid),
    wasRunning: true,
  };
}

function writeSanitizedLogs(manifest, secrets) {
  const rawDir = manifest.rawDir;
  if (!fs.existsSync(rawDir)) {
    return;
  }
  const sections = [];
  const files = [
    ['build.log', 120],
    ['backend-console.log', 200],
    ['backend-app.log', 200],
    ['vite.log', 200],
  ];
  for (const [name, maxLines] of files) {
    const filePath = path.join(rawDir, name);
    if (!fs.existsSync(filePath)) {
      continue;
    }
    const content = fs.readFileSync(filePath, 'utf8');
    sections.push(
      `===== ${name} (sanitized tail) =====\n${sanitizeLog(content, secrets, {
        maxLines,
      })}`,
    );
  }
  if (sections.length > 0) {
    ensureDir(manifest.evidenceDir);
    fs.writeFileSync(
      path.join(manifest.evidenceDir, 'logs-sanitized.txt'),
      sections.join('\n'),
    );
  } else {
    ensureDir(manifest.evidenceDir);
    fs.writeFileSync(
      path.join(manifest.evidenceDir, 'logs-sanitized.txt'),
      '(no runtime logs captured)\n',
    );
  }
}

async function cleanupContainersAndVolumes(runId, manifest) {
  const key = runKey(runId);
  const idsResult = await docker(
    [
      'ps',
      '-aq',
      '--filter',
      `label=${OWNER_LABEL}`,
      '--filter',
      `label=verify-web-antd.run-id=${runId}`,
    ],
    { allowFailure: true },
  );
  const ids = new Set(
    idsResult.stdout
      .split(/\s+/)
      .map((item) => item.trim())
      .filter(Boolean),
  );
  for (const name of [key.postgres, key.redis]) {
    const info = await inspectContainer(name);
    if (info) {
      ids.add(info.id);
    }
  }

  const removedContainers = [];
  for (const id of ids) {
    const inspectResult = await docker(['inspect', id], {
      allowFailure: true,
    });
    if (inspectResult.code !== 0) {
      continue;
    }
    const data = JSON.parse(inspectResult.stdout)[0];
    const labels = data?.Config?.Labels ?? {};
    const name = String(data?.Name ?? '').replace(/^\//, '');
    if (
      labels[OWNER_LABEL.split('=')[0]] !== OWNER_VALUE ||
      labels['verify-web-antd.run-id'] !== runId
    ) {
      continue;
    }
    await docker(['rm', '-f', id]);
    removedContainers.push(name);
  }

  const remainingContainers = await docker(
    [
      'ps',
      '-aq',
      '--filter',
      `label=${OWNER_LABEL}`,
      '--filter',
      `label=verify-web-antd.run-id=${runId}`,
    ],
    { allowFailure: true },
  );
  const remainingContainerIds = remainingContainers.stdout
    .split(/\s+/)
    .map((item) => item.trim())
    .filter(Boolean);

  const volumeList = await docker(
    [
      'volume',
      'ls',
      '-q',
      '--filter',
      `label=${OWNER_LABEL}`,
      '--filter',
      `label=verify-web-antd.run-id=${runId}`,
    ],
    { allowFailure: true },
  );
  const volumes = new Set(
    volumeList.stdout
      .split(/\s+/)
      .map((item) => item.trim())
      .filter(Boolean),
  );
  if (manifest?.containers?.postgres?.volume) {
    const inspectVolume = await docker(
      ['volume', 'inspect', manifest.containers.postgres.volume],
      {
        allowFailure: true,
      },
    );
    if (inspectVolume.code === 0) {
      volumes.add(manifest.containers.postgres.volume);
    }
  }

  const removedVolumes = [];
  for (const volume of volumes) {
    const inspectVolume = await docker(['volume', 'inspect', volume], {
      allowFailure: true,
    });
    if (inspectVolume.code !== 0) {
      continue;
    }
    const data = JSON.parse(inspectVolume.stdout)[0];
    const labels = data?.Labels ?? {};
    if (
      labels[OWNER_LABEL.split('=')[0]] !== OWNER_VALUE ||
      labels['verify-web-antd.run-id'] !== runId
    ) {
      continue;
    }
    await docker(['volume', 'rm', volume]);
    removedVolumes.push(volume);
  }

  return {
    removedContainers,
    removedVolumes,
    remainingContainerIds,
  };
}

async function cleanupRunInternal(
  runId,
  { failureStatus, manifest: suppliedManifest, secrets: suppliedSecrets } = {},
) {
  const manifest =
    suppliedManifest ??
    (fs.existsSync(manifestPathFor(runId)) ? loadRunManifest(runId) : null);
  if (!manifest) {
    throw new Error(
      `Cannot clean up ${runId}: manifest not found at ${manifestPathFor(runId)}.`,
    );
  }

  const secrets = [...(suppliedSecrets ?? [])];
  try {
    secrets.push(readDbPassword(runId));
  } catch {
    // raw dir may already be gone
  }
  try {
    secrets.push(readCredentials().password);
  } catch {
    // environment may not have credentials on a later cleanup invocation
  }

  const errors = [];
  const processResults = {};
  const removedProcesses = [];

  for (const [role, record] of Object.entries(manifest.processes ?? {})) {
    try {
      const result = await stopProcessRecord(record, role);
      processResults[role] = result;
      if (result.stopped) {
        removedProcesses.push(record?.pid);
      }
      if (!result.stopped) {
        errors.push(`${role} process did not stop`);
      }
    } catch (error) {
      processResults[role] = {
        error: stripSecrets(error.message, secrets),
        stopped: false,
      };
      errors.push(`${role} process: ${stripSecrets(error.message, secrets)}`);
    }
  }

  try {
    writeSanitizedLogs(manifest, secrets);
  } catch (error) {
    errors.push(`sanitize logs: ${stripSecrets(error.message, secrets)}`);
  }

  let dockerResult = {
    removedContainers: [],
    removedVolumes: [],
    remainingContainerIds: [],
  };
  try {
    dockerResult = await cleanupContainersAndVolumes(runId, manifest);
    if (dockerResult.remainingContainerIds.length > 0) {
      errors.push(
        `containers remain: ${dockerResult.remainingContainerIds.join(', ')}`,
      );
    }
  } catch (error) {
    errors.push(`docker cleanup: ${stripSecrets(error.message, secrets)}`);
  }

  const rawDir = rawDirFor(runId);
  try {
    fs.rmSync(rawDir, { force: true, recursive: true });
  } catch (error) {
    errors.push(`remove raw dir: ${stripSecrets(error.message, secrets)}`);
  }

  const remainingPids = Object.values(manifest.processes ?? {})
    .map((record) => record?.pid)
    .filter((pid) => typeof pid === 'number' && isPidAlive(pid));
  if (remainingPids.length > 0) {
    errors.push(`processes remain: ${remainingPids.join(', ')}`);
  }

  const evidenceExists = fs.existsSync(manifest.evidenceDir);
  const manifestExists = fs.existsSync(
    path.join(manifest.evidenceDir, 'run.json'),
  );
  if (!evidenceExists || !manifestExists) {
    errors.push('evidence directory or run manifest is missing after cleanup');
  }

  manifest.status =
    failureStatus ?? (manifest.status === 'failed' ? 'failed' : 'stopped');
  manifest.stoppedAt = new Date().toISOString();
  manifest.cleanup = {
    containersRemaining: dockerResult.remainingContainerIds.length,
    errors,
    processesRemaining: remainingPids.length,
    removedProcesses,
    removedContainers: dockerResult.removedContainers,
    removedVolumes: dockerResult.removedVolumes,
  };
  saveManifest(manifest);
  const summary = {
    command: 'cleanup',
    containersRemaining: manifest.cleanup.containersRemaining,
    errors,
    evidenceDir: manifest.evidenceDir,
    evidencePreserved: evidenceExists,
    ok: errors.length === 0,
    processesRemaining: remainingPids.length,
    processes: processResults,
    rawDirRemoved: !fs.existsSync(rawDir),
    removedContainers: dockerResult.removedContainers,
    removedVolumes: dockerResult.removedVolumes,
    runId,
  };
  writeEvidenceJson(manifest.evidenceDir, 'cleanup.json', summary);
  if (errors.length > 0) {
    throw new Error(`Cleanup completed with errors: ${errors.join('; ')}`);
  }
  return summary;
}

async function cleanupRun(runId) {
  return cleanupRunInternal(runId);
}

function featureListFromOptions(options) {
  const requested = options.feature
    ? String(options.feature)
    : 'attendance-meal-matrix';
  if (requested === 'all') {
    return [
      'erp-home',
      'attendance-meal-matrix',
      'meal-record',
      'daily-record',
      'work-log-detail',
      'finance-account',
      'purchase-proof',
      'ai-backup',
    ];
  }
  return requested
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean);
}

async function driveRun(runId, options) {
  const features = featureListFromOptions(options);
  const manifest = loadRunManifest(runId);
  if (manifest.status !== 'ready') {
    throw new Error(
      `Run ${runId} is not ready (status=${manifest.status}). Run launch/doctor first.`,
    );
  }
  const credentials = readCredentials();
  const driveModule = await import('./drive.mjs');
  return driveModule.driveFeatures({
    credentials,
    dbQuery: (sql, timeoutMs) => dbQuery(runId, manifest, sql, timeoutMs),
    features,
    manifest,
    runId,
  });
}

async function proveRun(options) {
  const runId = validateRunId(
    options['run-id'] ? String(options['run-id']) : createRunId(),
  );
  const features = featureListFromOptions(options);
  const steps = [];
  const secrets = [];
  try {
    secrets.push(readCredentials().password);
  } catch {
    // reported by launch
  }

  let failure;
  let launchSummary;
  let doctorSummary;
  let driveSummary;

  try {
    launchSummary = await launchRun({
      ...options,
      'run-id': runId,
    });
    steps.push({ name: 'launch', ok: true, summary: launchSummary });

    doctorSummary = await runDoctor(runId);
    steps.push({ name: 'doctor', ok: true, summary: doctorSummary });

    driveSummary = await driveRun(runId, {
      ...options,
      feature: features.join(','),
    });
    steps.push({ name: 'drive', ok: true, summary: driveSummary });
  } catch (error) {
    failure = error;
    steps.push({
      name: 'failure',
      ok: false,
      error: stripSecrets(error?.message ?? String(error), secrets),
    });
  } finally {
    try {
      const cleanupSummary = await cleanupRunInternal(runId);
      steps.push({ name: 'cleanup', ok: true, summary: cleanupSummary });
    } catch (error) {
      steps.push({
        name: 'cleanup',
        ok: false,
        error: stripSecrets(error?.message ?? String(error), secrets),
      });
      if (!failure) {
        failure = error;
      }
    }
  }

  const evidenceDir = evidenceDirFor(runId);
  const manifest = fs.existsSync(manifestPathFor(runId))
    ? loadRunManifest(runId)
    : null;
  const expectedEvidence = [
    'run.json',
    'build.json',
    'launch.json',
    'seed.json',
    'doctor.json',
    'drive.json',
    'cleanup.json',
    'logs-sanitized.txt',
  ];
  const missingEvidence = expectedEvidence.filter(
    (fileName) => !fileExistsNonEmpty(path.join(evidenceDir, fileName)),
  );
  const screenshotsDir = path.join(evidenceDir, 'screenshots');
  const screenshots = fs.existsSync(screenshotsDir)
    ? fs.readdirSync(screenshotsDir).filter((name) => name.endsWith('.png'))
    : [];
  if (screenshots.length === 0) {
    missingEvidence.push('screenshots/*.png');
  }
  if (!manifest || manifest.status !== 'stopped') {
    missingEvidence.push('stopped run manifest');
  }
  if (missingEvidence.length > 0 && !failure) {
    failure = new Error(
      `Proof evidence missing after cleanup: ${missingEvidence.join(', ')}`,
    );
  }

  const proof = {
    command: 'prove',
    completedAt: new Date().toISOString(),
    evidenceDir,
    features,
    missingEvidence,
    ok: !failure,
    runId,
    screenshots,
    steps,
  };
  if (fs.existsSync(evidenceDir)) {
    writeEvidenceJson(evidenceDir, 'proof.json', proof);
  }
  if (failure) {
    throw new Error(
      `Proof failed for ${runId}: ${stripSecrets(failure.message, secrets)}`,
    );
  }
  return proof;
}

async function main() {
  const { command, options } = parseCli(process.argv.slice(2));
  let result;
  switch (command) {
    case 'launch':
      result = await launchRun(options);
      break;
    case 'seed':
      result = await runSeed(requireRunId(options));
      break;
    case 'doctor':
      result = await runDoctor(requireRunId(options));
      break;
    case 'drive':
      result = await driveRun(requireRunId(options), options);
      break;
    case 'cleanup':
      result = await cleanupRun(requireRunId(options));
      break;
    case 'prove':
      result = await proveRun(options);
      break;
    case 'help':
    case '--help':
    case '-h':
      printUsage();
      return;
    default:
      printUsage();
      throw new Error(`Unknown command: ${command}`);
  }
  process.stdout.write(`${JSON.stringify(result, null, 2)}\n`);
}

main().catch((error) => {
  const message = stripSecrets(error?.message ?? String(error));
  process.stderr.write(`verify-web-antd: ${message}\n`);
  if (process.env.VERIFY_DEBUG === '1' && error?.stack) {
    process.stderr.write(`${stripSecrets(error.stack)}\n`);
  }
  process.exitCode = 1;
});
