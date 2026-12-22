<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { ref } from 'vue';
import { useRouter } from 'vue-router';

import { useAccess } from '@vben/access';
import { useVbenModal } from '@vben/common-ui';
import { downloadFileFromBlobPart } from '@vben/utils';

import { Button, message, Segmented, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  confirmPayroll,
  deletePayroll,
  exportPayroll,
  getPayrollPage,
  returnPayroll,
} from '#/api/erp/construction/labor';
import { DictTag } from '#/components/dict-tag';
import { $t } from '#/locales';

import { ERP_LABOR_DICT } from '../constants';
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

const router = useRouter();
const { hasAccessByCodes } = useAccess();

const STAGE_OPTIONS = [
  { label: '待确认', value: 0 },
  { label: '待发放', value: 10 },
  { label: '已发放', value: 20 },
  { label: '全部', value: -1 },
];
const activeStatus = ref<number>(0);

function handleStageChange(value: number | string) {
  activeStatus.value = typeof value === 'number' ? value : 0;
  void gridApi.reload();
}

function hasPendingPayment(row: ErpConstructionLaborApi.Payroll) {
  return Number(row.pendingPaymentAmount ?? 0) > 0;
}

function canReturn(row: ErpConstructionLaborApi.Payroll) {
  return (
    row.status === 10 &&
    Number(row.paidAmount ?? 0) === 0 &&
    !hasPendingPayment(row)
  );
}

function getReturnDisabledTip(row: ErpConstructionLaborApi.Payroll) {
  if (hasPendingPayment(row)) {
    const nos = row.pendingPaymentNos?.join('、') || '';
    return `已被待确认付款单${nos ? ` ${nos}` : ''} 占用，请先在收付款管理退回`;
  }
  return '已有付款记录，不能退回';
}

function goPayable() {
  void router.push('/erp/finance/payable-hub?tab=payable');
}

function goCashSettlement() {
  void router.push('/erp/finance/cash-settlement');
}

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
  const formValues = await gridApi.formApi.getValues();
  const data = await exportPayroll({
    ...formValues,
    status: activeStatus.value === -1 ? undefined : activeStatus.value,
  });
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
    message.success('工资单确认成功，已流转至应付台账');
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
            status: activeStatus.value === -1 ? undefined : activeStatus.value,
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
        <template #toolbar-actions>
          <div class="ml-3 flex flex-wrap items-center gap-3">
            <Segmented
              :options="STAGE_OPTIONS"
              :value="activeStatus"
              size="small"
              @change="handleStageChange"
            />
            <span class="text-xs font-normal text-muted-foreground">
              确认后自动流转至
              <Button
                class="!h-auto !px-1 text-xs"
                size="small"
                type="link"
                @click="goPayable"
              >
                应付台账
              </Button>
            </span>
          </div>
        </template>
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
        <template #status="{ row }">
          <div class="flex flex-wrap items-center gap-1" @click.stop>
            <template v-if="hasPendingPayment(row)">
              <Tag color="cyan">待出纳确认</Tag>
              <Button
                v-for="docNo in row.pendingPaymentNos ?? []"
                :key="docNo"
                class="!h-auto !px-1 text-xs"
                size="small"
                type="link"
                @click="goCashSettlement"
              >
                {{ docNo }}
              </Button>
            </template>
            <DictTag
              v-else
              :type="ERP_LABOR_DICT.PAYROLL_STATUS"
              :value="row.status"
            />
          </div>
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
                label: '去出纳确认',
                type: 'link',
                ifShow: () => hasPendingPayment(row),
                onClick: goCashSettlement,
              },
              {
                label: '退回',
                type: 'link',
                danger: true,
                icon: ACTION_ICON.REFRESH,
                auth: ['erp:payroll:confirm'],
                ifShow: () => row.status === 10,
                disabled: !canReturn(row),
                tooltip: canReturn(row)
                  ? undefined
                  : getReturnDisabledTip(row),
                popConfirm: {
                  title: `确认将工资单 ${row.no} 退回草稿继续修改吗？将反冲成本与借支冲销。`,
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
