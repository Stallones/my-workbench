import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { getDictOptions } from '@vben/hooks';

import { z } from '#/adapter/form';
import {
  getOwnerContractsByProjectId,
  getRetentionPage,
} from '#/api/erp/construction/owner-finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';

import {
  ERP_OWNER_DICT,
  formatMoney,
  formatPercent,
  getOptionLabel,
  RETENTION_RATE_STATUS_OPTIONS,
  RETENTION_STATUS,
  toDateString,
} from '../owner-constants';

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

/** 台账搜索表单 */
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

/** 台账列 */
export function useRetentionGridColumns(): VxeTableGridOptions<ErpConstructionOwnerFinanceApi.Retention>['columns'] {
  return [
    { field: 'no', title: '台账号', minWidth: 150 },
    { field: 'projectName', title: '项目', minWidth: 170 },
    { field: 'contractName', title: '合同', minWidth: 170 },
    {
      field: 'retentionType',
      title: '类型',
      minWidth: 120,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_OWNER_DICT.RETENTION_TYPE },
      },
    },
    {
      field: 'finalSettlementAmount',
      title: '最终结算额',
      minWidth: 130,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'contractRetentionRate',
      title: '合同比例',
      minWidth: 100,
      align: 'right',
      formatter: ({ cellValue }) => formatPercent(cellValue),
    },
    {
      field: 'targetAmount',
      title: '目标金额',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'retainedAmount',
      title: '累计已扣',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'adjustedAmount',
      title: '累计调整',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'releasedAmount',
      title: '累计已释放',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'balanceAmount',
      title: '余额',
      minWidth: 120,
      align: 'right',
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
      width: 100,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 当月比率搜索表单 */
export function useRateGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'periodYm',
      label: '期间',
      component: 'DatePicker',
      componentProps: {
        picker: 'month',
        format: 'YYYY-MM',
        valueFormat: 'YYYY-MM',
        allowClear: true,
        placeholder: '请选择期间',
      },
    },
  ];
}

/** 当月比率列 */
export function useRateGridColumns(): VxeTableGridOptions<ErpConstructionOwnerFinanceApi.RetentionRate>['columns'] {
  return [
    { field: 'periodYm', title: '期间', minWidth: 100 },
    {
      field: 'rate',
      title: '比率',
      minWidth: 100,
      align: 'right',
      formatter: ({ cellValue }) => formatPercent(cellValue),
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 90,
      formatter: ({ cellValue }) =>
        getOptionLabel(RETENTION_RATE_STATUS_OPTIONS, cellValue),
    },
    { field: 'remark', title: '备注', minWidth: 200 },
    {
      title: '操作',
      width: 150,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 当月比率新增/修改表单 */
export function useRateFormSchema(): VbenFormSchema[] {
  return [
    {
      component: 'Input',
      fieldName: 'id',
      dependencies: {
        triggerFields: [''],
        show: () => false,
      },
    },
    {
      fieldName: 'periodYm',
      label: '期间',
      component: 'DatePicker',
      componentProps: {
        picker: 'month',
        format: 'YYYY-MM',
        valueFormat: 'YYYY-MM',
        placeholder: '请选择期间',
      },
      rules: 'required',
    },
    {
      fieldName: 'rate',
      label: '比率',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        max: 100,
        precision: 2,
        step: 0.01,
        addonAfter: '%',
        placeholder: '请输入质保金比率（百分比）',
      },
      defaultValue: 0,
      rules: z
        .number({ message: '比率不能为空' })
        .min(0, '比率不能小于 0')
        .max(100, '比率不能大于 100'),
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: RETENTION_RATE_STATUS_OPTIONS,
        placeholder: '请选择状态',
      },
      defaultValue: 0,
      rules: 'selectRequired',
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

/** 质保金台账下拉（释放/调整选择用，仅可选有余额且未释放完毕的台账） */
export async function getRetentionSelectList() {
  const result = await getRetentionPage({ pageNo: 1, pageSize: 100 });
  return (result.list ?? []).filter(
    (item) =>
      item.status !== RETENTION_STATUS.RELEASED &&
      (item.balanceAmount ?? 0) > 0,
  );
}

/** 质保金释放可选台账（仅已结算且有余额，后端要求 status=10） */
export async function getReleaseRetentionSelectList() {
  const result = await getRetentionPage({ pageNo: 1, pageSize: 100 });
  return (result.list ?? []).filter(
    (item) =>
      item.status === RETENTION_STATUS.SETTLED && (item.balanceAmount ?? 0) > 0,
  );
}

/** 质保金释放搜索表单 */
export function useReleaseGridFormSchema(): VbenFormSchema[] {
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
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_OWNER_DICT.RETENTION_DOC_STATUS, 'number'),
        allowClear: true,
        placeholder: '请选择状态',
      },
    },
  ];
}

