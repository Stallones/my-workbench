import type { ErpAiApi } from '#/api/erp/ai';

export interface ParsedMemorySections {
  section1Rows: ErpAiApi.MemoryTableRow[];
  section2Rows: ErpAiApi.MemoryTableRow[];
  section3Rows: ErpAiApi.MemoryTableRow[];
  section4Rules: string[];
}

export interface MemorySectionConfig {
  headers: string[];
  heading: string;
  section: 1 | 2 | 3;
  title: string;
  typeOptions: Array<{ label: string; value: string }>;
}

export const MEMORY_SECTION_CONFIGS: Record<1 | 2 | 3, MemorySectionConfig> = {
  1: {
    section: 1,
    heading: '## 1. 人员与班组映射',
    title: '1. 人员与班组映射',
    headers: [
      '口语/别名',
      '类型',
      '目标ID',
      '标准名称',
      '备注/习惯口径',
      '更新日期',
    ],
    typeOptions: [
      { label: '工人 (WORKER)', value: 'WORKER' },
      { label: '班组 (TEAM)', value: 'TEAM' },
      { label: '员工 (USER)', value: 'USER' },
    ],
  },
  2: {
    section: 2,
    heading: '## 2. 供应商与物料目录映射',
    title: '2. 供应商与物料目录映射',
    headers: [
      '常见叫法/单据写法',
      '类型',
      '目标ID',
      '标准名称/规格',
      '换算/备注',
      '更新日期',
    ],
    typeOptions: [
      { label: '物料目录 (CATALOG)', value: 'CATALOG' },
      { label: '供应商 (SUPPLIER)', value: 'SUPPLIER' },
      { label: '仓库 (WAREHOUSE)', value: 'WAREHOUSE' },
    ],
  },
  3: {
    section: 3,
    heading: '## 3. 计价清单与合同清单映射',
    title: '3. 计价清单与合同清单映射',
    headers: [
      '现场简称',
      '目标类型',
      '目标ID',
      '清单编码与名称',
      '单位/计价说明',
      '更新日期',
    ],
    typeOptions: [
      { label: '计价清单 (PRICING_ITEM)', value: 'PRICING_ITEM' },
      { label: '合同清单 (CONTRACT_ITEM)', value: 'CONTRACT_ITEM' },
      { label: '清单项 (BOQ)', value: 'BOQ' },
    ],
  },
};

function cleanCell(value?: string): string {
  if (!value) {
    return '';
  }
  return value.replaceAll('|', '/').replaceAll(/\r?\n/g, ' ').trim();
}

function isTableHeaderOrSeparator(trimmed: string): boolean {
  if (/^\|[\s\-:|]+\|$/.test(trimmed)) {
    return true;
  }
  return (
    trimmed.includes('口语/别名') ||
    trimmed.includes('常见叫法/单据写法') ||
    trimmed.includes('现场简称')
  );
}

function parseTableRow(line: string): ErpAiApi.MemoryTableRow | null {
  let inner = line;
  if (inner.startsWith('|')) {
    inner = inner.slice(1);
  }
  if (inner.endsWith('|')) {
    inner = inner.slice(0, -1);
  }
  const cells = inner.split('|').map((item) => item.trim());
  if (cells.length === 0 || !cells[0]) {
    return null;
  }
  return {
    key: cells[0] ?? '',
    type: cells[1] ?? '',
    targetId: cells[2] ?? '',
    standardName: cells[3] ?? '',
    remark: cells[4] ?? '',
    updateDate: cells[5] ?? '',
  };
}

/** 前端实时解析记忆 Markdown 为 4 节结构化数据（与后端 MemoryMarkdownEngine 口径一致） */
export function parseMemoryMarkdown(rawContent: string): ParsedMemorySections {
  const section1Rows: ErpAiApi.MemoryTableRow[] = [];
  const section2Rows: ErpAiApi.MemoryTableRow[] = [];
  const section3Rows: ErpAiApi.MemoryTableRow[] = [];
  const section4Rules: string[] = [];

  let currentSection = 0;
  const lines = (rawContent || '').split(/\r?\n/);

  for (const line of lines) {
    const trimmed = line.trim();
    if (trimmed.startsWith('## 1.')) {
      currentSection = 1;
      continue;
    }
    if (trimmed.startsWith('## 2.')) {
      currentSection = 2;
      continue;
    }
    if (trimmed.startsWith('## 3.')) {
      currentSection = 3;
      continue;
    }
    if (trimmed.startsWith('## 4.')) {
      currentSection = 4;
      continue;
    }
    if (trimmed.startsWith('## ')) {
      currentSection = 0;
      continue;
    }

    if (currentSection >= 1 && currentSection <= 3) {
      if (trimmed.startsWith('|') && !isTableHeaderOrSeparator(trimmed)) {
        const row = parseTableRow(trimmed);
        if (row && row.key) {
          if (currentSection === 1) {
            section1Rows.push(row);
          } else if (currentSection === 2) {
            section2Rows.push(row);
          } else {
            section3Rows.push(row);
          }
        }
      }
    } else if (
      currentSection === 4 &&
      (trimmed.startsWith('- ') || trimmed.startsWith('* '))
    ) {
      const rule = trimmed.slice(2).trim();
      if (rule) {
        section4Rules.push(rule);
      }
    }
  }

  return { section1Rows, section2Rows, section3Rows, section4Rules };
}

function formatTableRowLine(row: ErpAiApi.MemoryTableRow): string {
  return `| ${[
    cleanCell(row.key),
    cleanCell(row.type),
    cleanCell(row.targetId),
    cleanCell(row.standardName),
    cleanCell(row.remark),
    cleanCell(row.updateDate),
  ].join(' | ')} |`;
}

function buildSectionTableLines(
  section: 1 | 2 | 3,
  rows: ErpAiApi.MemoryTableRow[],
): string[] {
  const cfg = MEMORY_SECTION_CONFIGS[section];
  return [
    cfg.heading,
    `| ${cfg.headers.join(' | ')} |`,
    '|---|---|---|---|---|---|',
    ...rows.map((row) => formatTableRowLine(row)),
  ];
}

/** 将结构化 4 节内容同步回标准 Markdown 模板（保留文首标题与元信息） */
export function replaceMemorySectionsInMarkdown(
  rawContent: string,
  scope: string,
  title: string,
  sections: ParsedMemorySections,
): string {
  const lines = (rawContent || '').split(/\r?\n/);
  const preamble: string[] = [];
  for (const line of lines) {
    if (line.trim().startsWith('## ')) {
      break;
    }
    preamble.push(line);
  }
  while (preamble.length > 0 && preamble[preamble.length - 1]?.trim() === '') {
    preamble.pop();
  }
  if (preamble.length === 0) {
    const headingLabel =
      scope === 'global'
        ? '全局记忆（scope: global）'
        : `项目记忆：${title || scope}（scope: ${scope}）`;
    preamble.push(`# ${headingLabel}`, '', '> 最后更新：- | 更新人：-');
  }

  const out: string[] = [
    ...preamble,
    '',
    ...buildSectionTableLines(1, sections.section1Rows),
    '',
    ...buildSectionTableLines(2, sections.section2Rows),
    '',
    ...buildSectionTableLines(3, sections.section3Rows),
    '',
    '## 4. 业务规则与习惯',
    ...sections.section4Rules.map(
      (rule) => `- ${rule.replaceAll(/\r?\n/g, ' ').trim()}`,
    ),
    '',
  ];
  return out.join('\n');
}
