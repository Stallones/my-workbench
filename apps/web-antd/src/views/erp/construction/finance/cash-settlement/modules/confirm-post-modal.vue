<script lang="ts" setup>
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import type { CashSettlementRow } from '../data';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Alert, message } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm, z } from '#/adapter/form';
import {
  confirmPostPayment,
  confirmPostOwnerReceipt,
  getPayment,
} from '#/api/erp/construction/finance';
import { getOwnerReceipt } from '#/api/erp/construction/owner-finance';
import { getAccountSimpleList } from '#/api/erp/finance/account';

import { formatMoney, PAYMENT_METHOD_OPTIONS } from '../../constants';
import { toDateString } from '../../owner-constants';
import { getSettlementTypeLabel, getSettlementTypeOptions } from '../data';

const emit = defineEmits<{
  success: [];
}>();

const row = ref<CashSettlementRow>();
const direction = ref<ErpConstructionFinanceApi.CashSettlementDirection>();
const receipt = ref<ErpConstructionOwnerFinanceApi.OwnerReceipt>();
const payment = ref<ErpConstructionFinanceApi.Payment>();
const receiptFormValues = ref<Record<string, any>>({});

const receiptGrossAmount = computed(() =>
  Number(receipt.value?.amount ?? row.value?.amount ?? 0),
);
const qualTaxDeductAmount = computed(() =>
  Number(receiptFormValues.value.qualTaxDeductAmount ?? 0),
);
const qualMgmtFeeAmount = computed(() =>
  Number(receiptFormValues.value.qualMgmtFeeAmount ?? 0),
);
const netCashAmount = computed(() =>
  Number(
    (
      receiptGrossAmount.value -
      qualTaxDeductAmount.value -
      qualMgmtFeeAmount.value
    ).toFixed(2),
  ),
);

const modalTitle = computed(() => {
  if (direction.value === 'RECEIPT') {
    return receipt.value?.no
      ? `确认收款过账 - ${receipt.value.no}`
      : '确认收款过账';
  }
  return payment.value?.no
    ? `确认付款过账 - ${payment.value.no}`
    : '确认付款过账';
});

const [ReceiptForm, receiptFormApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 110,
  },
  wrapperClass: 'grid-cols-2',
  layout: 'horizontal',
  schema: [
    {
      fieldName: 'settlementType',
      label: '结算方式',
      component: 'Select',
      componentProps: {
        options: getSettlementTypeOptions(),
        placeholder: '请选择结算方式',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'accountId',
      label: '收款账户',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['settlementType'],
        show: (values) => values.settlementType === 'CASH',
      },
      componentProps: {
        api: getAccountSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '现金结算净到账大于 0 时必填',
      },
    },
    {
      fieldName: 'receiptDate',
      label: '收款日期',
      component: 'DatePicker',
      componentProps: {
        class: 'w-full',
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        placeholder: '请选择收款日期',
      },
      rules: 'required',
    },
    {
      fieldName: 'bankTxnNo',
      label: '银行流水号',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '请输入银行流水号',
      },
    },
    {
      fieldName: 'qualTaxDeductAmount',
      label: '资质扣税',
      component: 'InputNumber',
      defaultValue: 0,
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '资质公司扣税/税差',
      },
      rules: z.number().min(0, '资质扣税不能小于 0'),
    },
    {
      fieldName: 'qualMgmtFeeAmount',
      label: '资质管理费',
      component: 'InputNumber',
      defaultValue: 0,
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '资质公司扣管理费/挂靠费',
      },
      rules: z.number().min(0, '资质管理费不能小于 0'),
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      componentProps: {
        rows: 2,
        placeholder: '出纳核对说明，可空',
      },
      formItemClass: 'col-span-2',
    },
  ],
  showDefaultActions: false,
  handleValuesChange: (values) => {
    receiptFormValues.value = { ...values };
  },
});

