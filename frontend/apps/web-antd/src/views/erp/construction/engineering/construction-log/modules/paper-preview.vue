<script lang="ts" setup>
import type { ErpConstructionLogApi } from '#/api/erp/construction/construction-log';

import { computed } from 'vue';

import dayjs from 'dayjs';

import {
  buildPaperMaterialColumns,
  formatQuantityDisplay,
  getOptionalColumnValue,
  toDateString,
  WEATHER_OPTIONS,
} from '../data';

defineOptions({ name: 'ConstructionLogPaperPreview' });

const props = defineProps<{
  log?: Partial<ErpConstructionLogApi.ConstructionLog>;
}>();

const formattedCnDate = computed(() => {
  const dateStr = toDateString(props.log?.logDate);
  if (!dateStr) {
    return '';
  }
  const d = dayjs(dateStr);
  return d.isValid() ? d.format('YYYY年MM月DD日') : dateStr;
});

const weatherSet = computed(() => new Set(props.log?.weatherTypes || []));

const materials = computed(() => props.log?.materials || []);

const page2Columns = computed(() =>
  buildPaperMaterialColumns(props.log?.materialOptionalColumns),
);

function resolvePaperCellText(
  item: ErpConstructionLogApi.ConstructionLogMaterial,
  col: ReturnType<typeof buildPaperMaterialColumns>[number],
  idx: number,
): string {
  if (col.optional) {
    return getOptionalColumnValue(item, col.optional);
  }
  switch (col.fixedKey) {
    case 'date': {
      return item.arrivalDateText || '';
    }
    case 'name': {
      return item.materialName || '';
    }
    case 'qty': {
      return formatQuantityDisplay(item.quantity);
    }
    case 'seq': {
      return String(idx + 1);
    }
    case 'unit': {
      return item.unit || '';
    }
    default: {
      return '';
    }
  }
}

function isRedHighlightCell(
  item: ErpConstructionLogApi.ConstructionLogMaterial,
  col: ReturnType<typeof buildPaperMaterialColumns>[number],
): boolean {
  if (!col.optional?.redWhenValue || item.strikethrough) {
    return false;
  }
  return getOptionalColumnValue(item, col.optional) === col.optional.redWhenValue;
}
</script>