/** 质保金释放列 */
export function useReleaseGridColumns(): VxeTableGridOptions<ErpConstructionOwnerFinanceApi.RetentionRelease>['columns'] {
  return [
    { field: 'no', title: '释放号', minWidth: 160 },
    { field: 'contractName', title: '合同', minWidth: 180 },
    {
      field: 'releaseDate',
      title: '释放日期',
      minWidth: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '',
    },
    {
      field: 'releaseType',
      title: '类型',
      minWidth: 110,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_OWNER_DICT.RETENTION_RELEASE_TYPE },
      },
    },
    {
      field: 'amount',
      title: '释放金额',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    { field: 'receivableId', title: '关联应收', minWidth: 110 },
    {
      field: 'status',
      title: '状态',
      minWidth: 100,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_OWNER_DICT.RETENTION_DOC_STATUS },
      },
    },
    {
      title: '操作',
      width: 280,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 质保金释放表单 */
export function useReleaseFormSchema(): VbenFormSchema[] {
  return [
    {
      component: 'Input',
      fieldName: 'id',
      dependencies: {
        triggerFields: [''],
        show: () => false,
      },
    },
    {
      fieldName: 'retentionId',
      label: '质保金台账',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['id'],
        componentProps: (values) => ({
          api: getReleaseRetentionSelectList,
          labelField: 'no',
          valueField: 'id',
          allowClear: true,
          showSearch: true,
          disabled: !!values.id,
          placeholder: '请选择已结算且有余额的质保金台账',
        }),
      },
      componentProps: {
        api: getReleaseRetentionSelectList,
        labelField: 'no',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择已结算且有余额的质保金台账',
      },
      rules: 'selectRequired',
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
      fieldName: 'releaseType',
      label: '释放类型',
      component: 'Select',
      componentProps: {
        options: getDictOptions(
          ERP_OWNER_DICT.RETENTION_RELEASE_TYPE,
          'string',
        ),
        placeholder: '请选择释放类型',
      },
      defaultValue: 'PARTIAL',
      rules: 'selectRequired',
    },
    {
      fieldName: 'amount',
      label: '释放金额',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '请输入释放金额，单位：元',
      },
      rules: z
        .number({ message: '释放金额不能为空' })
        .gt(0, '释放金额必须大于 0'),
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

/** 质保金调整搜索表单 */
export function useAdjustmentGridFormSchema(): VbenFormSchema[] {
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
      fieldName: 'adjustmentType',
      label: '调整类型',
      component: 'Select',
      componentProps: {
        options: getDictOptions(
          ERP_OWNER_DICT.RETENTION_ADJUSTMENT_TYPE,
          'string',
        ),
        allowClear: true,
        placeholder: '请选择调整类型',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_OWNER_DICT.RETENTION_DOC_STATUS, 'number'),
        allowClear: true,
        placeholder: '请选择状态',
      },
    },
  ];
}

/** 质保金调整列 */
export function useAdjustmentGridColumns(): VxeTableGridOptions<ErpConstructionOwnerFinanceApi.RetentionAdjustment>['columns'] {
  return [
    { field: 'no', title: '调整号', minWidth: 160 },
    { field: 'contractName', title: '合同', minWidth: 180 },
    {
      field: 'adjustmentType',
      title: '类型',
      minWidth: 130,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_OWNER_DICT.RETENTION_ADJUSTMENT_TYPE },
      },
    },
    {
      field: 'adjustmentDate',
      title: '调整日期',
      minWidth: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '',
    },
    {
      field: 'amount',
      title: '调整金额',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    { field: 'reason', title: '原因', minWidth: 200 },
    {
      field: 'status',
      title: '状态',
      minWidth: 100,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_OWNER_DICT.RETENTION_DOC_STATUS },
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

/** 质保金调整表单 */
export function useAdjustmentFormSchema(): VbenFormSchema[] {
  return [
    {
      component: 'Input',
      fieldName: 'id',
      dependencies: {
        triggerFields: [''],
        show: () => false,
      },
    },
    {
      fieldName: 'retentionId',
      label: '质保金台账',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['id'],
        componentProps: (values) => ({
          api: getRetentionSelectList,
          labelField: 'no',
          valueField: 'id',
          allowClear: true,
          showSearch: true,
          disabled: !!values.id,
          placeholder: '请选择质保金台账',
        }),
      },
      componentProps: {
        api: getRetentionSelectList,
        labelField: 'no',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择质保金台账',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'adjustmentType',
      label: '调整类型',
      component: 'Select',
      componentProps: {
        options: getDictOptions(
          ERP_OWNER_DICT.RETENTION_ADJUSTMENT_TYPE,
          'string',
        ),
        placeholder: '请选择调整类型',
      },
      defaultValue: 'MANUAL',
      rules: 'selectRequired',
    },
    {
      fieldName: 'adjustmentDate',
      label: '调整日期',
      component: 'DatePicker',
      componentProps: {
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        placeholder: '请选择调整日期',
      },
      rules: 'required',
    },
    {
      fieldName: 'amount',
      label: '调整金额',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        precision: 2,
        step: 0.01,
        placeholder: '正数补扣，负数退还',
      },
      rules: z
        .number({ message: '调整金额不能为空' })
        .refine((value) => value !== 0, '调整金额不能为 0'),
    },
    {
      fieldName: 'reason',
      label: '调整原因',
      component: 'Textarea',
      componentProps: {
        rows: 2,
        placeholder: '请输入调整原因',
      },
      rules: 'required',
      formItemClass: 'col-span-2',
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

/** 质保金结算确认表单 */
export function useSettleFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'finalSettlementAmount',
      label: '最终结算金额',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '请输入最终结算金额，单位：元',
      },
      rules: z
        .number({ message: '最终结算金额不能为空' })
        .min(0, '最终结算金额不能小于 0'),
    },
    {
      fieldName: 'contractRetentionRate',
      label: '合同最终比例',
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
        .number({ message: '合同比例不能为空' })
        .min(0, '比例不能小于 0')
        .max(100, '比例不能大于 100'),
    },
    {
      fieldName: 'reason',
      label: '结算说明',
      component: 'Textarea',
      componentProps: {
        rows: 2,
        placeholder: '请输入结算说明',
      },
      rules: 'required',
      formItemClass: 'col-span-2',
    },
  ];
}
