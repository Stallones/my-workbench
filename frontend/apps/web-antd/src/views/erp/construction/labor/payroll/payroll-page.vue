<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { useAccess } from '@vben/access';
import { useVbenModal } from '@vben/common-ui';
import { downloadFileFromBlobPart } from '@vben/utils';

import { Button, message } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  confirmPayroll,
  deletePayroll,
  exportPayroll,
  getPayrollPage,
  returnPayroll,
} from '#/api/erp/construction/labor';
import { $t } from '#/locales';

import { useGridColumns, useGridFormSchema } from './data';
import Detail from './modules/detail.vue';
import GenerateForm from './modules/generate-form.vue';

/** 月工资内容（应付 Hub 使用） */
defineOptions({ name: 'ErpConstructionLaborPayrollContent' });

const [GenerateModal, generateModalApi] = useVbenModal({
  connectedComponent: GenerateForm,
  destroyOnClose: true,
});

const [DetailModal, detailModalApi] = useVbenModal({
  connectedComponent: Detail,
  destroyOnClose: true,
});

const { hasAccessByCodes } = useAccess();

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

/** 生成工资 */
function handleGenerate() {
  generateModalApi.setData({}).open();
}

/** 导出工资单 */
async function handleExport() {
  const data = await exportPayroll(await gridApi.formApi.getValues());
  downloadFileFromBlobPart({ fileName: '工资单.xls', source: data });
}

/** 查看详情 */
function handleDetail(row: ErpConstructionLaborApi.Payroll) {
  detailModalApi.setData(row).open();
}

/** 删除工资单 */
async function handleDelete(row: ErpConstructionLaborApi.Payroll) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no]),
    duration: 0,
  });
  try {
    await deletePayroll(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no]));
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 确认工资单 */
async function handleConfirm(row: ErpConstructionLaborApi.Payroll) {
  const hideLoading = message.loading({
    content: '确认中...',
    duration: 0,
  });
  try {
    await confirmPayroll(row.id as number);
    message.success('确认成功');
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 退回工资单（已确认且未付款 -> 退回草稿） */
async function handleReturn(row: ErpConstructionLaborApi.Payroll) {
  const hideLoading = message.loading({
    content: '退回草稿中...',
    duration: 0,
  });
  try {
    await returnPayroll(row.id as number);
    message.success('已退回草稿，可继续修改或重新生成');
    handleRefresh();
  } finally {
    hideLoading();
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
          return await getPayrollPage({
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
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpConstructionLaborApi.Payroll>,
});
</script>

<template>
  <div class="flex h-full min-h-0 flex-col gap-3">
    <GenerateModal @success="handleRefresh" />
    <DetailModal @success="handleRefresh" />
    <div
      class="mb-3 shrink-0 rounded-md bg-muted/40 px-3 py-2 text-xs text-muted-foreground"
    >
      记工确认后会自动并入「当月 ×
      项目」草稿工资单；「补录同步」仅用于历史记工或手工补录，正常月份无需手动生成。
    </div>
    <div class="min-h-0 flex-1">
      <Grid table-title="工资单">
        <template #no="{ row }">
          <Button
            v-if="hasAccessByCodes(['erp:payroll:query'])"
            class="!px-0"
            size="small"
            type="link"
            @click.stop="handleDetail(row)"
          >
            {{ row.no }}
          </Button>
          <span v-else>{{ row.no }}</span>
        </template>
        <template #toolbar-tools>
          <TableAction
            :actions="[
              {
                label: '补录同步',
                icon: ACTION_ICON.ADD,
                auth: ['erp:payroll:create'],
                onClick: handleGenerate,
              },
              {
                label: $t('ui.actionTitle.export'),
                type: 'primary',
                icon: ACTION_ICON.DOWNLOAD,
                auth: ['erp:payroll:export'],
                onClick: handleExport,
              },
            ]"
          />
        </template>
        <template #actions="{ row }">
          <TableAction
            :actions="[
              {
                label: '确认',
                type: 'link',
                icon: ACTION_ICON.AUDIT,
                auth: ['erp:payroll:confirm'],
                ifShow: () => row.status === 0,
                popConfirm: {
                  title: `确认要确认工资单 ${row.no} 吗？`,
                  confirm: handleConfirm.bind(null, row),
                },
              },
              {
                label: '退回',
                type: 'link',
                danger: true,
                icon: ACTION_ICON.REFRESH,
                auth: ['erp:payroll:confirm'],
                ifShow: () =>
                  row.status === 10 && Number(row.paidAmount ?? 0) === 0,
                popConfirm: {
                  title: `确认将工资单 ${row.no} 退回草稿继续修改吗？将反冲成本与借支冲销。`,
                  confirm: handleReturn.bind(null, row),
                },
              },
              {
                label: $t('common.delete'),
                type: 'link',
                danger: true,
                icon: ACTION_ICON.DELETE,
                auth: ['erp:payroll:delete'],
                ifShow: () => row.status === 0,
                popConfirm: {
                  title: $t('ui.actionMessage.deleteConfirm', [row.no]),
                  confirm: handleDelete.bind(null, row),
                },
              },
            ]"
          />
        </template>
      </Grid>
    </div>
  </div>
</template>
