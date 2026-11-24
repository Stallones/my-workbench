<script lang="ts" setup>
import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { message } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm, z } from '#/adapter/form';
import { getEngReworkPage } from '#/api/erp/construction/engineering';
import { createOtherEntry } from '#/api/erp/construction/finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getAccountSimpleList } from '#/api/erp/finance/account';
import { getPurchaseReturnPage } from '#/api/erp/purchase/return';
import { applyDefaultProjectToForm } from '#/views/erp/construction/shared/use-default-project';

import { formatMoney } from '../../constants';
import { toDateString } from '../../owner-constants';

interface OtherEntryFormData {
  /** 预填方向：IN 其他收入 / OUT 其他支出 */
  direction?: 'IN' | 'OUT';
  /** 预填账户（账户与收支页选中账户时） */
  accountId?: number;
}

const emit = defineEmits(['success']);

const direction = ref<'IN' | 'OUT'>('IN');
const initializing = ref(false);

const getTitle = computed(() =>
  direction.value === 'IN' ? '登记其他收入' : '登记其他支出',
);

/** 方向选项 */
const DIRECTION_OPTIONS = [
  { label: '其他收入', value: 'IN' },
  { label: '其他支出', value: 'OUT' },
];

/** 6 类有效成本（禁用分包/返工） */
const COST_TYPE_OPTIONS = [
  { label: '人工', value: 'LABOR' },
  { label: '材料', value: 'MATERIAL' },
  { label: '机械', value: 'MACHINE' },
  { label: '费用', value: 'EXPENSE' },
  { label: '税金', value: 'TAX' },
  { label: '其他', value: 'OTHER' },
];

/** 收入关联业务（采购退货现金退款 / 供应商返工赔款） */
const BIZ_TYPE_OPTIONS = [
  { label: '采购退货现金退款', value: 'PURCHASE_RETURN' },
  { label: '供应商返工现金赔款', value: 'REWORK_CLAIM' },
];

/** 常用类别（可输入自定义类别） */
const CATEGORY_OPTIONS = [
  { label: '利息收入', value: '利息收入' },
  { label: '租金收入', value: '租金收入' },
  { label: '废料收入', value: '废料收入' },
  { label: '补贴收入', value: '补贴收入' },
  { label: '办公费', value: '办公费' },
  { label: '招待费', value: '招待费' },
  { label: '差旅费', value: '差旅费' },
  { label: '材料杂费', value: '材料杂费' },
  { label: '手续费', value: '手续费' },
  { label: '其他', value: '其他' },
];

/** 解析关联业务单号：仅收入方向按关联类型取对应单据 */
function resolveBizId(values: Record<string, any>) {
  if (values.direction !== 'IN') {
    return undefined;
  }
  if (values.bizType === 'PURCHASE_RETURN') {
    return values.bizId;
  }
  if (values.bizType === 'REWORK_CLAIM') {
    return values.reworkId;
  }
  return undefined;
}

/** 已审核且仍有待退金额的采购退货单 */
async function getApprovedPurchaseReturnOptions() {
  const result = await getPurchaseReturnPage({
    pageNo: 1,
    pageSize: 200,
    status: 20,
    refundEnable: true,
  });
  return (result.list ?? [])
    .map((row) => {
      const refundable =
        Number(row.totalPrice ?? 0) - Number(row.refundPrice ?? 0);
      return {
        label: `${row.no ?? row.id}（${
          row.supplierName ?? '供应商'
        }，可退 ${formatMoney(refundable)}）`,
        refundable,
        value: row.id as number,
      };
    })
    .filter((option) => option.refundable > 0);
}

