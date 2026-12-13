<script lang="ts" setup>
import type { ReimburseTreeSelection } from './modules/reimburse-tree.vue';

import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { ref } from 'vue';

import { useAccess } from '@vben/access';
import { confirm, Page, useVbenDrawer, useVbenModal } from '@vben/common-ui';

import { Button, Card, Image, message, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  batchApproveReimburse,
  deleteReimburse,
  getReimbursePage,
  returnReimburse,
} from '#/api/erp/construction/finance';
import { $t } from '#/locales';

import { REIMBURSE_STATUS } from '../constants';
import {
  getReimburseStatusColor,
  getReimburseStatusLabel,
  useGridColumns,
  useGridFormSchema,
} from './data';
import ApproveForm from './modules/approve-form.vue';
import Detail from './modules/detail.vue';
import Form from './modules/form.vue';
import ReimburseTree from './modules/reimburse-tree.vue';

const props = withDefaults(
  defineProps<{
    defaultPayWithSalary?: boolean;
    expenseCategory?: string;
    title?: string;
  }>(),
  {
    title: '报销单',
    expenseCategory: undefined,
    defaultPayWithSalary: false,
  },
);

const { hasAccessByCodes } = useAccess();
const selectedRows = ref<ErpConstructionFinanceApi.Reimburse[]>([]);
const treeRef = ref<InstanceType<typeof ReimburseTree>>();
const treeSelection = ref<ReimburseTreeSelection>({ mode: 'all' });

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

const [ApproveModal, approveModalApi] = useVbenModal({
  connectedComponent: ApproveForm,
  destroyOnClose: true,
});

const [DetailDrawer, detailDrawerApi] = useVbenDrawer({
  connectedComponent: Detail,
  destroyOnClose: true,
});

/** 刷新表格与左侧树统计 */
function handleRefresh() {
  selectedRows.value = [];
  gridApi.query();
  void treeRef.value?.reload(true);
}

/** 左侧树选择变更 */
function handleTreeSelect(selection: ReimburseTreeSelection) {
  treeSelection.value = selection;
  selectedRows.value = [];
  gridApi.query();
}

