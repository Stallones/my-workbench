<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionMachineApi } from '#/api/erp/construction/machine';

import { computed, nextTick, ref } from 'vue';

import { useAccess } from '@vben/access';
import { Page, useVbenModal } from '@vben/common-ui';

import { Descriptions, message, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  confirmMachineSettlement,
  deleteMachineSettlement,
  getMachineSettlement,
  getMachineSettlementPage,
  voidMachineSettlement,
} from '#/api/erp/construction/machine';
import { $t } from '#/locales';
import { formatMoney } from '#/views/erp/construction/finance/constants';

import { toDateString } from '../../finance/owner-constants';
import PaymentForm from '../../finance/payment/modules/payment-form.vue';
import {
  getErrorMessage,
  getSettlementStatusTag,
  useGridColumns,
  useGridFormSchema,
  useSettlementItemColumns,
} from './data';
import Form from './modules/form.vue';

/** 机械月结 */
defineOptions({ name: 'ErpConstructionMachineSettlement' });

/** 付款明细状态颜色：成功绿 / 失败红 / 其余默认 */
function getPaymentStatusColor(itemStatus?: number) {
  if (itemStatus === 10) {
    return 'green';
  }
  if (itemStatus === 20) {
    return 'red';
  }
  return 'default';
}

const { hasAccessByCodes } = useAccess();
const crossProjectCounts = ref<Record<number, number>>({});
const crossProjectHydrating = new Set<number>();

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

const [PaymentModal, paymentModalApi] = useVbenModal({
  connectedComponent: PaymentForm,
  destroyOnClose: true,
});

/** 一步付款需同时具备结算付款、付款新增与付款过账权限 */
const hasOneStepPayAccess = computed(
  () =>
    hasAccessByCodes(['erp:machine-settlement:pay']) &&
    hasAccessByCodes(['erp:payment:create']) &&
    hasAccessByCodes(['erp:payment:post']),
);

/** 是否可继续付款 */
function canPay(row: ErpConstructionMachineApi.MachineSettlement) {
  return (
    (row.status === 10 || row.status === 15) &&
    Number(row.unpaidAmount ?? 0) > 0
  );
}

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

/** 新建月结 */
function handleCreate() {
  formModalApi.setData({}).open();
}

/** 编辑月结草稿 */
function handleEdit(row: ErpConstructionMachineApi.MachineSettlement) {
  formModalApi.setData({ id: row.id }).open();
}

/** 立即付款（统一付款一步创建并过账） */
function handlePay(row: ErpConstructionMachineApi.MachineSettlement) {
  if (!hasOneStepPayAccess.value) {
    message.warning('一步付款需要结算付款、付款新增与付款过账权限');
    return;
  }
  if (!row.id) {
    return;
  }
  const amount = Number(row.unpaidAmount ?? 0);
  if (amount <= 0) {
    message.warning('该结算单已无可付金额');
    return;
  }
  paymentModalApi
    .setData({
      title: `机械月结付款 - ${row.no ?? ''}`,
      successMessage: '机械月结付款成功',
      postImmediately: true,
      preset: {
        paymentType: 'MACHINE',
        payeeType: 'SUPPLIER',
        payeeId: row.supplierId,
        projectId: row.projectId ?? undefined,
        remark: `机械月结 ${row.no ?? ''}`,
        items: [
          {
            bizType: 'MACHINE_SETTLEMENT',
            bizId: row.id,
            bizNo: row.no,
            projectId: row.projectId ?? undefined,
            amount,
          },
        ],
      },
    })
    .open();
}

/** 确认过账 */
async function handleConfirm(row: ErpConstructionMachineApi.MachineSettlement) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: '确认过账中...',
    duration: 0,
  });
  try {
    await confirmMachineSettlement(row.id);
    message.success('确认过账成功，已写入项目成本并形成应付');
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '确认过账失败'));
  } finally {
    hideLoading();
  }
}

/** 作废红冲 */
async function handleVoid(row: ErpConstructionMachineApi.MachineSettlement) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({ content: '作废中...', duration: 0 });
  try {
    await voidMachineSettlement(row.id);
    message.success('月结单已作废并红冲成本');
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '作废月结单失败'));
  } finally {
    hideLoading();
  }
}

/** 删除月结草稿 */
async function handleDelete(row: ErpConstructionMachineApi.MachineSettlement) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no]),
    duration: 0,
  });
  try {
    await deleteMachineSettlement(row.id);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no]));
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '删除月结草稿失败'));
  } finally {
    hideLoading();
  }
}

