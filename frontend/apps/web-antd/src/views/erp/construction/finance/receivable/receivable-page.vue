<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { ref } from 'vue';
import { useRouter } from 'vue-router';

import { useAccess } from '@vben/access';
import { useVbenModal } from '@vben/common-ui';

import { Button, InputNumber, message, Modal, Segmented, Tag } from 'ant-design-vue';
import dayjs from 'dayjs';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  createOwnerReceipt,
  deleteReceivable,
  getReceivablePage,
} from '#/api/erp/construction/owner-finance';
import { $t } from '#/locales';

import {
  formatMoney,
  isManualReceivableSource,
  RECEIVABLE_STATUS,
} from '../owner-constants';
import { useGridColumns, useGridFormSchema } from './data';
import Detail from './modules/detail.vue';
import Form from './modules/form.vue';
import ReturnModal from './modules/return-modal.vue';

/** 应收台账 */
defineOptions({ name: 'ErpConstructionFinanceReceivableContent' });

const router = useRouter();
const { hasAccessByCodes } = useAccess();
const selectedRows = ref<ErpConstructionOwnerFinanceApi.Receivable[]>([]);
const receiptRow = ref<ErpConstructionOwnerFinanceApi.Receivable>();
const receiptAmount = ref<number | string>(0);
const activeStage = ref<string>('PENDING_PUSH');

const STAGE_OPTIONS = [
  { label: '待发起收款', value: 'PENDING_PUSH' },
  { label: '待出纳确认', value: 'IN_TRANSIT' },
  { label: '已收清', value: 'RECEIVED' },
  { label: '全部', value: 'ALL' },
];

function handleStageChange(value: number | string) {
  activeStage.value = typeof value === 'string' ? value : 'PENDING_PUSH';
  void gridApi.reload();
}

function goCashSettlement() {
  void router.push('/erp/finance/cash-settlement');
}

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

const [DetailModal, detailModalApi] = useVbenModal({
  connectedComponent: Detail,
  destroyOnClose: true,
});

const [ReturnModalComp, returnModalApi] = useVbenModal({
  connectedComponent: ReturnModal,
  destroyOnClose: true,
});

const [ReceiptModal, receiptModalApi] = useVbenModal({
  cancelText: '取消',
  confirmText: '推送收款',
  async onConfirm() {
    const row = receiptRow.value;
    if (!row?.id) {
      return;
    }
    const maxAmount = getAvailableAmount(row);
    const amount = Number(receiptAmount.value);
    if (!Number.isFinite(amount) || amount <= 0) {
      message.warning('本次收款金额必须大于 0');
      return;
    }
    if (amount > maxAmount + 1e-6) {
      message.warning('本次收款金额不能超过当前可发起金额');
      return;
    }
    if (!row.projectId) {
      message.warning('应收缺少项目信息，无法发起收款');
      return;
    }
    receiptModalApi.lock();
    try {
      await createOwnerReceipt(buildReceiptPayload(row, amount));
      await receiptModalApi.close();
      handleRefresh();
      showPushedSuccess(1);
    } catch (error: unknown) {
      message.error(getApiErrorMessage(error, '发起收款失败'));
    } finally {
      receiptModalApi.unlock();
    }
  },
  onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      receiptRow.value = undefined;
      receiptAmount.value = 0;
      return;
    }
    const data =
      (receiptModalApi.getData() as ErpConstructionOwnerFinanceApi.Receivable) ??
      undefined;
    if (!data?.id) {
      return;
    }
    receiptRow.value = data;
    receiptAmount.value = getAvailableAmount(data);
  },
});

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

/** 新增应收（手工来源） */
function handleCreate() {
  formModalApi.setData({}).open();
}

/** 编辑应收（手工来源） */
function handleEdit(row: ErpConstructionOwnerFinanceApi.Receivable) {
  formModalApi.setData({ id: row.id }).open();
}

/** 查看详情 */
function handleDetail(row: ErpConstructionOwnerFinanceApi.Receivable) {
  detailModalApi.setData(row).open();
}

/** 删除应收 */
async function handleDelete(row: ErpConstructionOwnerFinanceApi.Receivable) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no]),
    duration: 0,
  });
  try {
    await deleteReceivable(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no]));
    handleRefresh();
  } finally {
    hideLoading();
  }
}

function isAutoSource(row: ErpConstructionOwnerFinanceApi.Receivable) {
  return !isManualReceivableSource(row.sourceType);
}

function isMeasurementSource(row: ErpConstructionOwnerFinanceApi.Receivable) {
  return row.sourceType === 'MEASUREMENT' && Boolean(row.sourceId);
}