/** 已确认、供应商责任且仍有未追偿金额的返工单 */
async function getConfirmedSupplierReworkOptions() {
  const result = await getEngReworkPage({
    pageNo: 1,
    pageSize: 200,
    status: 10,
    liabilityType: 'SUPPLIER',
  });
  return (result.list ?? [])
    .map((row) => {
      const remaining = Math.max(
        Number(row.undeductedAmount ?? 0) > 0
          ? Number(row.undeductedAmount)
          : Number(row.totalAmount ?? 0) - Number(row.deductAmount ?? 0),
        0,
      );
      return {
        label: `${row.no ?? row.id}（${row.projectName ?? '项目'}，未赔 ${formatMoney(remaining)}）`,
        remaining,
        value: row.id as number,
      };
    })
    .filter((option) => option.remaining > 0);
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
  schema: [
    {
      fieldName: 'direction',
      label: '类型',
      component: 'Select',
      componentProps: {
        options: DIRECTION_OPTIONS,
        placeholder: '请选择类型',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'accountId',
      label: '账户',
      component: 'ApiSelect',
      componentProps: {
        api: getAccountSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择收付款账户',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'entryDate',
      label: '发生日期',
      component: 'DatePicker',
      componentProps: {
        valueFormat: 'YYYY-MM-DD',
        format: 'YYYY-MM-DD',
        placeholder: '请选择发生日期',
      },
      rules: 'required',
    },
    {
      fieldName: 'category',
      label: '类别',
      component: 'AutoComplete',
      componentProps: {
        options: CATEGORY_OPTIONS,
        allowClear: true,
        placeholder: '请选择或输入类别',
      },
      rules: 'required',
    },
    {
      fieldName: 'amount',
      label: '金额',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '请输入金额，单位：元',
      },
      rules: z.number({ message: '金额不能为空' }).gt(0, '金额必须大于 0'),
    },
    {
      fieldName: 'projectId',
      label: '项目',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['includeInCost'],
        rules: (values) =>
          values.direction === 'OUT' && values.includeInCost
            ? 'selectRequired'
            : null,
      },
      componentProps: {
        api: getProjectSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择项目（计入成本时必填）',
      },
    },
    {
      fieldName: 'includeInCost',
      label: '计入项目成本',
      component: 'Switch',
      dependencies: {
        triggerFields: ['direction'],
        show: (values) => values.direction === 'OUT',
      },
      defaultValue: false,
      componentProps: {
        checkedChildren: '计入',
        unCheckedChildren: '不计入',
      },
    },
    {
      fieldName: 'costType',
      label: '成本类型',
      component: 'Select',
      dependencies: {
        triggerFields: ['direction', 'includeInCost'],
        show: (values) => values.direction === 'OUT' && values.includeInCost,
        rules: (values) =>
          values.direction === 'OUT' && values.includeInCost
            ? 'selectRequired'
            : null,
      },
      componentProps: {
        options: COST_TYPE_OPTIONS,
        allowClear: true,
        placeholder: '请选择 6 类有效成本之一',
      },
    },
    {
      fieldName: 'bizType',
      label: '关联业务',
      component: 'Select',
      dependencies: {
        triggerFields: ['direction'],
        show: (values) => values.direction === 'IN',
      },
      componentProps: {
        options: BIZ_TYPE_OPTIONS,
        allowClear: true,
        placeholder: '可选：采购退货现金退款 / 返工现金赔款',
      },
    },
    {
      fieldName: 'bizId',
      label: '退货单',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['direction', 'bizType'],
        show: (values) =>
          values.direction === 'IN' && values.bizType === 'PURCHASE_RETURN',
        rules: (values) =>
          values.direction === 'IN' && values.bizType === 'PURCHASE_RETURN'
            ? 'selectRequired'
            : null,
      },
      componentProps: {
        api: getApprovedPurchaseReturnOptions,
        labelField: 'label',
        valueField: 'value',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择已审核采购退货单',
      },
    },
    {
      fieldName: 'reworkId',
      label: '返工单',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['direction', 'bizType'],
        show: (values) =>
          values.direction === 'IN' && values.bizType === 'REWORK_CLAIM',
        rules: (values) =>
          values.direction === 'IN' && values.bizType === 'REWORK_CLAIM'
            ? 'selectRequired'
            : null,
      },
      componentProps: {
        api: getConfirmedSupplierReworkOptions,
        labelField: 'label',
        valueField: 'value',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择已确认的供应商责任返工单',
      },
    },
    {
      fieldName: 'counterparty',
      label: '对方',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '请输入对方名称',
      },
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      componentProps: {
        rows: 2,
        placeholder: '请输入备注',
      },
      formItemClass: 'col-span-2',
    },
  ],
  showDefaultActions: false,
  handleValuesChange: (values, changedFields) => {
    if (values.direction) {
      direction.value = values.direction;
    }
    if (initializing.value) {
      return;
    }
    if (changedFields.includes('direction')) {
      formApi.setValues({
        bizId: undefined,
        reworkId: undefined,
        bizType: undefined,
        costType: undefined,
        includeInCost: false,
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
    const values = await formApi.getValues();
    if (values.direction === 'OUT' && values.includeInCost) {
      if (!values.projectId) {
        message.error('计入项目成本时必须选择项目');
        return;
      }
      if (!values.costType) {
        message.error('计入项目成本时必须选择成本类型');
        return;
      }
    }
    if (
      values.direction === 'IN' &&
      values.bizType === 'PURCHASE_RETURN' &&
      !values.bizId
    ) {
      message.error('采购退货现金退款必须选择已审核退货单');
      return;
    }
    if (
      values.direction === 'IN' &&
      values.bizType === 'REWORK_CLAIM' &&
      !values.reworkId
    ) {
      message.error('供应商返工现金赔款必须选择已确认的返工单');
      return;
    }
    modalApi.lock();
    try {
      const includeInCost =
        values.direction === 'OUT' && Boolean(values.includeInCost);
      await createOtherEntry({
        direction: values.direction,
        accountId: values.accountId,
        entryDate: toDateString(values.entryDate) ?? values.entryDate,
        category: values.category,
        amount: Number(values.amount ?? 0),
        projectId: values.projectId || undefined,
        includeInCost,
        costType: includeInCost ? values.costType : undefined,
        bizType:
          values.direction === 'IN' ? values.bizType || undefined : undefined,
        bizId: resolveBizId(values),
        counterparty: values.counterparty || undefined,
        remark: values.remark || undefined,
      });
      await modalApi.close();
      emit('success');
      message.success('登记成功');
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      direction.value = 'IN';
      initializing.value = false;
      return;
    }
    const data = (modalApi.getData() as OtherEntryFormData) ?? {};
    const presetDirection = data.direction === 'OUT' ? 'OUT' : 'IN';
    direction.value = presetDirection;
    initializing.value = true;
    try {
      await formApi.reset();
      await formApi.setValues({
        direction: presetDirection,
        accountId: data.accountId,
        entryDate: dayjs().format('YYYY-MM-DD'),
        includeInCost: false,
      });
      await applyDefaultProjectToForm(formApi);
    } finally {
      initializing.value = false;
    }
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-1/2">
    <Form class="mx-4" />
  </Modal>
</template>
