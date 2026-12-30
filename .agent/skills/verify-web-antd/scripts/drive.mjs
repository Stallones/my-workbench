import {
  FIXTURE,
  apiGet,
  apiLogin,
  captureScreenshot,
  launchBrowser,
  loginViaUi,
  newBrowserContext,
  stripSecrets,
  waitFor,
  writeEvidenceJson,
} from './lib.mjs';

const SUPPORTED_FEATURES = [
  'erp-home',
  'attendance-meal-matrix',
  'meal-record',
  'daily-record',
  'work-log-detail',
];

const ROUTES = {
  'attendance-meal-matrix': '/erp/labor/attendance-meal-matrix',
  'daily-record': '/erp/labor/daily-record',
  'erp-home': '/erp/home',
  'meal-record': '/erp/labor/meal-record',
  'payable-hub': '/erp/finance/payable-hub',
  'work-log-detail': '/erp/labor/work-log-detail',
};

const FIXTURE_MEAL_RECORD_ID = 9003003;
const FIXTURE_MEAL_RECORD_NO = 'WGVERIFY-CF-20261110-L';
const FIXTURE_WORK_LOG_ID = 9001002;
const FIXTURE_WORK_LOG_NO = 'WGVERIFY-WL-20261110';
const MEAL_ACTIVE_TAB = '.meal-record-page .ant-tabs-tabpane-active';
const PAYABLE_ACTIVE_TAB = '.finance-hub .ant-tabs-tabpane-active';

const KNOWN_PRODUCT_ISSUES = [];