function canReturnSource(row: ErpConstructionOwnerFinanceApi.Receivable) {
  return (
    isMeasurementSource(row) &&
    row.status !== RECEIVABLE_STATUS.VOIDED &&
    Number(row.receivedAmount ?? 0) === 0 &&
    !hasPendingReceipt(row)
  );
}

function getReturnDisabledTip(row: ErpConstructionOwnerFinanceApi.Receivable) {
  if (hasPendingReceipt(row)) {
    return '存在待出纳确认收款单，请先在收付款管理退回';
  }
  return '已有收款记录，不能退回';
}

function handleReturn(row: ErpConstructionOwnerFinanceApi.Receivable) {
  returnModalApi.setData(row).open();
}

function getAvailableAmount(row?: ErpConstructionOwnerFinanceApi.Receivable) {
  return Number(row?.availableAmount ?? row?.unreceivedAmount ?? 0);
}

function hasPendingReceipt(row?: ErpConstructionOwnerFinanceApi.Receivable) {
  return Number(row?.pendingReceiptAmount ?? 0) > 0;
}

function canDelete(row: ErpConstructionOwnerFinanceApi.Receivable) {
  return (
    !isAutoSource(row) &&
    row.status === RECEIVABLE_STATUS.PENDING &&
    Number(row.receivedAmount ?? 0) === 0 &&
    !hasPendingReceipt(row)
  );
}

function deleteDisabledTip(row: ErpConstructionOwnerFinanceApi.Receivable) {
  if (isAutoSource(row)) {
    return '自动来源应收不支持直接删除，需调整请点击退回';
  }
  if (Number(row.receivedAmount ?? 0) > 0) {
    return '已有收款，不能删除';
  }
  if (hasPendingReceipt(row)) {
    return '存在待确认收款单，请先在收付款管理退回';
  }
  return row.status === RECEIVABLE_STATUS.PENDING
    ? undefined
    : '当前状态不能删除';
}

/** 仅待收款/部分收款且仍有可发起收款金额时允许发起收款 */
function canStartReceipt(row: ErpConstructionOwnerFinanceApi.Receivable) {
  return (
    (row.status === RECEIVABLE_STATUS.PENDING ||
      row.status === RECEIVABLE_STATUS.PARTIAL) &&
    getAvailableAmount(row) > 0
  );
}

function getReceivableStatusTag(row: ErpConstructionOwnerFinanceApi.Receivable) {
  if (
    hasPendingReceipt(row) &&
    getAvailableAmount(row) <= 0 &&
    Number(row.unreceivedAmount ?? 0) > 0
  ) {
    return { color: 'cyan', label: '待出纳确认' };
  }
  switch (row.status) {
    case RECEIVABLE_STATUS.PARTIAL: {
      return { color: 'processing', label: '部分收款' };
    }
    case RECEIVABLE_STATUS.PENDING: {
      return { color: 'orange', label: '待收款' };
    }
    case RECEIVABLE_STATUS.RECEIVED: {
      return { color: 'success', label: '已收清' };
    }
    case RECEIVABLE_STATUS.VOIDED: {
      return { color: 'default', label: '已作废' };
    }
    default: {
      return { color: 'default', label: '-' };
    }
  }
}

/** 行内发起收款 */
function handleStartReceipt(row: ErpConstructionOwnerFinanceApi.Receivable) {
  if (!canStartReceipt(row)) {
    message.warning('仅待收款/部分收款且当前可发起金额大于 0 的应收可发起收款');
    return;
  }
  receiptModalApi.setData(row).open();
}

/** 勾选批量发起收款：按各行当前可发起金额逐条生成草稿 */
function handleBatchStartReceipt() {
  const rows = selectedRows.value.filter(canStartReceipt);
  if (rows.length === 0) {
    message.warning('请勾选待收款/部分收款且当前可发起金额大于 0 的应收');
    return;
  }
  if (rows.length < selectedRows.value.length) {
    message.info(
      `已忽略 ${selectedRows.value.length - rows.length} 条不可发起收款的应收`,
    );
  }
  Modal.confirm({
    title: `批量发起收款（${rows.length} 笔）`,
    content:
      '将按各行当前可发起收款金额逐条生成待确认收款草稿，并推送至收付款管理，是否继续？',
    okText: '推送收款',
    cancelText: '取消',
    async onOk() {
      let successCount = 0;
      for (const row of rows) {
        try {
          await createOwnerReceipt(
            buildReceiptPayload(row, getAvailableAmount(row)),
          );
          successCount += 1;
        } catch (error: unknown) {
          const errorMessage = getApiErrorMessage(error, '发起收款失败');
          message.error(`${row.no ? `应收 ${row.no}：` : ''}${errorMessage}`);
        }
      }
      if (successCount > 0) {
        handleRefresh();
        showPushedSuccess(successCount);
      }
    },
  });
}

