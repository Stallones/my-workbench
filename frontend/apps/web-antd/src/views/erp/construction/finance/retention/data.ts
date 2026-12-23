import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { getDictOptions } from '@vben/hooks';

import { z } from '#/adapter/form';
import { createNumericColumnOptions } from '#/adapter/vxe-table';
import { getOwnerContractsByProjectId } from '#/api/erp/construction/owner-finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';

import { ERP_OWNER_DICT, formatMoney } from '../owner-constants';

/** 项目合同联动下拉（仅业主/补充且生效） */
function getContractSelectProps(projectId?: number) {
  return {
    api: async () => await getOwnerContractsByProjectId(projectId),
    immediate: false,
    alwaysLoad: true,
    labelField: 'no',
    valueField: 'id',
    allowClear: true,
    showSearch: true,
    placeholder: '请选择甲方合同',
  };
}

/** 质保金台账搜索表单 */
export function useRetentionGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'projectId',
      label: '项目',
      component: 'ApiSelect',
      componentProps: {
        api: getProjectSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择项目',
      },
    },
    {
      fieldName: 'contractId',
      label: '合同',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['projectId'],
        componentProps: (values) => getContractSelectProps(values.projectId),
      },
      componentProps: getContractSelectProps(),
    },
    {
      fieldName: 'retentionType',
      label: '类型',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_OWNER_DICT.RETENTION_TYPE, 'string'),
        allowClear: true,
        placeholder: '请选择质保金类型',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_OWNER_DICT.RETENTION_STATUS, 'number'),
        allowClear: true,
        placeholder: '请选择状态',
      },
    },
  ];
}

/** 质保金比例展示：小数 0.05 -> 5.00 */
function formatRetentionRate(value?: null | number | string) {
  const rate = Number(value);
  if (!Number.isFinite(rate)) {
    return '-';
  }
  return (rate * 100).toFixed(2);
}

/** 质保金台账列 */
export function useRetentionGridColumns(): VxeTableGridOptions<ErpConstructionOwnerFinanceApi.Retention>['columns'] {
  return [
    {
      field: 'projectName',
      title: '项目',
      minWidth: 170,
      slots: { default: 'projectName' },
    },
    { field: 'contractName', title: '业主合同', minWidth: 190 },
    {
      field: 'finalSettlementAmount',
      title: '总结算金额（元）',
      minWidth: 145,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'contractRetentionRate',
      title: '质保金比例(%)',
      minWidth: 130,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatRetentionRate(cellValue),
    },
    {
      field: 'targetAmount',
      title: '应扣质保金（元）',
      minWidth: 140,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'retainedAmount',
      title: '累计已扣（元）',
      minWidth: 135,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'releasedAmount',
      title: '已释放（元）',
      minWidth: 125,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'balanceAmount',
      title: '未释余额（元）',
      minWidth: 135,
      ...createNumericColumnOptions(),
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 100,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_OWNER_DICT.RETENTION_STATUS },
      },
    },
    {
      title: '操作',
      width: 260,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 核定总结算表单 */
export function useSettleFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'finalSettlementAmount',
      label: '总结算金额',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0.01,
        precision: 2,
        step: 0.01,
        placeholder: '请输入总结算金额，单位：元',
      },
      rules: z
        .number({ message: '总结算金额不能为空' })
        .gt(0, '总结算金额必须大于 0'),
    },
    {
      fieldName: 'contractRetentionRate',
      label: '质保金比例',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        max: 100,
        precision: 2,
        step: 0.01,
        addonAfter: '%',
        placeholder: '请输入质保金比例（百分比）',
      },
      rules: z
        .number({ message: '质保金比例不能为空' })
        .min(0, '比例不能小于 0')
        .max(100, '比例不能大于 100'),
    },
    {
      fieldName: 'reason',
      label: '原因',
      component: 'Textarea',
      componentProps: {
        rows: 2,
        placeholder: '请输入核定总结算原因',
      },
      rules: 'required',
      formItemClass: 'col-span-2',
    },
  ];
}

/** 释放转应收表单 */
export function useQuickReleaseFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'amount',
      label: '释放金额',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0.01,
        precision: 2,
        step: 0.01,
        placeholder: '请输入释放金额，单位：元',
      },
      rules: z
        .number({ message: '释放金额不能为空' })
        .gt(0, '释放金额必须大于 0'),
    },
    {
      fieldName: 'releaseDate',
      label: '释放日期',
      component: 'DatePicker',
      componentProps: {
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        placeholder: '请选择释放日期',
      },
      rules: 'required',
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
  ];
}
