import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { getDictOptions } from '@vben/hooks';

import { createNumericColumnOptions } from '#/adapter/vxe-table';
import { getProjectSimpleList } from '#/api/erp/construction/project';

import {
  ERP_PROJECT_DICT,
  formatPercent,
  toDateString,
} from '../project/constants';

/** 税点展示（0~100 百分比数值） */
function formatTaxPercent(value?: null | number | string) {
  if (value === null || value === undefined || value === '') {
    return '-';
  }
  const num = Number(value);
  return Number.isFinite(num) ? `${num.toFixed(2)}%` : '-';
}

/** 合同列表搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'projectId',
      label: '所属项目',
      component: 'ApiSelect',
      componentProps: {
        api: () => getProjectSimpleList({ projectType: 'PROJECT' }),
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择项目',
      },
    },
    {
      fieldName: 'name',
      label: '合同名称',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '请输入合同名称',
      },
    },
    {
      fieldName: 'no',
      label: '合同编号',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '请输入合同编号',
      },
    },
    {
      fieldName: 'contractType',
      label: '合同类型',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_PROJECT_DICT.CONTRACT_TYPE).filter(
          (option) => option.value === 'OWNER' || option.value === 'SUPPLEMENT',
        ),
        allowClear: true,
        placeholder: '请选择合同类型',
      },
    },
    {
      fieldName: 'status',
      label: '合同状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_PROJECT_DICT.CONTRACT_STATUS, 'number'),
        allowClear: true,
        placeholder: '请选择合同状态',
      },
    },
  ];
}

/** 合同列表字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionProjectApi.Contract>['columns'] {
  return [
    {
      field: 'no',
      title: '合同编号',
      width: 145,
      slots: { default: 'no' },
    },
    {
      field: 'name',
      title: '合同名称',
      minWidth: 180,
      showOverflow: 'tooltip',
    },
    {
      field: 'projectName',
      title: '所属项目',
      minWidth: 150,
      showOverflow: 'tooltip',
      formatter: ({ cellValue }) => cellValue || '-',
    },
    {
      field: 'contractType',
      title: '合同类型',
      width: 95,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_PROJECT_DICT.CONTRACT_TYPE },
      },
    },
    {
      field: 'employerName',
      title: '发包方',
      minWidth: 140,
      showOverflow: 'tooltip',
      formatter: ({ cellValue }) => cellValue || '-',
    },
    {
      field: 'contractorName',
      title: '承包方',
      minWidth: 140,
      showOverflow: 'tooltip',
      formatter: ({ cellValue }) => cellValue || '-',
    },
    {
      field: 'signLocation',
      title: '签订地点',
      minWidth: 130,
      showOverflow: 'tooltip',
      formatter: ({ cellValue }) => cellValue || '-',
    },
    {
      field: 'contractAmount',
      title: '合同金额（元）',
      width: 130,
      ...createNumericColumnOptions(),
      formatter: 'formatAmount2',
    },
    {
      field: 'retentionRate',
      title: '质保金比例',
      width: 95,
      align: 'right',
      headerAlign: 'right',
      className: 'tabular-nums',
      formatter: ({ cellValue }) => formatPercent(cellValue),
    },
    {
      field: 'taxPercent',
      title: '税点',
      width: 85,
      align: 'right',
      headerAlign: 'right',
      className: 'tabular-nums',
      formatter: ({ cellValue }) => formatTaxPercent(cellValue),
    },
    {
      field: 'signDate',
      title: '签订日期',
      width: 105,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    {
      field: 'startDate',
      title: '开始日期',
      width: 105,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    {
      field: 'endDate',
      title: '结束日期',
      width: 105,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    {
      field: 'status',
      title: '状态',
      width: 85,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_PROJECT_DICT.CONTRACT_STATUS },
      },
    },
    {
      title: '操作',
      width: 210,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}