/** 跨项目行按需拉取明细统计项目数 */
function hydrateCrossProjectCounts(
  rows: ErpConstructionMachineApi.MachineSettlement[],
) {
  for (const row of rows) {
    if (row.projectId || !row.id) {
      continue;
    }
    const id = row.id;
    if (
      crossProjectCounts.value[id] !== undefined ||
      crossProjectHydrating.has(id)
    ) {
      continue;
    }
    crossProjectHydrating.add(id);
    void getMachineSettlement(id)
      .then((detail) => {
        const itemProjectCount = new Set(
          (detail.items ?? [])
            .map((item) => item.projectId)
            .filter((projectId): projectId is number => !!projectId),
        ).size;
        const projectCount = detail.projectAmounts?.length || itemProjectCount;
        crossProjectCounts.value = {
          ...crossProjectCounts.value,
          [id]: projectCount,
        };
      })
      .catch(() => {
        crossProjectCounts.value = { ...crossProjectCounts.value, [id]: 0 };
      })
      .finally(() => {
        crossProjectHydrating.delete(id);
      });
  }
}

function getCrossProjectCount(
  row: ErpConstructionMachineApi.MachineSettlement,
) {
  if (!row.id) {
    return 0;
  }
  return crossProjectCounts.value[row.id] ?? 0;
}

// ==================== 详情 ====================

const detail = ref<ErpConstructionMachineApi.MachineSettlement>();

const [DetailItemGrid, detailItemGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: useSettlementItemColumns(),
    data: [],
    minHeight: 200,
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
  } as VxeTableGridOptions<ErpConstructionMachineApi.MachineSettlementItem>,
});

async function syncDetailGrid() {
  await nextTick();
  await detailItemGridApi.grid?.reloadData(detail.value?.items ?? []);
}

const [DetailModal, detailModalApi] = useVbenModal({
  class: 'w-4/5',
  showCancelButton: false,
  showConfirmButton: false,
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      detail.value = undefined;
      return;
    }
    const data =
      (detailModalApi.getData() as ErpConstructionMachineApi.MachineSettlement) ??
      undefined;
    if (!data?.id) {
      return;
    }
    detailModalApi.lock();
    try {
      detail.value = await getMachineSettlement(data.id);
      await syncDetailGrid();
    } catch (error: unknown) {
      message.error(getErrorMessage(error, '加载月结详情失败'));
    } finally {
      detailModalApi.unlock();
    }
  },
});