/** 批量审批：按申请金额全额审批并进入应付台账，可跨报销人 */
async function handleBatchApprove() {
  const rows = selectedRows.value;
  if (rows.length === 0) {
    message.warning('请先勾选待审批的报销记录');
    return;
  }
  const invalid = rows.find((row) => row.status !== REIMBURSE_STATUS.DRAFT);
  if (invalid) {
    message.warning(`报销单 ${invalid.no} 不是待审批状态，不能批量审批`);
    return;
  }
  try {
    await confirm(
      `已选 ${rows.length} 笔报销单，将按申请金额全额审批并进入应付台账，是否继续？`,
    );
  } catch {
    return;
  }
  const hideLoading = message.loading({
    content: '批量审批中...',
    duration: 0,
  });
  try {
    await batchApproveReimburse({
      ids: rows.map((row) => row.id as number),
    });
    message.success('批量审批成功，已进入应付台账');
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 新增报销单 */
function handleCreate() {
  formModalApi
    .setData({
      fixedExpenseCategory: props.expenseCategory,
      defaultPayWithSalary: props.defaultPayWithSalary,
      defaultProjectId: treeSelection.value.projectId,
      defaultClaimantName: treeSelection.value.claimantName,
      unassignedProject: treeSelection.value.unassignedProject,
    })
    .open();
}

/** 编辑报销单 */
function handleEdit(row: ErpConstructionFinanceApi.Reimburse) {
  formModalApi
    .setData({
      id: row.id,
      fixedExpenseCategory: props.expenseCategory,
    })
    .open();
}

/** 审批报销单（随工资发放的报销也必须先审批进入待付款） */
function handleApprove(row: ErpConstructionFinanceApi.Reimburse) {
  approveModalApi.setData(row).open();
}

/** 查看详情 */
function handleDetail(row: ErpConstructionFinanceApi.Reimburse) {
  detailDrawerApi.setData(row).open();
}

/** 删除报销单 */
async function handleDelete(row: ErpConstructionFinanceApi.Reimburse) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no]),
    duration: 0,
  });
  try {
    await deleteReimburse(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no]));
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 退回报销单（已审批且未发生付款或工资归集 -> 退回草稿） */
async function handleReturn(row: ErpConstructionFinanceApi.Reimburse) {
  const hideLoading = message.loading({
    content: '退回草稿中...',
    duration: 0,
  });
  try {
    await returnReimburse(row.id as number);
    message.success('已退回草稿，可继续修改');
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 是否允许退回草稿：已审批且未发生任何付款或工资归集 */
function canReturn(row: ErpConstructionFinanceApi.Reimburse) {
  if (row.status !== REIMBURSE_STATUS.APPROVED) {
    return false;
  }
  return Number(row.paidAmount ?? 0) === 0 && !row.paymentId && !row.payrollId;
}

const [Grid, gridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useGridFormSchema({
      fixedExpenseCategory: props.expenseCategory,
    }),
  },
  gridOptions: {
    columns: useGridColumns(),
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          selectedRows.value = [];
          const treeParams: Partial<ErpConstructionFinanceApi.ReimbursePageParam> =
            treeSelection.value.mode === 'all'
              ? {}
              : {
                  projectId: treeSelection.value.unassignedProject
                    ? undefined
                    : treeSelection.value.projectId,
                  unassignedProject:
                    treeSelection.value.unassignedProject || undefined,
                  claimantNameExact: treeSelection.value.claimantName,
                };
          return await getReimbursePage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
            ...treeParams,
            ...(props.expenseCategory
              ? { expenseCategory: props.expenseCategory }
              : {}),
          });
        },
      },
    },
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    rowClassName: () =>
      hasAccessByCodes(['erp:reimburse:query']) ? 'cursor-pointer' : '',
    checkboxConfig: {
      highlight: true,
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpConstructionFinanceApi.Reimburse>,
  gridEvents: {
    cellClick: ({
      row,
      column,
    }: {
      column?: { slots?: { default?: string }; type?: string };
      row: ErpConstructionFinanceApi.Reimburse;
    }) => {
      if (!hasAccessByCodes(['erp:reimburse:query'])) {
        return;
      }
      if (
        column?.type === 'checkbox' ||
        column?.slots?.default === 'actions' ||
        column?.slots?.default === 'proofImages'
      ) {
        return;
      }
      handleDetail(row);
    },
    checkboxAll: ({
      records,
    }: {
      records: ErpConstructionFinanceApi.Reimburse[];
    }) => {
      selectedRows.value = records;
    },
    checkboxChange: ({
      records,
    }: {
      records: ErpConstructionFinanceApi.Reimburse[];
    }) => {
      selectedRows.value = records;
    },
  },
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <ApproveModal @success="handleRefresh" />
    <DetailDrawer />
    <div class="flex h-full gap-4">
      <Card class="h-full w-72 shrink-0 overflow-auto" size="small">
        <ReimburseTree ref="treeRef" @select="handleTreeSelect" />
      </Card>
      <div class="min-w-0 flex-1">
        <Grid :table-title="title">
          <template #no="{ row }">
            <Button
              v-if="hasAccessByCodes(['erp:reimburse:query'])"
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
                  label: $t('ui.actionTitle.create', [title]),
                  type: 'primary',
                  icon: ACTION_ICON.ADD,
                  auth: ['erp:reimburse:create'],
                  onClick: handleCreate,
                },
                {
                  label: `批量审批${selectedRows.length > 0 ? `（${selectedRows.length}）` : ''}`,
                  type: 'primary',
                  icon: ACTION_ICON.AUDIT,
                  auth: ['erp:reimburse:approve'],
                  disabled: selectedRows.length === 0,
                  tooltip:
                    selectedRows.length === 0
                      ? '请先勾选待审批的报销记录'
                      : '按申请金额全额审批并进入应付台账',
                  onClick: handleBatchApprove,
                },
              ]"
            />
          </template>
          <template #proofImages="{ row }">
            <div
              v-if="row.proofImages && row.proofImages.length > 0"
              class="flex items-center gap-1"
              @click.stop
            >
              <Image.PreviewGroup>
                <Image
                  v-for="(url, idx) in row.proofImages.slice(0, 3)"
                  :key="`${row.id}-${idx}-${url}`"
                  :height="32"
                  :src="url"
                  :width="32"
                  class="rounded border border-border object-cover"
                />
              </Image.PreviewGroup>
              <span
                v-if="row.proofImages.length > 3"
                class="text-xs text-muted-foreground"
              >
                +{{ row.proofImages.length - 3 }}
              </span>
            </div>
            <span v-else class="text-xs text-muted-foreground">-</span>
          </template>
          <template #status="{ row }">
            <Tag :color="getReimburseStatusColor(row.status)">
              {{ getReimburseStatusLabel(row.status) }}
            </Tag>
          </template>
          <template #actions="{ row }">
            <div @click.stop>
              <TableAction
                :actions="[
                  {
                    label: $t('common.edit'),
                    type: 'link',
                    icon: ACTION_ICON.EDIT,
                    auth: ['erp:reimburse:update'],
                    ifShow: () => row.status === REIMBURSE_STATUS.DRAFT,
                    onClick: handleEdit.bind(null, row),
                  },
                  {
                    label: '审批',
                    type: 'link',
                    auth: ['erp:reimburse:approve'],
                    ifShow: () => row.status === REIMBURSE_STATUS.DRAFT,
                    onClick: handleApprove.bind(null, row),
                  },
                  {
                    label: '退回',
                    type: 'link',
                    danger: true,
                    icon: ACTION_ICON.REFRESH,
                    auth: ['erp:reimburse:approve'],
                    ifShow: () => canReturn(row),
                    popConfirm: {
                      title: `确认将报销单 ${row.no} 退回草稿继续修改吗？`,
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
                    auth: ['erp:reimburse:delete'],
                    ifShow: () => row.status === REIMBURSE_STATUS.DRAFT,
                    popConfirm: {
                      title: $t('ui.actionMessage.deleteConfirm', [row.no]),
                      confirm: handleDelete.bind(null, row),
                    },
                  },
                ]"
              />
            </div>
          </template>
        </Grid>
      </div>
    </div>
  </Page>
</template>
