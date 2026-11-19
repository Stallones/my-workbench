<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { nextTick, ref } from 'vue';

import { Page } from '@vben/common-ui';
import { formatDateTime } from '@vben/utils';

import { Descriptions } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getWorkLog, getWorkLogPage } from '#/api/erp/construction/labor';
import { DictTag } from '#/components/dict-tag';

import { useResizablePane } from '../../shared/use-resizable-pane';
import { ERP_LABOR_DICT, formatMoney, toDateString } from '../constants';
import { useGridColumns, useGridFormSchema, useItemColumns } from './data';

defineOptions({ name: 'ErpConstructionLaborWorkLogDetail' });

/** 当前选中的记工单（详情） */
const selectedLog = ref<ErpConstructionLaborApi.WorkLog>();
/** 明细加载状态 */
const detailLoading = ref(false);
/** 明细请求序号，用于丢弃过期响应 */
let detailRequestSeq = 0;

/** 主表高度（可拖拽调整），默认约占可视区 42% */
const {
  paneHeight: masterHeight,
  setSplitContainer,
  handleDividerPointerDown,
} = useResizablePane({
  storageKey: 'erp:work-log-detail:master-height',
  defaultRatio: 0.42,
  minHeight: 220,
  bottomMinHeight: 220,
});

/** 记工明细表格 */
const [ItemGrid, itemGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: useItemColumns(),
    data: [],
    height: 'auto',
    border: true,
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    pagerConfig: {
      enabled: false,
    },
    toolbarConfig: {
      enabled: false,
    },
  } as VxeTableGridOptions<ErpConstructionLaborApi.WorkLogItem>,
});

/** 选中记工单：按 id 查询详情并刷新明细子表 */
async function selectLog(row: ErpConstructionLaborApi.WorkLog) {
  if (!row.id) {
    return;
  }
  const requestSeq = ++detailRequestSeq;
  detailLoading.value = true;
  // 切换单据时先清空旧详情，避免加载期间头部与高亮行不一致
  if (selectedLog.value?.id !== row.id) {
    selectedLog.value = undefined;
    await itemGridApi.grid?.reloadData([]);
  }
  try {
    const detail = await getWorkLog(row.id);
    // 快速切换行时丢弃过期响应，避免明细串单
    if (requestSeq !== detailRequestSeq) {
      return;
    }
    selectedLog.value = detail;
    await nextTick();
    await itemGridApi.grid?.reloadData(detail.items ?? []);
  } catch {
    if (requestSeq === detailRequestSeq) {
      selectedLog.value = undefined;
      await itemGridApi.grid?.reloadData([]);
    }
  } finally {
    if (requestSeq === detailRequestSeq) {
      detailLoading.value = false;
    }
  }
}

const [Grid, gridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useGridFormSchema(),
  },
  gridOptions: {
    columns: useGridColumns(),
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          const { workDateRange, ...rest } = (formValues ??
            {}) as ErpConstructionLaborApi.WorkLogPageParam;
          const params: ErpConstructionLaborApi.WorkLogPageParam = {
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...rest,
          };
          // 区间仅在开头、结尾都选择时传给后端
          const [rangeBegin, rangeEnd] = workDateRange ?? [];
          if (rangeBegin && rangeEnd) {
            params.workDateRange = [rangeBegin, rangeEnd];
          }
          const result = await getWorkLogPage(params);
          return result;
        },
      },
    },
    rowConfig: {
      keyField: 'id',
      isHover: true,
      isCurrent: true,
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpConstructionLaborApi.WorkLog>,
  gridEvents: {
    cellClick: ({ row }: { row: ErpConstructionLaborApi.WorkLog }) => {
      selectLog(row);
    },
    // 数据落表后同步详情：保留仍在列表中的选中行，否则选中第一行
    dataChange: ({
      visibleData,
    }: {
      visibleData?: ErpConstructionLaborApi.WorkLog[];
    }) => {
      const rows = visibleData ?? [];
      const currentId = selectedLog.value?.id;
      if (currentId && rows.some((row) => row.id === currentId)) {
        return;
      }
      const firstRow = rows[0];
      if (!firstRow?.id) {
        // 筛选/翻页后没有数据：清空详情，避免展示旧单
        detailRequestSeq++;
        selectedLog.value = undefined;
        detailLoading.value = false;
        itemGridApi.grid?.reloadData([]);
        return;
      }
      gridApi.grid?.setCurrentRow?.(firstRow);
      selectLog(firstRow);
    },
  },
});
</script>

<template>
  <Page auto-content-height>
    <div :ref="setSplitContainer" class="flex h-full min-h-0 flex-col">
      <!-- 主表：全部状态的记工单，默认不筛状态；高度可拖拽调整 -->
      <div
        class="work-log-master-pane shrink-0"
        :style="{
          height: `${masterHeight}px`,
          maxHeight: 'calc(100% - 232px)',
          minHeight: '220px',
        }"
      >
        <Grid table-title="记工单列表" />
      </div>

      <!-- 拖拽分隔条 -->
      <div
        class="work-log-detail-divider group flex h-3 shrink-0 cursor-row-resize items-center justify-center"
        role="separator"
        aria-orientation="horizontal"
        title="拖动调整主表高度"
        @pointerdown="handleDividerPointerDown"
      >
        <span
          class="h-1 w-16 rounded-full bg-gray-300 transition-colors group-hover:bg-blue-500"
        ></span>
      </div>

      <!-- 明细区：单头信息 + 记工明细，只读 -->
      <div class="flex min-h-0 flex-1 flex-col rounded-md bg-card p-4">
        <Descriptions
          v-if="selectedLog"
          bordered
          size="small"
          :column="3"
          class="shrink-0"
        >
          <Descriptions.Item label="记工单号">
            {{ selectedLog.no || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="项目">
            {{ selectedLog.projectName || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="记工日期">
            {{ toDateString(selectedLog.workDate) ?? '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="天气">
            {{ selectedLog.weather || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="状态">
            <DictTag
              :type="ERP_LABOR_DICT.WORK_LOG_STATUS"
              :value="selectedLog.status"
            />
          </Descriptions.Item>
          <Descriptions.Item label="记工员">
            {{ selectedLog.recorderUserName || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="确认时间">
            {{ formatDateTime(selectedLog.confirmTime) || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="合计金额">
            {{ formatMoney(selectedLog.totalAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="备注">
            {{ selectedLog.remark || '-' }}
          </Descriptions.Item>
        </Descriptions>

        <div class="relative mt-3 min-h-0 flex-1">
          <ItemGrid class="h-full" />
          <div
            v-if="!selectedLog && !detailLoading"
            class="absolute inset-0 z-10 flex items-center justify-center rounded-md bg-card text-sm text-gray-500"
          >
            请选择记工单
          </div>
          <div
            v-if="detailLoading"
            class="absolute inset-0 z-10 flex items-center justify-center rounded-md bg-card text-sm text-gray-500"
          >
            加载中...
          </div>
        </div>
      </div>
    </div>
  </Page>
</template>