const [PaymentForm, paymentFormApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 110,
  },
  wrapperClass: 'grid-cols-2',
  layout: 'horizontal',
  schema: [
    {
      fieldName: 'accountId',
      label: '付款账户',
      component: 'ApiSelect',
      componentProps: {
        api: getAccountSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择付款账户',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'paymentDate',
      label: '付款日期',
      component: 'DatePicker',
      componentProps: {
        class: 'w-full',
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        placeholder: '请选择付款日期',
      },
      rules: 'required',
    },
    {
      fieldName: 'paymentMethod',
      label: '付款方式',
      component: 'Select',
      componentProps: {
        options: PAYMENT_METHOD_OPTIONS,
        placeholder: '请选择付款方式',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      componentProps: {
        rows: 2,
        placeholder: '出纳核对说明，可空',
      },
      formItemClass: 'col-span-2',
    },
  ],
  showDefaultActions: false,
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const current = row.value;
    if (!current?.id || !direction.value) {
      return;
    }
    if (direction.value === 'RECEIPT') {
      await confirmReceipt(current.id);
      return;
    }
    await confirmPayment(current.id);
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      row.value = undefined;
      direction.value = undefined;
      receipt.value = undefined;
      payment.value = undefined;
      receiptFormValues.value = {};
      return;
    }
    const data = modalApi.getData() as CashSettlementRow | undefined;
    if (!data?.id || !data.direction) {
      return;
    }
    row.value = data;
    direction.value = data.direction;
    modalApi.lock();
    try {
      await (data.direction === 'RECEIPT'
        ? loadReceipt(data)
        : loadPayment(data));
    } catch (error: unknown) {
      message.error(getBackendErrorMessage(error, '加载单据详情失败'));
      await modalApi.close();
    } finally {
      modalApi.unlock();
    }
  },
});

async function loadReceipt(data: CashSettlementRow) {
  const detail = await getOwnerReceipt(data.id as number);
  receipt.value = detail;
  const values = {
    accountId: detail.accountId ?? data.accountId,
    settlementType: detail.settlementType ?? 'CASH',
    receiptDate:
      toDateString(detail.receiptDate) ?? dayjs().format('YYYY-MM-DD'),
    bankTxnNo: detail.bankTxnNo ?? data.bankTxnNo ?? '',
    qualTaxDeductAmount: Number(
      detail.qualTaxDeductAmount ?? data.qualTaxDeductAmount ?? 0,
    ),
    qualMgmtFeeAmount: Number(
      detail.qualMgmtFeeAmount ?? data.qualMgmtFeeAmount ?? 0,
    ),
    remark: detail.remark ?? '',
  };
  receiptFormValues.value = values;
  await receiptFormApi.reset();
  await receiptFormApi.setValues(values);
  receiptFormValues.value = { ...values };
}

async function loadPayment(data: CashSettlementRow) {
  const detail = await getPayment(data.id as number);
  payment.value = detail;
  await paymentFormApi.reset();
  await paymentFormApi.setValues({
    accountId: detail.accountId ?? data.accountId,
    paymentDate:
      toDateString(detail.paymentDate) ?? dayjs().format('YYYY-MM-DD'),
    paymentMethod: detail.paymentMethod ?? 'BANK',
    remark: detail.remark ?? '',
  });
}

async function confirmReceipt(id: number) {
  const { valid } = await receiptFormApi.validate();
  if (!valid) {
    return;
  }
  const values = await receiptFormApi.getValues();
  const settlementType = values.settlementType ?? 'CASH';
  const taxAmount = Number(values.qualTaxDeductAmount ?? 0);
  const feeAmount = Number(values.qualMgmtFeeAmount ?? 0);
  if (
    !Number.isFinite(taxAmount) ||
    !Number.isFinite(feeAmount) ||
    taxAmount < 0 ||
    feeAmount < 0
  ) {
    message.warning('资质扣税与资质管理费不能为负数');
    return;
  }
  const grossAmount = Number(receipt.value?.amount ?? 0);
  const netAmount = Number((grossAmount - taxAmount - feeAmount).toFixed(2));
  if (netAmount < 0) {
    message.warning('资质扣税与资质管理费合计不能超过收款毛额');
    return;
  }
  if (settlementType === 'CASH' && netAmount > 0 && !values.accountId) {
    message.warning('现金结算且净到账大于 0 时，必须选择收款账户');
    return;
  }
  modalApi.lock();
  try {
    await confirmPostOwnerReceipt({
      id,
      accountId: settlementType === 'CASH' ? values.accountId : undefined,
      receiptDate: values.receiptDate,
      settlementType,
      bankTxnNo: values.bankTxnNo?.trim() || undefined,
      qualTaxDeductAmount: taxAmount,
      qualMgmtFeeAmount: feeAmount,
      remark: values.remark?.trim() || undefined,
    });
    await modalApi.close();
    emit('success');
    message.success('收款已确认并过账');
  } catch (error: unknown) {
    message.error(getBackendErrorMessage(error, '确认收款过账失败'));
  } finally {
    modalApi.unlock();
  }
}

