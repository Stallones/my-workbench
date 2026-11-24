<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceInvoiceApi } from '#/api/erp/construction/finance/invoice';

import { computed, onMounted, ref, watch } from 'vue';

import { Page, useVbenModal } from '@vben/common-ui';

import {
  Alert,
  Button,
  Input,
  message,
  Select,
  Table,
  Tabs,
} from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deleteInvoice,
  getInvoicePage,
  getInvoiceProjectSummary,
  voidInvoice,
} from '#/api/erp/construction/finance/invoice';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { $t } from '#/locales';

import { formatMoney, INVOICE_STATUS } from '../constants';
import { useGridColumns, useGridFormSchema } from './data';
import Form from './modules/form.vue';

/** 发票与税费（聚合页：发票登记台账 / 项目开票与税费汇总） */
defineOptions({ name: 'ErpConstructionFinanceInvoiceTax' });

const activeTab = ref('ledger');

// ==================== Tab 1 发票台账 ====================

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

/** 刷新台账（同步刷新汇总） */
function handleRefresh() {
  gridApi.query();
  if (activeTab.value === 'summary') {
    void loadSummary();
  }
}

/** 新增发票 */
function handleCreate() {
  formModalApi.setData({}).open();
}

/** 编辑发票（采购入库同步票仅允许改抬头） */
function handleEdit(row: ErpConstructionFinanceInvoiceApi.Invoice) {
  formModalApi.setData({ id: row.id }).open();
}

/** 作废发票（同步票须回采购入库反审核） */
async function handleVoid(row: ErpConstructionFinanceInvoiceApi.Invoice) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({ content: '作废中...', duration: 0 });
  try {
    await voidInvoice(row.id);
    message.success('作废成功');
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 删除发票（同步票须回采购入库反审核） */
async function handleDelete(row: ErpConstructionFinanceInvoiceApi.Invoice) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no ?? '']),
    duration: 0,
  });
  try {
    await deleteInvoice(row.id);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no ?? '']));
    handleRefresh();
  } finally {
    hideLoading();
  }
}

function isSynced(row: ErpConstructionFinanceInvoiceApi.Invoice) {
  return Boolean(row.purchaseInSynced);
}

function isVoid(row: ErpConstructionFinanceInvoiceApi.Invoice) {
  return row.status === INVOICE_STATUS.VOID;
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
          return await getInvoicePage({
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
  } as VxeTableGridOptions<ErpConstructionFinanceInvoiceApi.Invoice>,
});

// ==================== Tab 2 项目开票与税费汇总 ====================

const summaryLoading = ref(false);
const summaryRows = ref<
  ErpConstructionFinanceInvoiceApi.InvoiceProjectSummary[]
>([]);
const summaryProjectId = ref<number>();
const summaryPeriodYm = ref('');
const projectOptions = ref<{ label: string; value: number }[]>([]);

const gapSummaryCount = computed(
  () =>
    summaryRows.value.filter((row) => Number(row.qualInvoiceGapAmount ?? 0) > 0)
      .length,
);

/** 汇总表格按列取金额（模板内避免动态索引类型告警） */
function getSummaryAmount(
  record: ErpConstructionFinanceInvoiceApi.InvoiceProjectSummary,
  key: string,
) {
  return (record as Record<string, any>)[key];
}

/** 加载项目开票与税费汇总 */
async function loadSummary() {
  summaryLoading.value = true;
  try {
    summaryRows.value = await getInvoiceProjectSummary({
      projectId: summaryProjectId.value,
      periodYm: summaryPeriodYm.value || undefined,
    });
  } finally {
    summaryLoading.value = false;
  }
}

/** 重置汇总筛选 */
async function resetSummary() {
  summaryProjectId.value = undefined;
  summaryPeriodYm.value = '';
  await loadSummary();
}

watch(activeTab, (tab) => {
  if (tab === 'summary') {
    void loadSummary();
  }
});

onMounted(async () => {
  try {
    const projects = await getProjectSimpleList();
    projectOptions.value = projects.map((project) => ({
      label: project.name ?? `#${project.id}`,
      value: project.id as number,
    }));
    const defaultProject = projects.find((project) => project.defaultStatus);
    if (defaultProject?.id && summaryProjectId.value === undefined) {
      summaryProjectId.value = defaultProject.id;
    }
  } catch {
    projectOptions.value = [];
  }
  await loadSummary();
});