function buildReceiptPayload(
  row: ErpConstructionOwnerFinanceApi.Receivable,
  amount: number,
) {
  return {
    projectId: row.projectId as number,
    contractId: row.contractId,
    customerId: row.customerId,
    receiptType: 'PROGRESS',
    settlementType: 'CASH',
    receiptDate: dayjs().format('YYYY-MM-DD'),
    amount,
    remark: `来源应收：${row.no ?? row.id}`,
    allocations: [{ receivableId: row.id as number, amount }],
  } satisfies ErpConstructionOwnerFinanceApi.OwnerReceiptSaveReq;
}

function getApiErrorMessage(error: unknown, fallback: string) {
  if (error !== null && typeof error === 'object') {
    const record = error as Record<string, unknown>;
    const directMessage = extractMessage(record.data);
    if (directMessage) {
      return directMessage;
    }
    const response = record.response;
    if (response !== null && typeof response === 'object') {
      const responseMessage = extractMessage(
        (response as Record<string, unknown>).data,
      );
      if (responseMessage) {
        return responseMessage;
      }
    }
    const ownMessage = extractMessage(error);
    if (ownMessage) {
      return ownMessage;
    }
  }
  return fallback;
}

function extractMessage(value: unknown) {
  if (value === null || typeof value !== 'object') {
    return undefined;
  }
  const record = value as Record<string, unknown>;
  for (const key of ['msg', 'message', 'error']) {
    const candidate = record[key];
    if (typeof candidate === 'string' && candidate.trim()) {
      return candidate;
    }
  }
  return undefined;
}

/** 成功后提示并引导出纳确认 */
function showPushedSuccess(count: number) {
  Modal.success({
    title: '已推送至收付款管理',
    content:
      count > 1
        ? `已生成 ${count} 笔待确认收款草稿，等待出纳确认。`
        : '已生成待确认收款草稿，等待出纳确认。',
    okText: '前往收付款管理',
    onOk: () => {
      void router.push('/erp/finance/cash-settlement');
    },
  });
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
          return await getReceivablePage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
            stage: activeStage.value,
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
  } as VxeTableGridOptions<ErpConstructionOwnerFinanceApi.Receivable>,
  gridEvents: {
    // 数据刷新后清空旧勾选，避免批量发起引用了不在当前结果集的应收
    dataChange: () => {
      selectedRows.value = [];
    },
    checkboxAll: ({
      records,
    }: {
      records: ErpConstructionOwnerFinanceApi.Receivable[];
    }) => {
      selectedRows.value = records;
    },
    checkboxChange: ({
      records,
    }: {
      records: ErpConstructionOwnerFinanceApi.Receivable[];
    }) => {
      selectedRows.value = records;
    },
  },
});
</script>

