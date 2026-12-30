import fs from 'node:fs';
import net from 'node:net';
import os from 'node:os';
import path from 'node:path';
import { spawnSync } from 'node:child_process';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';

const SCRIPT_DIR = path.dirname(fileURLToPath(import.meta.url));

export const SKILL_DIR = path.resolve(SCRIPT_DIR, '..');
export const REPO_ROOT = path.resolve(SCRIPT_DIR, '../../../..');
export const EVIDENCE_ROOT = path.join(REPO_ROOT, '.local', 'verification');
export const RAW_ROOT = process.env.VERIFY_RAW_ROOT
  ? path.resolve(process.env.VERIFY_RAW_ROOT)
  : path.join(os.tmpdir(), 'verify-web-antd');
export const FRONTEND_DIR = path.join(REPO_ROOT, 'frontend');
export const APP_DIR = path.join(FRONTEND_DIR, 'apps', 'web-antd');
export const BACKEND_DIR = path.join(REPO_ROOT, 'backend');
export const BACKEND_JAR = path.join(
  BACKEND_DIR,
  'yudao-server',
  'target',
  'yudao-server.jar',
);
export const MIGRATION_DIR = path.join(
  BACKEND_DIR,
  'yudao-server',
  'src',
  'main',
  'resources',
  'db',
  'migration',
);
export const BASELINE_SQL = path.join(
  BACKEND_DIR,
  'sql',
  'postgresql',
  'ruoyi-vue-pro.sql',
);
export const QUARTZ_SQL = path.join(
  BACKEND_DIR,
  'sql',
  'postgresql',
  'quartz.sql',
);
export const SEED_SQL = path.join(SCRIPT_DIR, 'seed.sql');
export const VITE_CONFIG = path.join(SCRIPT_DIR, 'vite.verify.config.ts');

export const PG_IMAGE = 'pgvector/pgvector:pg16';
export const REDIS_IMAGE = 'redis:7';
export const OWNER_VALUE = 'verify-web-antd-skill';
export const OWNER_LABEL = `verify-web-antd.owner=${OWNER_VALUE}`;
export const DB_NAME = 'verify_web_antd';
export const DB_USER = 'postgres';

export const FIXTURE = Object.freeze({
  month: '2026-11',
  project: {
    id: 900001,
    no: 'VP-202611',
    name: '验收项目 2026年11月',
    startDate: '2026-11-01',
    endDate: '2026-11-30',
  },
  emptyProject: {
    id: 900002,
    no: 'VP-EMPTY-202611',
    name: '验收空项目 2026年11月',
  },
  fullMonthProject: {
    id: 900003,
    no: 'VP-FULL-202612',
    name: '验收整月项目 2026年12月',
    startDate: '2026-12-01',
    endDate: '2026-12-31',
  },
  workers: {
    alpha: { id: 900101, no: 'WGVERIFY-001', name: '验收甲' },
    beta: { id: 900102, no: 'WGVERIFY-002', name: '验收乙' },
    gamma: { id: 900103, no: 'WGVERIFY-003', name: '验收丙' },
    left: { id: 900104, no: 'WGVERIFY-004', name: '验收丁' },
    future: { id: 900105, no: 'WGVERIFY-005', name: '验收戊' },
    fullMonth: { id: 900106, no: 'WGVERIFY-006', name: '验收全月' },
  },
  dates: {
    mixed: '2026-11-02',
    unconfirmed: '2026-11-10',
    confirmed: '2026-11-11',
    saveAttendance: '2026-11-09',
  },
  warehouse: {
    id: 900001,
    name: '验收一号现场仓',
  },
  supplier: {
    id: 900001,
    name: '验收建材供应商',
  },
  account: {
    id: 900001,
    name: '验收建行基准户',
    no: 'ACC-VERIFY-001',
    bankName: '中国建设银行',
    bankAccountNo: '6227000012345678901',
    holderName: '验收建设工程有限公司',
  },
  expected: Object.freeze({
    grand: {
      confirmed: {
        attendanceCount: 2,
        attendanceDays: 1,
        fullDays: 1,
        halfDays: 0,
        leaveDays: 1,
        normalHours: 9,
        overtimeHours: 0,
        attendanceAmount: 300,
        lunchPortions: 1,
        dinnerPortions: 2,
        mealAmount: 70,
      },
      unconfirmed: {
        attendanceCount: 2,
        attendanceDays: 1.5,
        fullDays: 1,
        halfDays: 1,
        leaveDays: 0,
        normalHours: 13.5,
        overtimeHours: 1,
        attendanceAmount: 470,
        lunchPortions: 3,
        dinnerPortions: 2,
        mealAmount: 116,
      },
    },
    alpha: {
      confirmed: {
        attendanceCount: 2,
        attendanceDays: 1,
        fullDays: 1,
        halfDays: 0,
        leaveDays: 1,
        normalHours: 9,
        overtimeHours: 0,
        attendanceAmount: 300,
        lunchPortions: 1,
        dinnerPortions: 1,
        mealAmount: 45,
      },
      unconfirmed: {
        attendanceCount: 1,
        attendanceDays: 0.5,
        fullDays: 0,
        halfDays: 1,
        leaveDays: 0,
        normalHours: 4.5,
        overtimeHours: 1,
        attendanceAmount: 200,
        lunchPortions: 1,
        dinnerPortions: 2,
        mealAmount: 72,
      },
    },
    beta: {
      confirmed: {
        attendanceCount: 0,
        attendanceDays: 0,
        fullDays: 0,
        halfDays: 0,
        leaveDays: 0,
        normalHours: 0,
        overtimeHours: 0,
        attendanceAmount: 0,
        lunchPortions: 0,
        dinnerPortions: 1,
        mealAmount: 25,
      },
      unconfirmed: {
        attendanceCount: 1,
        attendanceDays: 1,
        fullDays: 1,
        halfDays: 0,
        leaveDays: 0,
        normalHours: 9,
        overtimeHours: 0,
        attendanceAmount: 270,
        lunchPortions: 2,
        dinnerPortions: 0,
        mealAmount: 44,
      },
    },
  }),
});