const summaryColumns: TableColumnsType<ErpConstructionFinanceInvoiceApi.InvoiceProjectSummary> =
  [
    {
      title: '项目',
      dataIndex: 'projectName',
      key: 'projectName',
      width: 180,
      fixed: 'left',
    },
    {
      title: '审定产值',
      dataIndex: 'approvedOutputAmount',
      key: 'approvedOutputAmount',
      width: 130,
      align: 'right',
    },
    {
      title: '资质→甲方开票',
      dataIndex: 'qualToOwnerAmount',
      key: 'qualToOwnerAmount',
      width: 140,
      align: 'right',
    },
    {
      title: '未给甲方开票',
      dataIndex: 'unbilledOwnerAmount',
      key: 'unbilledOwnerAmount',
      width: 140,
      align: 'right',
    },
    {
      title: '对外销项税额',
      dataIndex: 'qualToOwnerTaxAmount',
      key: 'qualToOwnerTaxAmount',
      width: 130,
      align: 'right',
    },
    {
      title: '个体→资质开票',
      dataIndex: 'selfToQualAmount',
      key: 'selfToQualAmount',
      width: 140,
      align: 'right',
    },
    {
      title: '供应商→资质',
      dataIndex: 'supplierToQualAmount',
      key: 'supplierToQualAmount',
      width: 130,
      align: 'right',
    },
    {
      title: '供应商→我方',
      dataIndex: 'supplierToSelfAmount',
      key: 'supplierToSelfAmount',
      width: 130,
      align: 'right',
    },
    {
      title: '专票进项税',
      dataIndex: 'supplierSpecialTaxAmount',
      key: 'supplierSpecialTaxAmount',
      width: 120,
      align: 'right',
    },
    {
      title: '尚缺资质票额',
      dataIndex: 'qualInvoiceGapAmount',
      key: 'qualInvoiceGapAmount',
      width: 140,
      align: 'right',
    },
    {
      title: '个体实缴税',
      dataIndex: 'selfTaxPaidAmount',
      key: 'selfTaxPaidAmount',
      width: 120,
      align: 'right',
    },
    {
      title: '资质扣税',
      dataIndex: 'qualTaxDeductAmount',
      key: 'qualTaxDeductAmount',
      width: 120,
      align: 'right',
    },
    {
      title: '资质管理费',
      dataIndex: 'qualMgmtFeeAmount',
      key: 'qualMgmtFeeAmount',
      width: 120,
      align: 'right',
    },
    {
      title: '其他税金成本',
      dataIndex: 'otherTaxCostAmount',
      key: 'otherTaxCostAmount',
      width: 130,
      align: 'right',
    },
    {
      title: '税金成本合计',
      dataIndex: 'totalTaxCostAmount',
      key: 'totalTaxCostAmount',
      width: 130,
      align: 'right',
    },
  ];
</script>

