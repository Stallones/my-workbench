<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { ref } from 'vue';
import { useRouter } from 'vue-router';

import { useAccess } from '@vben/access';
import { Page, useVbenDrawer, useVbenModal } from '@vben/common-ui';

import { Button, message, Modal, Segmented } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deleteMeasurement,
  getMeasurementPage,
  returnMeasurement,
  submitMeasurement,
} from '#/api/erp/construction/owner-finance';
import { $t } from '#/locales';

import { formatMoney, MEASUREMENT_STATUS } from '../owner-constants';
import {
  getMeasurementCategorySubtotals,
  useGridColumns,
  useGridFormSchema,
} from './data';
import ApproveForm from './modules/approve-form.vue';
import ConsumptionForm from './modules/consumption-form.vue';
import Detail from './modules/detail.vue';
import Form from './modules/form.vue';

/** 月度计量 */
defineOptions({ name: 'ErpConstructionFinanceMeasurement' });

const router = useRouter();
const { hasAccessByCodes } = useAccess();

type MeasurementStage = 'ALL' | 'APPROVED' | 'IN_PROGRESS';

const STAGE_OPTIONS = [
  { label: '待申报/待审定', value: 'IN_PROGRESS' },
  { label: '已审定', value: 'APPROVED' },
  { label: '全部', value: 'ALL' },
];

const activeStage = ref<MeasurementStage>('IN_PROGRESS');

function handleStageChange(value: number | string) {
  activeStage.value =
    typeof value === 'string' ? (value as MeasurementStage) : 'IN_PROGRESS';
  void gridApi.reload();
}

function goReceivableHub() {
  void router.push('/erp/finance/receivable-hub?tab=receivable');
}

const [FormDrawer, formDrawerApi] = useVbenDrawer({
  connectedComponent: Form,
  destroyOnClose: true,
});

const [ApproveModal, approveModalApi] = useVbenModal({
  connectedComponent: ApproveForm,
  destroyOnClose: true,
});

const [DetailModal, detailModalApi] = useVbenModal({
  connectedComponent: Detail,
  destroyOnClose: true,
});

const [ConsumptionModal, consumptionModalApi] = useVbenModal({
  connectedComponent: ConsumptionForm,
  destroyOnClose: true,
});

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

/** 审定成功后刷新并提示流转至应收管理 */
function handleApproved() {
  handleRefresh();
  Modal.success({
    title: '审定成功',
    content: '审定成功，已生成应收并流转至应收管理（质保金同步计提）。',
    okText: '前往应收管理',
    okCancel: true,
    cancelText: '留在月度计量',
    onOk: () => {
      goReceivableHub();
    },
  });
}

/** 新增计量单 */
function handleCreate() {
  formDrawerApi.setData({}).open();
}

/** 编辑计量单 */
function handleEdit(row: ErpConstructionOwnerFinanceApi.Measurement) {
  formDrawerApi.setData({ id: row.id }).open();
}

/** 查看详情 */
function handleDetail(row: ErpConstructionOwnerFinanceApi.Measurement) {
  detailModalApi.setData(row).open();
}

/** 审定 */
function handleApprove(row: ErpConstructionOwnerFinanceApi.Measurement) {
  approveModalApi.setData(row).open();
}

/** 材料消耗维护（草稿/已申报） */
function handleConsumptions(row: ErpConstructionOwnerFinanceApi.Measurement) {
  consumptionModalApi.setData({ id: row.id }).open();
}

/** 提交计量单 */
async function handleSubmit(row: ErpConstructionOwnerFinanceApi.Measurement) {
  const hideLoading = message.loading({ content: '提交中...', duration: 0 });
  try {
    await submitMeasurement(row.id as number);
    message.success('提交成功');
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 退回计量单（仅已申报 -> 退回草稿继续修改；已审定须在应收台账退回） */
async function handleReturn(row: ErpConstructionOwnerFinanceApi.Measurement) {
  const hideLoading = message.loading({
    content: '退回草稿中...',
    duration: 0,
  });
  try {
    await returnMeasurement(row.id as number);
    message.success('已退回草稿，可继续修改');
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 删除计量单 */
async function handleDelete(row: ErpConstructionOwnerFinanceApi.Measurement) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no]),
    duration: 0,
  });
  try {
    await deleteMeasurement(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no]));
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 是否可退回草稿：仅已申报阶段尚未进入应收台账 */
function canReturn(row: ErpConstructionOwnerFinanceApi.Measurement) {
  return row.status === MEASUREMENT_STATUS.DECLARED;
}

