<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpStockAuxConsumeApi } from '#/api/erp/stock/aux-consume';

import { ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';
import { erpCountInputFormatter } from '@vben/utils';

import { message, Tag } from 'ant-design-vue';

import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getAuxConsumePage, voidAuxConsume } from '#/api/erp/stock/aux-consume';

const emit = defineEmits(['success']);

const OP_TYPE_LABELS: Record<string, string> = {
  MARK_EMPTY: '标记用完',
  PHYSICAL_ADJUST: '实盘余量核销',
  RESTOCK_CLEAR: '采购入库顺手核销',
};

function getOpTypeLabel(value?: string) {
  return value ? (OP_TYPE_LABELS[value] ?? value) : '-';
}

const filters = ref<{ projectId?: number; status?: number }>({});

function getErrorMessage(error: unknown, fallback = '操作失败') {
  if (
    error !== null &&
    typeof error === 'object' &&
    'message' in error &&
    typeof error.message === 'string' &&
    error.message
  ) {
    return error.message;
  }
  return fallback;
}

/** 作废辅材核销：精确回补原 B 批次 */
async function handleVoid(row: ErpStockAuxConsumeApi.AuxConsume) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({ content: '作废中...', duration: 0 });
  try {
    await voidAuxConsume(row.id);
    message.success('核销单已作废，原批次数量已精确回补');
    gridApi.query();
    emit('success');
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '作废核销单失败'));
  } finally {
    hideLoading();
  }
}

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      { field: 'no', title: '核销单号', minWidth: 160 },
      { field: 'projectName', title: '项目', minWidth: 140 },
      { field: 'warehouseName', title: '现场仓', minWidth: 110 },
      {
        field: 'opType',
        title: '核销方式',
        width: 150,
        formatter: ({ cellValue }) => getOpTypeLabel(cellValue),
      },
      { field: 'bizDate', title: '业务日期', width: 110 },
      {
        field: 'items',
        title: '核销品种',
        width: 100,
        formatter: ({ row }) => `${row.items?.length ?? 0} 项`,
      },
      {
        field: 'consumeTotal',
        title: '核销数量合计',
        width: 130,
        align: 'right',
        formatter: ({ row }) =>
          erpCountInputFormatter(
            (row.items ?? []).reduce(
              (sum: number, item: any) => sum + Number(item.consumeCount ?? 0),
              0,
            ),
          ) || '-',
      },
      {
        field: 'status',
        title: '状态',
        width: 90,
        slots: { default: 'status' },
      },
      { field: 'remark', title: '备注', minWidth: 150 },
      {
        field: 'createTime',
        title: '创建时间',
        minWidth: 160,
        formatter: 'formatDate',
      },
      {
        title: '操作',
        width: 90,
        fixed: 'right',
        slots: { default: 'actions' },
      },
    ] as VxeTableGridOptions<ErpStockAuxConsumeApi.AuxConsume>['columns'],
    height: 420,
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }) => {
          return await getAuxConsumePage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...filters.value,
          });
        },
      },
    },
    rowConfig: { keyField: 'id', isHover: true },
    toolbarConfig: { refresh: true, search: false },
  } as VxeTableGridOptions<ErpStockAuxConsumeApi.AuxConsume>,
});

const projectOptions = ref<Array<{ label: string; value: number }>>([]);

async function loadProjects() {
  if (projectOptions.value.length > 0) {
    return;
  }
  const projects = await getProjectSimpleList();
  projectOptions.value = projects.map((item) => ({
    label: item.name,
    value: item.id!,
  }));
}

const [Modal] = useVbenModal({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      filters.value = {};
      return;
    }
    await loadProjects();
    filters.value = {};
    gridApi.query();
  },
});
</script>

<template>
  <Modal title="辅材核销记录" class="w-4/5" :show-confirm-button="false">
    <div class="mb-2 flex flex-wrap items-center gap-2">
      <select
        v-model="filters.projectId"
        class="h-8 rounded border border-border bg-background px-2 text-sm"
        @change="gridApi.query()"
      >
        <option :value="undefined">全部项目</option>
        <option
          v-for="option in projectOptions"
          :key="option.value"
          :value="option.value"
        >
          {{ option.label }}
        </option>
      </select>
      <select
        v-model="filters.status"
        class="h-8 rounded border border-border bg-background px-2 text-sm"
        @change="gridApi.query()"
      >
        <option :value="undefined">全部状态</option>
        <option :value="20">已生效</option>
        <option :value="40">已作废</option>
      </select>
    </div>
    <Grid>
      <template #status="{ row }">
        <Tag :color="row.status === 20 ? 'success' : 'default'">
          {{ row.status === 20 ? '已生效' : '已作废' }}
        </Tag>
      </template>
      <template #actions="{ row }">
        <TableAction
          v-if="row.status === 20"
          :actions="[
            {
              label: '作废',
              type: 'link',
              danger: true,
              auth: ['erp:stock:aux-consume-void'],
              popConfirm: {
                title: `确认作废核销单 ${row.no} 并回补原批次吗？`,
                confirm: handleVoid.bind(null, row),
              },
            },
          ]"
        />
        <span v-else>-</span>
      </template>
    </Grid>
  </Modal>
</template>
