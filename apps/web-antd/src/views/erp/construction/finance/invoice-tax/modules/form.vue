<script lang="ts" setup>
import type { ErpConstructionFinanceInvoiceApi } from '#/api/erp/construction/finance/invoice';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm } from '#/adapter/form';
import {
  createInvoice,
  getInvoice,
  updateInvoice,
  updateInvoiceReceiverType,
} from '#/api/erp/construction/finance/invoice';
import { $t } from '#/locales';
import { applyDefaultProjectToForm } from '#/views/erp/construction/shared/use-default-project';

import { INVOICE_DIRECTION_DEFAULT_RECEIVER } from '../../constants';
import { toDateString } from '../../owner-constants';
import { useInvoiceFormSchema } from '../data';

interface InvoiceFormData {
  id?: number;
}

const emit = defineEmits(['success']);
const invoice = ref<ErpConstructionFinanceInvoiceApi.Invoice>();
const initializing = ref(false);

const getTitle = computed(() => {
  if (invoice.value?.purchaseInSynced) {
    return '修改发票抬头（采购入库同步票）';
  }
  return invoice.value?.id
    ? $t('ui.actionTitle.edit', ['发票'])
    : $t('ui.actionTitle.create', ['发票']);
});

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 110,
  },
  wrapperClass: 'grid-cols-2',
  layout: 'horizontal',
  schema: useInvoiceFormSchema(),
  showDefaultActions: false,
  handleValuesChange: (values, changedFields) => {
    if (initializing.value) {
      return;
    }
    if (changedFields.includes('projectId')) {
      formApi.setValues({ contractId: undefined });
    }
    // 发票方向切换时联动默认受票方（与后端默认一致）
    if (changedFields.includes('direction')) {
      formApi.setValues({
        receiverType:
          INVOICE_DIRECTION_DEFAULT_RECEIVER[values.direction] ?? undefined,
      });
    }
    // 含税金额或税率变更时同步重算不含税金额与税额，避免残留旧值触发后端等式校验失败
    if (
      changedFields.includes('amountTaxIncl') ||
      changedFields.includes('taxPercent')
    ) {
      const rawIncl = values.amountTaxIncl;
      if (rawIncl === undefined || rawIncl === null || rawIncl === '') {
        formApi.setValues({
          amountTaxExcl: undefined,
          taxAmount: undefined,
        });
      } else {
        const incl = Number(rawIncl);
        const taxPercent = Number(values.taxPercent ?? 0);
        if (
          Number.isFinite(incl) &&
          Number.isFinite(taxPercent) &&
          taxPercent >= 0
        ) {
          if (taxPercent === 0) {
            formApi.setValues({
              amountTaxExcl: Number(incl.toFixed(2)),
              taxAmount: 0,
            });
          } else {
            const tax = Number(
              ((incl * taxPercent) / (100 + taxPercent)).toFixed(2),
            );
            const excl = Number((incl - tax).toFixed(2));
            formApi.setValues({
              amountTaxExcl: excl,
              taxAmount: tax,
            });
          }
        }
      }
    }
  },
});

function normalizeFileUrl(value: unknown) {
  if (Array.isArray(value)) {
    return value[0];
  }
  return value as string | undefined;
}

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    const values = await formApi.getValues();
    modalApi.lock();
    try {
      // 采购入库同步票只允许改抬头，避免绕过采购入库改金额/作废
      if (invoice.value?.purchaseInSynced && invoice.value.id) {
        await updateInvoiceReceiverType({
          id: invoice.value.id,
          receiverType: values.receiverType,
        });
      } else {
        const data: ErpConstructionFinanceInvoiceApi.InvoiceSaveReq = {
          projectId: values.projectId,
          contractId: values.contractId || undefined,
          direction: values.direction,
          receiverType: values.receiverType,
          issuerName: values.issuerName,
          receiverName: values.receiverName,
          invoiceType: values.invoiceType,
          invoiceNo: values.invoiceNo,
          invoiceDate: values.invoiceDate,
          periodYm: values.periodYm || undefined,
          amountTaxIncl: Number(values.amountTaxIncl ?? 0),
          taxPercent: Number(values.taxPercent ?? 0),
          amountTaxExcl:
            values.amountTaxExcl === undefined || values.amountTaxExcl === null
              ? undefined
              : Number(values.amountTaxExcl),
          taxAmount:
            values.taxAmount === undefined || values.taxAmount === null
              ? undefined
              : Number(values.taxAmount),
          selfTaxPaid:
            values.direction === 'SELF_TO_QUAL'
              ? Number(values.selfTaxPaid ?? 0)
              : 0,
          includeInCost:
            values.direction === 'SELF_TO_QUAL' &&
            Boolean(values.includeInCost),
          fileUrl: normalizeFileUrl(values.fileUrl),
          remark: values.remark,
        };
        if (invoice.value?.id) {
          data.id = invoice.value.id;
          await updateInvoice(data);
        } else {
          await createInvoice(data);
        }
      }
      await modalApi.close();
      emit('success');
      message.success($t('ui.actionMessage.operationSuccess'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      invoice.value = undefined;
      return;
    }
    const data = (modalApi.getData() as InvoiceFormData) ?? {};
    if (!data.id) {
      invoice.value = undefined;
      initializing.value = true;
      try {
        await formApi.reset();
        await formApi.setValues({
          direction: 'QUAL_TO_OWNER',
          receiverType: 'OWNER',
          invoiceType: 'SPECIAL',
          invoiceDate: dayjs().format('YYYY-MM-DD'),
          taxPercent: 0,
          selfTaxPaid: 0,
          includeInCost: false,
          purchaseInSynced: false,
        });
        await applyDefaultProjectToForm(formApi);
      } finally {
        initializing.value = false;
      }
      return;
    }
    modalApi.lock();
    try {
      invoice.value = await getInvoice(data.id);
      initializing.value = true;
      await formApi.reset();
      await formApi.setValues({
        ...invoice.value,
        purchaseInSynced: Boolean(invoice.value.purchaseInSynced),
        invoiceDate: toDateString(invoice.value.invoiceDate),
      });
    } finally {
      initializing.value = false;
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-3/4">
    <div
      v-if="invoice?.purchaseInSynced"
      class="mx-3 mb-2 rounded border border-orange-300 bg-orange-50 p-2 text-sm text-orange-600"
    >
      该发票由采购入库自动同步生成，仅允许修改受票抬头归属；金额、票号请回到采购入库单修改，作废请走采购入库反审核。
    </div>
    <Form class="mx-3" />
  </Modal>
</template>