const [Grid, gridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useGridFormSchema(),
  },
  gridOptions: {
    columns: useGridColumns(),
    expandConfig: {
      expandAll: false,
    },
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          return await getMeasurementPage({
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
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpConstructionOwnerFinanceApi.Measurement>,
});
</script>

<template>
  <Page auto-content-height>
    <FormDrawer @success="handleRefresh" />
    <ApproveModal @success="handleApproved" />
    <DetailModal />
    <ConsumptionModal @success="handleRefresh" />
    <Grid table-title="月度计量">
      <template #toolbar-actions>
        <div class="ml-3 flex flex-wrap items-center gap-3">
          <Segmented
            :options="STAGE_OPTIONS"
            :value="activeStage"
            size="small"
            @change="handleStageChange"
          />
          <span class="text-xs font-normal text-muted-foreground">
            审定后自动流转至
            <Button
              class="!h-auto !px-1 text-xs"
              size="small"
              type="link"
              @click="goReceivableHub"
            >
              应收管理
            </Button>
            （质保金同步计提）
          </span>
        </div>
      </template>
      <template #no="{ row }">
        <Button
          v-if="hasAccessByCodes(['erp:measurement:query'])"
          class="!px-0"
          size="small"
          type="link"
          @click.stop="handleDetail(row)"
        >
          {{ row.no }}
        </Button>
        <span v-else>{{ row.no }}</span>
      </template>
      <template #expand_content="{ row }">
        <div
          :class="
            getMeasurementCategorySubtotals(row).length > 3
              ? 'mx-4 my-2 grid grid-cols-4 gap-3'
              : 'mx-4 my-2 grid grid-cols-3 gap-3'
          "
        >
          <div
            v-for="item in getMeasurementCategorySubtotals(row)"
            :key="item.key"
            class="rounded border bg-card p-2"
          >
            <div class="mb-1 text-xs text-gray-500">{{ item.label }}</div>
            <div class="text-sm">
              申报
              <span :class="item.declaredAmount < 0 ? 'text-red-500' : ''">
                {{ formatMoney(item.declaredAmount) }}
              </span>
            </div>
            <div class="text-sm">
              审定
              <span :class="item.approvedAmount < 0 ? 'text-red-500' : ''">
                {{ formatMoney(item.approvedAmount) }}
              </span>
            </div>
          </div>
        </div>
      </template>
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: $t('ui.actionTitle.create', ['月度计量']),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:measurement:create'],
              onClick: handleCreate,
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
              auth: ['erp:measurement:update'],
              ifShow: () => row.status === MEASUREMENT_STATUS.DRAFT,
              onClick: handleEdit.bind(null, row),
            },
            {
              label: '提交',
              type: 'link',
              icon: ACTION_ICON.AUDIT,
              auth: ['erp:measurement:submit'],
              ifShow: () => row.status === MEASUREMENT_STATUS.DRAFT,
              popConfirm: {
                title: `确认要提交计量单 ${row.no} 吗？提交后将冻结当月质保金率。`,
                confirm: handleSubmit.bind(null, row),
              },
            },
            {
              label: '审定',
              type: 'link',
              icon: ACTION_ICON.AUDIT,
              auth: ['erp:measurement:approve'],
              ifShow: () => row.status === MEASUREMENT_STATUS.DECLARED,
              onClick: handleApprove.bind(null, row),
            },
            {
              label: '材料消耗',
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:measurement:update-consumption'],
              ifShow: () =>
                row.status === MEASUREMENT_STATUS.DRAFT ||
                row.status === MEASUREMENT_STATUS.DECLARED,
              onClick: handleConsumptions.bind(null, row),
            },
            {
              label: '去应收台账',
              type: 'link',
              ifShow: () => row.status === MEASUREMENT_STATUS.APPROVED,
              onClick: goReceivableHub,
            },
            {
              label: '退回',
              type: 'link',
              danger: true,
              icon: ACTION_ICON.REFRESH,
              auth: ['erp:measurement:approve', 'erp:measurement:void'],
              ifShow: () => canReturn(row),
              popConfirm: {
                title: `确认将计量单 ${row.no} 退回草稿继续修改吗？`,
                confirm: handleReturn.bind(null, row),
              },
            },
          ]"
          :drop-down-actions="[
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:measurement:delete'],
              ifShow: () => row.status === MEASUREMENT_STATUS.DRAFT,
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