export const REQUIRED_PERMISSIONS = [
  'erp:account:create',
  'erp:account:delete',
  'erp:account:query',
  'erp:account:transfer:create',
  'erp:account:transfer:query',
  'erp:account:transfer:void',
  'erp:account:update',
  'erp:ai-agent:chat',
  'erp:ai-mcp-log:query',
  'erp:attendance-meal-matrix:query',
  'erp:backup:config',
  'erp:backup:query',
  'erp:backup:refresh-dev',
  'erp:backup:run',
  'erp:daily-labor:query',
  'erp:fund-ledger:query',
  'erp:fund-ledger:update',
  'erp:meal-record:confirm',
  'erp:meal-record:create',
  'erp:meal-record:delete',
  'erp:meal-record:query',
  'erp:meal-record:unconfirm',
  'erp:meal-record:update',
  'erp:payable:query',
  'erp:payable:return',
  'erp:payment:query',
  'erp:payroll:query',
  'erp:project:query',
  'erp:project-cost:query',
  'erp:purchase-catalog:query',
  'erp:purchase-in:query',
  'erp:purchase-in:update-status',
  'erp:purchase-order:create',
  'erp:purchase-order:delete',
  'erp:purchase-order:query',
  'erp:purchase-order:update',
  'erp:purchase-order:update-status',
  'erp:purchase-return:create',
  'erp:purchase-return:delete',
  'erp:purchase-return:query',
  'erp:purchase-return:update',
  'erp:purchase-return:update-status',
  'erp:statistics:query',
  'erp:stock:query',
  'erp:supplier:query',
  'erp:warehouse:query',
  'erp:work-log:confirm',
  'erp:work-log:create',
  'erp:work-log:query',
  'erp:work-log:update',
  'erp:work-log:void',
];

export const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