<template>
  <FormModal @success="handleRefresh" />
  <DetailModal />
  <ReturnModalComp @success="handleRefresh" />
  <ReceiptModal
    :title="receiptRow?.no ? `发起收款 - ${receiptRow.no}` : '发起收款'"
    class="w-[440px]"
  >
    <div class="space-y-3 px-4 py-2">
      <div class="space-y-1 rounded-md bg-muted/40 p-3 text-sm">
        <div class="flex items-center justify-between">
          <span class="text-muted-foreground">应收金额</span>
          <span class="text-foreground">
            {{ formatMoney(receiptRow?.amount) }}
          </span>
        </div>
        <div class="flex items-center justify-between">
          <span class="text-muted-foreground">未收金额</span>
          <span class="text-foreground">
            {{ formatMoney(receiptRow?.unreceivedAmount) }}
          </span>
        </div>
        <div
          v-if="hasPendingReceipt(receiptRow)"
          class="flex items-center justify-between"
        >
          <span class="text-muted-foreground">待出纳确认</span>
          <span class="text-amber-600">
            {{ formatMoney(receiptRow?.pendingReceiptAmount) }}
          </span>
        </div>
        <div class="flex items-center justify-between">
          <span class="text-muted-foreground">可发起收款</span>
          <span class="font-medium text-primary">
            {{ formatMoney(getAvailableAmount(receiptRow)) }}
          </span>
        </div>
      </div>
      <div>
        <div class="mb-1 text-sm text-foreground">本次收款金额</div>
        <InputNumber
          v-model:value="receiptAmount"
          class="!w-full"
          :min="0.01"
          :max="getAvailableAmount(receiptRow)"
          :precision="2"
          :step="0.01"
          placeholder="请输入本次收款金额"
        />
      </div>
      <div class="text-xs text-muted-foreground">
        默认等于当前可发起收款金额，可修改但不得超过可发起金额；提交后生成待出纳确认的收款草稿。
      </div>
    </div>
  </ReceiptModal>
  <Grid table-title="应收台账">
    <template #toolbar-actions>
      <div class="ml-3 flex flex-wrap items-center gap-3">
        <Segmented
          :options="STAGE_OPTIONS"
          :value="activeStage"
          size="small"
          @change="handleStageChange"
        />
        <span class="text-xs font-normal text-muted-foreground">
          发起收款后自动流转至
          <Button
            class="!h-auto !px-1 text-xs"
            size="small"
            type="link"
            @click="goCashSettlement"
          >
            收付款管理
          </Button>
        </span>
      </div>
    </template>
        <template #no="{ row }">
          <Button
            v-if="hasAccessByCodes(['erp:receivable:query'])"
            class="!px-0"
            size="small"
            type="link"
            @click.stop="handleDetail(row)"
          >
            {{ row.no }}
          </Button>
          <span v-else>{{ row.no }}</span>
        </template>
        <template #pendingReceiptAmount="{ row }">
          <div
            v-if="hasPendingReceipt(row)"
            class="flex flex-col items-end gap-0.5"
            @click.stop
          >
            <span class="text-amber-600">
              {{ formatMoney(row.pendingReceiptAmount) }}
            </span>
            <div class="flex flex-wrap justify-end gap-1">
              <Button
                v-for="docNo in row.pendingReceiptNos ?? []"
                :key="docNo"
                class="!h-auto !px-0 text-xs"
                size="small"
                type="link"
                @click="goCashSettlement"
              >
                {{ docNo }}
              </Button>
            </div>
          </div>
          <span v-else class="text-muted-foreground">-</span>
        </template>
        <template #availableAmount="{ row }">
          <span
            :class="
              getAvailableAmount(row) > 0
                ? 'font-semibold'
                : 'text-muted-foreground'
            "
          >
            {{ formatMoney(getAvailableAmount(row)) }}
          </span>
        </template>
        <template #status="{ row }">
          <Tag :color="getReceivableStatusTag(row).color">
            {{ getReceivableStatusTag(row).label }}
          </Tag>
        </template>
        <template #toolbar-tools>
          <TableAction
            :actions="[
              {
                label: '新增手工应收/预收款',
                type: 'primary',
                icon: ACTION_ICON.ADD,
                auth: ['erp:receivable:create'],
                onClick: handleCreate,
              },
              {
                label: '批量发起收款',
                type: 'primary',
                icon: ACTION_ICON.AUDIT,
                auth: ['erp:owner-receipt:create'],
                disabled: selectedRows.length === 0,
                tooltip:
                  selectedRows.length === 0 ? '请先勾选待收款的应收' : undefined,
                onClick: handleBatchStartReceipt,
              },
            ]"
          />
        </template>
        <template #actions="{ row }">
          <TableAction
            :actions="[
              {
                label: '发起收款',
                type: 'link',
                icon: ACTION_ICON.AUDIT,
                auth: ['erp:owner-receipt:create'],
                ifShow: () => canStartReceipt(row),
                onClick: handleStartReceipt.bind(null, row),
              },
              {
                label: '去出纳确认',
                type: 'link',
                ifShow: () => hasPendingReceipt(row),
                onClick: goCashSettlement,
              },
              {
                label: $t('common.edit'),
                type: 'link',
                icon: ACTION_ICON.EDIT,
                auth: ['erp:receivable:update'],
                ifShow: () => row.status !== RECEIVABLE_STATUS.VOIDED,
                disabled: isAutoSource(row),
                tooltip: isAutoSource(row)
                  ? '自动来源应收不支持直接修改，需调整请点击退回'
                  : undefined,
                onClick: handleEdit.bind(null, row),
              },
              {
                label: '退回',
                type: 'link',
                danger: true,
                icon: ACTION_ICON.REFRESH,
                auth: ['erp:receivable:return'],
                ifShow: () =>
                  isMeasurementSource(row) &&
                  row.status !== RECEIVABLE_STATUS.VOIDED &&
                  row.status !== RECEIVABLE_STATUS.RECEIVED,
                disabled: !canReturnSource(row),
                tooltip: canReturnSource(row)
                  ? undefined
                  : getReturnDisabledTip(row),
                onClick: handleReturn.bind(null, row),
              },
            ]"
            :drop-down-actions="[
              {
                label: $t('common.delete'),
                type: 'link',
                danger: true,
                icon: ACTION_ICON.DELETE,
                auth: ['erp:receivable:delete'],
                ifShow: () => row.status !== RECEIVABLE_STATUS.VOIDED,
                disabled: !canDelete(row),
                tooltip: deleteDisabledTip(row),
                popConfirm: {
                  title: $t('ui.actionMessage.deleteConfirm', [row.no]),
                  confirm: handleDelete.bind(null, row),
                },
              },
            ]"
          />
        </template>
      </Grid>
</template>