<template>
  <Page auto-content-height>
    <div class="finance-hub flex h-full min-h-0 flex-col px-2 pt-2">
      <Tabs v-model:active-key="activeTab" class="min-h-0 flex-1">
        <Tabs.TabPane key="ledger" tab="发票登记台账" force-render>
          <div v-if="activeTab === 'ledger'" class="h-full min-h-0">
            <FormModal @success="handleRefresh" />
            <Grid table-title="发票登记台账">
              <template #toolbar-tools>
                <TableAction
                  :actions="[
                    {
                      label: $t('ui.actionTitle.create', ['发票']),
                      type: 'primary',
                      icon: ACTION_ICON.ADD,
                      auth: ['erp:fin-invoice:create'],
                      onClick: handleCreate,
                    },
                  ]"
                />
              </template>
              <template #actions="{ row }">
                <TableAction
                  :actions="[
                    {
                      label: isSynced(row) ? '改抬头' : $t('common.edit'),
                      type: 'link',
                      icon: ACTION_ICON.EDIT,
                      auth: ['erp:fin-invoice:update'],
                      ifShow: () => !isVoid(row),
                      onClick: handleEdit.bind(null, row),
                    },
                    {
                      label: '作废',
                      type: 'link',
                      danger: true,
                      icon: ACTION_ICON.CLOSE,
                      auth: ['erp:fin-invoice:void'],
                      ifShow: () => !isVoid(row) && !isSynced(row),
                      popConfirm: {
                        title: `确认作废发票 ${row.no} 吗？`,
                        confirm: handleVoid.bind(null, row),
                      },
                    },
                    {
                      label: $t('common.delete'),
                      type: 'link',
                      danger: true,
                      icon: ACTION_ICON.DELETE,
                      auth: ['erp:fin-invoice:delete'],
                      ifShow: () => !isVoid(row) && !isSynced(row),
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
        </Tabs.TabPane>
        <Tabs.TabPane key="summary" tab="项目开票与税费汇总" force-render>
          <div
            v-if="activeTab === 'summary'"
            class="flex h-full min-h-0 flex-col gap-2"
          >
            <div class="flex shrink-0 flex-wrap items-center gap-2">
              <Select
                v-model:value="summaryProjectId"
                :options="projectOptions"
                allow-clear
                show-search
                class="w-64"
                placeholder="全部项目"
                :filter-option="
                  (input, option) =>
                    String(option?.label ?? '')
                      .toLowerCase()
                      .includes(input.toLowerCase())
                "
              />
              <Input
                v-model:value="summaryPeriodYm"
                allow-clear
                class="w-40"
                placeholder="归属月份 YYYY-MM"
              />
              <Button
                type="primary"
                :loading="summaryLoading"
                @click="loadSummary"
              >
                查询
              </Button>
              <Button @click="resetSummary">重置</Button>
            </div>
            <Alert
              v-if="gapSummaryCount > 0"
              class="shrink-0"
              type="warning"
              show-icon
              :message="`存在 ${gapSummaryCount} 个项目尚缺资质公司票额，请尽快补开个体→资质或供应商→资质发票`"
            />
            <div class="min-h-0 flex-1 overflow-auto rounded-md bg-card">
              <Table
                :columns="summaryColumns"
                :data-source="summaryRows"
                :loading="summaryLoading"
                :pagination="false"
                :scroll="{ x: 2000 }"
                row-key="projectId"
                size="small"
              >
                <template #bodyCell="{ column, record }">
                  <template
                    v-if="
                      [
                        'approvedOutputAmount',
                        'qualToOwnerAmount',
                        'unbilledOwnerAmount',
                        'qualToOwnerTaxAmount',
                        'selfToQualAmount',
                        'supplierToQualAmount',
                        'supplierToSelfAmount',
                        'supplierSpecialTaxAmount',
                        'qualInvoiceGapAmount',
                        'selfTaxPaidAmount',
                        'qualTaxDeductAmount',
                        'qualMgmtFeeAmount',
                        'otherTaxCostAmount',
                        'totalTaxCostAmount',
                      ].includes(column.key as string)
                    "
                  >
                    <span
                      :class="
                        (column.key === 'qualInvoiceGapAmount' &&
                          Number(record.qualInvoiceGapAmount ?? 0) > 0) ||
                        (column.key === 'unbilledOwnerAmount' &&
                          Number(record.unbilledOwnerAmount ?? 0) > 0)
                          ? 'font-semibold text-red-500'
                          : ''
                      "
                    >
                      {{
                        formatMoney(
                          getSummaryAmount(record, column.dataIndex as string),
                        )
                      }}
                    </span>
                  </template>
                </template>
              </Table>
            </div>
          </div>
        </Tabs.TabPane>
      </Tabs>
    </div>
  </Page>
</template>

<style scoped>
.finance-hub :deep(.ant-tabs) {
  display: flex;
  flex-direction: column;
}

.finance-hub :deep(.ant-tabs-nav) {
  margin-bottom: 8px;
}

.finance-hub :deep(.ant-tabs-content-holder) {
  display: flex;
  flex: 1;
  min-height: 0;
}

.finance-hub :deep(.ant-tabs-content) {
  flex: 1;
  min-height: 0;
}

.finance-hub :deep(.ant-tabs-tabpane) {
  height: 100%;
}
</style>
