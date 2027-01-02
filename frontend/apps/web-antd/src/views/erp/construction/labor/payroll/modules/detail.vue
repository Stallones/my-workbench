<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { computed, nextTick, ref } from 'vue';

import { useAccess } from '@vben/access';
import { useVbenModal } from '@vben/common-ui';

import {
  Button,
  Descriptions,
  Input,
  InputNumber,
  message,
  Table,
  Tag,
} from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  getPayroll,
  syncPayrollMonthlyWorkers,
  updatePayroll,
} from '#/api/erp/construction/labor';
import { DictTag } from '#/components/dict-tag';
import { $t } from '#/locales';
import SensitiveText from '#/views/erp/shared/sensitive-text.vue';

import DocFlowTimeline from '../../../shared/doc-flow-timeline.vue';
import {
  ERP_LABOR_DICT,
  formatHours,
  formatMoneyThousand,
  getOptionLabel,
  PAYROLL_ALLOC_SOURCE_KIND_OPTIONS,
  PAYROLL_SCOPE_TYPE_OPTIONS,
} from '../../constants';
import { usePayrollItemColumns } from '../data';

const emit = defineEmits(['success']);

const payroll = ref<ErpConstructionLaborApi.Payroll>();
const rows = ref<ErpConstructionLaborApi.PayrollItem[]>([]);
const headerRemark = ref('');
const syncingMonthly = ref(false);

const isDraft = computed(() => payroll.value?.status === 0);
const { hasAccessByCodes } = useAccess();
/** 草稿且具备工资更新权限时才允许编辑、保存 */
const canUpdate = computed(
  () => isDraft.value && hasAccessByCodes(['erp:payroll:update']),
);
const canSyncMonthly = computed(
  () => canUpdate.value && payroll.value?.scopeType === 'ALL',
);

const computedTotalGross = computed(() =>
  rows.value.reduce((acc, row) => acc + Number(row.grossAmount ?? 0), 0),
);
const computedTotalNet = computed(() =>
  rows.value.reduce((acc, row) => acc + Number(row.netAmount ?? 0), 0),
);

const allocColumns = [
  { title: '归属项目', dataIndex: 'projectName', key: 'projectName', width: 200 },
  { title: '归属类型', dataIndex: 'projectType', key: 'projectType', width: 120 },
  { title: '来源', dataIndex: 'sourceKind', key: 'sourceKind', width: 110 },
  {
    title: '正常工时',
    dataIndex: 'normalHours',
    key: 'normalHours',
    width: 100,
    align: 'right' as const,
  },
  {
    title: '加班工时',
    dataIndex: 'overtimeHours',
    key: 'overtimeHours',
    width: 100,
    align: 'right' as const,
  },
  {
    title: '金额（元）',
    dataIndex: 'workAmount',
    key: 'workAmount',
    width: 150,
    align: 'right' as const,
  },
  { title: '备注', dataIndex: 'remark', key: 'remark', width: 180 },
];

/** 即时重算单行小计（不改动后端税率逻辑，仅作草稿编辑即时反馈） */
function recomputeRow(row: ErpConstructionLaborApi.PayrollItem) {
  const allocs = row.allocs ?? [];
  if (allocs.length > 0) {
    let projectWork = 0;
    let overheadWork = 0;
    for (const alloc of allocs) {
      const amt = Math.max(0, Number(alloc.workAmount ?? 0));
      if (alloc.projectType === 'OVERHEAD') {
        overheadWork += amt;
      } else {
        projectWork += amt;
      }
    }
    row.projectWorkAmount = Number(projectWork.toFixed(6));
    row.overheadWorkAmount = Number(overheadWork.toFixed(6));
    row.workAmount = Number((projectWork + overheadWork).toFixed(6));
    row.projectSummary = allocs
      .map(
        (a) =>
          `${a.projectName || `项目#${a.projectId}`} ${formatMoneyThousand(a.workAmount)}`,
      )
      .join(' / ');
  }
  const work = Number(row.workAmount ?? 0);
  const reimburse = Number(row.reimburseAmount ?? 0);
  const gross = Number((work + reimburse).toFixed(6));
  const tax = Number(row.taxAmount ?? 0);
  const deduction = Math.max(0, Number(row.deductionAmount ?? 0));
  row.grossAmount = gross;
  row.netAmount = Number((gross - tax - deduction).toFixed(6));
}

