<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { useAccess } from '@vben/access';
import { useVbenModal } from '@vben/common-ui';

import { Button } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { getRetentionPage } from '#/api/erp/construction/owner-finance';

import { RETENTION_STATUS } from '../owner-constants';
import { useRetentionGridColumns, useRetentionGridFormSchema } from './data';
import Detail from './modules/detail.vue';
import QuickReleaseForm from './modules/quick-release-form.vue';
import SettleForm from './modules/settle-form.vue';

/** 质保金台账（核定总结算 / 释放转应收） */
defineOptions({ name: 'ErpConstructionFinanceRetentionContent' });

const { hasAccessByCodes } = useAccess();

const [DetailModal, detailModalApi] = useVbenModal({
  connectedComponent: Detail,
  destroyOnClose: true,
});

const [SettleFormModal, settleFormModalApi] = useVbenModal({
  connectedComponent: SettleForm,
  destroyOnClose: true,
});

const [QuickReleaseFormModal, quickReleaseFormModalApi] = useVbenModal({
  connectedComponent: QuickReleaseForm,
  destroyOnClose: true,
});

/** 刷新台账 */
function handleRefresh() {
  gridApi.query();
}

/** 查看质保金台账详情 */
function handleDetail(row: ErpConstructionOwnerFinanceApi.Retention) {
  detailModalApi.setData(row).open();
}

/** 核定总结算 */
function handleSettle(row: ErpConstructionOwnerFinanceApi.Retention) {
  settleFormModalApi.setData(row).open();
}

/** 释放转应收 */
function handleQuickRelease(row: ErpConstructionOwnerFinanceApi.Retention) {
  quickReleaseFormModalApi.setData(row).open();
}

const [Grid, gridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useRetentionGridFormSchema(),
  },
  gridOptions: {
    columns: useRetentionGridColumns(),
    height: 'auto',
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
</script>

<template>
  <DetailModal />
  <SettleFormModal @success="handleRefresh" />
  <QuickReleaseFormModal @success="handleRefresh" />
  <Grid table-title="质保金台账">
    <template #projectName="{ row }">
      <Button
        v-if="hasAccessByCodes(['erp:retention:query'])"
        class="!px-0"
        size="small"
        type="link"
        @click.stop="handleDetail(row)"
      >
        {{ row.projectName || '-' }}
      </Button>
      <span v-else>{{ row.projectName || '-' }}</span>
    </template>
    <template #actions="{ row }">
      <TableAction
        :actions="[
          {
            label: '核定总结算',
            type: 'link',
            icon: ACTION_ICON.AUDIT,
            auth: ['erp:retention:approve'],
            ifShow: () =>
              (row.status === RETENTION_STATUS.ACCRUING ||
                row.status === RETENTION_STATUS.SETTLED) &&
              Number(row.releasedAmount ?? 0) === 0,
            onClick: handleSettle.bind(null, row),
          },
          {
            label: '释放转应收',
            type: 'link',
            icon: ACTION_ICON.ADD,
            auth: ['erp:retention:approve'],
            ifShow: () =>
              row.status === RETENTION_STATUS.SETTLED &&
              Number(row.balanceAmount ?? 0) > 0,
            onClick: handleQuickRelease.bind(null, row),
          },
        ]"
      />
    </template>
  </Grid>
</template>
