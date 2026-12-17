<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionMachineApi } from '#/api/erp/construction/machine';

import type { PayableSourceDetailPayload } from './types';

import { onMounted, ref, watch } from 'vue';

import { Descriptions, message } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  getMachine,
  getMachineSettlement,
  getMachineShift,
} from '#/api/erp/construction/machine';

import { formatMoney } from '../../../constants';
import { toDateString } from '../../../owner-constants';
import { buildStaticGridOptions, getErrorMessage, reloadGrid } from './types';

interface SettlementDetailRow
  extends ErpConstructionMachineApi.MachineSettlementItem {
  machinePlate?: string;
  overtimeReason?: string;
  workContent?: string;
}

const props = defineProps<{
  payload?: PayableSourceDetailPayload;
  sourceId: number;
}>();

const emit = defineEmits<{
  loadingChange: [loading: boolean];
}>();

const machineSettlement = ref<ErpConstructionMachineApi.MachineSettlement>();

const settlementColumns: VxeTableGridOptions<SettlementDetailRow>['columns'] = [
  { field: 'itemTypeName', title: '类型', minWidth: 100 },
  { field: 'projectName', title: '项目', minWidth: 140 },
  { field: 'shiftNo', title: '台班单号', minWidth: 160 },
  {
    title: '机械/车牌',
    minWidth: 180,
    slots: { default: 'machine' },
  },
  {
    field: 'workDate',
    title: '作业日期',
    minWidth: 110,
    formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
  },
  {
    field: 'shiftDays',
    title: '天数',
    minWidth: 90,
    align: 'right',
  },
  {
    field: 'dailyRate',
    title: '日租',
    minWidth: 110,
    align: 'right',
    formatter: ({ cellValue }) => formatMoney(cellValue),
  },
  {
    field: 'amount',
    title: '金额',
    minWidth: 110,
    align: 'right',
    formatter: ({ cellValue }) => formatMoney(cellValue),
  },
  { field: 'overtimeReason', title: '加班原因', minWidth: 140 },
  { field: 'workContent', title: '作业内容', minWidth: 170 },
  { field: 'description', title: '费用/调整说明', minWidth: 150 },
  { field: 'remark', title: '备注', minWidth: 130 },
];

const [SettlementGrid, settlementGridApi] = useVbenVxeGrid({
  gridOptions: buildStaticGridOptions(settlementColumns),
});

async function load(id: number) {
  emit('loadingChange', true);
  try {
    machineSettlement.value = await getMachineSettlement(id);
    await loadSettlementDetails(machineSettlement.value);
  } catch (error) {
    message.error(getErrorMessage(error, '加载来源单据失败'));
  } finally {
    emit('loadingChange', false);
  }
}

/** 月结明细补齐台班加班/作业内容及机械车牌 */
async function loadSettlementDetails(
  settlement: ErpConstructionMachineApi.MachineSettlement,
) {
  const items = settlement.items ?? [];
  const shiftIds = [
    ...new Set(
      items
        .map((item) => item.shiftId)
        .filter((shiftId): shiftId is number => !!shiftId),
    ),
  ];
  const shifts = await Promise.all(
    shiftIds.map((shiftId) => getMachineShift(shiftId).catch(() => undefined)),
  );
  const shiftMap = new Map(
    shifts
      .filter(
        (shift): shift is ErpConstructionMachineApi.MachineShift => !!shift,
      )
      .map((shift) => [shift.id as number, shift]),
  );
  const machineIds = [
    ...new Set(
      items
        .map((item) => item.machineId)
        .filter((machineId): machineId is number => !!machineId),
    ),
  ];
  const machines = await Promise.all(
    machineIds.map((machineId) => getMachine(machineId).catch(() => undefined)),
  );
  const machinePlateMap = Object.fromEntries(
    machines
      .filter(
        (machine): machine is ErpConstructionMachineApi.Machine => !!machine,
      )
      .map((machine) => [machine.id as number, machine.plateOrSerial ?? '']),
  );
  const rows: SettlementDetailRow[] = items.map((item) => {
    const shift = item.shiftId ? shiftMap.get(item.shiftId) : undefined;
    return {
      ...item,
      machineName: item.machineName ?? shift?.machineName,
      machinePlate: item.machineId
        ? machinePlateMap[item.machineId]
        : undefined,
      overtimeReason: shift?.overtimeReason,
      workContent: shift?.workContent,
    };
  });
  await reloadGrid(settlementGridApi, rows);
}

function getSettlementMachine(row: SettlementDetailRow) {
  const machineName = row.machineName || row.machineNo || '-';
  return `${machineName}${row.machinePlate ? ` / ${row.machinePlate}` : ''}`;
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
  <div v-if="machineSettlement" class="flex flex-col gap-3">
    <Descriptions bordered :column="3" size="small">
      <Descriptions.Item label="月结单号">
        {{ machineSettlement.no }}
      </Descriptions.Item>
      <Descriptions.Item label="供应商">
        {{ machineSettlement.supplierName || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="账期">
        {{ machineSettlement.periodYm || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="结算日期">
        {{ toDateString(machineSettlement.settleDate) || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="项目">
        {{ machineSettlement.projectName || '跨项目' }}
      </Descriptions.Item>
      <Descriptions.Item label="合同">
        {{ machineSettlement.contractNo || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="台班金额">
        {{ formatMoney(machineSettlement.shiftAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="调整金额">
        {{ formatMoney(machineSettlement.adjustAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="应付金额">
        {{ formatMoney(machineSettlement.payableAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="已付金额">
        {{ formatMoney(machineSettlement.paidAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="未付金额">
        {{ formatMoney(machineSettlement.unpaidAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="状态">
        {{ machineSettlement.statusName || machineSettlement.status }}
      </Descriptions.Item>
      <Descriptions.Item label="备注" :span="3">
        {{ machineSettlement.remark || '-' }}
      </Descriptions.Item>
    </Descriptions>
    <SettlementGrid table-title="机械月结明细">
      <template #machine="{ row }">
        {{ getSettlementMachine(row) }}
      </template>
    </SettlementGrid>
  </div>
</template>
