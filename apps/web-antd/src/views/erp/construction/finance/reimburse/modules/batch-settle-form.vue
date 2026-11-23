<script lang="ts" setup>
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm } from '#/adapter/form';
import { batchSettleReimburse } from '#/api/erp/construction/finance';
import { getAccountSimpleList } from '#/api/erp/finance/account';
import { $t } from '#/locales';

import { formatMoney, REIMBURSE_STATUS } from '../../constants';

interface BatchSettleData {
  rows?: ErpConstructionFinanceApi.Reimburse[];
}

const emit = defineEmits(['success']);
const rows = ref<ErpConstructionFinanceApi.Reimburse[]>([]);

/** 本次待结清金额：草稿取单头金额，已审批取扣除冲借支与已付后的余额 */
function getSettleAmount(row: ErpConstructionFinanceApi.Reimburse) {
  if (row.status === REIMBURSE_STATUS.DRAFT) {
    return Number(row.amount ?? row.totalAmount ?? 0);
  }
  return Math.max(
    Number(row.approvedAmount ?? row.amount ?? row.totalAmount ?? 0) -
      Number(row.loanOffsetAmount ?? 0) -
      Number(row.paidAmount ?? 0),
    0,
  );
}

const totalAmount = computed(() =>
  rows.value.reduce((sum, row) => sum + getSettleAmount(row), 0),
);
/** 只有草稿能在本次批量核销中追加冲借支，已审批行只能账户补付 */
const draftOffsetCapacity = computed(() =>
  rows.value
    .filter((row) => row.status === REIMBURSE_STATUS.DRAFT)
    .reduce((sum, row) => sum + getSettleAmount(row), 0),
);
const claimantText = computed(() => {
  const names = [
    ...new Set(rows.value.map((row) => row.claimantName ?? '未命名')),
  ];
  return names.join('、');
});

/** 账户下拉：私户优先，展示类型与持有人 */
async function getAccountOptions() {
  const list = await getAccountSimpleList();
  return list
    .toSorted((a, b) => {
      const rank = (type?: string) => (type === 'PRIVATE' ? 0 : 1);
      return rank(a.accountType) - rank(b.accountType);
    })
    .map((account) => ({
      ...account,
      label: `${account.name}${
        account.accountType === 'PRIVATE' ? ' · 私户' : ''
      }${account.holderName ? `（${account.holderName}）` : ''}`,
      value: account.id,
    }));
}

const [Form, formApi] = useVbenForm({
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
      fieldName: 'settlementMode',
      label: '核销方式',
      component: 'RadioGroup',
      componentProps: {
        options: [
          { label: '账户打款', value: 'ACCOUNT' },
          { label: '冲借支并补付', value: 'LOAN_OFFSET' },
        ],
        buttonStyle: 'solid',
        optionType: 'button',
      },
      defaultValue: 'ACCOUNT',
      rules: 'selectRequired',
    },
    {
      fieldName: 'accountId',
      label: '出款账户',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['settlementMode'],
        rules: (values) =>
          values.settlementMode === 'ACCOUNT' ? 'selectRequired' : null,
      },
      componentProps: {
        api: getAccountOptions,
        labelField: 'label',
        valueField: 'value',
        allowClear: true,
        showSearch: true,
        placeholder: '私户优先，余额可为负',
      },
    },
    {
      fieldName: 'loanOffsetAmount',
      label: '冲借支金额',
      component: 'InputNumber',
      dependencies: {
        triggerFields: ['settlementMode'],
        show: (values) => values.settlementMode === 'LOAN_OFFSET',
      },
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        placeholder: '默认 0；剩余由账户补付',
      },
      defaultValue: 0,
    },
    {
      fieldName: 'settleDate',
      label: '核销日期',
      component: 'DatePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        class: '!w-full',
      },
      rules: 'required',
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      componentProps: {
        rows: 2,
        placeholder: '备注（可选）',
      },
      formItemClass: 'col-span-2',
    },
  ],
  showDefaultActions: false,
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    const values = await formApi.getValues();
    if (values.settlementMode === 'ACCOUNT' && !values.accountId) {
      message.error('账户打款必须选择出款账户');
      return;
    }
    if (
      values.settlementMode === 'LOAN_OFFSET' &&
      Number(values.loanOffsetAmount ?? 0) > totalAmount.value
    ) {
      message.error('冲借支金额不能大于所选报销金额合计');
      return;
    }
    if (
      values.settlementMode === 'LOAN_OFFSET' &&
      Number(values.loanOffsetAmount ?? 0) > draftOffsetCapacity.value
    ) {
      message.error(
        '已审批待付款的记录不支持追加冲借支，冲借支只能落在本次待审批的草稿上',
      );
      return;
    }
    if (
      values.settlementMode === 'LOAN_OFFSET' &&
      Number(values.loanOffsetAmount ?? 0) < totalAmount.value &&
      !values.accountId
    ) {
      message.error('冲借支后仍有补付金额，请选择出款账户');
      return;
    }
    modalApi.lock();
    try {
      await batchSettleReimburse({
        ids: rows.value.map((row) => row.id as number),
        settlementMode: values.settlementMode,
        accountId: values.accountId,
        loanOffsetAmount:
          values.settlementMode === 'LOAN_OFFSET'
            ? Number(values.loanOffsetAmount ?? 0)
            : 0,
        settleDate: values.settleDate,
        remark: values.remark,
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
      rows.value = [];
      return;
    }
    const data = modalApi.getData() as BatchSettleData;
    rows.value = data?.rows ?? [];
    const accounts = await getAccountOptions();
    const defaultAccount =
      accounts.find((account) => account.accountType === 'PRIVATE') ??
      accounts[0];
    await formApi.reset();
    await formApi.setValues({
      settlementMode: 'ACCOUNT',
      accountId: defaultAccount?.id,
      loanOffsetAmount: 0,
      settleDate: dayjs().format('YYYY-MM-DD'),
      remark: '',
    });
  },
});
</script>

<template>
  <Modal title="批量核销报销" class="w-2/3">
    <div class="mx-3 mb-3 rounded-md bg-muted/40 px-3 py-2 text-sm">
      <div class="text-foreground">
        已选 {{ rows.length }} 笔 · 合计
        <span class="font-semibold">{{ formatMoney(totalAmount) }}</span>
      </div>
      <div class="mt-1 text-xs text-muted-foreground">
        报销人：{{
          claimantText || '-'
        }}。请只勾选同一报销人的记录；私户垫付可从私户出款，余额允许为负并在账户页提示待公户补回。
        <template v-if="draftOffsetCapacity < totalAmount">
          已审批待付款的记录仅支持账户补付，不能追加冲借支。
        </template>
      </div>
    </div>
    <Form class="mx-3" />
  </Modal>
</template>
