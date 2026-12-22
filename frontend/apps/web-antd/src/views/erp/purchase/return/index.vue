<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpPurchaseReturnApi } from '#/api/erp/purchase/return';

import { ref } from 'vue';
import { useRouter } from 'vue-router';

import { useAccess } from '@vben/access';
import { DocAlert, Page, useVbenModal } from '@vben/common-ui';
import { downloadFileFromBlobPart, isEmpty } from '@vben/utils';

import { Button, message, Segmented } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deletePurchaseReturn,
  exportPurchaseReturn,
  getPurchaseReturnPage,
  updatePurchaseReturnStatus,
} from '#/api/erp/purchase/return';
import { $t } from '#/locales';

import { useGridColumns, useGridFormSchema } from './data';
import Form from './modules/form.vue';

/** ERP 采购退货列表 */
defineOptions({ name: 'ErpPurchaseReturn' });

type StageKey = 'ALL' | 'PENDING_AUDIT' | 'SETTLED' | 'TRANSFERRED';

const router = useRouter();
const { hasAccessByCodes } = useAccess();
const activeStage = ref<StageKey>('PENDING_AUDIT');

const STAGE_OPTIONS = [
  { label: '待审批', value: 'PENDING_AUDIT' },
  { label: '已流转', value: 'TRANSFERRED' },
  { label: '已结清', value: 'SETTLED' },
  { label: '全部', value: 'ALL' },
];

function buildStageParams() {
  switch (activeStage.value) {
    case 'PENDING_AUDIT': {
      return { status: 10 };
    }
    case 'SETTLED': {
      return { status: 20, refundStatus: 2 };
    }
    case 'TRANSFERRED': {
      return { status: 20, refundEnable: true };
    }
    default: {
      return {};
    }
  }
}

function handleStageChange(value: number | string) {
  activeStage.value =
    typeof value === 'string' ? (value as StageKey) : 'PENDING_AUDIT';
  checkedIds.value = [];
  void gridApi.reload();
}

function goPayableHub() {
  void router.push('/erp/finance/payable-hub?tab=payable');
}

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

const checkedIds = ref<number[]>([]);
function handleRowCheckboxChange({
  records,
}: {
  records: ErpPurchaseReturnApi.PurchaseReturn[];
}) {
  checkedIds.value = records.map((item) => item.id!);
}

/** 新增采购退货 */
function handleCreate() {
  formModalApi.setData({ formType: 'create' }).open();
}

/** 编辑采购退货 */
function handleEdit(row: ErpPurchaseReturnApi.PurchaseReturn) {
  formModalApi.setData({ formType: 'edit', id: row.id }).open();
}

/** 查看详情 */
function handleDetail(row: ErpPurchaseReturnApi.PurchaseReturn) {
  formModalApi.setData({ formType: 'detail', id: row.id }).open();
}

/** 删除采购退货 */
async function handleDelete(ids: number[]) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting'),
    duration: 0,
  });
  try {
    await deletePurchaseReturn(ids);
    message.success($t('ui.actionMessage.deleteSuccess'));
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 审批/退回操作 */
async function handleUpdateStatus(
  row: ErpPurchaseReturnApi.PurchaseReturn,
  status: number,
) {
  const hideLoading = message.loading({
    content: `${status === 20 ? '审批' : '退回'}中...`,
    duration: 0,
  });
  try {
    await updatePurchaseReturnStatus(row.id!, status);
    message.success(
      status === 20 ? '审批成功，已进入应付管理抵扣待付余额' : '已退回草稿',
    );
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 导出表格 */
async function handleExport() {
  const formValues = await gridApi.formApi.getValues();
  const data = await exportPurchaseReturn({
    ...formValues,
    ...buildStageParams(),
  });
  downloadFileFromBlobPart({ fileName: '采购退货.xls', source: data });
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
          checkedIds.value = [];
          return await getPurchaseReturnPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
            ...buildStageParams(),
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
  } as VxeTableGridOptions<ErpPurchaseReturnApi.PurchaseReturn>,
  gridEvents: {
    checkboxAll: handleRowCheckboxChange,
    checkboxChange: handleRowCheckboxChange,
  },
});
</script>

<template>
  <Page auto-content-height>
    <template #doc>
      <DocAlert
        title="【采购】采购订单、入库、退货"
        url="https://doc.iocoder.cn/erp/purchase/"
      />
    </template>
    <FormModal @success="handleRefresh" />

    <Grid table-title="采购退货列表">
      <template #toolbar-actions>
        <div class="ml-3 flex flex-wrap items-center gap-3">
          <Segmented
            :options="STAGE_OPTIONS"
            :value="activeStage"
            size="small"
            @change="handleStageChange"
          />
          <span class="text-xs font-normal text-muted-foreground">
            审批后自动抵扣
            <Button
              class="!h-auto !px-1 text-xs"
              size="small"
              type="link"
              @click="goPayableHub"
            >
              应付管理
            </Button>
            待付余额
          </span>
        </div>
      </template>
      <template #no="{ row }">
        <Button
          v-if="hasAccessByCodes(['erp:purchase-return:query'])"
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
              label: $t('ui.actionTitle.create', ['采购退货']),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:purchase-return:create'],
              onClick: handleCreate,
            },
            {
              label: $t('ui.actionTitle.export'),
              type: 'primary',
              icon: ACTION_ICON.DOWNLOAD,
              auth: ['erp:purchase-return:export'],
              onClick: handleExport,
            },
            {
              label: '批量删除',
              type: 'primary',
              danger: true,
              disabled: isEmpty(checkedIds),
              icon: ACTION_ICON.DELETE,
              auth: ['erp:purchase-return:delete'],
              popConfirm: {
                title: `是否删除所选中数据？`,
                confirm: handleDelete.bind(null, checkedIds),
              },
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
              auth: ['erp:purchase-return:update'],
              ifShow: () => row.status !== 20,
              onClick: handleEdit.bind(null, row),
            },
            {
              label: '审批',
              type: 'link',
              icon: ACTION_ICON.AUDIT,
              auth: ['erp:purchase-return:update-status'],
              ifShow: () => row.status === 10,
              popConfirm: {
                title: `确认审批${row.no}吗？`,
                confirm: handleUpdateStatus.bind(null, row, 20),
              },
            },
            {
              label: '退回',
              type: 'link',
              danger: true,
              icon: ACTION_ICON.REFRESH,
              auth: ['erp:purchase-return:update-status'],
              ifShow: () => row.status === 20,
              popConfirm: {
                title: `确认将${row.no}退回草稿继续修改吗？`,
                confirm: handleUpdateStatus.bind(null, row, 10),
              },
            },
          ]"
          :drop-down-actions="[
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:purchase-return:delete'],
              ifShow: () => row.status !== 20,
              popConfirm: {
                title: $t('ui.actionMessage.deleteConfirm', [row.no]),
                confirm: () => handleDelete([row.id!]),
              },
            },
          ]"
        />
      </template>
    </Grid>
  </Page>
</template>
