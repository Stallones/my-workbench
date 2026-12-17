<script lang="ts" setup>
import type { ErpConstructionMachineApi } from '#/api/erp/construction/machine';

import type { PayableSourceDetailPayload } from './types';

import { onMounted, ref, watch } from 'vue';

import { Descriptions, message } from 'ant-design-vue';

import { getMachine, getMachineShift } from '#/api/erp/construction/machine';

import { formatMoney } from '../../../constants';
import { toDateString } from '../../../owner-constants';
import { getErrorMessage } from './types';

const props = defineProps<{
  payload?: PayableSourceDetailPayload;
  sourceId: number;
}>();

const emit = defineEmits<{
  loadingChange: [loading: boolean];
}>();

const machineShift = ref<ErpConstructionMachineApi.MachineShift>();
const machinePlate = ref<string>();

async function load(id: number) {
  emit('loadingChange', true);
  machinePlate.value = undefined;
  try {
    machineShift.value = await getMachineShift(id);
    if (machineShift.value.machineId) {
      const machine = await getMachine(machineShift.value.machineId).catch(
        () => undefined,
      );
      machinePlate.value = machine?.plateOrSerial;
    }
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
  <div v-if="machineShift" class="flex flex-col gap-3">
    <Descriptions bordered :column="3" size="small">
      <Descriptions.Item label="台班单号">
        {{ machineShift.no }}
      </Descriptions.Item>
      <Descriptions.Item label="项目">
        {{ machineShift.projectName || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="供应商">
        {{ machineShift.supplierName || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="机械">
        {{ machineShift.machineName || machineShift.machineNo || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="车牌/机身号">
        {{ machinePlate || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="合同">
        {{ machineShift.contractNo || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="作业日期">
        {{ toDateString(machineShift.workDate) || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="账期">
        {{ machineShift.periodYm || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="状态">
        {{ machineShift.statusName || machineShift.status }}
      </Descriptions.Item>
      <Descriptions.Item label="台班天数">
        {{ machineShift.shiftDays ?? '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="日租">
        {{ formatMoney(machineShift.dailyRate) }}
      </Descriptions.Item>
      <Descriptions.Item label="台班金额">
        {{ formatMoney(machineShift.amount) }}
      </Descriptions.Item>
      <Descriptions.Item label="机手">
        {{ machineShift.operatorName || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="加班原因">
        {{ machineShift.overtimeReason || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="作业内容">
        {{ machineShift.workContent || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="月结单">
        {{ machineShift.settlementNo || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="备注" :span="2">
        {{ machineShift.remark || '-' }}
      </Descriptions.Item>
    </Descriptions>
  </div>
</template>