function handleAllocAmountChange(
  row: ErpConstructionLaborApi.PayrollItem,
  alloc: ErpConstructionLaborApi.PayrollItemAlloc,
  value: null | number | string,
) {
  alloc.workAmount = value === null || value === '' ? 0 : Math.max(0, Number(value));
  recomputeRow(row);
}

function handleDeductionChange(row: ErpConstructionLaborApi.PayrollItem) {
  recomputeRow(row);
}

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: usePayrollItemColumns(),
    data: rows.value,
    minHeight: 300,
    border: true,
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    expandConfig: {
      trigger: 'cell',
    },
    pagerConfig: {
      enabled: false,
    },
    toolbarConfig: {
      enabled: false,
    },
  } as VxeTableGridOptions<ErpConstructionLaborApi.PayrollItem>,
});

/** 同步明细到表格 */
async function syncGrid() {
  await nextTick();
  if (gridApi.grid) {
    await gridApi.grid.reloadData(rows.value);
  }
}

async function reloadPayroll(id: number) {
  payroll.value = await getPayroll(id);
  rows.value = payroll.value.items ?? [];
  headerRemark.value = payroll.value.remark ?? '';
  await syncGrid();
}

async function handleSyncMonthlyWorkers() {
  if (!payroll.value?.id || !canSyncMonthly.value) {
    return;
  }
  syncingMonthly.value = true;
  try {
    await syncPayrollMonthlyWorkers(payroll.value.id);
    message.success('已同步在职固定月薪人员');
    await reloadPayroll(payroll.value.id);
    emit('success');
  } finally {
    syncingMonthly.value = false;
  }
}

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    if (!payroll.value?.id || !canUpdate.value) {
      await modalApi.close();
      return;
    }
    modalApi.lock();
    try {
      await updatePayroll({
        id: payroll.value.id,
        taxEnabled: payroll.value.taxEnabled ?? false,
        remark: headerRemark.value,
        items: rows.value.map((item) => ({
          id: item.id,
          loanOffsetAmount: 0,
          deductionAmount: item.deductionAmount ?? 0,
          taxAmount: payroll.value?.taxEnabled ? item.taxAmount : 0,
          remark: item.remark,
          allocs: (item.allocs ?? [])
            .filter((alloc) => alloc.sourceKind === 'MONTHLY_SALARY' && alloc.id)
            .map((alloc) => ({
              id: alloc.id as number,
              workAmount: alloc.workAmount ?? 0,
              remark: alloc.remark,
            })),
        })),
      });
      await modalApi.close();
      emit('success');
      message.success($t('ui.actionMessage.operationSuccess'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      payroll.value = undefined;
      rows.value = [];
      headerRemark.value = '';
      return;
    }
    const data = modalApi.getData() as ErpConstructionLaborApi.Payroll;
    if (!data || !data.id) {
      return;
    }
    modalApi.lock();
    try {
      await reloadPayroll(data.id);
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal
    :title="payroll ? `工资单详情 - ${payroll.no}` : '工资单详情'"
    class="w-[85%]"
    confirm-text="保存"
    :show-confirm-button="canUpdate"
  >
    <DocFlowTimeline
      v-if="payroll"
      :doc-id="payroll.id"
      doc-type="PAYROLL"
      @navigate="modalApi.close()"
    />
    <Descriptions v-if="payroll" :column="3" bordered size="small" class="mb-4">
      <Descriptions.Item label="工资单号">
        {{ payroll.no }}
      </Descriptions.Item>
      <Descriptions.Item label="工资月份">
        {{ payroll.periodYm }}
      </Descriptions.Item>
      <Descriptions.Item label="状态">
        <DictTag
          :type="ERP_LABOR_DICT.PAYROLL_STATUS"
          :value="payroll.status"
        />
      </Descriptions.Item>
      <Descriptions.Item label="核算范围">
        {{
          payroll.scopeName ||
          getOptionLabel(PAYROLL_SCOPE_TYPE_OPTIONS, payroll.scopeType)
        }}
      </Descriptions.Item>
      <Descriptions.Item label="应发合计（元）">
        <span class="tabular-nums">
          {{ formatMoneyThousand(computedTotalGross) }}
        </span>
      </Descriptions.Item>
      <Descriptions.Item label="实发合计（元）">
        <span class="font-medium tabular-nums">
          {{ formatMoneyThousand(computedTotalNet) }}
        </span>
      </Descriptions.Item>
      <Descriptions.Item label="备注" :span="3">
        <Input
          v-if="canUpdate"
          v-model:value="headerRemark"
          placeholder="请输入备注"
        />
        <span v-else>{{ payroll.remark || '-' }}</span>
      </Descriptions.Item>
    </Descriptions>

    <div v-if="canSyncMonthly" class="mb-2 flex items-center justify-between">
      <span class="text-xs text-muted-foreground">
        点击行左侧展开箭头可查看并调整固定月薪拆解金额；记工来源金额需通过记工单修改。
      </span>
      <Button
        size="small"
        type="primary"
        ghost
        :loading="syncingMonthly"
        @click="handleSyncMonthlyWorkers"
      >
        同步月薪人员
      </Button>
    </div>

    <Grid table-title="工资明细（每人一行）">
      <template #deductionAmount="{ row }">
        <InputNumber
          v-if="canUpdate"
          v-model:value="row.deductionAmount"
          :min="0"
          :precision="2"
          :step="0.01"
          class="w-full"
          @change="handleDeductionChange(row)"
        />
        <span v-else class="tabular-nums">
          {{ formatMoneyThousand(row.deductionAmount) }}
        </span>
      </template>
      <template #bankAccount="{ row }">
        <SensitiveText
          biz-type="PAYROLL_ITEM"
          :biz-id="row.id"
          field="bankAccount"
          kind="bankAccount"
          :value="row.bankAccount"
          :can-reveal="hasAccessByCodes(['erp:worker:sensitive'])"
          copy-label="银行卡号"
        />
      </template>
      <template #remark="{ row }">
        <Input
          v-if="canUpdate"
          v-model:value="row.remark"
          class="w-full"
          placeholder="备注"
        />
        <span v-else>{{ row.remark || '-' }}</span>
      </template>
      <template #expand="{ row }">
        <div class="bg-muted/20 px-6 py-3">
          <Table
            :columns="allocColumns"
            :data-source="row.allocs ?? []"
            :pagination="false"
            bordered
            row-key="id"
            size="small"
          >
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'projectType'">
                <Tag :color="record.projectType === 'OVERHEAD' ? 'orange' : 'blue'">
                  {{ record.projectType === 'OVERHEAD' ? '公司公共费用' : '工程项目' }}
                </Tag>
              </template>
              <template v-else-if="column.key === 'sourceKind'">
                <Tag :color="record.sourceKind === 'MONTHLY_SALARY' ? 'purple' : 'cyan'">
                  {{
                    getOptionLabel(
                      PAYROLL_ALLOC_SOURCE_KIND_OPTIONS,
                      record.sourceKind,
                    )
                  }}
                </Tag>
              </template>
              <template v-else-if="column.key === 'normalHours'">
                <span class="tabular-nums">{{ formatHours(record.normalHours) }}</span>
              </template>
              <template v-else-if="column.key === 'overtimeHours'">
                <span class="tabular-nums">{{ formatHours(record.overtimeHours) }}</span>
              </template>
              <template v-else-if="column.key === 'workAmount'">
                <InputNumber
                  v-if="canUpdate && record.sourceKind === 'MONTHLY_SALARY'"
                  :value="record.workAmount"
                  :min="0"
                  :precision="2"
                  :step="100"
                  class="w-full"
                  @change="
                    (val) =>
                      handleAllocAmountChange(
                        row,
                        record as ErpConstructionLaborApi.PayrollItemAlloc,
                        val,
                      )
                  "
                />
                <span v-else class="tabular-nums">
                  {{ formatMoneyThousand(record.workAmount) }}
                </span>
              </template>
              <template v-else-if="column.key === 'remark'">
                <Input
                  v-if="canUpdate && record.sourceKind === 'MONTHLY_SALARY'"
                  v-model:value="record.remark"
                  size="small"
                  placeholder="备注"
                />
                <span v-else>{{ record.remark || '-' }}</span>
              </template>
            </template>
          </Table>
        </div>
      </template>
    </Grid>
  </Modal>
</template>