<template>
  <div v-if="log" class="mx-auto flex max-w-[740px] flex-col gap-5">
    <!-- 第 1 页：施工日志主表 -->
    <div class="paper-sheet">
      <div class="mb-3 text-center text-[22px] font-bold tracking-widest">
        施工日志
      </div>

      <div class="mb-1.5 flex items-center justify-between text-[12.5px]">
        <span>编号：{{ log.logNo || 'HFL-WX-2026-001' }}</span>
        <span>日期：{{ formattedCnDate }}</span>
      </div>

      <table class="log-table w-full border-collapse text-[12.5px]">
        <colgroup>
          <col style="width: 18%" />
          <col style="width: 34%" />
          <col style="width: 16%" />
          <col style="width: 32%" />
        </colgroup>
        <tbody>
          <tr>
            <td class="label-cell">工程名称</td>
            <td colspan="3" class="value-cell text-center">
              {{ log.engineeringName || '' }}
            </td>
          </tr>
          <tr>
            <td class="label-cell">施工单位</td>
            <td colspan="3" class="value-cell text-center">
              {{ log.constructionUnit || '' }}
            </td>
          </tr>
          <tr>
            <td class="label-cell">施工人员</td>
            <td class="value-cell text-center">
              {{
                log.workerCount !== undefined && log.workerCount !== null
                  ? `${log.workerCount}人`
                  : ''
              }}
            </td>
            <td class="label-cell">管理人员</td>
            <td class="value-cell text-center">
              {{
                log.managerCount !== undefined && log.managerCount !== null
                  ? `${log.managerCount}人`
                  : ''
              }}
            </td>
          </tr>
          <tr>
            <td class="label-cell">施工机械</td>
            <td
              colspan="3"
              class="value-cell whitespace-pre-wrap"
              :class="
                (log.machineryDesc || '').includes('\n')
                  ? 'text-left'
                  : 'text-center'
              "
            >
              {{ log.machineryDesc || '' }}
            </td>
          </tr>
          <tr>
            <td class="label-cell">天气</td>
            <td colspan="3" class="value-cell">
              <div class="flex flex-wrap items-center gap-x-3 gap-y-1">
                <span
                  v-for="w in WEATHER_OPTIONS"
                  :key="w.value"
                  class="inline-flex items-center gap-1"
                >
                  <span
                    class="inline-flex size-3.5 items-center justify-center border border-black text-[10px] leading-none"
                  >
                    {{ weatherSet.has(w.value) ? '✓' : '' }}
                  </span>
                  <span>{{ w.label }}</span>
                </span>
                <span class="ml-2">
                  气温：
                  <span class="temp-blank">{{ log.tempMin?.trim() || '' }}</span>
                  ℃至
                  <span class="temp-blank">{{ log.tempMax?.trim() || '' }}</span>
                  ℃
                </span>
              </div>
            </td>
          </tr>
          <tr>
            <td class="label-cell h-[78px]">
              当日到货
              <br />
              材料设备
            </td>
            <td
              colspan="3"
              class="value-cell h-[78px] whitespace-pre-wrap"
              :class="
                (log.dailyArrivalText || '/').trim() === '/'
                  ? 'text-center align-middle'
                  : 'text-left align-top'
              "
            >
              {{ log.dailyArrivalText?.trim() || '/' }}
            </td>
          </tr>
          <tr>
            <td class="label-cell h-[78px]">总体进度</td>
            <td
              colspan="3"
              class="value-cell h-[78px] whitespace-pre-wrap align-top"
            >
              {{ log.overallProgress || '' }}
            </td>
          </tr>
          <tr>
            <td class="label-cell h-[132px]">
              今日工作
              <br />
              完成情况
            </td>
            <td
              colspan="3"
              class="value-cell h-[132px] whitespace-pre-wrap align-top"
            >
              {{ log.todayWorkSummary || '' }}
            </td>
          </tr>
          <tr>
            <td class="label-cell h-[112px]">
              明日
              <br />
              工作计划
            </td>
            <td
              colspan="3"
              class="value-cell h-[112px] whitespace-pre-wrap align-top"
            >
              {{ log.tomorrowWorkPlan || '' }}
            </td>
          </tr>
          <tr>
            <td class="label-cell h-[100px] text-[#d93025]">
              现场需协调
              <br />
              解决事项及
              <br />
              紧前工作
            </td>
            <td
              colspan="3"
              class="value-cell h-[100px] whitespace-pre-wrap align-top"
            >
              {{ log.coordinationIssues || '' }}
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <!-- 第 2 页：材料构配件设备到货情况汇总表 -->
    <div class="paper-sheet">
      <div class="mb-2.5 text-center text-[15px] font-bold">
        材料构配件设备到货情况汇总表
      </div>

      <table class="log-table w-full border-collapse text-[12px]">
        <colgroup>
          <col
            v-for="col in page2Columns"
            :key="col.key"
            :style="{ width: col.widthPercent }"
          />
        </colgroup>
        <thead>
          <tr>
            <th v-for="col in page2Columns" :key="col.key" class="mat-th">
              {{ col.label }}
            </th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="materials.length === 0">
            <td
              :colspan="page2Columns.length"
              class="mat-td py-5 text-center text-gray-500"
            >
              暂无材料到货记录
            </td>
          </tr>
          <tr
            v-for="(item, idx) in materials"
            :key="item.id ?? idx"
            :class="item.strikethrough ? 'text-[#d93025] line-through' : ''"
          >
            <td
              v-for="col in page2Columns"
              :key="col.key"
              class="mat-td text-center"
              :class="isRedHighlightCell(item, col) ? 'text-[#d93025]' : ''"
            >
              {{ resolvePaperCellText(item, col, idx) }}
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<style scoped>
.paper-sheet {
  padding: 32px 36px;
  font-family: SimSun, 'Songti SC', 'Noto Serif CJK SC', serif;
  color: #111;
  background: #fff;
  border: 1px solid #d9d9d9;
  box-shadow: 0 2px 10px rgb(0 0 0 / 8%);
}

.log-table td,
.log-table th {
  border: 1px solid #3c3c3c;
}

.label-cell {
  padding: 6px 8px;
  line-height: 1.45;
  text-align: center;
  vertical-align: middle;
}

.value-cell {
  padding: 7px 10px;
  line-height: 1.5;
}

.temp-blank {
  display: inline-block;
  min-width: 34px;
  padding: 0 4px;
  text-align: center;
  border-bottom: 1px solid #111;
}

.mat-th {
  padding: 5px 4px;
  font-weight: 700;
  text-align: center;
  vertical-align: middle;
}

.mat-td {
  padding: 4px 5px;
  line-height: 1.35;
  vertical-align: middle;
}
</style>
