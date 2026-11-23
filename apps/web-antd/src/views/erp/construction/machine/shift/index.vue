<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionMachineApi } from '#/api/erp/construction/machine';

import { computed, ref } from 'vue';

import { Page, useVbenDrawer, useVbenModal } from '@vben/common-ui';

import { message, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  confirmMachineShifts,
  deleteMachineShift,
  getMachineShiftPage,
  unconfirmMachineShift,
  voidMachineShift,
} from '#/api/erp/construction/machine';
import { $t } from '#/locales';
import { formatMoney } from '#/views/erp/construction/finance/constants';

import {
  getErrorMessage,
  getShiftUnpaidAmount,
  getShiftStatusTag,
  useGridColumns,
  useGridFormSchema,
} from './data';
import BatchForm from './modules/batch-form.vue';
import Form from './modules/form.vue';

/** 台班记录 */
defineOptions({ name: 'ErpConstructionMachineShift' });

const selectedRows = ref<ErpConstructionMachineApi.MachineShift[]>([]);
const confirmableRows = computed(() =>
  selectedRows.value.filter(
    (row) => isDraftOperable(row) && row.id !== undefined,
  ),
);

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

const [BatchDrawer, batchDrawerApi] = useVbenDrawer({
  connectedComponent: BatchForm,
  destroyOnClose: true,
});

/** 是否已被月结占用 */
function isSettled(row: ErpConstructionMachineApi.MachineShift) {
  return row.settlementId !== null && row.settlementId !== undefined;
}

/** 是否已有付款核销 */
function isPaid(row: ErpConstructionMachineApi.MachineShift) {
  return Number(row.paidAmount ?? 0) > 0;
}

/** 草稿且未结算、未付款时才允许编辑/确认/删除 */
function isDraftOperable(row: ErpConstructionMachineApi.MachineShift) {
  return row.status === 0 && !isSettled(row) && !isPaid(row);
}

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

/** 新增台班 */
function handleCreate() {
  formModalApi.setData(null).open();
}

/** 编辑台班 */
function handleEdit(row: ErpConstructionMachineApi.MachineShift) {
  formModalApi.setData(row).open();
}

/** 批量录入 */
function handleBatchCreate() {
  batchDrawerApi.setData({}).open();
}

/** 单条确认 */
async function handleConfirm(row: ErpConstructionMachineApi.MachineShift) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({ content: '确认中...', duration: 0 });
  try {
    await confirmMachineShifts([row.id]);
    message.success('台班确认成功');
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '确认台班失败'));
  } finally {
    hideLoading();
  }
}

/** 批量确认勾选草稿台班 */
async function handleBatchConfirm() {
  const rows = confirmableRows.value;
  if (rows.length === 0) {
    message.warning('请勾选草稿状态且未结算的台班');
    return;
  }
  const hideLoading = message.loading({
    content: `批量确认 ${rows.length} 条台班...`,
    duration: 0,
  });
  try {
    await confirmMachineShifts(rows.map((row) => row.id as number));
    message.success(`已确认 ${rows.length} 条台班`);
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '批量确认台班失败'));
  } finally {
    hideLoading();
  }
}

/** 反确认回草稿 */
async function handleUnconfirm(row: ErpConstructionMachineApi.MachineShift) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({ content: '反确认中...', duration: 0 });
  try {
    await unconfirmMachineShift(row.id);
    message.success('已反确认回草稿');
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '反确认失败'));
  } finally {
    hideLoading();
  }
}

/** 作废台班 */
async function handleVoid(row: ErpConstructionMachineApi.MachineShift) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({ content: '作废中...', duration: 0 });
  try {
    await voidMachineShift(row.id);
    message.success('台班已作废');
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '作废台班失败'));
  } finally {
    hideLoading();
  }
}

