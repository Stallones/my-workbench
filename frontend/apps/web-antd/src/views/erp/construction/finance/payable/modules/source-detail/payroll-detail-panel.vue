<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import type { PayableSourceDetailPayload } from './types';

import { onMounted, ref, watch } from 'vue';

import { Descriptions, message } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getPayroll } from '#/api/erp/construction/labor';

import { formatMoney } from '../../../constants';
import { buildStaticGridOptions, getErrorMessage, reloadGrid } from './types';

const props = defineProps<{
  payload?: PayableSourceDetailPayload;
  sourceId: number;
}>();

const emit = defineEmits<{
  loadingChange: [loading: boolean];
}>();

const payroll = ref<ErpConstructionLaborApi.Payroll>();

const payrollGridColumns: VxeTableGridOptions<ErpConstructionLaborApi.PayrollItem>['columns'] =
  [
    { type: 'seq', title: '序号', width: 60 },
    { field: 'workerName', title: '工人', minWidth: 110 },
    { field: 'teamName', title: '班组', minWidth: 110 },
    { field: 'bankName', title: '开户行', minWidth: 130 },
    { field: 'bankAccount', title: '银行卡快照', minWidth: 150 },
    { field: 'projectName', title: '项目', minWidth: 150 },
    { field: 'workTypeName', title: '工种', minWidth: 100 },
    {
      field: 'normalHours',
      title: '正常工时',
      minWidth: 100,
      align: 'right',
    },
    {
      field: 'overtimeHours',
      title: '加班工时',
      minWidth: 100,
      align: 'right',
    },
    {
      field: 'grossAmount',
      title: '应发',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'loanOffsetAmount',
      title: '借支冲销',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'deductionAmount',
      title: '扣款',
      minWidth: 100,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'taxAmount',
      title: '税额',
      minWidth: 100,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'netAmount',
      title: '实发',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    { field: 'remark', title: '备注', minWidth: 140 },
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
        {{ formatMoney(payroll.totalGrossAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="实发合计">
        {{ formatMoney(payroll.totalNetAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="已付金额">
        {{ formatMoney(payroll.paidAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="确认时间">
        {{ payroll.confirmTime || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="备注">
        {{ payroll.remark || '-' }}
      </Descriptions.Item>
    </Descriptions>
    <PayrollItemGrid table-title="工人工资明细" />
  </div>
</template>
