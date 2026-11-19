<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { ref } from 'vue';

import { Page, useVbenModal } from '@vben/common-ui';

import { message, Tabs } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  approveRetentionAdjustment,
  approveRetentionRelease,
  deleteRetentionAdjustment,
  deleteRetentionRate,
  deleteRetentionRelease,
  getRetentionAdjustmentPage,
  getRetentionPage,
  getRetentionRatePage,
  getRetentionReleasePage,
  voidRetentionAdjustment,
  voidRetentionRelease,
} from '#/api/erp/construction/owner-finance';
import { $t } from '#/locales';

import { RETENTION_DOC_STATUS, RETENTION_STATUS } from '../owner-constants';
import {
  useAdjustmentGridColumns,
  useAdjustmentGridFormSchema,
  useRateGridColumns,
  useRateGridFormSchema,
  useReleaseGridColumns,
  useReleaseGridFormSchema,
  useRetentionGridColumns,
  useRetentionGridFormSchema,
} from './data';
import AdjustmentForm from './modules/adjustment-form.vue';
import Detail from './modules/detail.vue';
import RateForm from './modules/rate-form.vue';
import ReleaseForm from './modules/release-form.vue';
import SettleForm from './modules/settle-form.vue';

/** 质保金（台账 + 释放 + 调整 + 当月比率） */
defineOptions({ name: 'ErpConstructionFinanceRetention' });

const activeTab = ref('retention');

const [DetailModal, detailModalApi] = useVbenModal({
  connectedComponent: Detail,
  destroyOnClose: true,
});

const [RateFormModal, rateFormModalApi] = useVbenModal({
  connectedComponent: RateForm,
  destroyOnClose: true,
});

const [ReleaseFormModal, releaseFormModalApi] = useVbenModal({
  connectedComponent: ReleaseForm,
  destroyOnClose: true,
});

const [AdjustmentFormModal, adjustmentFormModalApi] = useVbenModal({
  connectedComponent: AdjustmentForm,
  destroyOnClose: true,
});

const [SettleFormModal, settleFormModalApi] = useVbenModal({
  connectedComponent: SettleForm,
  destroyOnClose: true,
});

/** 刷新台账 */
function handleRetentionRefresh() {
  retentionGridApi.query();
}

/** 刷新比率 */
function handleRateRefresh() {
  rateGridApi.query();
}

/** 刷新释放 */
function handleReleaseRefresh() {
  releaseGridApi.query();
}

/** 刷新调整 */
function handleAdjustmentRefresh() {
  adjustmentGridApi.query();
}

/** 释放/调整变更同时刷新台账（余额变化） */
function handleReleaseChange() {
  handleReleaseRefresh();
  handleRetentionRefresh();
}

function handleAdjustmentChange() {
  handleAdjustmentRefresh();
  handleRetentionRefresh();
}

/** 查看质保金台账详情 */
function handleDetail(row: ErpConstructionOwnerFinanceApi.Retention) {
  detailModalApi.setData(row).open();
}

/** 新增当月比率 */
function handleRateCreate() {
  rateFormModalApi.setData({}).open();
}

/** 编辑当月比率 */
function handleRateEdit(row: ErpConstructionOwnerFinanceApi.RetentionRate) {
  rateFormModalApi.setData(row).open();
}

/** 删除当月比率 */
async function handleRateDelete(
  row: ErpConstructionOwnerFinanceApi.RetentionRate,
) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.periodYm]),
    duration: 0,
  });
  try {
    await deleteRetentionRate(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.periodYm]));
    handleRateRefresh();
  } finally {
    hideLoading();
  }
}

/** 结算确认 */
function handleSettle(row: ErpConstructionOwnerFinanceApi.Retention) {
  settleFormModalApi.setData(row).open();
}

/** 从台账新增释放 */
function handleReleaseCreate(row?: ErpConstructionOwnerFinanceApi.Retention) {
  releaseFormModalApi.setData({ retentionId: row?.id }).open();
}

