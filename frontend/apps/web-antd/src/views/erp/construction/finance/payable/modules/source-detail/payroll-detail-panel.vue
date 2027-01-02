<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import type { PayableSourceDetailPayload } from './types';

import { onMounted, ref, watch } from 'vue';

import { useAccess } from '@vben/access';
import { Descriptions, message, Table, Tag } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getPayroll } from '#/api/erp/construction/labor';
import SensitiveText from '#/views/erp/shared/sensitive-text.vue';

import {
  formatHours,
  formatMoneyThousand,
  getOptionLabel,
  PAYROLL_ALLOC_SOURCE_KIND_OPTIONS,
  WORKER_PAY_MODE_OPTIONS,
} from '../../../../labor/constants';
import { buildStaticGridOptions, getErrorMessage, reloadGrid } from './types';

const props = defineProps<{
  payload?: PayableSourceDetailPayload;
  sourceId: number;
}>();

const emit = defineEmits<{
  loadingChange: [loading: boolean];
}>();

const { hasAccessByCodes } = useAccess();
const payroll = ref<ErpConstructionLaborApi.Payroll>();

const allocColumns = [
  { title: '归属项目', dataIndex: 'projectName', key: 'projectName', width: 180 },
  { title: '归属类型', dataIndex: 'projectType', key: 'projectType', width: 110 },
  { title: '来源', dataIndex: 'sourceKind', key: 'sourceKind', width: 100 },
  {
    title: '正常工时',
    dataIndex: 'normalHours',
    key: 'normalHours',
    width: 90,
    align: 'right' as const,
  },
  {
    title: '加班工时',
    dataIndex: 'overtimeHours',
    key: 'overtimeHours',
    width: 90,
    align: 'right' as const,
  },
  {
    title: '金额（元）',
    dataIndex: 'workAmount',
    key: 'workAmount',
    width: 120,
    align: 'right' as const,
  },
];

const payrollGridColumns: VxeTableGridOptions<ErpConstructionLaborApi.PayrollItem>['columns'] =
  [
    { type: 'expand', width: 44, slots: { content: 'expand' } },
    { type: 'seq', title: '序号', width: 56 },
    { field: 'workerName', title: '工人', minWidth: 100 },
    {
      field: 'payMode',
      title: '计薪方式',
      minWidth: 96,
      formatter: ({ cellValue }) =>
        getOptionLabel(WORKER_PAY_MODE_OPTIONS, cellValue ?? 'DAILY'),
    },
    {
      field: 'projectWorkAmount',
      title: '项目工费',
      minWidth: 110,
      align: 'right',
      className: 'tabular-nums',
      formatter: ({ cellValue }) => formatMoneyThousand(cellValue),
    },
    {
      field: 'overheadWorkAmount',
      title: '公共月薪',
      minWidth: 110,
      align: 'right',
      className: 'tabular-nums',
      formatter: ({ cellValue }) => formatMoneyThousand(cellValue),
    },
    {
      field: 'reimburseAmount',
      title: '随薪报销',
      minWidth: 110,
      align: 'right',
      className: 'tabular-nums',
      formatter: ({ cellValue }) => formatMoneyThousand(cellValue),
    },
    {
      field: 'grossAmount',
      title: '应发合计',
      minWidth: 110,
      align: 'right',
      className: 'tabular-nums',
      formatter: ({ cellValue }) => formatMoneyThousand(cellValue),
    },
    {
      field: 'deductionAmount',
      title: '扣款',
      minWidth: 100,
      align: 'right',
      className: 'tabular-nums',
      formatter: ({ cellValue }) => formatMoneyThousand(cellValue),
    },
    {
      field: 'taxAmount',
      title: '税额',
      minWidth: 100,
      align: 'right',
      className: 'tabular-nums',
      formatter: ({ cellValue }) => formatMoneyThousand(cellValue),
    },
    {
      field: 'netAmount',
      title: '实发',
      minWidth: 110,
      align: 'right',
      className: 'tabular-nums font-medium',
      formatter: ({ cellValue }) => formatMoneyThousand(cellValue),
    },
    { field: 'bankName', title: '开户行', minWidth: 120 },
    {
      field: 'bankAccount',
      title: '银行卡快照',
      minWidth: 230,
      slots: { default: 'bankAccount' },
    },
    {
      field: 'projectSummary',
      title: '归属项目摘要',
      minWidth: 200,
      formatter: ({ row }) => row.projectSummary || row.projectName || '-',
    },
    { field: 'remark', title: '备注', minWidth: 130 },
  ];

const [PayrollItemGrid, payrollItemGridApi] = useVbenVxeGrid({
  gridOptions: buildStaticGridOptions(payrollGridColumns),
});

async function load(id: number) {
  emit('loadingChange', true);
  try {
    payroll.value = await getPayroll(id);
    await reloadGrid(payrollItemGridApi, payroll.value.items ?? []);
  } catch (error) {
    message.error(getErrorMessage(error, '加载来源单据失败'));
  } finally {
    emit('loadingChange', false);
  }
}

onMounted(() => load(props.sourceId));
watch(
  () => props.sourceId,
  (id) => {
    void load(id);
  },
);
</script>

<template>
  <div v-if="payroll" class="flex flex-col gap-3">
    <Descriptions bordered :column="3" size="small">
      <Descriptions.Item label="工资单号">
        {{ payroll.no }}
      </Descriptions.Item>
      <Descriptions.Item label="工资月份">
        {{ payroll.periodYm }}
      </Descriptions.Item>
      <Descriptions.Item label="状态">
        {{ payroll.status }}
      </Descriptions.Item>
      <Descriptions.Item label="范围">
        {{ payroll.scopeName || payroll.scopeType }}
      </Descriptions.Item>
      <Descriptions.Item label="应发合计">
        <span class="tabular-nums">
          {{ formatMoneyThousand(payroll.totalGrossAmount) }}
        </span>
      </Descriptions.Item>
      <Descriptions.Item label="实发合计">
        <span class="font-medium tabular-nums">
          {{ formatMoneyThousand(payroll.totalNetAmount) }}
        </span>
      </Descriptions.Item>
      <Descriptions.Item label="已付金额">
        <span class="tabular-nums">
          {{ formatMoneyThousand(payroll.paidAmount) }}
        </span>
      </Descriptions.Item>
      <Descriptions.Item label="确认时间">
        {{ payroll.confirmTime || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="备注">
        {{ payroll.remark || '-' }}
      </Descriptions.Item>
    </Descriptions>
    <PayrollItemGrid table-title="工人工资明细">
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
      <template #expand="{ row }">
        <div class="bg-muted/20 px-5 py-2">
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
                <span class="tabular-nums">
                  {{ formatMoneyThousand(record.workAmount) }}
                </span>
              </template>
            </template>
          </Table>
        </div>
      </template>
    </PayrollItemGrid>
  </div>
</template>