/** 删除草稿台班 */
async function handleDelete(row: ErpConstructionMachineApi.MachineShift) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no]),
    duration: 0,
  });
  try {
    await deleteMachineShift(row.id);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no]));
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '删除台班失败'));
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
          return await getMachineShiftPage({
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
    checkboxConfig: {
      highlight: true,
      range: true,
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpConstructionMachineApi.MachineShift>,
  gridEvents: {
    // 数据刷新后清空旧勾选，避免批量确认引用上一页/上一状态的记录
    dataChange: () => {
      selectedRows.value = [];
    },
    checkboxAll: ({
      records,
    }: {
      records: ErpConstructionMachineApi.MachineShift[];
    }) => {
      selectedRows.value = records;
    },
    checkboxChange: ({
      records,
    }: {
      records: ErpConstructionMachineApi.MachineShift[];
    }) => {
      selectedRows.value = records;
    },
  },
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <BatchDrawer @success="handleRefresh" />
    <Grid table-title="台班记录">
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: $t('ui.actionTitle.create', ['台班']),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:machine-shift:create'],
              onClick: handleCreate,
            },
            {
              label: '批量录入',
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:machine-shift:create'],
              onClick: handleBatchCreate,
            },
            {
              label: `批量确认${confirmableRows.length ? `（${confirmableRows.length}）` : ''}`,
              type: 'primary',
              icon: ACTION_ICON.AUDIT,
              auth: ['erp:machine-shift:confirm'],
              disabled: confirmableRows.length === 0,
              tooltip:
                confirmableRows.length === 0
                  ? '请先勾选草稿且未结算的台班'
                  : undefined,
              popConfirm: {
                title: `确认批量确认 ${confirmableRows.length} 条台班吗？确认后直接计入项目成本并进入应付台账（无需月结）。`,
                confirm: handleBatchConfirm,
              },
            },
          ]"
        />
      </template>
      <template #machine="{ row }">
        {{ row.machineNo }} {{ row.machineName }}
      </template>
      <template #status="{ row }">
        <Tag :color="getShiftStatusTag(row.status).color">
          {{ getShiftStatusTag(row.status).label }}
        </Tag>
      </template>
      <template #paid="{ row }">
        <div class="flex flex-col items-start gap-1">
          <div class="flex flex-wrap gap-1">
            <Tag color="green"> 已付 {{ formatMoney(row.paidAmount) }} </Tag>
            <Tag :color="getShiftUnpaidAmount(row) > 0 ? 'orange' : 'default'">
              未付 {{ formatMoney(getShiftUnpaidAmount(row)) }}
            </Tag>
          </div>
          <Tag v-if="isSettled(row)" color="blue">
            历史月结：{{ row.settlementNo || row.settlementId }}
          </Tag>
        </div>
      </template>
      <template #actions="{ row }">
        <TableAction
          :actions="[
            {
              label: $t('common.edit'),
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:machine-shift:update'],
              ifShow: () => isDraftOperable(row),
              onClick: handleEdit.bind(null, row),
            },
            {
              label: '确认',
              type: 'link',
              icon: ACTION_ICON.AUDIT,
              auth: ['erp:machine-shift:confirm'],
              ifShow: () => isDraftOperable(row),
              popConfirm: {
                title: `确认台班 ${row.no} 吗？确认后直接计入项目成本并进入应付台账（无需月结）。`,
                confirm: handleConfirm.bind(null, row),
              },
            },
            {
              label: '反确认',
              type: 'link',
              icon: ACTION_ICON.REFRESH,
              auth: ['erp:machine-shift:confirm'],
              ifShow: () =>
                row.status === 10 && !isSettled(row) && !isPaid(row),
              popConfirm: {
                title: `确认将台班 ${row.no} 反确认回草稿吗？`,
                confirm: handleUnconfirm.bind(null, row),
              },
            },
            {
              label: '作废',
              type: 'link',
              danger: true,
              icon: ACTION_ICON.CLOSE,
              auth: ['erp:machine-shift:void'],
              ifShow: () =>
                row.status === 10 && !isSettled(row) && !isPaid(row),
              popConfirm: {
                title: `确认作废台班 ${row.no} 吗？`,
                confirm: handleVoid.bind(null, row),
              },
            },
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:machine-shift:delete'],
              ifShow: () => isDraftOperable(row),
              popConfirm: {
                title: $t('ui.actionMessage.deleteConfirm', [row.no]),
                confirm: handleDelete.bind(null, row),
              },
            },
          ]"
        />
      </template>
    </Grid>
  </Page>
</template>
