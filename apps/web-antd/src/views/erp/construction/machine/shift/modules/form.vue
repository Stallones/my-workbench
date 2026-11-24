<script lang="ts" setup>
import type { ErpConstructionMachineApi } from '#/api/erp/construction/machine';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Alert, message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import {
  createMachineShift,
  getMachineShift,
  updateMachineShift,
} from '#/api/erp/construction/machine';
import { $t } from '#/locales';
import { toDateString } from '#/views/erp/construction/finance/owner-constants';
import { applyDefaultProjectToForm } from '#/views/erp/construction/shared/use-default-project';

import {
  getErrorMessage,
  getLeasedMachineOptions,
  useFormSchema,
} from '../data';

const emit = defineEmits(['success']);
const shift = ref<ErpConstructionMachineApi.MachineShift>();
const initializing = ref(false);

const getTitle = computed(() =>
  shift.value?.id
    ? $t('ui.actionTitle.edit', ['台班'])
    : $t('ui.actionTitle.create', ['台班']),
);

/** 选中机械后带出档案默认日租（允许覆盖，不回写档案） */
async function syncDefaultDailyRate(machineId?: number) {
  if (!machineId) {
    return;
  }
  try {
    const machines = await getLeasedMachineOptions();
    const machine = machines.find((item) => item.id === machineId);
    if (machine) {
      await formApi.setValues({
        dailyRate: Number(machine.defaultDailyRate ?? 0),
      });
    }
  } catch {
    // 默认日租加载失败不阻断手工录入
  }
}

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 100,
  },
  wrapperClass: 'grid-cols-2',
  layout: 'horizontal',
  schema: useFormSchema(),
  showDefaultActions: false,
  handleValuesChange: (values, changedFields) => {
    if (initializing.value) {
      return;
    }
    if (changedFields.includes('projectId')) {
      void formApi.setValues({ contractId: undefined });
    }
    if (changedFields.includes('machineId')) {
      void syncDefaultDailyRate(values.machineId as number | undefined);
    }
  },
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    const values = (await formApi.getValues()) as Record<string, unknown>;
    const overtimeConfirmed = Boolean(values.overtimeConfirmed);
    const overtimeReason = String(values.overtimeReason ?? '').trim();
    if (overtimeConfirmed && !overtimeReason) {
      message.warning('已开启加班确认，请填写加班/换班原因');
      return;
    }
    const data: ErpConstructionMachineApi.MachineShiftSaveReq = {
      projectId: Number(values.projectId),
      machineId: Number(values.machineId),
      contractId: values.contractId ? Number(values.contractId) : undefined,
      workDate: String(values.workDate ?? ''),
      shiftDays: Number(values.shiftDays ?? 0),
      dailyRate: Number(values.dailyRate ?? 0),
      overtimeConfirmed,
      overtimeReason: overtimeConfirmed ? overtimeReason : undefined,
      operatorName: (values.operatorName as string | undefined) || undefined,
      workContent: (values.workContent as string | undefined) || undefined,
      remark: (values.remark as string | undefined) || undefined,
    };
    if (shift.value?.id) {
      data.id = shift.value.id;
    }
    modalApi.lock();
    try {
      await (shift.value?.id
        ? updateMachineShift(data)
        : createMachineShift(data));
      await modalApi.close();
      emit('success');
      message.success($t('ui.actionMessage.operationSuccess'));
    } catch (error: unknown) {
      message.error(getErrorMessage(error, '保存台班失败'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      shift.value = undefined;
      return;
    }
    const data =
      (modalApi.getData() as ErpConstructionMachineApi.MachineShift) ??
      undefined;
    initializing.value = true;
    try {
      await formApi.reset();
      if (!data?.id) {
        shift.value = undefined;
        await applyDefaultProjectToForm(formApi);
        return;
      }
      modalApi.lock();
      shift.value = await getMachineShift(data.id);
      await formApi.setValues({
        id: shift.value.id,
        projectId: shift.value.projectId,
        machineId: shift.value.machineId,
        contractId: shift.value.contractId,
        workDate: toDateString(shift.value.workDate),
        shiftDays: Number(shift.value.shiftDays ?? 1),
        dailyRate: Number(shift.value.dailyRate ?? 0),
        overtimeConfirmed: Boolean(shift.value.overtimeConfirmed),
        overtimeReason: shift.value.overtimeReason,
        operatorName: shift.value.operatorName,
        workContent: shift.value.workContent,
        remark: shift.value.remark,
      });
    } catch (error: unknown) {
      message.error(getErrorMessage(error, '加载台班失败'));
      await modalApi.close();
    } finally {
      initializing.value = false;
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-3/5">
    <Alert
      class="mx-4 mb-3"
      type="info"
      show-icon
      message="台班确认后直接计入项目成本并进入应付台账（无需月结）"
    />
    <Form class="mx-4" />
  </Modal>
</template>