export function stripSecrets(value, secrets = []) {
  let text = String(value ?? '');
  for (const secret of secrets) {
    if (typeof secret === 'string' && secret.length > 0) {
      text = text.split(secret).join('<redacted>');
    }
  }
  text = text
    .replace(/Bearer\s+[A-Za-z0-9._~+/=-]+/gi, 'Bearer <redacted>')
    .replace(
      /("?(?:password|passwd|pwd|token|accessToken|refreshToken|authorization|cookie|set-cookie|secret|DB_PASSWORD|POSTGRES_PASSWORD)"?\s*[:=]\s*)(["']?)([^"'\s,}]+)\2/gi,
      '$1"<redacted>"',
    )
    .replace(
      /^(\s*(?:Authorization|Proxy-Authorization|Cookie|Set-Cookie)\s*:\s*).*$/gim,
      '$1<redacted>',
    );
  return text;
}

export function sanitizeLog(text, secrets = [], { maxLines = 200 } = {}) {
  const lines = stripSecrets(text, secrets)
    .split(/\r?\n/)
    .map((line) => (line.length > 500 ? `${line.slice(0, 500)}…` : line));
  const tail = lines.length > maxLines ? lines.slice(-maxLines) : lines;
  return `${tail.join('\n').trimEnd()}\n`;
}

export function ensureDir(dir, mode = 0o755) {
  fs.mkdirSync(dir, { recursive: true, mode });
}

export function readJson(filePath) {
  return JSON.parse(fs.readFileSync(filePath, 'utf8'));
}

export function writeJson(filePath, value) {
  ensureDir(path.dirname(filePath));
  fs.writeFileSync(filePath, `${JSON.stringify(value, null, 2)}\n`);
}

export function readEnvFile(filePath) {
  const result = {};
  if (!fs.existsSync(filePath)) {
    return result;
  }
  for (const rawLine of fs.readFileSync(filePath, 'utf8').split(/\r?\n/)) {
    const line = rawLine.trim();
    if (!line || line.startsWith('#')) {
      continue;
    }
    const index = line.indexOf('=');
    if (index <= 0) {
      continue;
    }
    const key = line.slice(0, index).trim();
    let value = line.slice(index + 1).trim();
    if (
      (value.startsWith('"') && value.endsWith('"')) ||
      (value.startsWith("'") && value.endsWith("'"))
    ) {
      value = value.slice(1, -1);
    }
    result[key] = value;
  }
  return result;
}

export function readCredentials() {
  const username =
    process.env.VERIFY_USERNAME ||
    readEnvFile(path.join(APP_DIR, '.env.development'))
      .VITE_APP_DEFAULT_USERNAME ||
    '';
  const password =
    process.env.VERIFY_PASSWORD ||
    readEnvFile(path.join(APP_DIR, '.env.development'))
      .VITE_APP_DEFAULT_PASSWORD ||
    '';
  if (!username || !password) {
    throw new Error(
      'Missing verification credentials. Set VERIFY_USERNAME/VERIFY_PASSWORD or keep VITE_APP_DEFAULT_USERNAME/VITE_APP_DEFAULT_PASSWORD in frontend/apps/web-antd/.env.development.',
    );
  }
  return { password, username };
}

export function validateRunId(runId) {
  if (!/^[a-z0-9][a-z0-9-]{5,56}$/.test(runId)) {
    throw new Error(
      'Invalid run id. Use 6-57 lowercase letters, digits, or hyphens.',
    );
  }
  return runId;
}

export function createRunId() {
  const stamp = new Date()
    .toISOString()
    .replace(/[-:]/g, '')
    .replace(/\.\d{3}Z$/, '')
    .replace('T', '-');
  const suffix = Math.floor(Math.random() * 0xffff)
    .toString(16)
    .padStart(4, '0');
  return `${stamp}-${suffix}`;
}

export function runKey(runId) {
  const prefix = `verify-web-antd-${runId}`;
  return {
    prefix,
    postgres: `${prefix}-pg`,
    postgresVolume: `${prefix}-pgdata`,
    redis: `${prefix}-redis`,
  };
}

export function evidenceDirFor(runId) {
  return path.join(EVIDENCE_ROOT, runId);
}

export function rawDirFor(runId) {
  return path.join(RAW_ROOT, runId);
}

export function manifestPathFor(runId) {
  return path.join(evidenceDirFor(runId), 'run.json');
}

export function dbPasswordPathFor(runId) {
  return path.join(rawDirFor(runId), 'db-password');
}

export function loadRunManifest(runId) {
  validateRunId(runId);
  const manifestPath = manifestPathFor(runId);
  if (!fs.existsSync(manifestPath)) {
    throw new Error(`Run manifest not found: ${manifestPath}`);
  }
  return readJson(manifestPath);
}

export function readDbPassword(runId) {
  const filePath = dbPasswordPathFor(runId);
  if (!fs.existsSync(filePath)) {
    throw new Error(
      `Temporary database password file is missing: ${filePath}. The run cannot reach its isolated database; clean up and launch again.`,
    );
  }
  return fs.readFileSync(filePath, 'utf8').trim();
}

function executableExists(candidate) {
  try {
    fs.accessSync(candidate, fs.constants.X_OK);
    return true;
  } catch {
    return false;
  }
}

function firstExecutable(candidates, fallback) {
  for (const candidate of candidates) {
    if (!candidate) {
      continue;
    }
    if (candidate.includes(path.sep)) {
      if (executableExists(candidate)) {
        return candidate;
      }
      continue;
    }
    for (const directory of (process.env.PATH ?? '').split(path.delimiter)) {
      if (!directory) {
        continue;
      }
      const resolved = path.join(directory, candidate);
      if (executableExists(resolved)) {
        return resolved;
      }
    }
  }
  return fallback;
}

const TOOLS = Object.freeze({
  docker: firstExecutable(
    [process.env.VERIFY_DOCKER_BIN, '/usr/bin/docker', '/usr/local/bin/docker'],
    'docker',
  ),
  java: firstExecutable(
    [
      process.env.VERIFY_JAVA_BIN,
      process.env.JAVA_HOME && path.join(process.env.JAVA_HOME, 'bin', 'java'),
      '/opt/jdk-21/bin/java',
      'java',
    ],
    'java',
  ),
  mvn: firstExecutable(
    [process.env.VERIFY_MVN_BIN, '/opt/maven/bin/mvn', 'mvn'],
    'mvn',
  ),
  node: firstExecutable(
    [process.env.VERIFY_NODE_BIN, process.execPath, 'node'],
    process.execPath,
  ),
});

export function getTools() {
  return TOOLS;
}

export async function getFreePort() {
  const server = net.createServer();
  await new Promise((resolve, reject) => {
    server.once('error', reject);
    server.listen(0, '127.0.0.1', resolve);
  });
  const address = server.address();
  const port = typeof address === 'object' && address ? address.port : 0;
  await new Promise((resolve) => server.close(resolve));
  if (!port) {
    throw new Error('Could not allocate a free local TCP port.');
  }
  return port;
}

export async function waitFor(
  label,
  fn,
  { intervalMs = 1000, timeoutMs = 30000, shouldAbort } = {},
) {
  const deadline = Date.now() + timeoutMs;
  let lastError;
  while (Date.now() < deadline) {
    if (shouldAbort?.()) {
      throw new Error(`${label}: process exited while waiting.`);
    }
    try {
      const value = await fn();
      if (value) {
        return value;
      }
    } catch (error) {
      lastError = error;
    }
    await sleep(intervalMs);
  }
  const detail = lastError ? ` (${lastError.message})` : '';
  throw new Error(`${label} timed out after ${timeoutMs}ms${detail}`);
}

export function tcpReachable(host, port, timeoutMs = 2000) {
  return new Promise((resolve) => {
    const socket = net.createConnection({ host, port });
    const finish = (value) => {
      socket.destroy();
      resolve(value);
    };
    socket.setTimeout(timeoutMs);
    socket.once('connect', () => finish(true));
    socket.once('error', () => finish(false));
    socket.once('timeout', () => finish(false));
  });
}

export function runCommand(
  command,
  args,
  {
    cwd,
    env,
    input,
    inputFile,
    timeoutMs = 120000,
    maxBuffer = 8 * 1024 * 1024,
  } = {},
) {
  return new Promise((resolve, reject) => {
    const child = spawnSync(command, args, {
      cwd,
      encoding: 'utf8',
      env: { ...process.env, ...env },
      input:
        input !== undefined
          ? input
          : inputFile
            ? fs.readFileSync(inputFile)
            : undefined,
      maxBuffer,
      timeout: timeoutMs,
    });
    if (child.error) {
      reject(child.error);
      return;
    }
    resolve({
      code: child.status ?? 1,
      signal: child.signal,
      stderr: child.stderr ?? '',
      stdout: child.stdout ?? '',
    });
  });
}

export function requireCommandSuccess(result, label) {
  if (result.code !== 0) {
    const details = [result.stderr, result.stdout]
      .filter(Boolean)
      .join('\n')
      .trim()
      .slice(0, 2000);
    throw new Error(`${label} failed (exit ${result.code}): ${details}`);
  }
  return result;
}

export function readProcInfo(pid) {
  try {
    const stat = fs.readFileSync(`/proc/${pid}/stat`, 'utf8');
    const close = stat.lastIndexOf(')');
    if (close < 0) {
      return null;
    }
    const fields = stat
      .slice(close + 2)
      .trim()
      .split(/\s+/);
    const state = fields[0];
    const pgrp = Number(fields[2]);
    const startTime = fields[19];
    const cmdline = fs
      .readFileSync(`/proc/${pid}/cmdline`, 'utf8')
      .replace(/\0/g, ' ')
      .trim();
    let environ = '';
    try {
      environ = fs.readFileSync(`/proc/${pid}/environ`, 'utf8');
    } catch {
      environ = '';
    }
    return { cmdline, environ, pgrp, startTime, state };
  } catch {
    return null;
  }
}

export function isPidAlive(pid) {
  const info = readProcInfo(pid);
  return Boolean(info && info.state !== 'Z');
}

export function isProcessGroupAlive(pgid) {
  try {
    process.kill(-pgid, 0);
    return true;
  } catch (error) {
    return error?.code !== 'ESRCH';
  }
}

export function listProcessGroupPids(pgid) {
  const pids = [];
  let entries = [];
  try {
    entries = fs.readdirSync('/proc');
  } catch {
    return pids;
  }
  for (const entry of entries) {
    if (!/^\d+$/.test(entry)) {
      continue;
    }
    const info = readProcInfo(Number(entry));
    if (info && info.pgrp === pgid && info.state !== 'Z') {
      pids.push(Number(entry));
    }
  }
  return pids;
}

export async function fetchJson(url, options = {}) {
  const response = await fetch(url, {
    ...options,
    signal: AbortSignal.timeout(options.timeoutMs ?? 15000),
  });
  const text = await response.text();
  let json;
  try {
    json = JSON.parse(text);
  } catch {
    throw new Error(
      `Expected JSON from ${new URL(url).pathname}, received HTTP ${response.status}.`,
    );
  }
  return { json, response, text };
}

export async function apiLogin(backendUrl, credentials) {
  const { json, response } = await fetchJson(
    `${backendUrl}/admin-api/system/auth/login`,
    {
      body: JSON.stringify({
        password: credentials.password,
        username: credentials.username,
      }),
      headers: { 'content-type': 'application/json' },
      method: 'POST',
    },
  );
  if (!response.ok || json.code !== 0 || !json.data?.accessToken) {
    throw new Error(
      `Real login failed (HTTP ${response.status}, code ${json.code ?? 'unknown'}).`,
    );
  }
  return json.data.accessToken;
}

export async function apiGet(backendUrl, apiPath, token) {
  const { json, response } = await fetchJson(`${backendUrl}${apiPath}`, {
    headers: token ? { Authorization: `Bearer ${token}` } : undefined,
  });
  if (!response.ok || json.code !== 0) {
    throw new Error(
      `API GET ${apiPath} failed (HTTP ${response.status}, code ${json.code ?? 'unknown'}).`,
    );
  }
  return json.data;
}

export async function apiPost(backendUrl, apiPath, token, body) {
  const { json, response } = await fetchJson(`${backendUrl}${apiPath}`, {
    body: body === undefined ? undefined : JSON.stringify(body),
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(body === undefined ? {} : { 'content-type': 'application/json' }),
    },
    method: 'POST',
  });
  if (!response.ok || json.code !== 0) {
    throw new Error(
      `API POST ${apiPath} failed (HTTP ${response.status}, code ${json.code ?? 'unknown'}).`,
    );
  }
  return json.data;
}

export function hasPermission(permissions, expected) {
  if (!Array.isArray(permissions)) {
    return false;
  }
  return (
    permissions.includes(expected) ||
    permissions.includes('*:*:*') ||
    permissions.includes('*')
  );
}

export function latestMigrationFile() {
  const files = fs
    .readdirSync(MIGRATION_DIR)
    .map((file) => {
      const match = /^V(\d+)__.*\.sql$/.exec(file);
      return match ? { number: Number(match[1]), file } : null;
    })
    .filter(Boolean)
    .sort((left, right) => left.number - right.number);
  if (files.length === 0) {
    throw new Error(`No Flyway migrations found in ${MIGRATION_DIR}`);
  }
  return files.at(-1);
}

export function loadChromium() {
  const requireFromFrontend = createRequire(
    path.join(FRONTEND_DIR, 'package.json'),
  );
  const playwright = requireFromFrontend('playwright');
  return playwright.chromium;
}

export function findChromiumExecutable() {
  const explicit = [
    process.env.VERIFY_CHROMIUM_PATH,
    process.env.PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH,
  ].filter(Boolean);

  const browserRoots =
    process.env.PLAYWRIGHT_BROWSERS_PATH &&
    process.env.PLAYWRIGHT_BROWSERS_PATH !== '0'
      ? [process.env.PLAYWRIGHT_BROWSERS_PATH]
      : [path.join(os.homedir(), '.cache', 'ms-playwright'), '/ms-playwright'];
  const fullChromium = [];
  const headlessShell = [];
  for (const browserRoot of browserRoots) {
    if (!fs.existsSync(browserRoot)) {
      continue;
    }
    for (const name of fs.readdirSync(browserRoot)) {
      const match = /^(chromium|chromium_headless_shell)-(\d+)$/.exec(name);
      if (!match) {
        continue;
      }
      const revision = Number(match[2]);
      const relativePaths =
        match[1] === 'chromium'
          ? [
              ['chrome-linux64', 'chrome'],
              ['chrome-linux', 'chrome'],
            ]
          : [['chrome-headless-shell-linux64', 'chrome-headless-shell']];
      for (const relativePath of relativePaths) {
        const target =
          match[1] === 'chromium_headless_shell' ? headlessShell : fullChromium;
        target.push({
          executable: path.join(browserRoot, name, ...relativePath),
          revision,
        });
      }
    }
  }
  headlessShell.sort((left, right) => right.revision - left.revision);
  fullChromium.sort((left, right) => right.revision - left.revision);

  const candidates = [
    ...explicit,
    ...headlessShell.map(({ executable }) => executable),
    loadChromium().executablePath(),
    ...fullChromium.map(({ executable }) => executable),
  ];
  for (const candidate of candidates) {
    if (candidate && executableExists(candidate)) {
      return candidate;
    }
  }
  throw new Error(
    'No Chromium executable found. Install a Playwright Chromium build or set VERIFY_CHROMIUM_PATH to a working Chromium/Chrome binary.',
  );
}

export async function launchBrowser() {
  const chromium = loadChromium();
  return chromium.launch({
    args: ['--no-sandbox', '--disable-dev-shm-usage'],
    executablePath: findChromiumExecutable(),
    headless: true,
  });
}

export async function newBrowserContext(browser) {
  return browser.newContext({
    locale: 'zh-CN',
    timezoneId: 'Asia/Shanghai',
    viewport: { height: 900, width: 1440 },
  });
}

export async function loginViaUi(page, frontendUrl, credentials) {
  await page.goto(`${frontendUrl}/auth/login`, {
    waitUntil: 'domcontentloaded',
  });
  const usernameInput = page.locator('input[placeholder="请输入用户名"]');
  const passwordInput = page.locator('input[placeholder="请输入密码"]');
  const loginButton = page.locator('button[aria-label="login"]');
  await usernameInput.waitFor({ state: 'visible', timeout: 30000 });
  await passwordInput.waitFor({ state: 'visible', timeout: 30000 });
  await loginButton.waitFor({ state: 'visible', timeout: 30000 });
  await usernameInput.fill(credentials.username);
  await passwordInput.fill(credentials.password);
  await loginButton.click();
  await page.waitForURL((url) => !url.pathname.startsWith('/auth/login'), {
    timeout: 30000,
  });
  await page.waitForLoadState('domcontentloaded');
}

export async function captureScreenshot(page, evidenceDir, relativePath) {
  const target = path.join(evidenceDir, relativePath);
  ensureDir(path.dirname(target));
  await page.screenshot({
    animations: 'disabled',
    path: target,
    fullPage: false,
  });
  return target;
}

export function writeEvidenceJson(evidenceDir, fileName, value) {
  const target = path.join(evidenceDir, fileName);
  writeJson(target, value);
  return target;
}

export function fileExistsNonEmpty(filePath) {
  try {
    return fs.statSync(filePath).size > 0;
  } catch {
    return false;
  }
}

export function runSynchronousProbe(command, args, options) {
  return spawnSync(command, args, {
    encoding: 'utf8',
    ...options,
  });
}