async function confirmPayment(id: number) {
  const { valid } = await paymentFormApi.validate();
  if (!valid) {
    return;
  }
  const values = await paymentFormApi.getValues();
  if (!values.accountId) {
    message.warning('请选择付款账户');
    return;
  }
  modalApi.lock();
  try {
    await confirmPostPayment({
      id,
      accountId: values.accountId,
      paymentDate: values.paymentDate,
      paymentMethod: values.paymentMethod,
      remark: values.remark?.trim() || undefined,
    });
    await modalApi.close();
    emit('success');
    message.success('付款已确认并过账');
  } catch (error: unknown) {
    message.error(getBackendErrorMessage(error, '确认付款过账失败'));
  } finally {
    modalApi.unlock();
  }
}

/** 提取后端业务提示，避免只显示通用 HTTP 文案 */
function getBackendErrorMessage(error: unknown, fallback: string) {
  if (error && typeof error === 'object') {
    const responseData =
      'response' in error
        ? (error.response as { data?: Record<string, unknown> } | undefined)
            ?.data
        : undefined;
    const backendMessage =
      responseData?.msg ?? responseData?.message ?? responseData?.error;
    if (typeof backendMessage === 'string' && backendMessage) {
      return backendMessage;
    }
    if ('message' in error && typeof error.message === 'string') {
      return error.message;
    }
  }
  return fallback;
}
</script>

<template>
  <Modal :title="modalTitle" class="w-[680px]">
    <div v-if="direction === 'RECEIPT'" class="space-y-3 px-4 pb-2">
      <Alert
        type="info"
        show-icon
        message="确认后立即过账：按收款毛额核销应收，按净现金到账计入账户，资质扣费写入项目成本。"
      />
      <div
        class="grid grid-cols-2 gap-x-4 gap-y-2 rounded-md border border-border bg-muted/40 p-3 text-sm"
      >
        <div>
          <span class="text-muted-foreground">收款毛额：</span>
          <span class="font-medium">{{ formatMoney(receiptGrossAmount) }}</span>
        </div>
        <div>
          <span class="text-muted-foreground">净现金到账：</span>
          <span class="font-semibold">{{ formatMoney(netCashAmount) }}</span>
        </div>
        <div>
          <span class="text-muted-foreground">当前结算方式：</span>
          {{ getSettlementTypeLabel(receipt?.settlementType) }}
        </div>
        <div>
          <span class="text-muted-foreground">项目：</span>
          {{ receipt?.projectName || row?.projectName || '-' }}
        </div>
        <div class="col-span-2">
          <span class="text-muted-foreground">客户：</span>
          {{ receipt?.customerName || row?.counterpartyName || '-' }}
        </div>
      </div>
      <ReceiptForm />
    </div>

    <div v-else class="space-y-3 px-4 pb-2">
      <Alert
        type="info"
        show-icon
        message="确认后立即过账：付款账户余额扣减，并核销对应应付源单。"
      />
      <div
        class="grid grid-cols-2 gap-x-4 gap-y-2 rounded-md border border-border bg-muted/40 p-3 text-sm"
      >
        <div>
          <span class="text-muted-foreground">付款单号：</span>
          {{ payment?.no || row?.no || '-' }}
        </div>
        <div>
          <span class="text-muted-foreground">付款金额：</span>
          <span class="font-semibold">
            {{ formatMoney(payment?.totalAmount ?? row?.amount) }}
          </span>
        </div>
        <div>
          <span class="text-muted-foreground">收款方：</span>
          {{ payment?.payeeName || row?.counterpartyName || '-' }}
        </div>
        <div>
          <span class="text-muted-foreground">项目：</span>
          {{ payment?.projectName || row?.projectName || '-' }}
        </div>
      </div>
      <PaymentForm />
    </div>
  </Modal>
</template>
