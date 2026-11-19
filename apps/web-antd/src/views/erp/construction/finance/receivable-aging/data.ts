import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import dayjs from 'dayjs';

import { getOwnerContractsByProjectId } from '#/api/erp/construction/owner-finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getCustomerSimpleList } from '#/api/erp/sale/customer';

import {
  AGING_BUCKET_OPTIONS,
  formatMoney,
  getOptionLabel,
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

/** 账龄筛选表单 */
export function useAgingFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'asOfDate',
      label: '基准日',
      component: 'DatePicker',
      componentProps: {
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        allowClear: false,
        placeholder: '请选择基准日',
      },
      defaultValue: dayjs().format('YYYY-MM-DD'),
      rules: 'required',
    },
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
      fieldName: 'customerId',
      label: '客户',
      component: 'ApiSelect',
      componentProps: {
        api: getCustomerSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择客户',
      },
    },
  ];
}

/** 账龄明细列 */
export function useAgingGridColumns(): VxeTableGridOptions<ErpConstructionOwnerFinanceApi.AgingDetail>['columns'] {
  return [
    { field: 'customerName', title: '客户', minWidth: 140 },
    { field: 'projectName', title: '项目', minWidth: 170 },
    { field: 'contractName', title: '合同', minWidth: 160 },
    { field: 'no', title: '应收号', minWidth: 170 },
    {
      field: 'dueDate',
      title: '到期日',
      minWidth: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '',
    },
    {
      field: 'amount',
      title: '应收金额',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'receivedAmount',
      title: '已收',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'unreceivedAmount',
      title: '未收',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'overdueDays',
      title: '逾期天数',
      minWidth: 100,
      align: 'right',
      formatter: ({ cellValue }) =>
        cellValue === null || cellValue === undefined ? '-' : cellValue,
    },
    {
      field: 'bucket',
      title: '账龄桶',
      minWidth: 110,
      formatter: ({ cellValue, row }) =>
        row.bucketName ??
        (cellValue ? getOptionLabel(AGING_BUCKET_OPTIONS, cellValue) : '-'),
    },
  ];
}