function escapeRegExp(value) {
  return String(value).replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

function exactMatcher(value) {
  return new RegExp(`^\\s*${escapeRegExp(value)}\\s*$`);
}

function compactText(value) {
  return String(value ?? '')
    .replace(/\s+/g, ' ')
    .trim();
}

function shorten(value, maxLength = 400) {
  const text = typeof value === 'string' ? value : JSON.stringify(value);
  return text.length > maxLength ? `${text.slice(0, maxLength)}…` : text;
}

function parseDbJson(value, label) {
  try {
    return JSON.parse(value);
  } catch {
    throw new Error(
      `${label}: expected a JSON aggregate from dbQuery, received ${shorten(value)}`,
    );
  }
}

function dateStringFromApi(value) {
  if (Array.isArray(value) && value.length >= 3) {
    const [year, month, day] = value.map(Number);
    return `${year}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`;
  }
  if (typeof value === 'number' && Number.isFinite(value)) {
    const parts = new Intl.DateTimeFormat('en-CA', {
      day: '2-digit',
      month: '2-digit',
      timeZone: 'Asia/Shanghai',
      year: 'numeric',
    }).formatToParts(new Date(value));
    const byType = Object.fromEntries(
      parts.map((part) => [part.type, part.value]),
    );
    return `${byType.year}-${byType.month}-${byType.day}`;
  }
  if (typeof value === 'string') {
    const matched = value.match(/^(\d{4}-\d{2}-\d{2})/);
    if (matched) {
      return matched[1];
    }
  }
  throw new Error(
    `Cannot convert API date value ${shorten(value)} to YYYY-MM-DD.`,
  );
}

function mealSettlementQuery(settlementId) {
  return [
    'SELECT COALESCE(json_agg(json_build_object(',
    "  'id', id,",
    "  'no', no,",
    "  'projectId', project_id,",
    "  'recordCount', record_count,",
    "  'mealCount', meal_count,",
    "  'lunchCount', lunch_count,",
    "  'dinnerCount', dinner_count,",
    "  'totalAmount', total_amount,",
    "  'paidAmount', paid_amount,",
    "  'status', status,",
    "  'deleted', deleted",
    ") ORDER BY id), '[]'::json)",
    'FROM erp_meal_settlement',
    `WHERE id = ${Number(settlementId)}`,
  ].join('\n');
}

function projectCostQuery(sourceType, sourceId) {
  return [
    'SELECT COALESCE(json_agg(json_build_object(',
    "  'id', id,",
    "  'projectId', project_id,",
    "  'sourceType', source_type,",
    "  'sourceId', source_id,",
    "  'amount', amount,",
    "  'direction', direction,",
    "  'reversalOf', reversal_of,",
    "  'deleted', deleted",
    ") ORDER BY id), '[]'::json)",
    'FROM erp_project_cost',
    `WHERE source_type = '${sourceType}' AND source_id = ${Number(sourceId)}`,
  ].join('\n');
}

const PROJECT_PAYROLL_QUERY = [
  'SELECT COALESCE(json_agg(json_build_object(',
  "  'id', id,",
  "  'periodYm', period_ym,",
  "  'scopeType', scope_type,",
  "  'scopeId', scope_id,",
  "  'status', status,",
  "  'totalGrossAmount', total_gross_amount",
  ") ORDER BY id), '[]'::json)",
  'FROM erp_payroll',
  "WHERE period_ym = '2026-11' AND scope_type = 'PROJECT' AND scope_id = 900001 AND deleted = 0",
].join('\n');

function workLogItemPayrollQuery(logId) {
  return [
    'SELECT COALESCE(json_agg(json_build_object(',
    "  'id', id,",
    "  'payrollId', payroll_id",
    ") ORDER BY id), '[]'::json)",
    'FROM erp_work_log_item',
    `WHERE log_id = ${Number(logId)} AND deleted = 0`,
  ].join('\n');
}

class FeatureChecker {
  constructor(feature) {
    this.feature = feature;
    this.checks = [];
    this.screenshots = [];
    this.apiReadbacks = {};
    this.dbChecks = {};
  }

  assert(condition, check, actual) {
    if (!condition) {
      this.checks.push({ actual: shorten(actual), check, ok: false });
      throw new Error(`[${this.feature}] ${check} failed: ${shorten(actual)}`);
    }
    this.checks.push({ actual: shorten(actual), check, ok: true });
  }

  equal(actual, expected, check) {
    const ok = JSON.stringify(actual) === JSON.stringify(expected);
    this.assert(
      ok,
      check,
      `actual=${shorten(actual)} expected=${shorten(expected)}`,
    );
  }

  includes(haystack, needle, check) {
    const text = String(haystack ?? '');
    this.assert(
      text.includes(needle),
      check,
      `missing ${shorten(needle)} in ${shorten(text)}`,
    );
  }

  recordApi(key, value) {
    this.apiReadbacks[key] = value;
  }

  recordDb(key, value) {
    this.dbChecks[key] = value;
  }

  summary() {
    return {
      apiReadbacks: this.apiReadbacks,
      checks: this.checks,
      dbChecks: this.dbChecks,
      feature: this.feature,
      ok: true,
      screenshots: this.screenshots,
    };
  }
}

async function snap(page, evidenceDir, relativePath, checker) {
  await captureScreenshot(page, evidenceDir, relativePath);
  checker.screenshots.push(relativePath);
}

async function collapseAiDock(page) {
  await ensureAiDockState(page, false);
}

async function ensureAiDockState(page, shouldBeOpen) {
  const dock = page.locator('[data-layout-region="ai-assistant-dock"]').first();
  if (shouldBeOpen) {
    if ((await dock.count()) > 0 && (await dock.isVisible().catch(() => false))) {
      return;
    }
    const expand = page
      .locator('button[aria-label="展开 ERP AI 对话助手"]:visible')
      .first();
    await expand.waitFor({ state: 'visible', timeout: 10000 });
    await expand.click({ timeout: 5000 });
    await dock.waitFor({ state: 'visible', timeout: 10000 });
    await page.waitForTimeout(250);
    return;
  }
  const collapse = page.locator('button[aria-label="收起"]:visible').first();
  await collapse.waitFor({ state: 'visible', timeout: 3000 }).catch(() => {});
  if ((await collapse.count()) > 0) {
    await collapse.click({ timeout: 5000 }).catch(() => {});
    await page.waitForTimeout(350);
  }
}

async function navigateViaSidebar(page, route, { keepAiDock = false } = {}) {
  const sidebar = page
    .locator('[data-layout-region="sidebar"]:visible')
    .first();
  await sidebar.waitFor({ state: 'visible', timeout: 15000 });
  const link = sidebar.locator(`a[href="${route}"]:visible`).first();
  if ((await link.count()) === 0) {
    if (route === ROUTES['erp-home']) {
      const erp = sidebar
        .locator('.vben-sub-menu-content__title:visible')
        .filter({ hasText: /^\s*ERP\s*系统\s*$/ })
        .first();
      if ((await erp.count()) > 0) {
        await erp.click();
      }
    } else {
      const labor = sidebar
        .locator('.vben-sub-menu-content__title:visible')
        .filter({ hasText: /^\s*劳务管理\s*$/ })
        .first();
      if ((await labor.count()) > 0) {
        await labor.click();
      } else {
        const erp = sidebar
          .locator('.vben-sub-menu-content__title:visible')
          .filter({ hasText: /^\s*ERP\s*系统\s*$/ })
          .first();
        if ((await erp.count()) > 0) {
          await erp.click();
        }
        await labor.waitFor({ state: 'visible', timeout: 10000 });
        await labor.click();
      }
    }
  }
  await link.waitFor({ state: 'visible', timeout: 10000 });
  await link.click();
  await page.waitForURL((url) => url.pathname === route, { timeout: 15000 });
  await page.waitForLoadState('domcontentloaded');
  if (!keepAiDock) {
    await collapseAiDock(page);
  }
}

async function expectToast(page, expected, checker, checkName) {
  const notice = page
    .locator('.ant-message-notice')
    .filter({ hasText: expected })
    .first();
  await notice.waitFor({ state: 'visible', timeout: 10000 });
  const text = compactText(await notice.innerText());
  checker.includes(text, expected, checkName);
  return text;
}

async function confirmPopconfirm(page, expectedTitle, checker, checkName) {
  const popover = page
    .locator('.ant-popconfirm:not(.ant-popover-hidden)')
    .filter({ hasText: expectedTitle })
    .last();
  await popover.waitFor({ state: 'visible', timeout: 10000 });
  checker.includes(
    compactText(await popover.innerText()),
    expectedTitle,
    checkName,
  );
  const okButton = popover
    .locator('.ant-popconfirm-buttons button.ant-btn-primary')
    .first();
  if ((await okButton.count()) > 0) {
    await okButton.click();
  } else {
    await popover.locator('.ant-popconfirm-buttons button').last().click();
  }
  await popover.waitFor({ state: 'hidden', timeout: 10000 }).catch(() => {});
}

async function clickSegmented(scope, label) {
  const item = scope
    .locator('.ant-segmented-item')
    .filter({ hasText: exactMatcher(label) })
    .first();
  await item.waitFor({ state: 'visible', timeout: 10000 });
  await item.click();
}

async function clickAntTab(scope, label) {
  const tab = scope
    .locator('.ant-tabs-tab')
    .filter({ hasText: exactMatcher(label) })
    .first();
  await tab.waitFor({ state: 'visible', timeout: 10000 });
  await tab.click();
  const page = scope.page();
  await waitFor(
    `tab ${label} active`,
    async () => {
      const activeTab = scope.locator('.ant-tabs-tab-active').first();
      const text = compactText(await activeTab.innerText());
      return exactMatcher(label).test(text);
    },
    { timeoutMs: 10000 },
  );
  await page.waitForTimeout(100);
}

async function selectAntOption(selectLocator, optionLabel) {
  await selectLocator.click();
  const page = selectLocator.page();
  const dropdown = page.locator('.ant-select-dropdown:visible').last();
  await dropdown.waitFor({ state: 'visible', timeout: 5000 });
  const option = dropdown
    .locator('.ant-select-item-option')
    .filter({ hasText: exactMatcher(optionLabel) })
    .first();
  await option.waitFor({ state: 'visible', timeout: 5000 });
  await option.click();
  await dropdown.waitFor({ state: 'hidden', timeout: 5000 }).catch(() => {});
}

async function readDescriptions(scope) {
  return scope.locator('.ant-descriptions-item-label').evaluateAll((labels) => {
    const output = {};
    for (const labelElement of labels) {
      const label = (labelElement.textContent ?? '')
        .replace(/\s+/g, ' ')
        .trim();
      if (!label) {
        continue;
      }
      const sibling = labelElement.nextElementSibling;
      const contentElement =
        sibling && sibling.classList.contains('ant-descriptions-item-content')
          ? sibling
          : labelElement.parentElement?.querySelector(
              '.ant-descriptions-item-content',
            );
      const content = (contentElement?.textContent ?? '')
        .replace(/\s+/g, ' ')
        .trim();
      output[label] = content;
    }
    return output;
  });
}

function vxeMainRows(page, root) {
  return page.locator(`${root} .vxe-table--main-wrapper .vxe-body--row`);
}

function vxeFixedRightRows(page, root) {
  return page.locator(`${root} .vxe-table--fixed-right-wrapper .vxe-body--row`);
}

async function waitForVxeRow(page, root, rowText, timeout = 15000) {
  const deadline = Date.now() + timeout;
  let seen = [];
  while (Date.now() < deadline) {
    const rows = vxeMainRows(page, root);
    const count = await rows.count();
    seen = [];
    for (let index = 0; index < count; index += 1) {
      const text = compactText(await rows.nth(index).innerText());
      seen.push(text);
      if (text.includes(rowText)) {
        return { index, text };
      }
    }
    await page.waitForTimeout(150);
  }
  throw new Error(
    `VXE row containing "${rowText}" not found within ${timeout}ms; rows=${shorten(seen, 500)}`,
  );
}

async function waitForVxeRowText(
  page,
  root,
  rowText,
  expectedSubstrings,
  timeout = 15000,
) {
  const deadline = Date.now() + timeout;
  let lastText = '';
  while (Date.now() < deadline) {
    const rows = vxeMainRows(page, root);
    const count = await rows.count();
    for (let index = 0; index < count; index += 1) {
      const text = compactText(await rows.nth(index).innerText());
      if (text.includes(rowText)) {
        lastText = text;
        if (expectedSubstrings.every((item) => text.includes(item))) {
          return text;
        }
      }
    }
    await page.waitForTimeout(150);
  }
  throw new Error(
    `VXE row "${rowText}" did not contain ${JSON.stringify(
      expectedSubstrings,
    )}; last=${shorten(lastText, 500)}`,
  );
}

async function waitForVxeRowAbsent(page, root, rowText, timeout = 15000) {
  await waitFor(
    `row ${rowText} to leave list`,
    async () => {
      const texts = await vxeMainRows(page, root).allInnerTexts();
      return !texts.some((text) => compactText(text).includes(rowText));
    },
    { intervalMs: 200, timeoutMs: timeout },
  );
}

async function clickVxeAction(page, root, rowText, actionLabel) {
  const { index } = await waitForVxeRow(page, root, rowText);
  const fixedRows = vxeFixedRightRows(page, root);
  await fixedRows.nth(index).waitFor({ state: 'visible', timeout: 10000 });
  const button = fixedRows
    .nth(index)
    .locator('button, a')
    .filter({ hasText: exactMatcher(actionLabel) })
    .first();
  await button.waitFor({ state: 'visible', timeout: 5000 });
  await button.click();
}

async function clickVxeRow(page, root, rowText) {
  const { index } = await waitForVxeRow(page, root, rowText);
  const row = vxeMainRows(page, root).nth(index);
  const cell = row.locator('td').filter({ hasText: rowText }).first();
  if ((await cell.count()) > 0) {
    await cell.click();
  } else {
    await row.locator('td').first().click();
  }
}

async function readMatrixCards(page) {
  return page.locator('.amm-summary-card').evaluateAll((cards) =>
    cards.map((card) => {
      const norm = (element) =>
        (element?.innerText ?? '').replace(/\s+/g, ' ').trim();
      return {
        confirmed: norm(
          card.querySelector(
            '.amm-summary-card__states [data-state="confirmed"]',
          ),
        ),
        filtered: Boolean(card.querySelector('.amm-summary-card__filter')),
        label: norm(card.querySelector('.amm-summary-card__label')),
        metric: card.dataset.metric ?? '',
        note: norm(card.querySelector('.amm-summary-card__note')),
        total: norm(card.querySelector('.amm-summary-card__value')),
        unconfirmed: norm(
          card.querySelector(
            '.amm-summary-card__states [data-state="unconfirmed"]',
          ),
        ),
      };
    }),
  );
}

async function clickMatrixCell(page, ariaLabelPrefix) {
  const probe = await page.evaluate((prefix) => {
    const button = [
      ...document.querySelectorAll('button.amm-cell-button'),
    ].find(
      (candidate) =>
        candidate.getAttribute('aria-label')?.startsWith(prefix) ?? false,
    );
    if (!button) {
      return { found: false };
    }
    const scroller = document.querySelector('.amm-matrix-viewport');
    const thead = scroller?.querySelector('thead');
    if (!scroller || !thead) {
      return { error: 'matrix viewport or sticky header missing', found: true };
    }
    const bandTop = thead.getBoundingClientRect().bottom;
    const bandBottom = scroller.getBoundingClientRect().bottom;
    const targetY = bandTop + (bandBottom - bandTop) / 2;
    for (let attempt = 0; attempt < 6; attempt += 1) {
      const rect = button.getBoundingClientRect();
      const centerY = rect.top + rect.height / 2;
      const delta = centerY - targetY;
      if (Math.abs(delta) > 2) {
        scroller.scrollTop += delta;
      }
      const next = button.getBoundingClientRect();
      const x = next.left + next.width / 2;
      const y = next.top + next.height / 2;
      const hit = document.elementFromPoint(x, y);
      if (hit && (hit === button || button.contains(hit))) {
        return {
          bandBottom,
          bandTop,
          found: true,
          hit: true,
          rectBottom: next.bottom,
          rectTop: next.top,
          scrollTop: scroller.scrollTop,
          x,
          y,
        };
      }
    }
    const rect = button.getBoundingClientRect();
    return {
      bandBottom,
      bandTop,
      found: true,
      hit: false,
      scrollTop: scroller.scrollTop,
      x: rect.left + rect.width / 2,
      y: rect.top + rect.height / 2,
    };
  }, ariaLabelPrefix);
  if (!probe.found) {
    throw new Error(
      `Matrix cell starting with "${ariaLabelPrefix}" not found.`,
    );
  }
  if (!probe.hit) {
    throw new Error(
      `Matrix cell starting with "${ariaLabelPrefix}" is obscured after scrolling (scrollTop=${probe.scrollTop}, band=${probe.bandTop}-${probe.bandBottom}).`,
    );
  }
  await page.mouse.move(probe.x, probe.y);
  await page.mouse.click(probe.x, probe.y);
  return probe;
}

async function driveAttendanceMealMatrix(env) {
  const { checker, evidenceDir, page, token, backendUrl } = env;
  await navigateViaSidebar(page, ROUTES['attendance-meal-matrix']);
  await page.locator('.amm-page').waitFor({ state: 'visible', timeout: 15000 });
  checker.equal(
    new URL(page.url()).pathname,
    ROUTES['attendance-meal-matrix'],
    'reached attendance matrix via sidebar',
  );
  await waitFor(
    'matrix summary cards loaded',
    async () => (await page.locator('.amm-summary-card').count()) === 5,
    { timeoutMs: 15000 },
  );
  const title = compactText(
    await page.locator('h1.amm-page-title').innerText(),
  );
  checker.equal(title, '考勤就餐汇总', 'matrix page title');

  const meta = compactText(await page.locator('.amm-meta').innerText());
  for (const expected of [
    '项目：验收项目 2026年11月',
    '项目周期：2026-11-01 ~ 2026-11-30',
    '记录范围：2026-11-01 ~ 2026-11-30',
    '全月 30 天 · 4 人',
  ]) {
    checker.includes(meta, expected, `matrix meta shows ${expected}`);
  }

  const workerNames = (
    await page.locator('tbody .amm-name-cell').allInnerTexts()
  )
    .map(compactText)
    .sort();
  checker.equal(
    workerNames,
    ['验收丙', '验收戊', '验收乙', '验收甲'].sort(),
    'matrix workers are 验收甲/乙/丙/戊',
  );

  const expectedCards = [
    {
      confirmed: '已确认 1',
      label: '出勤人次',
      metric: 'attendance',
      note: '全天 2 · 半天 1 · 请假 1 不计',
      total: '3 人次',
      unconfirmed: '待确认 2',
    },
    {
      confirmed: '已确认 9.00',
      label: '正常工时',
      metric: 'normalHours',
      note: '',
      total: '22.50 小时',
      unconfirmed: '待确认 13.50',
    },
    {
      confirmed: '已确认 0.00',
      label: '加班工时',
      metric: 'overtimeHours',
      note: '',
      total: '1.00 小时',
      unconfirmed: '待确认 1.00',
    },
    {
      confirmed: '已确认 1',
      label: '中餐人次',
      metric: 'lunch',
      note: '',
      total: '4 人次',
      unconfirmed: '待确认 3',
    },
    {
      confirmed: '已确认 2',
      label: '晚餐人次',
      metric: 'dinner',
      note: '',
      total: '4 人次',
      unconfirmed: '待确认 2',
    },
  ];
  const cards = await readMatrixCards(page);
  checker.equal(
    cards.map((card) => ({
      confirmed: card.confirmed,
      label: card.label,
      metric: card.metric,
      note: card.note,
      total: card.total,
      unconfirmed: card.unconfirmed,
    })),
    expectedCards,
    'matrix shows only attendance, hours, overtime and meal summary cards',
  );
  const pageText = compactText(await page.locator('.amm-page').innerText());
  for (const forbidden of ['¥', '￥', '金额', '单价', '确认态', '非确认态']) {
    checker.assert(
      !pageText.includes(forbidden),
      `matrix page excludes ${forbidden}`,
      pageText,
    );
  }

  const expectedCellLabels = [
    '验收甲 2026-11-02 周一，全天，已确认，正常 9.00 小时，加班 0.00 小时；中餐 1 人次，已确认；晚餐 2 人次，待确认，查看详情',
    '验收乙 2026-11-10 周二，全天，待确认，正常 9.00 小时，加班 0.00 小时；中餐 2 人次，待确认，查看详情',
    '验收乙 2026-11-11 周三，晚餐 1 人次，已确认，查看详情',
    '验收甲 2026-11-10 周二，半天，待确认，正常 4.50 小时，加班 1.00 小时；中餐 1 人次，待确认，查看详情',
    '验收甲 2026-11-11 周三，请假，已确认，正常 0.00 小时，加班 0.00 小时；晚餐 1 人次，已确认，查看详情',
  ].sort();
  const cellLabels = (
    await page
      .locator('.amm-cell-button')
      .evaluateAll((buttons) =>
        buttons.map((button) => button.getAttribute('aria-label')),
      )
  ).sort();
  checker.equal(
    cellLabels,
    expectedCellLabels,
    'matrix aria labels for the five recorded cells',
  );
  const cellMarks = await page
    .locator('.amm-cell-button')
    .evaluateAll((buttons) =>
      buttons
        .map((button) => ({
          label: button.getAttribute('aria-label') ?? '',
          text: (button.innerText ?? '').replace(/\s+/g, ''),
        }))
        .sort((left, right) => left.label.localeCompare(right.label)),
    );
  checker.equal(
    cellMarks.map((cell) => cell.text).sort(),
    ['班中晚', '班加中', '假晚', '班中', '晚'].sort(),
    'matrix cell text contains only 班/加/假/中/晚 marks',
  );

  const stateProbe = await page
    .locator('.amm-cell-button')
    .evaluateAll((buttons) => {
      const button = buttons.find((candidate) =>
        candidate.getAttribute('aria-label')?.startsWith('验收甲 2026-11-02'),
      );
      if (!button) {
        return null;
      }
      return [...button.querySelectorAll('.amm-cell-half')].map((half) => ({
        backgroundColor: getComputedStyle(half).backgroundColor,
        state: half.getAttribute('data-state') ?? '',
        text: (half.textContent ?? '').trim(),
        tone: half.getAttribute('data-tone') ?? '',
      }));
    });
  checker.equal(
    stateProbe?.map((part) => [part.text, part.state, part.tone]),
    [
      ['班', 'confirmed', 'attendance'],
      ['中', 'confirmed', 'meal'],
      ['晚', 'unconfirmed', 'unconfirmed'],
    ],
    'mixed cell sub-blocks use confirmation and type tones',
  );
  checker.assert(
    Boolean(
      stateProbe &&
      stateProbe[0].backgroundColor !== stateProbe[2].backgroundColor,
    ),
    'confirmed and pending sub-blocks have different background colors',
    stateProbe,
  );
  checker.assert(
    Boolean(
      stateProbe &&
      stateProbe[0].backgroundColor !== stateProbe[1].backgroundColor,
    ),
    'confirmed attendance and meal sub-blocks use different colors',
    stateProbe,
  );
  const legendColors = await page
    .locator('.amm-legend-swatch[data-tone]')
    .evaluateAll((swatches) =>
      Object.fromEntries(
        swatches.map((swatch) => [
          swatch.getAttribute('data-tone') ?? '',
          getComputedStyle(swatch).backgroundColor,
        ]),
      ),
    );
  checker.equal(
    new Set(Object.values(legendColors)).size,
    4,
    'legend exposes distinct attendance, overtime, meal and pending colors',
  );
  checker.assert(
    Boolean(
      stateProbe &&
      stateProbe[0].backgroundColor === legendColors.attendance &&
      stateProbe[1].backgroundColor === legendColors.meal &&
      stateProbe[2].backgroundColor === legendColors.unconfirmed,
    ),
    'cell tones match the attendance, meal and pending legend colors',
    { legendColors, stateProbe },
  );
  const overtimeProbe = await page.evaluate(() => {
    const button = [...document.querySelectorAll('.amm-cell-button')].find(
      (item) =>
        item.getAttribute('aria-label')?.startsWith('验收甲 2026-11-10') ?? false,
    );
    const half = button?.querySelector('.amm-cell-half--overtime');
    return half
      ? {
          backgroundColor: getComputedStyle(half).backgroundColor,
          tone: half.getAttribute('data-tone') ?? '',
        }
      : null;
  });
  checker.equal(
    overtimeProbe?.tone,
    'unconfirmed',
    'pending overtime sub-block uses the pending tone',
  );
  checker.assert(
    Boolean(
      overtimeProbe &&
      overtimeProbe.backgroundColor === legendColors.unconfirmed,
    ),
    'pending overtime uses the gray pending color',
    { legendColors, overtimeProbe },
  );

  await snap(
    page,
    evidenceDir,
    'screenshots/attendance-meal-matrix.png',
    checker,
  );

  const probe = await clickMatrixCell(page, '验收甲 2026-11-02');
  checker.assert(
    probe.hit,
    'matrix cell 验收甲 2026-11-02 is visible below the sticky header',
    probe,
  );
  const dialog = page
    .locator('div[role="dialog"]')
    .filter({ has: page.locator('.amm-detail-card') })
    .first();
  await dialog.waitFor({ state: 'visible', timeout: 5000 });
  checker.equal(
    await dialog.getAttribute('aria-label'),
    '验收甲 2026-11-02 出勤餐次详情',
    'matrix cell dialog aria-label',
  );
  const dialogText = compactText(await dialog.innerText());
  for (const expected of [
    '验收甲',
    '2026-11-02 · 周一',
    '出勤',
    '中餐',
    '晚餐',
    '全天',
    '正常工时 9.00 小时',
    '加班工时 0.00 小时',
    '中餐',
    '1 人次',
    '晚餐',
    '2 人次',
    '已确认全勤',
    '晚餐草稿',
    '点击外部或按 Esc 收起',
  ]) {
    checker.includes(
      dialogText,
      expected,
      `matrix cell detail shows ${expected}`,
    );
  }
  for (const forbidden of ['¥', '￥', '金额', '单价', '混合态']) {
    checker.assert(
      !dialogText.includes(forbidden),
      `matrix cell detail excludes ${forbidden}`,
      dialogText,
    );
  }
  await snap(
    page,
    evidenceDir,
    'screenshots/attendance-meal-matrix-detail.png',
    checker,
  );
  await page.keyboard.press('Escape');
  await dialog.waitFor({ state: 'hidden', timeout: 5000 });

  const search = page.locator('input[aria-label="搜索工人姓名"]');
  await search.fill('验收乙');
  await waitFor(
    'search narrows matrix to 验收乙',
    async () => (await page.locator('tbody tr').count()) === 1,
    { timeoutMs: 5000 },
  );
  checker.includes(
    compactText(await page.locator('.amm-matrix-count').innerText()),
    '1 / 4 人',
    'matrix search count 1 of 4',
  );
  await search.fill('不存在的工人');
  const empty = page.locator('.amm-matrix-empty');
  await empty.waitFor({ state: 'visible', timeout: 5000 });
  checker.includes(
    compactText(await empty.innerText()),
    '未找到匹配“不存在的工人”的工人',
    'matrix search empty state',
  );
  await search.fill('');
  await waitFor(
    'matrix search cleared restores 4 rows',
    async () => (await page.locator('tbody tr').count()) === 4,
    { timeoutMs: 5000 },
  );

  const rangeGroup = page
    .locator('.amm-control-group')
    .filter({
      has: page.locator('.amm-control-label', { hasText: /^\s*范围\s*$/ }),
    })
    .first();
  const controlLabels = await page
    .locator('.amm-control-label')
    .allInnerTexts()
    .then((labels) => labels.map(compactText));
  checker.assert(
    !controlLabels.includes('状态'),
    'matrix has no status filter',
    controlLabels,
  );
  await clickSegmented(rangeGroup, '出勤');
  await waitFor(
    'filtered matrix shows 3 attendance cards',
    async () => (await page.locator('.amm-summary-card').count()) === 3,
    { timeoutMs: 5000 },
  );
  const filteredCards = await readMatrixCards(page);
  checker.equal(
    filteredCards.map((card) => card.label),
    ['出勤人次', '正常工时', '加班工时'],
    'attendance focus hides meal cards',
  );
  checker.assert(
    filteredCards.every((card) => card.filtered),
    'filtered summary cards show 当前筛选 badge',
    filteredCards.map((card) => card.filtered),
  );
  checker.equal(
    filteredCards[0].total,
    '3 人次',
    'attendance focus totals 3 人次',
  );
  checker.equal(
    filteredCards[0].confirmed,
    '已确认 1',
    'attendance focus keeps the confirmed split',
  );
  checker.equal(
    await page.locator('.amm-cell-button').count(),
    4,
    'attendance focus shows 4 recorded cells',
  );
  const filteredOut = await page
    .locator('.amm-cell-empty[title="当前筛选无记录"]')
    .count();
  checker.equal(
    filteredOut,
    0,
    'range focus leaves out-of-focus cells blank without filter-hidden titles',
  );
  const filteredPageText = compactText(
    await page.locator('.amm-page').innerText(),
  );
  checker.assert(
    !filteredPageText.includes('筛选外'),
    'filtered-out cells contain no visible status or placeholder text',
    filteredPageText,
  );
  await clickSegmented(rangeGroup, '全部');
  await waitFor(
    'matrix filters reset',
    async () =>
      (await page.locator('.amm-summary-card').count()) === 5 &&
      (await page.locator('.amm-cell-button').count()) === 5 &&
      (await page.locator('.amm-summary-card__filter').count()) === 0,
    { timeoutMs: 5000 },
  );

  const projectSelect = page.locator('.amm-project-select');
  await selectAntOption(projectSelect, FIXTURE.emptyProject.name);
  await page
    .getByText('该项目暂无考勤或就餐记录')
    .waitFor({ state: 'visible', timeout: 10000 });
  checker.assert(
    true,
    'empty project shows empty state 该项目暂无考勤或就餐记录',
    FIXTURE.emptyProject.name,
  );
  await selectAntOption(projectSelect, FIXTURE.project.name);
  await waitFor(
    'matrix restored for default project',
    async () => (await page.locator('.amm-summary-card').count()) === 5,
    { timeoutMs: 10000 },
  );

  const monthInput = page.locator('.amm-month-picker input').first();
  await waitFor(
    'month picker shows 2026-11',
    async () => (await monthInput.inputValue()) === '2026-11',
    { timeoutMs: 5000 },
  );
  checker.equal(
    await monthInput.inputValue(),
    '2026-11',
    'month picker shows 2026-11',
  );
  checker.assert(
    await page.locator('button[aria-label="上一月"]').isDisabled(),
    '上一月 disabled at fixture month bounds',
    'disabled',
  );
  checker.assert(
    await page.locator('button[aria-label="下一月"]').isDisabled(),
    '下一月 disabled at fixture month bounds',
    'disabled',
  );

  await selectAntOption(projectSelect, FIXTURE.fullMonthProject.name);
  await waitFor(
    '31-day project renders a full month',
    async () =>
      (await page.locator('.amm-day-head').count()) === 31 &&
      compactText(await page.locator('.amm-meta').innerText()).includes(
        '全月 31 天 · 4 人',
      ),
    { timeoutMs: 10000 },
  );
  const fullMonthLayout = await page
    .locator('.amm-matrix-viewport')
    .evaluate((viewport) => {
      const headers = [...viewport.querySelectorAll('.amm-day-head')];
      const dayWidths = headers.map(
        (header) => header.getBoundingClientRect().width,
      );
      return {
        axisRows: new Set(
          headers.map((header) =>
            Math.round(header.getBoundingClientRect().top),
          ),
        ).size,
        clientWidth: viewport.clientWidth,
        dayCount: headers.length,
        lastDayRight: headers.at(-1)?.getBoundingClientRect().right ?? 0,
        minDayWidth: Math.min(...dayWidths),
        scrollWidth: viewport.scrollWidth,
        viewportRight: viewport.getBoundingClientRect().right,
      };
    });
  checker.recordApi('matrixFullMonthLayout', fullMonthLayout);
  checker.equal(fullMonthLayout.dayCount, 31, 'full-month matrix has 31 days');
  checker.equal(fullMonthLayout.axisRows, 1, '31 day headers stay on one row');
  checker.assert(
    fullMonthLayout.scrollWidth <= fullMonthLayout.clientWidth + 1,
    '31-day matrix has no horizontal scroll',
    fullMonthLayout,
  );
  checker.assert(
    fullMonthLayout.lastDayRight <= fullMonthLayout.viewportRight + 1,
    '31st day column fits inside the matrix viewport',
    fullMonthLayout,
  );
  checker.assert(
    fullMonthLayout.minDayWidth >= 22,
    '31 day columns keep enough width for 班/加/中/晚',
    fullMonthLayout,
  );
  await snap(
    page,
    evidenceDir,
    'screenshots/attendance-meal-matrix-full-month.png',
    checker,
  );
  await selectAntOption(projectSelect, FIXTURE.project.name);
  await waitFor(
    'default 30-day project restored after full-month layout proof',
    async () => (await page.locator('.amm-day-head').count()) === 30,
    { timeoutMs: 10000 },
  );

  const matrix = await apiGet(
    backendUrl,
    '/admin-api/erp/construction/labor/attendance-meal-matrix/monthly?projectId=900001&month=2026-11',
    token,
  );
  checker.recordApi('matrixMonthly', {
    cellCount: matrix.cells?.length,
    dayCount: matrix.days?.length,
    grandTotals: matrix.grandTotals,
    hasRecords: matrix.hasRecords,
    workerCount: matrix.workers?.length,
  });
  checker.equal(matrix.hasRecords, true, 'API matrix hasRecords is true');
  checker.equal(matrix.days?.length, 30, 'API matrix days count 30');
  checker.equal(matrix.workers?.length, 4, 'API matrix workers count 4');
  checker.equal(matrix.cells?.length, 5, 'API matrix cells count 5');
  checker.equal(
    Number(matrix.grandTotals.confirmed.fullDays) +
      Number(matrix.grandTotals.confirmed.halfDays),
    1,
    'API confirmed attendance person count 1',
  );
  checker.equal(
    Number(matrix.grandTotals.unconfirmed.fullDays) +
      Number(matrix.grandTotals.unconfirmed.halfDays),
    2,
    'API pending attendance person count 2',
  );
  checker.equal(
    Number(matrix.grandTotals.confirmed.normalHours),
    9,
    'API confirmed normal hours 9',
  );
  checker.equal(
    Number(matrix.grandTotals.unconfirmed.overtimeHours),
    1,
    'API pending overtime hours 1',
  );
  checker.equal(
    Number(matrix.grandTotals.confirmed.lunchPortions),
    1,
    'API confirmed lunch person count 1',
  );
  checker.equal(
    Number(matrix.grandTotals.unconfirmed.dinnerPortions),
    2,
    'API pending dinner person count 2',
  );
}

async function driveMealRecord(env) {
  const { checker, evidenceDir, page, token, backendUrl, dbQuery } = env;
  await navigateViaSidebar(page, ROUTES['meal-record']);
  await page
    .locator('.meal-record-page')
    .waitFor({ state: 'visible', timeout: 15000 });
  checker.equal(
    new URL(page.url()).pathname,
    ROUTES['meal-record'],
    'reached meal ledger via sidebar',
  );
  await waitForVxeRow(page, MEAL_ACTIVE_TAB, FIXTURE_MEAL_RECORD_NO);
  await waitFor(
    'meal summary loaded',
    async () => {
      const summary = await readDescriptions(
        page.locator(`${MEAL_ACTIVE_TAB} .ant-descriptions`).first(),
      );
      return summary['记录数'] === '4';
    },
    { timeoutMs: 15000 },
  );
  const summary = await readDescriptions(
    page.locator(`${MEAL_ACTIVE_TAB} .ant-descriptions`).first(),
  );
  checker.equal(summary['记录数'], '4', 'meal ledger record count 4');
  checker.equal(
    summary['总餐次（中 / 晚）'],
    '8 餐（4 / 4）',
    'meal ledger total portions 8 (4 / 4)',
  );
  checker.equal(summary['餐费总额'], '¥186.00', 'meal ledger total amount');
  checker.equal(
    summary['待入应付总额'],
    '¥116.00',
    'meal ledger draft amount',
  );
  checker.equal(
    summary['已入应付总额'],
    '¥70.00',
    'meal ledger confirmed amount',
  );

  const expectedRows = [
    {
      contains: ['2026-11-11', '晚餐', '25.00', '50.00', '已入应付', '历史直进'],
      no: 'WGVERIFY-CF-20261111-D',
    },
    {
      contains: ['2026-11-10', '中餐', '22.00', '66.00', '草稿'],
      no: FIXTURE_MEAL_RECORD_NO,
    },
    {
      contains: ['2026-11-02', '晚餐', '25.00', '50.00', '草稿'],
      no: 'WGVERIFY-CF-20261102-D',
    },
    {
      contains: ['2026-11-02', '中餐', '20.00', '20.00', '已入应付', '历史直进'],
      no: 'WGVERIFY-CF-20261102-L',
    },
  ];
  for (const expectedRow of expectedRows) {
    const row = await waitForVxeRow(page, MEAL_ACTIVE_TAB, expectedRow.no);
    for (const part of expectedRow.contains) {
      checker.includes(
        row.text,
        part,
        `meal row ${expectedRow.no} shows ${part}`,
      );
    }
  }

  // PR 2 numeric column convention check on 餐费总额（元）
  const numericAudit = await page.evaluate((tabSelector) => {
    const root = document.querySelector(tabSelector);
    if (!root) {
      return { ok: false, reason: 'active meal tab not found' };
    }
    const headers = [...root.querySelectorAll('.vxe-table--header-wrapper th')];
    const targetTh = headers.find(
      (th) => th.innerText.replace(/\s+/g, ' ').trim() === '餐费总额（元）',
    );
    if (!targetTh) {
      return { ok: false, reason: 'header 餐费总额（元） not found' };
    }
    const colid = targetTh.getAttribute('colid');
    const headerAlign = getComputedStyle(targetTh).textAlign;
    const cells = [
      ...root.querySelectorAll(
        `.vxe-table--main-wrapper .vxe-body--row td[colid="${colid}"]`,
      ),
    ];
    const cellStats = cells.map((td) => {
      const style = getComputedStyle(td);
      return {
        fontVariantNumeric: style.fontVariantNumeric,
        text: td.innerText.trim(),
        textAlign: style.textAlign,
      };
    });
    return {
      cellStats,
      colid,
      headerAlign,
      ok: true,
    };
  }, MEAL_ACTIVE_TAB);
  checker.assert(
    numericAudit.ok,
    'meal ledger numeric column 餐费总额（元） found',
    numericAudit.reason || numericAudit.colid,
  );
  checker.equal(
    numericAudit.headerAlign,
    'right',
    'meal ledger 餐费总额（元） header right-aligned',
  );
  checker.assert(
    Array.isArray(numericAudit.cellStats) && numericAudit.cellStats.length >= 4,
    'meal ledger 餐费总额（元） body cells present',
    numericAudit.cellStats?.length,
  );
  for (const [idx, cell] of (numericAudit.cellStats ?? []).entries()) {
    checker.equal(
      cell.textAlign,
      'right',
      `meal ledger amount cell ${idx} right-aligned`,
    );
    checker.includes(
      cell.fontVariantNumeric,
      'tabular-nums',
      `meal ledger amount cell ${idx} uses tabular-nums`,
    );
    checker.assert(
      !cell.text.includes('¥') && !cell.text.includes('￥'),
      `meal ledger amount cell ${idx} omits ¥ prefix`,
      cell.text,
    );
  }
  await snap(page, evidenceDir, 'screenshots/meal-record-ledger.png', checker);

  await clickVxeAction(page, MEAL_ACTIVE_TAB, FIXTURE_MEAL_RECORD_NO, '编辑');
  await page.waitForURL(
    (url) =>
      url.pathname === ROUTES['daily-record'] &&
      url.searchParams.get('projectId') === '900001' &&
      url.searchParams.get('date') === '2026-11-10' &&
      url.searchParams.get('mealType') === 'LUNCH' &&
      url.searchParams.get('task') === 'meal',
    { timeout: 15000 },
  );
  await page
    .locator('.daily-record-page')
    .waitFor({ state: 'visible', timeout: 15000 });
  await waitFor(
    'meal ledger 编辑 opens daily record meal context',
    async () => {
      const text = compactText(
        await page.locator('.daily-record-page').innerText(),
      );
      const dateValue = await page
        .locator('.daily-record-page .ant-picker input')
        .first()
        .inputValue();
      return (
        dateValue === '2026-11-10' &&
        text.includes('中餐：草稿（可编辑）') &&
        text.includes(`单号：${FIXTURE_MEAL_RECORD_NO}`)
      );
    },
    { timeoutMs: 15000 },
  );
  checker.assert(
    true,
    'meal ledger 编辑 opens /erp/labor/daily-record for 2026-11-10 lunch',
    page.url(),
  );
  await snap(
    page,
    evidenceDir,
    'screenshots/meal-record-entry-link.png',
    checker,
  );
  await navigateViaSidebar(page, ROUTES['meal-record']);
  await page
    .locator('.meal-record-page')
    .waitFor({ state: 'visible', timeout: 15000 });
  await waitForVxeRow(page, MEAL_ACTIVE_TAB, FIXTURE_MEAL_RECORD_NO);

  const detailRowInfo = await waitForVxeRow(
    page,
    MEAL_ACTIVE_TAB,
    FIXTURE_MEAL_RECORD_NO,
  );
  await vxeMainRows(page, MEAL_ACTIVE_TAB)
    .nth(detailRowInfo.index)
    .locator('button')
    .filter({ hasText: exactMatcher(FIXTURE_MEAL_RECORD_NO) })
    .first()
    .click();
  const drawer = page
    .locator('div[role="dialog"].z-popup')
    .filter({ hasText: '餐费记录明细' })
    .first();
  await drawer.waitFor({ state: 'visible', timeout: 10000 });
  await waitFor(
    'meal detail drawer loaded',
    async () => {
      const count = await drawer
        .locator('.vxe-table--main-wrapper .vxe-body--row')
        .count();
      const text = compactText(await drawer.innerText());
      return count === 2 && text.includes(FIXTURE_MEAL_RECORD_NO);
    },
    { timeoutMs: 10000 },
  );
  const drawerText = compactText(await drawer.innerText());
  for (const expected of [
    '餐费记录明细',
    FIXTURE_MEAL_RECORD_NO,
    '2026-11-10',
    '验收项目 2026年11月',
    '中餐',
    '66.00',
    '验收甲',
    '验收乙',
    '22.00',
    '44.00',
  ]) {
    checker.includes(
      drawerText,
      expected,
      `meal detail drawer shows ${expected}`,
    );
  }
  const drawerItemRows = (
    await drawer
      .locator('.vxe-table--main-wrapper .vxe-body--row')
      .allInnerTexts()
  ).map(compactText);
  checker.assert(
    drawerItemRows.some((text) => text.includes('验收甲')) &&
      drawerItemRows.some((text) => text.includes('验收乙')),
    'meal detail drawer lists 验收甲 and 验收乙',
    drawerItemRows,
  );
  await snap(page, evidenceDir, 'screenshots/meal-record-detail.png', checker);
  await drawer
    .locator('button')
    .filter({ hasText: /取\s*消/ })
    .first()
    .click();
  await drawer.waitFor({ state: 'hidden', timeout: 5000 });

  const beforeSettlementPage = await apiGet(
    backendUrl,
    '/admin-api/erp/construction/meal-record/settlement/page?projectId=900001&pageNo=1&pageSize=20',
    token,
  );
  checker.equal(
    beforeSettlementPage.total,
    0,
    'API meal settlement page empty before confirm',
  );

  await clickVxeAction(page, MEAL_ACTIVE_TAB, FIXTURE_MEAL_RECORD_NO, '确认');
  await confirmPopconfirm(
    page,
    '确认后将生成 1 张餐费汇总应付单并计入项目成本，确认继续？',
    checker,
    'meal confirm popconfirm title',
  );
  await expectToast(
    page,
    '确认成功，生成汇总应付单',
    checker,
    'meal confirm toast',
  );
  await waitForVxeRowText(page, MEAL_ACTIVE_TAB, FIXTURE_MEAL_RECORD_NO, [
    '已入应付',
    'CFHZ',
  ]);
  const confirmedMeal = await apiGet(
    backendUrl,
    `/admin-api/erp/construction/meal-record/get?id=${FIXTURE_MEAL_RECORD_ID}`,
    token,
  );
  checker.equal(
    confirmedMeal.status,
    10,
    'meal 9003003 status 10 after confirm',
  );
  checker.assert(
    Boolean(confirmedMeal.confirmTime),
    'meal 9003003 confirmTime set after confirm',
    confirmedMeal.confirmTime,
  );
  checker.assert(
    Number(confirmedMeal.settlementId) > 0,
    'meal 9003003 settlementId set after confirm',
    confirmedMeal.settlementId,
  );
  checker.assert(
    String(confirmedMeal.settlementNo ?? '').startsWith('CFHZ'),
    'meal 9003003 settlementNo starts with CFHZ',
    confirmedMeal.settlementNo,
  );
  const settlementId = Number(confirmedMeal.settlementId);
  const settlementNo = String(confirmedMeal.settlementNo);
  checker.recordApi('confirmedMeal', {
    confirmTime: confirmedMeal.confirmTime,
    id: confirmedMeal.id,
    no: confirmedMeal.no,
    settlementId,
    settlementNo,
    status: confirmedMeal.status,
  });

  const settlementDetail = await apiGet(
    backendUrl,
    `/admin-api/erp/construction/meal-record/settlement/get?id=${settlementId}`,
    token,
  );
  checker.equal(
    settlementDetail.no,
    settlementNo,
    'settlement detail no matches meal record',
  );
  checker.equal(
    Number(settlementDetail.projectId),
    900001,
    'settlement detail projectId 900001',
  );
  checker.equal(
    Number(settlementDetail.recordCount),
    1,
    'settlement detail recordCount 1',
  );
  checker.equal(
    Number(settlementDetail.mealCount),
    3,
    'settlement detail mealCount 3',
  );
  checker.equal(
    Number(settlementDetail.lunchCount),
    3,
    'settlement detail lunchCount 3',
  );
  checker.equal(
    Number(settlementDetail.dinnerCount),
    0,
    'settlement detail dinnerCount 0',
  );
  checker.equal(
    Number(settlementDetail.totalAmount),
    66,
    'settlement detail totalAmount 66',
  );
  checker.equal(
    Number(settlementDetail.status),
    10,
    'settlement detail status 10',
  );
  checker.equal(
    (settlementDetail.records ?? []).length,
    1,
    'settlement detail includes 1 record',
  );
  checker.recordApi('mealSettlement', {
    dinnerCount: settlementDetail.dinnerCount,
    id: settlementDetail.id,
    lunchCount: settlementDetail.lunchCount,
    mealCount: settlementDetail.mealCount,
    no: settlementDetail.no,
    projectId: settlementDetail.projectId,
    recordCount: settlementDetail.recordCount,
    status: settlementDetail.status,
    totalAmount: settlementDetail.totalAmount,
  });

  const costsAfterConfirm = parseDbJson(
    await dbQuery(projectCostQuery('MEAL_SETTLEMENT', settlementId)),
    'meal settlement costs after confirm',
  );
  checker.equal(
    costsAfterConfirm.length,
    1,
    'meal confirm creates a single MEAL_SETTLEMENT project cost row',
  );
  const [originalCost] = costsAfterConfirm;
  checker.equal(
    Number(originalCost.projectId),
    900001,
    'meal settlement cost row projectId 900001',
  );
  checker.equal(
    Number(originalCost.amount),
    66,
    'meal settlement cost row amount 66',
  );
  checker.equal(
    Number(originalCost.direction),
    1,
    'meal settlement cost row direction 1',
  );
  checker.assert(
    originalCost.reversalOf === null,
    'meal settlement cost row has no reversalOf',
    originalCost.reversalOf,
  );
  checker.equal(
    Number(originalCost.deleted),
    0,
    'meal settlement cost row not deleted',
  );
  checker.recordDb('mealCostAfterConfirm', costsAfterConfirm);

  const costPageAfterConfirm = await apiGet(
    backendUrl,
    `/admin-api/erp/project-cost/page?projectId=900001&sourceType=MEAL_SETTLEMENT&sourceId=${settlementId}&pageNo=1&pageSize=50`,
    token,
  );
  checker.equal(
    costPageAfterConfirm.total,
    1,
    'API project-cost page shows 1 MEAL_SETTLEMENT row after confirm',
  );
  checker.equal(
    Number(costPageAfterConfirm.list[0].amount),
    66,
    'API project cost amount 66 after meal confirm',
  );
  await snap(
    page,
    evidenceDir,
    'screenshots/meal-record-confirmed.png',
    checker,
  );

  await clickAntTab(page.locator('.meal-record-page'), '餐费汇总单');
  await waitForVxeRowText(page, MEAL_ACTIVE_TAB, settlementNo, [
    '2026-11-10',
    '66.00',
    '未付',
  ]);
  const settlementSummary = await readDescriptions(
    page.locator(`${MEAL_ACTIVE_TAB} .ant-descriptions`).first(),
  );
  checker.equal(settlementSummary['汇总单数'], '1', 'settlement count 1');
  checker.equal(
    settlementSummary['含餐次记录'],
    '1 条',
    'settlement record count 1 条',
  );
  checker.equal(
    settlementSummary['总餐次（中 / 晚）'],
    '3（3 / 0）',
    'settlement total portions 3 (3 / 0)',
  );
  checker.equal(
    settlementSummary['应付总额'],
    '¥66.00',
    'settlement total amount ¥66.00',
  );
  checker.equal(
    settlementSummary['已付总额'],
    '¥0.00',
    'settlement paid amount ¥0.00',
  );
  checker.equal(
    settlementSummary['未付总额'],
    '¥66.00',
    'settlement unpaid amount ¥66.00',
  );

  const settlementRowInfo = await waitForVxeRow(
    page,
    MEAL_ACTIVE_TAB,
    settlementNo,
  );
  await vxeMainRows(page, MEAL_ACTIVE_TAB)
    .nth(settlementRowInfo.index)
    .locator('button')
    .filter({ hasText: exactMatcher(settlementNo) })
    .first()
    .click();
  const settlementDrawer = page
    .locator('div[role="dialog"].z-popup')
    .filter({ hasText: '餐费汇总应付单详情' })
    .first();
  await settlementDrawer.waitFor({ state: 'visible', timeout: 10000 });
  await waitFor(
    'meal settlement detail drawer loaded',
    async () => {
      const count = await settlementDrawer
        .locator('.vxe-table--main-wrapper .vxe-body--row')
        .count();
      const text = compactText(await settlementDrawer.innerText());
      return count === 1 && text.includes(FIXTURE_MEAL_RECORD_NO);
    },
    { timeoutMs: 10000 },
  );
  const settlementDrawerText = compactText(await settlementDrawer.innerText());
  for (const expected of [
    settlementNo,
    '验收项目 2026年11月',
    '66.00',
    '2026-11-10',
    FIXTURE_MEAL_RECORD_NO,
  ]) {
    checker.includes(
      settlementDrawerText,
      expected,
      `meal settlement drawer shows ${expected}`,
    );
  }
  await snap(
    page,
    evidenceDir,
    'screenshots/meal-record-settlement-detail.png',
    checker,
  );
  await settlementDrawer
    .locator('button')
    .filter({ hasText: /取\s*消/ })
    .first()
    .click();
  await settlementDrawer.waitFor({ state: 'hidden', timeout: 5000 });

  await clickVxeAction(page, MEAL_ACTIVE_TAB, settlementNo, '去应付台账');
  await page.waitForURL(
    (url) =>
      url.pathname === ROUTES['payable-hub'] &&
      url.searchParams.get('tab') === 'payable',
    { timeout: 15000 },
  );
  await page
    .locator('.finance-hub')
    .waitFor({ state: 'visible', timeout: 15000 });
  await clickSegmented(page.locator(PAYABLE_ACTIVE_TAB), '餐费');
  await waitForVxeRow(page, PAYABLE_ACTIVE_TAB, settlementNo);
  await clickVxeAction(page, PAYABLE_ACTIVE_TAB, settlementNo, '退回');
  const returnModal = page
    .locator('div[role="dialog"]')
    .filter({ hasText: `退回源单 - ${settlementNo}` })
    .first();
  await returnModal.waitFor({ state: 'visible', timeout: 10000 });
  const returnModalText = compactText(await returnModal.innerText());
  checker.includes(
    returnModalText,
    '退回后将解散该餐费汇总单、移出应付台账、反冲项目成本，并释放所含餐费记录回草稿。',
    'payable return modal warning copy',
  );
  await returnModal
    .locator(
      'textarea[placeholder="请填写退回原因，便于业务端修改后重新推送"]',
    )
    .fill('验收退回测试');
  const confirmReturnBtn = returnModal
    .locator('button.ant-btn-primary')
    .filter({ hasText: /确\s*认/ })
    .first();
  if ((await confirmReturnBtn.count()) > 0) {
    await confirmReturnBtn.click();
  } else {
    await returnModal.locator('button.ant-btn-primary').last().click();
  }
  await expectToast(
    page,
    '已退回源单，业务端可修改后重新提交',
    checker,
    'payable return toast',
  );
  await returnModal.waitFor({ state: 'hidden', timeout: 10000 });
  await waitForVxeRowAbsent(page, PAYABLE_ACTIVE_TAB, settlementNo);
  await snap(
    page,
    evidenceDir,
    'screenshots/meal-record-payable-returned.png',
    checker,
  );

  await navigateViaSidebar(page, ROUTES['meal-record']);
  await page
    .locator('.meal-record-page')
    .waitFor({ state: 'visible', timeout: 15000 });
  await clickAntTab(page.locator('.meal-record-page'), '餐费明细');
  const revertedRowText = await waitForVxeRowText(
    page,
    MEAL_ACTIVE_TAB,
    FIXTURE_MEAL_RECORD_NO,
    ['草稿'],
  );
  checker.assert(
    !revertedRowText.includes(settlementNo),
    'reverted meal record row no longer shows settlement no',
    revertedRowText,
  );
  const revertedMeal = await apiGet(
    backendUrl,
    `/admin-api/erp/construction/meal-record/get?id=${FIXTURE_MEAL_RECORD_ID}`,
    token,
  );
  checker.equal(revertedMeal.status, 0, 'meal 9003003 status 0 after return');
  checker.assert(
    !revertedMeal.confirmTime,
    'meal 9003003 confirmTime cleared after return',
    revertedMeal.confirmTime,
  );
  checker.assert(
    !revertedMeal.settlementId,
    'meal 9003003 settlementId cleared after return',
    revertedMeal.settlementId,
  );
  checker.assert(
    !revertedMeal.settlementNo,
    'meal 9003003 settlementNo cleared after return',
    revertedMeal.settlementNo,
  );

  const settlementAfterReturn = parseDbJson(
    await dbQuery(mealSettlementQuery(settlementId)),
    'meal settlement after return',
  );
  checker.recordDb('mealSettlementAfterReturn', settlementAfterReturn);
  checker.equal(
    settlementAfterReturn.length,
    1,
    'meal settlement row remains for audit after return',
  );
  checker.equal(
    Number(settlementAfterReturn[0].deleted),
    1,
    'meal settlement row logically deleted after return',
  );

  const costsAfterReturn = parseDbJson(
    await dbQuery(projectCostQuery('MEAL_SETTLEMENT', settlementId)),
    'meal settlement costs after return',
  );
  checker.recordDb('mealCostAfterReturn', costsAfterReturn);
  checker.equal(
    costsAfterReturn.length,
    2,
    'meal settlement return creates reversal cost row alongside original',
  );
  const positiveCost = costsAfterReturn.find(
    (row) => Number(row.direction) === 1,
  );
  const reversalCost = costsAfterReturn.find(
    (row) => Number(row.direction) === -1,
  );
  checker.assert(
    Boolean(positiveCost),
    'original settlement cost row remains',
    costsAfterReturn,
  );
  checker.assert(
    Boolean(reversalCost),
    'reversal settlement cost row exists',
    costsAfterReturn,
  );
  checker.equal(
    Number(positiveCost.amount),
    66,
    'original settlement cost row amount 66',
  );
  checker.equal(
    Number(reversalCost.amount),
    -66,
    'reversal settlement cost row amount -66',
  );
  checker.equal(
    Number(reversalCost.reversalOf),
    Number(positiveCost.id),
    'reversal cost points at original settlement cost id',
  );
  checker.equal(
    Number(positiveCost.amount) + Number(reversalCost.amount),
    0,
    'settlement cost reversal nets to zero',
  );
  checker.equal(Number(reversalCost.deleted), 0, 'reversal row not deleted');
  const costPageAfterReturn = await apiGet(
    backendUrl,
    `/admin-api/erp/project-cost/page?projectId=900001&sourceType=MEAL_SETTLEMENT&sourceId=${settlementId}&pageNo=1&pageSize=50`,
    token,
  );
  checker.equal(
    costPageAfterReturn.total,
    2,
    'API project-cost page shows original + reversal after settlement return',
  );
  await snap(
    page,
    evidenceDir,
    'screenshots/meal-record-reversed.png',
    checker,
  );
}

function dailySummaryBar(page) {
  return page.locator('.daily-record-page .daily-record-summary').first();
}

function dailyRows(page) {
  return page.locator('.daily-record-page .ant-table-tbody tr.ant-table-row');
}

function dailyRow(page, workerName) {
  return dailyRows(page).filter({ hasText: workerName }).first();
}

async function waitForDailyProject(page) {
  const projectSelect = page.locator('.daily-record-page .ant-select').first();
  await projectSelect.waitFor({ state: 'visible', timeout: 15000 });
  await waitFor(
    'daily record default project selected',
    async () =>
      compactText(await projectSelect.innerText()).includes(
        '验收项目 2026年11月（默认）',
      ),
    { timeoutMs: 15000 },
  );
}

function waitForDailyDataResponse(page, date) {
  return page.waitForResponse(
    (response) => {
      if (response.status() !== 200) {
        return false;
      }
      const url = response.url();
      return (
        (url.includes('/admin-api/erp/work-log/get-by-date') &&
          url.includes(`workDate=${date}`)) ||
        (url.includes('/admin-api/erp/construction/meal-record/get-by-date') &&
          url.includes(`mealDate=${date}`))
      );
    },
    { timeout: 15000 },
  );
}

async function commitDailyDate(page, date) {
  const input = page.locator('.daily-record-page .ant-picker input').first();
  await input.waitFor({ state: 'visible', timeout: 10000 });
  const responsePromise = waitForDailyDataResponse(page, date);
  await input.click();
  await input.fill(date);
  await input.press('Enter');
  await responsePromise;
  await waitFor(
    `daily record rows rendered for ${date}`,
    async () => {
      const loading = await page
        .locator('.daily-record-page .ant-spin-spinning')
        .count();
      const rows = await dailyRows(page).count();
      return loading === 0 && rows === 3;
    },
    { timeoutMs: 15000 },
  );
  return input.inputValue();
}

async function setDailyDate(page, date) {
  const input = page.locator('.daily-record-page .ant-picker input').first();
  await input.waitFor({ state: 'visible', timeout: 10000 });
  if ((await input.inputValue()) === date) {
    const bounce = date === '2026-11-08' ? '2026-11-09' : '2026-11-08';
    await commitDailyDate(page, bounce);
  }
  return commitDailyDate(page, date);
}

async function driveDailyRecord(env) {
  const { checker, evidenceDir, page, token, backendUrl, dbQuery } = env;
  await navigateViaSidebar(page, ROUTES['daily-record']);
  await page
    .locator('.daily-record-page')
    .waitFor({ state: 'visible', timeout: 15000 });
  checker.equal(
    new URL(page.url()).pathname,
    ROUTES['daily-record'],
    'reached daily record via sidebar',
  );
  await waitForDailyProject(page);
  const dateValue = await setDailyDate(page, FIXTURE.dates.saveAttendance);
  checker.equal(
    dateValue,
    FIXTURE.dates.saveAttendance,
    'date picker committed 2026-11-09',
  );
  await waitFor(
    'daily record workers loaded',
    async () => {
      const texts = (await dailyRows(page).allInnerTexts()).map(compactText);
      return (
        texts.length === 3 &&
        ['验收甲', '验收乙', '验收丙'].every((name) =>
          texts.some((text) => text.includes(name)),
        )
      );
    },
    { timeoutMs: 15000 },
  );

  for (const [workerName, statusLabel] of [
    ['验收甲', '全勤'],
    ['验收乙', '半勤'],
    ['验收丙', '请假'],
  ]) {
    const row = dailyRow(page, workerName);
    await selectAntOption(row.locator('.ant-select').first(), statusLabel);
  }
  await page
    .locator('.daily-record-page input[placeholder="天气（选填）"]')
    .fill('晴');

  const attendanceSummaryParts = [
    '考勤汇总',
    '工人 3',
    '已登记 3',
    '未登记 0',
    '全勤 1',
    '半勤 1',
    '请假 1',
    '合计金额 ¥435.00',
  ];
  await waitFor(
    'attendance summary updated',
    async () => {
      const text = compactText(await dailySummaryBar(page).innerText());
      return attendanceSummaryParts.every((part) => text.includes(part));
    },
    { timeoutMs: 10000 },
  );
  const attendanceSummary = compactText(
    await dailySummaryBar(page).innerText(),
  );
  for (const part of attendanceSummaryParts) {
    checker.includes(
      attendanceSummary,
      part,
      `attendance summary shows ${part}`,
    );
  }
  checker.includes(
    compactText(await dailyRow(page, '验收甲').innerText()),
    '300.00',
    '验收甲 full attendance row shows 300.00',
  );
  checker.includes(
    compactText(await dailyRow(page, '验收乙').innerText()),
    '135.00',
    '验收乙 half attendance row shows 135.00',
  );
  await snap(
    page,
    evidenceDir,
    'screenshots/daily-record-attendance-filled.png',
    checker,
  );

  const saveAttendance = page
    .locator('.daily-record-page button')
    .filter({ hasText: exactMatcher('保存并锁定') })
    .first();
  await saveAttendance.click();
  await expectToast(
    page,
    '考勤已保存并锁定为待确认，请前往工单详情确认或退回',
    checker,
    'attendance save toast',
  );
  await page
    .locator('.ant-tag')
    .filter({ hasText: '考勤：待确认（已锁定）' })
    .first()
    .waitFor({ state: 'visible', timeout: 10000 });
  await waitFor(
    'attendance header status tags updated',
    async () => {
      const headerText = compactText(
        await page.locator('.daily-record-page .ant-card').first().innerText(),
      );
      return ['考勤：待确认', '中餐：未登记', '晚餐：未登记'].every((part) =>
        headerText.includes(part),
      );
    },
    { timeoutMs: 10000 },
  );
  checker.assert(
    await saveAttendance.isDisabled(),
    '保存并锁定 disabled after attendance lock',
    'disabled',
  );
  for (const workerName of ['验收甲', '验收乙', '验收丙']) {
    checker.assert(
      (await dailyRow(page, workerName)
        .locator('.ant-select-disabled')
        .count()) > 0,
      `${workerName} attendance select disabled after lock`,
      'disabled',
    );
  }
  const savedWorkLog = await apiGet(
    backendUrl,
    '/admin-api/erp/work-log/get-by-date?projectId=900001&workDate=2026-11-09',
    token,
  );
  checker.assert(
    Boolean(savedWorkLog?.id),
    'work log created for 2026-11-09',
    savedWorkLog,
  );
  checker.equal(savedWorkLog.status, 5, 'saved work log status 5 (待确认)');
  checker.equal(
    Number(savedWorkLog.totalAmount),
    435,
    'saved work log totalAmount 435',
  );
  checker.equal(savedWorkLog.weather, '晴', 'saved work log weather 晴');
  const savedItems = Object.fromEntries(
    (savedWorkLog.items ?? []).map((item) => [item.workerName, item]),
  );
  checker.equal(
    savedItems['验收甲']?.attendanceType,
    'FULL',
    'work log item 验收甲 FULL',
  );
  checker.equal(
    Number(savedItems['验收甲']?.amount),
    300,
    'work log item 验收甲 amount 300',
  );
  checker.equal(
    savedItems['验收乙']?.attendanceType,
    'HALF',
    'work log item 验收乙 HALF',
  );
  checker.equal(
    Number(savedItems['验收乙']?.amount),
    135,
    'work log item 验收乙 amount 135',
  );
  checker.equal(
    savedItems['验收丙']?.attendanceType,
    'LEAVE',
    'work log item 验收丙 LEAVE',
  );
  checker.equal(
    Number(savedItems['验收丙']?.amount),
    0,
    'work log item 验收丙 amount 0',
  );
  checker.recordApi('workLog20261109', {
    id: savedWorkLog.id,
    items: (savedWorkLog.items ?? []).map((item) => ({
      amount: item.amount,
      attendanceType: item.attendanceType,
      workerName: item.workerName,
    })),
    no: savedWorkLog.no,
    status: savedWorkLog.status,
    totalAmount: savedWorkLog.totalAmount,
    weather: savedWorkLog.weather,
  });
  await snap(
    page,
    evidenceDir,
    'screenshots/daily-record-attendance-saved.png',
    checker,
  );

  const goWorkLogDetail = page
    .locator('.daily-record-page button')
    .filter({ hasText: exactMatcher('前往工单详情') })
    .first();
  await goWorkLogDetail.waitFor({ state: 'visible', timeout: 10000 });
  await goWorkLogDetail.click();
  await page.waitForURL((url) => url.pathname === ROUTES['work-log-detail'], {
    timeout: 15000,
  });
  await page
    .locator('.work-log-master-pane')
    .waitFor({ state: 'visible', timeout: 15000 });
  const linkedWorkLogRow = await waitForVxeRow(
    page,
    '.work-log-master-pane',
    savedWorkLog.no,
  );
  checker.includes(
    linkedWorkLogRow.text,
    '435.00',
    'daily record 前往工单详情 opens saved work log 435.00',
  );
  await snap(
    page,
    evidenceDir,
    'screenshots/daily-record-work-log-detail-link.png',
    checker,
  );
  await navigateViaSidebar(page, ROUTES['daily-record']);
  await page
    .locator('.daily-record-page')
    .waitFor({ state: 'visible', timeout: 15000 });

  const taskSegmented = page
    .locator('.daily-record-page .ant-segmented')
    .filter({ hasText: '考勤' })
    .first();
  await clickSegmented(taskSegmented, '餐费');
  await waitFor(
    'meal table loaded',
    async () => {
      const header = compactText(
        await page
          .locator('.daily-record-page .ant-table-thead')
          .first()
          .innerText(),
      );
      const rows = await dailyRows(page).count();
      return header.includes('就餐状态') && rows === 3;
    },
    { timeoutMs: 15000 },
  );
  const mealTypeSegmented = page
    .locator('.daily-record-page .ant-segmented')
    .filter({ hasText: '中餐' })
    .first();
  const mealTypeText = compactText(await mealTypeSegmented.innerText());
  checker.includes(
    mealTypeText,
    '中餐（未登记）',
    'lunch meal type segment shows 未登记',
  );
  checker.includes(
    mealTypeText,
    '晚餐（未登记）',
    'dinner meal type segment shows 未登记',
  );

  const unitPriceInput = page
    .locator('.daily-record-page input[placeholder="餐标"]')
    .first();
  await waitFor(
    'meal unit price input enabled',
    async () => unitPriceInput.isEnabled(),
    {
      timeoutMs: 10000,
    },
  );
  await unitPriceInput.click();
  await unitPriceInput.fill('22');
  await unitPriceInput.press('Tab');

  for (const assignment of [
    { dined: '已就餐', name: '验收甲', portions: '1' },
    { dined: '已就餐', name: '验收乙', portions: '2' },
    { dined: '未就餐', name: '验收丙', portions: null },
  ]) {
    const row = dailyRow(page, assignment.name);
    await selectAntOption(row.locator('.ant-select').first(), assignment.dined);
    if (assignment.portions !== null) {
      const portionsInput = row.locator('.ant-input-number-input').first();
      await waitFor(
        `${assignment.name} portions input enabled`,
        async () => portionsInput.isEnabled(),
        { timeoutMs: 5000 },
      );
      await portionsInput.click();
      await portionsInput.fill(assignment.portions);
      await portionsInput.press('Tab');
    }
  }

  const mealSummaryParts = [
    '中餐汇总',
    '餐标 ¥22.00',
    '就餐人数 2',
    '总份数 3',
    '合计金额 ¥66.00',
    '状态 未登记',
  ];
  await waitFor(
    'meal summary updated',
    async () => {
      const text = compactText(await dailySummaryBar(page).innerText());
      return mealSummaryParts.every((part) => text.includes(part));
    },
    { timeoutMs: 10000 },
  );
  const mealSummary = compactText(await dailySummaryBar(page).innerText());
  for (const part of mealSummaryParts) {
    checker.includes(mealSummary, part, `meal summary shows ${part}`);
  }
  checker.includes(
    compactText(await dailyRow(page, '验收甲').innerText()),
    '22.00',
    '验收甲 meal row subtotal 22.00',
  );
  checker.includes(
    compactText(await dailyRow(page, '验收乙').innerText()),
    '44.00',
    '验收乙 meal row subtotal 44.00',
  );
  await snap(
    page,
    evidenceDir,
    'screenshots/daily-record-meal-filled.png',
    checker,
  );

  const saveMeal = page
    .locator('.daily-record-page button')
    .filter({ hasText: exactMatcher('保存草稿') })
    .first();
  await saveMeal.click();
  await expectToast(
    page,
    '餐费草稿已保存',
    checker,
    'meal draft save toast from daily record',
  );
  await page
    .locator('.ant-tag')
    .filter({ hasText: '中餐：草稿（可编辑）' })
    .first()
    .waitFor({ state: 'visible', timeout: 10000 });
  await waitFor(
    'meal header status updated to draft',
    async () => {
      const headerText = compactText(
        await page.locator('.daily-record-page .ant-card').first().innerText(),
      );
      return headerText.includes('中餐：草稿');
    },
    { timeoutMs: 10000 },
  );
  checker.assert(
    await saveMeal.isEnabled(),
    '保存草稿 remains enabled after draft save',
    'enabled',
  );
  await page
    .locator('.daily-record-page button')
    .filter({ hasText: exactMatcher('删除草稿') })
    .first()
    .waitFor({ state: 'visible', timeout: 10000 });
  await waitFor(
    'saved meal draft number displayed',
    async () =>
      compactText(await page.locator('.daily-record-page').innerText()).includes(
        '单号：CF',
      ),
    { timeoutMs: 10000 },
  );

  const mealRecord = await apiGet(
    backendUrl,
    '/admin-api/erp/construction/meal-record/get-by-date?projectId=900001&mealDate=2026-11-09&mealType=LUNCH',
    token,
  );
  checker.assert(
    Boolean(mealRecord?.id),
    'meal record created for 2026-11-09 LUNCH',
    mealRecord,
  );
  checker.equal(mealRecord.status, 0, 'saved meal record status 0 (草稿)');
  checker.assert(
    !mealRecord.settlementId,
    'saved draft meal record has no settlementId',
    mealRecord.settlementId,
  );
  checker.equal(
    Number(mealRecord.mealCount),
    3,
    'saved meal record mealCount 3',
  );
  checker.equal(
    Number(mealRecord.totalAmount),
    66,
    'saved meal record totalAmount 66',
  );
  const mealItems = Object.fromEntries(
    (mealRecord.items ?? []).map((item) => [item.workerName, item]),
  );
  checker.equal(
    Number(mealItems['验收甲']?.mealPortions),
    1,
    'meal item 验收甲 portions 1',
  );
  checker.equal(
    Number(mealItems['验收甲']?.amount),
    22,
    'meal item 验收甲 amount 22',
  );
  checker.equal(
    Number(mealItems['验收乙']?.mealPortions),
    2,
    'meal item 验收乙 portions 2',
  );
  checker.equal(
    Number(mealItems['验收乙']?.amount),
    44,
    'meal item 验收乙 amount 44',
  );
  checker.recordApi('mealRecord20261109', {
    id: mealRecord.id,
    items: (mealRecord.items ?? []).map((item) => ({
      amount: item.amount,
      mealPortions: item.mealPortions,
      workerName: item.workerName,
    })),
    mealCount: mealRecord.mealCount,
    no: mealRecord.no,
    settlementId: mealRecord.settlementId ?? null,
    status: mealRecord.status,
    totalAmount: mealRecord.totalAmount,
  });
  const mealCosts = parseDbJson(
    await dbQuery(projectCostQuery('MEAL_RECORD', mealRecord.id)),
    'daily meal cost',
  );
  checker.recordDb('dailyMealCost', mealCosts);
  checker.equal(
    mealCosts.length,
    0,
    'saving meal draft creates zero project cost rows',
  );
  await snap(
    page,
    evidenceDir,
    'screenshots/daily-record-meal-saved.png',
    checker,
  );

  const goMealLedger = page
    .locator('.daily-record-page button')
    .filter({ hasText: exactMatcher('前往餐费台账') })
    .first();
  await goMealLedger.waitFor({ state: 'visible', timeout: 10000 });
  await goMealLedger.click();
  await page.waitForURL((url) => url.pathname === ROUTES['meal-record'], {
    timeout: 15000,
  });
  await page
    .locator('.meal-record-page')
    .waitFor({ state: 'visible', timeout: 15000 });
  // Vben keeps an already-opened meal-record tab alive; refresh via the Search button.
  await page
    .locator(MEAL_ACTIVE_TAB)
    .locator('button')
    .filter({ hasText: /搜\s*索/ })
    .first()
    .click();
  const linkedMealRow = await waitForVxeRowText(
    page,
    MEAL_ACTIVE_TAB,
    mealRecord.no,
    ['2026-11-09', '中餐', '66.00', '草稿'],
  );
  checker.includes(
    linkedMealRow,
    mealRecord.no,
    'daily record 前往餐费台账 shows saved draft meal row',
  );
  await snap(
    page,
    evidenceDir,
    'screenshots/daily-record-meal-ledger-link.png',
    checker,
  );
}

async function driveWorkLogDetail(env) {
  const { checker, evidenceDir, page, token, backendUrl, dbQuery } = env;
  await navigateViaSidebar(page, ROUTES['work-log-detail']);
  await page
    .locator('.work-log-master-pane')
    .waitFor({ state: 'visible', timeout: 15000 });
  checker.equal(
    new URL(page.url()).pathname,
    ROUTES['work-log-detail'],
    'reached work log detail via sidebar',
  );
  const stageSegmented = page
    .locator('.work-log-master-pane .ant-segmented')
    .first();
  await stageSegmented.waitFor({ state: 'visible', timeout: 10000 });
  const stageText = compactText(await stageSegmented.innerText());
  for (const stage of ['待确认', '待发工资', '已进工资', '全部']) {
    checker.includes(stageText, stage, `work log stage ${stage} visible`);
  }

  const fixtureRow = await waitForVxeRow(
    page,
    '.work-log-master-pane',
    FIXTURE_WORK_LOG_NO,
  );
  checker.includes(
    fixtureRow.text,
    '470.00',
    'fixture work log row shows 470.00',
  );
  checker.includes(
    fixtureRow.text,
    '待确认',
    'fixture work log row shows 待确认',
  );
  await clickVxeRow(page, '.work-log-master-pane', FIXTURE_WORK_LOG_NO);
  const detailArea = page
    .locator('.work-log-detail-divider')
    .locator('xpath=following-sibling::div[1]');
  await waitFor(
    'fixture work log detail loaded',
    async () => {
      const text = compactText(await detailArea.innerText());
      return (
        text.includes(`记工明细（${FIXTURE_WORK_LOG_NO}）`) &&
        text.includes('验收甲') &&
        text.includes('验收乙') &&
        text.includes('待确认')
      );
    },
    { timeoutMs: 15000 },
  );
  const fixtureDetail = await readDescriptions(detailArea);
  checker.equal(
    fixtureDetail['记工单号'],
    FIXTURE_WORK_LOG_NO,
    'fixture detail shows 记工单号',
  );
  checker.equal(
    fixtureDetail['记工日期'],
    '2026-11-10',
    'fixture detail shows 记工日期 2026-11-10',
  );
  checker.equal(
    fixtureDetail['天气'],
    '多云',
    'fixture detail shows 天气 多云',
  );
  checker.equal(
    fixtureDetail['合计金额'],
    '470.00',
    'fixture detail shows 合计金额 470.00',
  );
  checker.equal(
    fixtureDetail['状态'],
    '待确认',
    'fixture detail shows 状态 待确认',
  );
  const fixtureItemRows = (
    await detailArea
      .locator('.vxe-table--main-wrapper .vxe-body--row')
      .allInnerTexts()
  ).map(compactText);
  checker.equal(fixtureItemRows.length, 2, 'fixture detail has 2 item rows');
  const fixtureItemsText = fixtureItemRows.join(' | ');
  for (const part of ['验收甲', '验收乙', '200.00', '270.00']) {
    checker.includes(
      fixtureItemsText,
      part,
      `fixture detail items show ${part}`,
    );
  }
  await snap(
    page,
    evidenceDir,
    'screenshots/work-log-detail-fixture.png',
    checker,
  );

  let workLog0909 = null;
  try {
    workLog0909 = await apiGet(
      backendUrl,
      '/admin-api/erp/work-log/get-by-date?projectId=900001&workDate=2026-11-09',
      token,
    );
  } catch {
    workLog0909 = null;
  }
  let target;
  let targetSource;
  let targetDate;
  if (workLog0909?.id && [0, 5].includes(Number(workLog0909.status))) {
    target = workLog0909;
    targetSource = 'daily-record-created-2026-11-09';
    targetDate = FIXTURE.dates.saveAttendance;
  } else {
    target = await apiGet(
      backendUrl,
      `/admin-api/erp/work-log/get?id=${FIXTURE_WORK_LOG_ID}`,
      token,
    );
    targetSource = 'seed-fixture-2026-11-10';
    targetDate = FIXTURE.dates.unconfirmed;
  }
  checker.assert(
    Boolean(target?.id && target?.no),
    'target work log resolved for confirm/return flow',
    { id: target?.id, no: target?.no, source: targetSource },
  );
  checker.recordApi('workLogTarget', {
    id: target.id,
    no: target.no,
    source: targetSource,
    status: target.status,
    totalAmount: target.totalAmount,
    workDate: target.workDate ? dateStringFromApi(target.workDate) : targetDate,
  });

  if (Number(target.id) !== FIXTURE_WORK_LOG_ID) {
    await waitForVxeRow(page, '.work-log-master-pane', target.no);
    await clickVxeRow(page, '.work-log-master-pane', target.no);
    await waitFor(
      'cross-feature target detail loaded',
      async () => {
        const text = compactText(await detailArea.innerText());
        return (
          text.includes(`记工明细（${target.no}）`) && text.includes('验收甲')
        );
      },
      { timeoutMs: 15000 },
    );
  }
  const targetDetail = await readDescriptions(detailArea);
  checker.equal(
    targetDetail['记工单号'],
    target.no,
    'confirm target detail shows its 记工单号',
  );
  checker.equal(
    targetDetail['状态'],
    '待确认',
    'confirm target starts in 待确认',
  );
  checker.equal(
    targetDetail['合计金额'],
    Number(target.totalAmount).toFixed(2),
    'confirm target detail shows its total amount',
  );

  const confirmButton = detailArea
    .locator('button.ant-btn-primary')
    .filter({ hasText: /确\s*认/ })
    .first();
  await confirmButton.waitFor({ state: 'visible', timeout: 10000 });
  await confirmButton.click();
  await confirmPopconfirm(
    page,
    `确认要确认记工单 ${target.no} 吗？确认后将自动并入当月项目工资单。`,
    checker,
    'work log confirm popconfirm',
  );
  await expectToast(
    page,
    '记工单确认成功，可在工资单生成月工资',
    checker,
    'work log confirm toast',
  );
  await waitForVxeRowAbsent(page, '.work-log-master-pane', target.no);

  const confirmed = await apiGet(
    backendUrl,
    `/admin-api/erp/work-log/get?id=${target.id}`,
    token,
  );
  checker.equal(
    confirmed.status,
    10,
    'target work log status 10 after confirm',
  );
  checker.assert(
    Boolean(confirmed.confirmTime),
    'target work log confirmTime set',
    confirmed.confirmTime,
  );
  const confirmedItems = confirmed.items ?? [];
  checker.assert(
    confirmedItems.length > 0 &&
      confirmedItems.every((item) => Number(item.payrollId) > 0),
    'all confirmed work log items have payrollId',
    confirmedItems.map((item) => item.payrollId),
  );
  const payrollsAfterConfirm = parseDbJson(
    await dbQuery(PROJECT_PAYROLL_QUERY),
    'project payrolls after confirm',
  );
  checker.recordDb('payrollAfterConfirm', payrollsAfterConfirm);
  checker.equal(
    payrollsAfterConfirm.length,
    1,
    'one project draft payroll exists after confirm',
  );
  const [payroll] = payrollsAfterConfirm;
  checker.equal(payroll.periodYm, '2026-11', 'payroll period 2026-11');
  checker.equal(payroll.scopeType, 'PROJECT', 'payroll scopeType PROJECT');
  checker.equal(Number(payroll.scopeId), 900001, 'payroll scopeId 900001');
  checker.equal(Number(payroll.status), 0, 'payroll status DRAFT (0)');
  checker.equal(
    Number(payroll.totalGrossAmount),
    Number(target.totalAmount),
    'payroll gross equals confirmed work log total',
  );
  const itemsAfterConfirm = parseDbJson(
    await dbQuery(workLogItemPayrollQuery(target.id)),
    'work log items after confirm',
  );
  checker.assert(
    itemsAfterConfirm.length > 0 &&
      itemsAfterConfirm.every(
        (item) => Number(item.payrollId) === Number(payroll.id),
      ),
    'all target work log items reference the payroll in DB',
    itemsAfterConfirm,
  );
  const payrollPage = await apiGet(
    backendUrl,
    '/admin-api/erp/payroll/page?periodYm=2026-11&scopeType=PROJECT&scopeId=900001&pageNo=1&pageSize=20',
    token,
  );
  checker.equal(
    payrollPage.total,
    1,
    'API payroll page shows one project payroll',
  );
  checker.equal(
    Number(payrollPage.list[0].totalGrossAmount),
    Number(target.totalAmount),
    'API payroll gross matches work log total',
  );

  await clickSegmented(stageSegmented, '已进工资');
  const inPayrollRow = await waitForVxeRow(
    page,
    '.work-log-master-pane',
    target.no,
  );
  checker.includes(
    inPayrollRow.text,
    '已确认',
    'confirmed target appears in 已进工资 stage',
  );
  await clickVxeRow(page, '.work-log-master-pane', target.no);
  await waitFor(
    'confirmed target detail loaded in 已进工资',
    async () => {
      const text = compactText(await detailArea.innerText());
      return (
        text.includes(`记工明细（${target.no}）`) &&
        text.includes('已确认') &&
        text.includes('已进工资单')
      );
    },
    { timeoutMs: 15000 },
  );
  const confirmedDetail = await readDescriptions(detailArea);
  checker.equal(
    confirmedDetail['状态'],
    '已确认',
    'confirmed target detail shows 已确认',
  );
  checker.assert(
    Boolean(confirmedDetail['确认时间']) && confirmedDetail['确认时间'] !== '-',
    'confirmed target detail shows 确认时间',
    confirmedDetail['确认时间'],
  );
  await snap(
    page,
    evidenceDir,
    'screenshots/work-log-detail-in-payroll.png',
    checker,
  );

  const returnButton = detailArea
    .locator('button')
    .filter({ hasText: /退回修改/ })
    .first();
  await returnButton.waitFor({ state: 'visible', timeout: 10000 });
  await returnButton.click();
  await confirmPopconfirm(
    page,
    `确认要退回记工单 ${target.no} 吗？将从工资单撤回并解锁「每日签到」修改。`,
    checker,
    'work log return popconfirm',
  );
  await expectToast(
    page,
    '已从工资单撤回并退回「每日签到」，可继续修改',
    checker,
    'work log return toast',
  );
  await waitForVxeRowAbsent(page, '.work-log-master-pane', target.no);

  const returned = await apiGet(
    backendUrl,
    `/admin-api/erp/work-log/get?id=${target.id}`,
    token,
  );
  checker.equal(
    returned.status,
    0,
    'target work log status 0 (草稿) after return',
  );
  checker.assert(
    !returned.confirmTime,
    'target work log confirmTime cleared after return',
    returned.confirmTime,
  );
  checker.assert(
    (returned.items ?? []).every(
      (item) =>
        item.payrollId === null ||
        item.payrollId === undefined ||
        Number(item.payrollId) === 0,
    ),
    'all target work log item payrollIds cleared via API',
    (returned.items ?? []).map((item) => item.payrollId),
  );
  const payrollsAfterReturn = parseDbJson(
    await dbQuery(PROJECT_PAYROLL_QUERY),
    'project payrolls after return',
  );
  checker.recordDb('payrollAfterReturn', payrollsAfterReturn);
  checker.equal(
    payrollsAfterReturn.length,
    0,
    'empty draft payroll removed after return',
  );
  const itemsAfterReturn = parseDbJson(
    await dbQuery(workLogItemPayrollQuery(target.id)),
    'work log items after return',
  );
  checker.assert(
    itemsAfterReturn.length > 0 &&
      itemsAfterReturn.every((item) => item.payrollId === null),
    'all target work log item payrollIds null in DB after return',
    itemsAfterReturn,
  );

  await clickSegmented(stageSegmented, '待确认');
  const returnedRow = await waitForVxeRow(
    page,
    '.work-log-master-pane',
    target.no,
  );
  checker.includes(
    returnedRow.text,
    '草稿',
    'returned target appears in 待确认 stage as 草稿',
  );
  await clickVxeRow(page, '.work-log-master-pane', target.no);
  await waitFor(
    'returned target detail loaded',
    async () => {
      const text = compactText(await detailArea.innerText());
      return (
        text.includes(`记工明细（${target.no}）`) &&
        text.includes('草稿') &&
        text.includes('未进工资单')
      );
    },
    { timeoutMs: 15000 },
  );
  const returnedDetail = await readDescriptions(detailArea);
  checker.equal(
    returnedDetail['状态'],
    '草稿',
    'returned target detail shows 草稿',
  );
  checker.equal(
    returnedDetail['确认时间'],
    '-',
    'returned target detail clears 确认时间',
  );
  await snap(
    page,
    evidenceDir,
    'screenshots/work-log-detail-returned.png',
    checker,
  );

  await navigateViaSidebar(page, ROUTES['daily-record']);
  await page
    .locator('.daily-record-page')
    .waitFor({ state: 'visible', timeout: 15000 });
  await waitForDailyProject(page);
  const taskSegmented = page
    .locator('.daily-record-page .ant-segmented')
    .filter({ hasText: '考勤' })
    .first();
  await clickSegmented(taskSegmented, '考勤');
  await setDailyDate(page, targetDate);
  await waitFor(
    'unlocked daily record loaded',
    async () => {
      const text = compactText(
        await page.locator('.daily-record-page').innerText(),
      );
      const rows = await dailyRows(page).count();
      return rows === 3 && text.includes('考勤：草稿（可编辑）');
    },
    { timeoutMs: 15000 },
  );
  const saveButton = page
    .locator('.daily-record-page button')
    .filter({ hasText: exactMatcher('保存并锁定') })
    .first();
  checker.assert(
    await saveButton.isEnabled(),
    '保存并锁定 enabled after work log return',
    'enabled',
  );
  checker.equal(
    await dailyRow(page, '验收甲').locator('.ant-select-disabled').count(),
    0,
    'attendance select editable after work log return',
  );
  await snap(
    page,
    evidenceDir,
    'screenshots/work-log-detail-daily-record-unlocked.png',
    checker,
  );
}

async function driveErpHome(env) {
  const { backendUrl, checker, evidenceDir, page, token } = env;
  const overviewDefault = await apiGet(
    backendUrl,
    '/admin-api/erp/overview/summary?projectId=900001',
    token,
  );
  const overviewAll = await apiGet(
    backendUrl,
    '/admin-api/erp/overview/summary',
    token,
  );
  checker.apiReadbacks.overviewDefault = overviewDefault;
  checker.apiReadbacks.overviewAll = overviewAll;

  if (new URL(page.url()).pathname !== ROUTES['erp-home']) {
    await navigateViaSidebar(page, ROUTES['erp-home']);
  } else {
    await collapseAiDock(page);
  }
  await page
    .locator('h1')
    .filter({ hasText: exactMatcher('概览') })
    .waitFor({ state: 'visible', timeout: 15000 });
  await page
    .locator('button')
    .filter({ hasText: FIXTURE.project.name })
    .first()
    .waitFor({ state: 'visible', timeout: 15000 });
  await waitFor(
    'erp-home default project overview loaded',
    async () => {
      const text = compactText(await page.locator('body').innerText());
      return (
        text.includes('(已筛选)') &&
        text.includes('近 6 个月采购入库（全部项目）') &&
        text.includes('记工单待确认')
      );
    },
    { timeoutMs: 15000 },
  );
  checker.equal(
    new URL(page.url()).pathname,
    ROUTES['erp-home'],
    'reached erp-home overview',
  );

  const pageText = compactText(await page.locator('body').innerText());
  const kpi = overviewDefault?.kpi ?? {};
  const expectedAttendance = Number(kpi.todayAttendance ?? 0);
  const expectedActiveWorkers = Number(kpi.workerActive ?? 0);
  checker.includes(pageText, '在建项目 3', 'KPI active projects 3');
  checker.includes(
    pageText,
    '共 3 个，未开工 0 个',
    'KPI total/not-started projects',
  );
  checker.includes(
    pageText,
    `今日出勤 ${expectedAttendance} 人`,
    'KPI today attendance matches API',
  );
  checker.includes(
    pageText,
    `在职工人 ${expectedActiveWorkers} 人`,
    'KPI active workers matches API',
  );
  checker.includes(
    pageText,
    '本月采购入库 ¥0.00',
    'KPI month purchase in amount ¥0.00',
  );
  checker.includes(
    pageText,
    '本月每日计量产值 ¥0.00',
    'KPI month daily measure amount ¥0.00',
  );

  // Split todo inbox check (finance redline vs business/AI)
  checker.includes(
    pageText,
    '待人工确认（财务红线）',
    'finance redline todo column visible',
  );
  checker.includes(
    pageText,
    '业务待办与 AI 待复核',
    'business/AI todo column visible',
  );
  const financeSection = page
    .locator('div')
    .filter({ hasText: '待人工确认（财务红线）' })
    .filter({ hasText: '当前无待处理项' })
    .first();
  checker.assert(
    (await financeSection.count()) > 0,
    'finance redline column shows 当前无待处理项 on clean seed',
    'visible',
  );
  const workLogTodoBtn = page
    .locator('button')
    .filter({ hasText: '记工单待确认' })
    .first();
  checker.includes(
    compactText(await workLogTodoBtn.innerText()),
    '1',
    'WORK_LOG_PENDING todo tag shows 1',
  );

  // Expand / collapse zero-count todos
  const expandZerosBtn = page
    .locator('button')
    .filter({ hasText: '展开全部（' })
    .first();
  await expandZerosBtn.waitFor({ state: 'visible', timeout: 5000 });
  await expandZerosBtn.click();
  await page
    .locator('button')
    .filter({ hasText: exactMatcher('收起零项') })
    .waitFor({ state: 'visible', timeout: 5000 });
  const expandedText = compactText(await page.locator('body').innerText());
  checker.includes(
    expandedText,
    '付款待审批/过账',
    'zero-count finance todo visible after expand',
  );
  checker.includes(
    expandedText,
    'AI 录入待复核',
    'zero-count AI todo visible after expand',
  );
  await page
    .locator('button')
    .filter({ hasText: exactMatcher('收起零项') })
    .click();
  await page
    .locator('button')
    .filter({ hasText: '展开全部（' })
    .waitFor({ state: 'visible', timeout: 5000 });

  // Projects table & default project marker
  for (const projectName of [
    FIXTURE.project.name,
    FIXTURE.emptyProject.name,
    FIXTURE.fullMonthProject.name,
  ]) {
    checker.includes(
      pageText,
      projectName,
      `overview projects table lists ${projectName}`,
    );
  }
  checker.includes(
    compactText(
      await page
        .locator('button')
        .filter({ hasText: FIXTURE.project.name })
        .first()
        .innerText(),
    ),
    '(已筛选)',
    'default project marked (已筛选) on entry',
  );
  checker.includes(
    pageText,
    '近 6 个月采购入库（全部项目）',
    'chart title notes 全部项目 when filtered to single project',
  );
  checker.includes(pageText, '甲供有货品项', 'owner A stock card visible');
  checker.includes(pageText, '自购有货品项', 'owner B stock card visible');
  checker.includes(pageText, '快捷入口', 'quick entries section visible');
  await snap(page, evidenceDir, 'screenshots/erp-home-overview.png', checker);

  // Filter to empty project via table click
  const emptyOverview = await apiGet(
    backendUrl,
    '/admin-api/erp/overview/summary?projectId=900002',
    token,
  );
  checker.apiReadbacks.overviewEmpty = emptyOverview;
  const emptyWorkLogPending = (emptyOverview?.todos ?? []).find(
    (item) => item.key === 'WORK_LOG_PENDING',
  )?.count;
  checker.equal(
    Number(emptyWorkLogPending ?? -1),
    0,
    'API WORK_LOG_PENDING is 0 for empty project 900002',
  );

  const emptyProjectBtn = page
    .locator('table button')
    .filter({ hasText: FIXTURE.emptyProject.name })
    .first();
  await emptyProjectBtn.click();
  await waitFor(
    'overview filtered to empty project',
    async () => {
      const btnText = compactText(await emptyProjectBtn.innerText());
      const bodyText = compactText(await page.locator('body').innerText());
      return (
        btnText.includes('(已筛选)') && !bodyText.includes('记工单待确认')
      );
    },
    { timeoutMs: 10000 },
  );
  checker.assert(
    true,
    'switching to empty project hides WORK_LOG_PENDING todo',
    FIXTURE.emptyProject.name,
  );

  // Click empty project again to clear filter (all projects)
  await emptyProjectBtn.click();
  await waitFor(
    'overview cleared to all projects',
    async () => {
      const bodyText = compactText(await page.locator('body').innerText());
      return (
        !bodyText.includes('(已筛选)') &&
        !bodyText.includes('近 6 个月采购入库（全部项目）') &&
        bodyText.includes('记工单待确认')
      );
    },
    { timeoutMs: 10000 },
  );
  checker.assert(
    true,
    'clearing project filter restores all-projects chart title and todo',
    'all projects',
  );

  // Restore default project filter
  await page
    .locator('table button')
    .filter({ hasText: FIXTURE.project.name })
    .first()
    .click();
  await waitFor(
    'overview restored to default project',
    async () => {
      const btnText = compactText(
        await page
          .locator('table button')
          .filter({ hasText: FIXTURE.project.name })
          .first()
          .innerText(),
      );
      return btnText.includes('(已筛选)');
    },
    { timeoutMs: 10000 },
  );

  // PR 4: AI assistant context bar & route-aware quick prompts (no LLM required)
  await ensureAiDockState(page, true);
  const dock = page.locator('[data-layout-region="ai-assistant-dock"]').first();
  await waitFor(
    'AI assistant context summary populated on erp-home',
    async () => {
      const text = compactText(await dock.innerText());
      return text.includes(`当前上下文：${FIXTURE.project.name} · 概览`);
    },
    { timeoutMs: 10000 },
  );
  checker.includes(
    compactText(await dock.innerText()),
    `当前上下文：${FIXTURE.project.name} · 概览`,
    'AI context bar tracks default project and route title on erp-home',
  );
  const contextCheckbox = dock
    .locator('label')
    .filter({ hasText: '附带当前页上下文' })
    .locator('input[type="checkbox"]')
    .first();
  checker.assert(
    await contextCheckbox.isChecked(),
    '附带当前页上下文 checked by default',
    'checked',
  );
  checker.includes(
    compactText(await dock.innerText()),
    '在建项目概况',
    'default quick prompt 在建项目概况 visible',
  );
  checker.includes(
    compactText(await dock.innerText()),
    '我的待办指引',
    'default quick prompt 我的待办指引 visible',
  );
  await snap(page, evidenceDir, 'screenshots/erp-home-ai-context.png', checker);

  // Navigate to daily-record while keeping AI dock open to verify route-aware prompts
  await navigateViaSidebar(page, ROUTES['daily-record'], { keepAiDock: true });
  await page
    .locator('.daily-record-page')
    .waitFor({ state: 'visible', timeout: 15000 });
  await waitFor(
    'AI assistant context updates for daily-record',
    async () => {
      const text = compactText(await dock.innerText());
      return (
        text.includes('每日考勤餐费') &&
        text.includes('核对考勤餐费') &&
        text.includes('登记今日打卡(带图)')
      );
    },
    { timeoutMs: 10000 },
  );
  checker.assert(
    true,
    'AI context bar and quick prompts switch for /erp/labor/daily-record',
    '每日考勤餐费',
  );
  const imgPromptBtn = dock
    .locator('button')
    .filter({ hasText: '登记今日打卡(带图)' })
    .first();
  await imgPromptBtn.click();
  const textarea = dock.locator('textarea').first();
  checker.equal(
    await textarea.inputValue(),
    '请按默认流程登记今日打卡',
    'image quick prompt fills textarea without auto-send',
  );
  checker.includes(
    compactText(await dock.innerText()),
    '请粘贴或点击回形针上传今日打卡合照后再发送',
    'image quick prompt displays upload hint',
  );
  await dock.locator('button[aria-label="关闭图片提示"]').click();
  await textarea.fill('');
  await ensureAiDockState(page, false);
}

const FEATURE_DRIVERS = {
  'attendance-meal-matrix': driveAttendanceMealMatrix,
  'daily-record': driveDailyRecord,
  'erp-home': driveErpHome,
  'meal-record': driveMealRecord,
  'work-log-detail': driveWorkLogDetail,
};

export async function driveFeatures({
  credentials,
  dbQuery,
  features,
  manifest,
  runId,
}) {
  const requested =
    Array.isArray(features) && features.length > 0
      ? features
      : ['attendance-meal-matrix'];
  const unknown = requested.filter(
    (feature) => !SUPPORTED_FEATURES.includes(feature),
  );
  if (unknown.length > 0) {
    throw new Error(
      `Unknown feature(s): ${unknown.join(', ')}. Supported: ${SUPPORTED_FEATURES.join(', ')}`,
    );
  }

  const evidenceDir = manifest.evidenceDir;
  const frontendUrl = manifest.urls.frontend;
  const backendUrl = manifest.urls.backend;
  const secrets = [credentials.password];
  const report = {
    command: 'drive',
    evidenceDir,
    features: requested,
    knownProductIssues: KNOWN_PRODUCT_ISSUES,
    ok: false,
    results: {},
    runId,
    startedAt: new Date().toISOString(),
  };
  const writeReport = () => {
    report.updatedAt = new Date().toISOString();
    writeEvidenceJson(evidenceDir, 'drive.json', report);
  };
  writeReport();

  const browser = await launchBrowser();
  const context = await newBrowserContext(browser);
  const page = await context.newPage();
  let currentFeature = null;
  let currentChecker = null;
  try {
    const token = await apiLogin(backendUrl, credentials);
    await loginViaUi(page, frontendUrl, credentials);
    await page.waitForTimeout(400);
    await collapseAiDock(page);
    report.auth = {
      backendApiTokenObtained: Boolean(token),
      uiLoginVerified: !new URL(page.url()).pathname.startsWith('/auth/login'),
    };

    for (const feature of requested) {
      currentFeature = feature;
      currentChecker = new FeatureChecker(feature);
      const env = {
        backendUrl,
        checker: currentChecker,
        dbQuery,
        evidenceDir,
        frontendUrl,
        manifest,
        page,
        runId,
        token,
      };
      try {
        await FEATURE_DRIVERS[feature](env);
        report.results[feature] = currentChecker.summary();
        writeReport();
      } catch (error) {
        const message = stripSecrets(error?.message ?? String(error), secrets);
        report.results[feature] = {
          ...currentChecker.summary(),
          error: message,
          ok: false,
        };
        writeReport();
        throw error;
      }
      currentFeature = null;
      currentChecker = null;
    }

    report.ok = true;
    report.finishedAt = new Date().toISOString();
    writeReport();
    return {
      command: 'drive',
      evidenceDir,
      features: requested,
      ok: true,
      results: report.results,
      runId,
    };
  } catch (error) {
    const message = stripSecrets(error?.message ?? String(error), secrets);
    report.ok = false;
    report.error = message;
    report.finishedAt = new Date().toISOString();
    if (currentFeature && !report.results[currentFeature]) {
      report.results[currentFeature] = {
        ...(currentChecker?.summary() ?? {
          checks: [],
          feature: currentFeature,
          ok: false,
          screenshots: [],
        }),
        error: message,
        ok: false,
      };
    }
    writeReport();
    throw new Error(message);
  } finally {
    await context.close().catch(() => {});
    await browser.close().catch(() => {});
  }
}