function handleDetail(row: ErpConstructionMachineApi.MachineSettlement) {
  if (!row.id) {
    return;
  }
  detailModalApi.setData(row).open();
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
          const result = await getMachineSettlementPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
          });
          hydrateCrossProjectCounts(result.list);
          return result;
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
  } as VxeTableGridOptions<ErpConstructionMachineApi.MachineSettlement>,
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <PaymentModal @success="handleRefresh" />
    <DetailModal :title="`机械月结详情 - ${detail?.no ?? ''}`">
      <div v-if="detail" class="mx-3 flex flex-col gap-3">
        <Descriptions :column="4" bordered size="small">
          <Descriptions.Item label="结算单号">
            {{ detail.no }}
          </Descriptions.Item>
          <Descriptions.Item label="供应商">
            {{ detail.supplierName || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="账期">
            {{ detail.periodYm }}
          </Descriptions.Item>
          <Descriptions.Item label="结算日期">
            {{ toDateString(detail.settleDate) ?? '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="归属项目">
            <template v-if="detail.projectId">
              {{ detail.projectName || `项目 #${detail.projectId}` }}
            </template>
            <template v-else>
              跨项目（{{ detail.projectAmounts?.length ?? 0 }} 个）
            </template>
          </Descriptions.Item>
          <Descriptions.Item label="租赁合同">
            {{ detail.contractNo || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="状态">
            <Tag :color="getSettlementStatusTag(detail.status).color">
              {{ getSettlementStatusTag(detail.status).label }}
            </Tag>
          </Descriptions.Item>
          <Descriptions.Item label="确认信息">
            {{ detail.confirmedBy || '-' }}
            {{ toDateString(detail.confirmTime) ?? '' }}
          </Descriptions.Item>
          <Descriptions.Item label="台班金额">
            {{ formatMoney(detail.shiftAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="调整金额">
            {{ formatMoney(detail.adjustAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="应付金额">
            {{ formatMoney(detail.payableAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="已付 / 未付">
            {{ formatMoney(detail.paidAmount) }} /
            <span
              :class="
                Number(detail.unpaidAmount ?? 0) < 0 ? 'text-red-500' : ''
              "
            >
              {{ formatMoney(detail.unpaidAmount) }}
            </span>
          </Descriptions.Item>
          <Descriptions.Item label="备注" :span="4">
            {{ detail.remark || '-' }}
          </Descriptions.Item>
        </Descriptions>
        <DetailItemGrid>
          <template #amount="{ row }">
            <span :class="Number(row.amount ?? 0) < 0 ? 'text-red-500' : ''">
              {{ formatMoney(row.amount) }}
            </span>
          </template>
        </DetailItemGrid>
        <div
          v-if="detail.projectAmounts && detail.projectAmounts.length > 0"
          class="rounded-md border border-gray-200 p-3"
        >
          <div class="mb-2 font-semibold">按项目成本分布</div>
          <div
            v-for="item in detail.projectAmounts"
            :key="item.projectId"
            class="flex items-center justify-between border-b border-dashed border-gray-100 py-1 text-sm last:border-0"
          >
            <span>{{ item.projectName || `项目 #${item.projectId}` }}</span>
            <span :class="Number(item.amount ?? 0) < 0 ? 'text-red-500' : ''">
              {{ formatMoney(item.amount) }}
            </span>
          </div>
        </div>
        <div class="rounded-md border border-gray-200 p-3">
          <div class="mb-2 font-semibold">付款记录</div>
          <div
            v-if="!detail.payments || detail.payments.length === 0"
            class="text-xs text-gray-500"
          >
            暂无付款记录
          </div>
          <div
            v-for="payment in detail.payments"
            :key="payment.paymentId"
            class="flex flex-wrap items-center justify-between gap-2 border-b border-dashed border-gray-100 py-1 text-sm last:border-0"
          >
            <span>
              {{ payment.paymentNo || `付款 #${payment.paymentId}` }}
              <span class="ml-2 text-xs text-gray-500">
                {{ toDateString(payment.paymentDate) ?? '-' }}
              </span>
            </span>
            <span class="flex items-center gap-3">
              <span>{{ formatMoney(payment.amount) }}</span>
              <Tag :color="getPaymentStatusColor(payment.itemStatus)">
                {{ payment.statusName || '-' }}
              </Tag>
              <span v-if="payment.failReason" class="text-xs text-red-500">
                {{ payment.failReason }}
              </span>
            </span>
          </div>
        </div>
      </div>
    </DetailModal>
    <Grid table-title="机械月结">
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: $t('ui.actionTitle.create', ['机械月结']),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:machine-settlement:create'],
              onClick: handleCreate,
            },
          ]"
        />
      </template>
      <template #projectScope="{ row }">
        <span v-if="row.projectId">
          {{ row.projectName || `项目 #${row.projectId}` }}
        </span>
        <span v-else>
          跨项目
          <span v-if="getCrossProjectCount(row) > 0">
            （{{ getCrossProjectCount(row) }} 个）
          </span>
        </span>
      </template>
      <template #unpaidAmount="{ row }">
        <span :class="Number(row.unpaidAmount ?? 0) < 0 ? 'text-red-500' : ''">
          {{ formatMoney(row.unpaidAmount) }}
        </span>
      </template>
      <template #status="{ row }">
        <Tag :color="getSettlementStatusTag(row.status).color">
          {{ getSettlementStatusTag(row.status).label }}
        </Tag>
      </template>
      <template #actions="{ row }">
        <TableAction
          :actions="[
            {
              label: '详情',
              type: 'link',
              icon: ACTION_ICON.VIEW,
              auth: ['erp:machine-settlement:query'],
              onClick: handleDetail.bind(null, row),
            },
            {
              label: $t('common.edit'),
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:machine-settlement:update'],
              ifShow: () => row.status === 0,
              onClick: handleEdit.bind(null, row),
            },
            {
              label: '确认过账',
              type: 'link',
              icon: ACTION_ICON.AUDIT,
              auth: ['erp:machine-settlement:confirm'],
              ifShow: () => row.status === 0,
              popConfirm: {
                title: `确认过账 ${row.no} 吗？确认后将按明细写入项目成本并形成应付。`,
                confirm: handleConfirm.bind(null, row),
              },
            },
            {
              label: '立即付款',
              type: 'link',
              icon: ACTION_ICON.ADD,
              ifShow: () => canPay(row) && hasOneStepPayAccess,
              onClick: handlePay.bind(null, row),
            },
            {
              label: '作废',
              type: 'link',
              danger: true,
              icon: ACTION_ICON.CLOSE,
              auth: ['erp:machine-settlement:void'],
              ifShow: () =>
                row.status === 10 && Number(row.paidAmount ?? 0) === 0,
              popConfirm: {
                title: `确认作废 ${row.no} 吗？将释放台班并红冲项目成本，仅未付款可作废。`,
                confirm: handleVoid.bind(null, row),
              },
            },
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:machine-settlement:delete'],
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
  </Page>
</template>
