<script lang="ts" setup>
import type { ErpConstructionMachineApi } from '#/api/erp/construction/machine';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { useVbenForm } from '#/adapter/form';
import {
  createMachine,
  getMachine,
  updateMachine,
} from '#/api/erp/construction/machine';
import { $t } from '#/locales';
import SupplierSelect from '#/views/erp/purchase/supplier/modules/supplier-select.vue';

import { getErrorMessage, useFormSchema } from '../data';

const emit = defineEmits(['success']);
const machine = ref<ErpConstructionMachineApi.Machine>();

const getTitle = computed(() =>
  machine.value?.id
    ? $t('ui.actionTitle.edit', ['机械档案'])
    : $t('ui.actionTitle.create', ['机械档案']),
);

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
    // 切换自有机械时清空外租专属字段，避免脏数据提交
    if (
      changedFields.includes('ownershipType') &&
      values.ownershipType === 'OWNED'
    ) {
      void formApi.setValues({
        supplierId: undefined,
        defaultDailyRate: 0,
        fuelIncluded: false,
        repairIncluded: false,
      });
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
    const ownershipType = String(values.ownershipType ?? 'LEASED');
    const isLeased = ownershipType === 'LEASED';
    const data: ErpConstructionMachineApi.MachineSaveReq = {
      name: String(values.name ?? ''),
      model: (values.model as string | undefined) || undefined,
      plateOrSerial: (values.plateOrSerial as string | undefined) || undefined,
      ownershipType,
      billingUnit: 'DAY',
      supplierId: isLeased
        ? (values.supplierId as number | undefined)
        : undefined,
      defaultDailyRate: isLeased ? Number(values.defaultDailyRate ?? 0) : 0,
      fuelIncluded: isLeased ? Boolean(values.fuelIncluded) : false,
      repairIncluded: isLeased ? Boolean(values.repairIncluded) : false,
      status: Number(values.status ?? 0),
      remark: (values.remark as string | undefined) || undefined,
    };
    if (machine.value?.id) {
      data.id = machine.value.id;
    }
    modalApi.lock();
    try {
      await (machine.value?.id ? updateMachine(data) : createMachine(data));
      await modalApi.close();
      emit('success');
      message.success($t('ui.actionMessage.operationSuccess'));
    } catch (error: unknown) {
      message.error(getErrorMessage(error, '保存机械档案失败'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      machine.value = undefined;
      return;
    }
    const data =
      (modalApi.getData() as ErpConstructionMachineApi.Machine) ?? undefined;
    if (!data?.id) {
      machine.value = undefined;
      await formApi.reset();
      return;
    }
    modalApi.lock();
    try {
      machine.value = await getMachine(data.id);
      await formApi.reset();
      await formApi.setValues({
        id: machine.value.id,
        name: machine.value.name,
        model: machine.value.model,
        plateOrSerial: machine.value.plateOrSerial,
        ownershipType: machine.value.ownershipType,
        supplierId: machine.value.supplierId,
        defaultDailyRate: Number(machine.value.defaultDailyRate ?? 0),
        fuelIncluded: Boolean(machine.value.fuelIncluded),
        repairIncluded: Boolean(machine.value.repairIncluded),
        status: machine.value.status ?? 0,
        remark: machine.value.remark,
      });
    } catch (error: unknown) {
      message.error(getErrorMessage(error, '加载机械档案失败'));
      await modalApi.close();
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-3/5">
    <Form class="mx-4">
      <template #supplierId="{ componentProps }">
        <SupplierSelect v-bind="componentProps" supplier-type="MACHINE" />
      </template>
    </Form>
  </Modal>
</template>
