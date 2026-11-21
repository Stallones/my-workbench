<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { Tag } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getProjectCostPage } from '#/api/erp/construction/finance';

import { formatMoney } from '../constants';
import {
  getCostDirectionLabel,
  getSignedCostAmount,
  useGridColumns,
  useGridFormSchema,
} from './data';

/** 项目成本台账 */
defineOptions({ name: 'ErpConstructionFinanceProjectCostContent' });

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
          return await getProjectCostPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
          });
        },
      },
    },
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    showFooter: true,
    footerMethod: ({ columns, data }) => {
      const total = data.reduce(
        (sum, row) => sum + getSignedCostAmount(row),
        0,
      );
      return [
        columns.map((_column, index) =>
          index === 0 ? `本页净成本合计：${formatMoney(total)}` : null,
        ),
      ];
    },
    toolbarConfig: {
      refresh: true,
      search: true,
      custom: true,
    },
  } as VxeTableGridOptions<ErpConstructionFinanceApi.ProjectCost>,
});

/** 供聚合页「项目毛利 → 成本额」页内下钻：预填项目/成本类型并刷新 */
defineExpose({
  async applyFilter(filter: { costType?: string; projectId?: number }) {
    await gridApi.formApi?.setValues(filter);
    const values = await gridApi.formApi?.getValues();
    if (values) {
      gridApi.formApi?.setLatestSubmissionValues(values);
    }
    await gridApi.reload();
  },
});
</script>

<template>
  <div class="flex h-full min-h-0 flex-col gap-2">
    <div class="min-h-0 flex-1">
      <Grid table-title="项目成本台账">
        <template #direction="{ row }">
          <Tag :color="Number(row.direction ?? 1) === -1 ? 'error' : 'success'">
            {{ getCostDirectionLabel(row.direction) }}
          </Tag>
        </template>
        <template #amount="{ row }">
          <span
            :class="
              getSignedCostAmount(row) < 0 || Number(row.direction ?? 1) === -1
                ? 'text-red-500'
                : ''
            "
          >
            {{ formatMoney(getSignedCostAmount(row)) }}
          </span>
        </template>
      </Grid>
    </div>
    <div class="shrink-0 px-3 pb-2 text-xs text-gray-500">
      底部「本页净成本合计」为当前页前端
      reduce（金额已带方向符号，不再二次乘方向）；全量核对请结合项目/成本类型/日期筛选。
      历史返工（REWORK）/分包（SUBCONTRACT）成本仍会回显，但不属于本阶段 6
      类有效成本筛选口径。
    </div>
  </div>
</template>