/** 从台账新增调整 */
function handleAdjustmentCreate(
  row?: ErpConstructionOwnerFinanceApi.Retention,
) {
  adjustmentFormModalApi.setData({ retentionId: row?.id }).open();
}

/** 编辑释放 */
function handleReleaseEdit(
  row: ErpConstructionOwnerFinanceApi.RetentionRelease,
) {
  releaseFormModalApi.setData({ id: row.id }).open();
}

/** 删除释放 */
async function handleReleaseDelete(
  row: ErpConstructionOwnerFinanceApi.RetentionRelease,
) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no]),
    duration: 0,
  });
  try {
    await deleteRetentionRelease(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no]));
    handleReleaseRefresh();
  } finally {
    hideLoading();
  }
}

/** 审批释放 */
async function handleReleaseApprove(
  row: ErpConstructionOwnerFinanceApi.RetentionRelease,
) {
  const hideLoading = message.loading({ content: '审批中...', duration: 0 });
  try {
    await approveRetentionRelease(row.id as number);
    message.success('审批成功，已生成质保金应收');
    handleReleaseChange();
  } finally {
    hideLoading();
  }
}

/** 作废释放 */
async function handleReleaseVoid(
  row: ErpConstructionOwnerFinanceApi.RetentionRelease,
) {
  const hideLoading = message.loading({ content: '作废中...', duration: 0 });
  try {
    await voidRetentionRelease(row.id as number);
    message.success('作废成功');
    handleReleaseChange();
  } finally {
    hideLoading();
  }
}

/** 编辑调整 */
function handleAdjustmentEdit(
  row: ErpConstructionOwnerFinanceApi.RetentionAdjustment,
) {
  adjustmentFormModalApi.setData({ id: row.id }).open();
}

/** 删除调整 */
async function handleAdjustmentDelete(
  row: ErpConstructionOwnerFinanceApi.RetentionAdjustment,
) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no]),
    duration: 0,
  });
  try {
    await deleteRetentionAdjustment(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no]));
    handleAdjustmentRefresh();
  } finally {
    hideLoading();
  }
}

/** 审批调整 */
async function handleAdjustmentApprove(
  row: ErpConstructionOwnerFinanceApi.RetentionAdjustment,
) {
  const hideLoading = message.loading({ content: '审批中...', duration: 0 });
  try {
    await approveRetentionAdjustment(row.id as number);
    message.success('审批成功');
    handleAdjustmentChange();
  } finally {
    hideLoading();
  }
}

/** 作废调整（仅草稿） */
async function handleAdjustmentVoid(
  row: ErpConstructionOwnerFinanceApi.RetentionAdjustment,
) {
  const hideLoading = message.loading({ content: '作废中...', duration: 0 });
  try {
    await voidRetentionAdjustment(row.id as number);
    message.success('作废成功');
    handleAdjustmentRefresh();
  } finally {
    hideLoading();
  }
}

const [RetentionGrid, retentionGridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useRetentionGridFormSchema(),
  },
  gridOptions: {
    columns: useRetentionGridColumns(),
    height: 600,
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          return await getRetentionPage({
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
  } as VxeTableGridOptions<ErpConstructionOwnerFinanceApi.Retention>,
});

const [ReleaseGrid, releaseGridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useReleaseGridFormSchema(),
  },
  gridOptions: {
    columns: useReleaseGridColumns(),
    height: 600,
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          return await getRetentionReleasePage({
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
  } as VxeTableGridOptions<ErpConstructionOwnerFinanceApi.RetentionRelease>,
});

const [AdjustmentGrid, adjustmentGridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useAdjustmentGridFormSchema(),
  },
  gridOptions: {
    columns: useAdjustmentGridColumns(),
    height: 600,
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          return await getRetentionAdjustmentPage({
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
  } as VxeTableGridOptions<ErpConstructionOwnerFinanceApi.RetentionAdjustment>,
});

const [RateGrid, rateGridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useRateGridFormSchema(),
  },
  gridOptions: {
    columns: useRateGridColumns(),
    height: 600,
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          return await getRetentionRatePage({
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
  } as VxeTableGridOptions<ErpConstructionOwnerFinanceApi.RetentionRate>,
});
</script>

<template>
  <Page auto-content-height>
    <DetailModal />
    <RateFormModal @success="handleRateRefresh" />
    <ReleaseFormModal @success="handleReleaseChange" />
    <AdjustmentFormModal @success="handleAdjustmentChange" />
    <SettleFormModal @success="handleAdjustmentChange" />
    <Tabs v-model:active-key="activeTab">
      <Tabs.TabPane key="retention" tab="台账" force-render>
        <RetentionGrid table-title="质保金台账">
          <template #actions="{ row }">
            <TableAction
              :actions="[
                {
                  label: $t('common.detail'),
                  type: 'link',
                  icon: ACTION_ICON.VIEW,
                  auth: ['erp:retention:query'],
                  onClick: handleDetail.bind(null, row),
                },
                {
                  label: '结算确认',
                  type: 'link',
                  icon: ACTION_ICON.AUDIT,
                  auth: ['erp:retention:approve'],
                  ifShow: () =>
                    row.status === RETENTION_STATUS.ACCRUING &&
                    Number(row.releasedAmount ?? 0) === 0,
                  onClick: handleSettle.bind(null, row),
                },
                {
                  label: '新增释放',
                  type: 'link',
                  icon: ACTION_ICON.ADD,
                  auth: ['erp:retention:create'],
                  ifShow: () =>
                    row.status === RETENTION_STATUS.SETTLED &&
                    Number(row.balanceAmount ?? 0) > 0,
                  onClick: handleReleaseCreate.bind(null, row),
                },
                {
                  label: '新增调整',
                  type: 'link',
                  icon: ACTION_ICON.ADD,
                  auth: ['erp:retention:create'],
                  ifShow: () => row.status !== RETENTION_STATUS.RELEASED,
                  onClick: handleAdjustmentCreate.bind(null, row),
                },
              ]"
            />
          </template>
        </RetentionGrid>
      </Tabs.TabPane>
      <Tabs.TabPane key="release" tab="释放" force-render>
        <ReleaseGrid table-title="质保金释放">
          <template #toolbar-tools>
            <TableAction
              :actions="[
                {
                  label: $t('ui.actionTitle.create', ['质保金释放']),
                  type: 'primary',
                  icon: ACTION_ICON.ADD,
                  auth: ['erp:retention:create'],
                  onClick: handleReleaseCreate.bind(null, undefined),
                },
              ]"
            />
          </template>
          <template #actions="{ row }">
            <TableAction
              :actions="[
                {
                  label: $t('common.edit'),
                  type: 'link',
                  icon: ACTION_ICON.EDIT,
                  auth: ['erp:retention:update'],
                  ifShow: () => row.status === RETENTION_DOC_STATUS.DRAFT,
                  onClick: handleReleaseEdit.bind(null, row),
                },
                {
                  label: $t('common.delete'),
                  type: 'link',
                  danger: true,
                  icon: ACTION_ICON.DELETE,
                  auth: ['erp:retention:delete'],
                  ifShow: () => row.status === RETENTION_DOC_STATUS.DRAFT,
                  popConfirm: {
                    title: $t('ui.actionMessage.deleteConfirm', [row.no]),
                    confirm: handleReleaseDelete.bind(null, row),
                  },
                },
                {
                  label: '审批',
                  type: 'link',
                  icon: ACTION_ICON.AUDIT,
                  auth: ['erp:retention:approve'],
                  ifShow: () => row.status === RETENTION_DOC_STATUS.DRAFT,
                  popConfirm: {
                    title: `确认审批释放 ${row.no} 吗？审批后将生成质保金应收。`,
                    confirm: handleReleaseApprove.bind(null, row),
                  },
                },
                {
                  label: '作废',
                  type: 'link',
                  danger: true,
                  icon: ACTION_ICON.CLOSE,
                  auth: ['erp:retention:void'],
                  ifShow: () =>
                    row.status === RETENTION_DOC_STATUS.DRAFT ||
                    row.status === RETENTION_DOC_STATUS.APPROVED,
                  popConfirm: {
                    title: `确认作废释放 ${row.no} 吗？关联应收有收款时会被拒绝。`,
                    confirm: handleReleaseVoid.bind(null, row),
                  },
                },
              ]"
            />
          </template>
        </ReleaseGrid>
      </Tabs.TabPane>
      <Tabs.TabPane key="adjustment" tab="调整" force-render>
        <AdjustmentGrid table-title="质保金调整">
          <template #toolbar-tools>
            <TableAction
              :actions="[
                {
                  label: $t('ui.actionTitle.create', ['质保金调整']),
                  type: 'primary',
                  icon: ACTION_ICON.ADD,
                  auth: ['erp:retention:create'],
                  onClick: handleAdjustmentCreate.bind(null, undefined),
                },
              ]"
            />
          </template>
          <template #actions="{ row }">
            <TableAction
              :actions="[
                {
                  label: $t('common.edit'),
                  type: 'link',
                  icon: ACTION_ICON.EDIT,
                  auth: ['erp:retention:update'],
                  ifShow: () => row.status === RETENTION_DOC_STATUS.DRAFT,
                  onClick: handleAdjustmentEdit.bind(null, row),
                },
                {
                  label: $t('common.delete'),
                  type: 'link',
                  danger: true,
                  icon: ACTION_ICON.DELETE,
                  auth: ['erp:retention:delete'],
                  ifShow: () => row.status === RETENTION_DOC_STATUS.DRAFT,
                  popConfirm: {
                    title: $t('ui.actionMessage.deleteConfirm', [row.no]),
                    confirm: handleAdjustmentDelete.bind(null, row),
                  },
                },
                {
                  label: '审批',
                  type: 'link',
                  icon: ACTION_ICON.AUDIT,
                  auth: ['erp:retention:approve'],
                  ifShow: () => row.status === RETENTION_DOC_STATUS.DRAFT,
                  popConfirm: {
                    title: `确认审批调整 ${row.no} 吗？`,
                    confirm: handleAdjustmentApprove.bind(null, row),
                  },
                },
                {
                  label: '作废',
                  type: 'link',
                  danger: true,
                  icon: ACTION_ICON.CLOSE,
                  auth: ['erp:retention:void'],
                  ifShow: () => row.status === RETENTION_DOC_STATUS.DRAFT,
                  popConfirm: {
                    title: `确认作废调整 ${row.no} 吗？`,
                    confirm: handleAdjustmentVoid.bind(null, row),
                  },
                },
              ]"
            />
          </template>
        </AdjustmentGrid>
      </Tabs.TabPane>
      <Tabs.TabPane key="rate" tab="当月比率" force-render>
        <RateGrid table-title="当月质保金比率">
          <template #toolbar-tools>
            <TableAction
              :actions="[
                {
                  label: $t('ui.actionTitle.create', ['当月比率']),
                  type: 'primary',
                  icon: ACTION_ICON.ADD,
                  auth: ['erp:retention:rate-update'],
                  onClick: handleRateCreate,
                },
              ]"
            />
          </template>
          <template #actions="{ row }">
            <TableAction
              :actions="[
                {
                  label: $t('common.edit'),
                  type: 'link',
                  icon: ACTION_ICON.EDIT,
                  auth: ['erp:retention:rate-update'],
                  onClick: handleRateEdit.bind(null, row),
                },
                {
                  label: $t('common.delete'),
                  type: 'link',
                  danger: true,
                  icon: ACTION_ICON.DELETE,
                  auth: ['erp:retention:rate-update'],
                  popConfirm: {
                    title: $t('ui.actionMessage.deleteConfirm', [row.periodYm]),
                    confirm: handleRateDelete.bind(null, row),
                  },
                },
              ]"
            />
          </template>
        </RateGrid>
      </Tabs.TabPane>
    </Tabs>
  </Page>
</template>
