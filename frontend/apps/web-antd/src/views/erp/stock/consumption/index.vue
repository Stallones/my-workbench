<script lang="ts" setup>
import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpStockLedgerApi } from '#/api/erp/stock/ledger';

import { onMounted, ref } from 'vue';

import { Page, useVbenModal } from '@vben/common-ui';
import { DICT_TYPE } from '@vben/constants';
import { getDictOptions } from '@vben/hooks';

import {
  ACTION_ICON,
  createNumericColumnOptions,
  TableAction,
  useVbenVxeGrid,
} from '#/adapter/vxe-table';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getConsumptionPage } from '#/api/erp/stock/ledger';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';

import CorrectForm from './modules/correct-form.vue';

/** ERP 工程量消耗台账 */
defineOptions({ name: 'ErpStockConsumption' });

const projectNames = ref<Record<number, string>>({});
const warehouseNames = ref<Record<number, string>>({});

onMounted(async () => {
  const [projects, warehouses] = await Promise.all([
    getProjectSimpleList(),
    getWarehouseSimpleList(),
  ]);
  projectNames.value = Object.fromEntries(
    projects.map((item) => [item.id!, item.name]),
  );
  warehouseNames.value = Object.fromEntries(
    warehouses.map((item) => [item.id!, item.name]),
  );
});

/** 搜索表单 */
function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'projectId',
      label: '项目',
      component: 'ApiSelect',
      componentProps: {
        placeholder: '请选择项目',
        allowClear: true,
        showSearch: true,
        api: getProjectSimpleList,
        labelField: 'name',
        valueField: 'id',
      },
    },
    {
      fieldName: 'boqItemId',
      label: '材料项编号',
      component: 'InputNumber',
      componentProps: {
        placeholder: '请输入材料项编号',
        class: '!w-full',
      },
    },
    {
      fieldName: 'ownerType',
      label: '货主',
      component: 'Select',
      componentProps: {
        options: getDictOptions(DICT_TYPE.ERP_STOCK_OWNER_TYPE, 'string'),
        placeholder: '请选择货主',
        allowClear: true,
      },
    },
    {
      fieldName: 'sourceType',
      label: '来源类型',
      component: 'Select',
      componentProps: {
        options: getDictOptions(DICT_TYPE.ERP_STOCK_SOURCE_TYPE, 'string'),
        placeholder: '请选择来源类型',
        allowClear: true,
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(DICT_TYPE.ERP_CONSUMPTION_STATUS, 'number'),
        placeholder: '请选择状态',
        allowClear: true,
      },
    },
  ];
}

/** 列表字段 */
function useGridColumns(): VxeTableGridOptions['columns'] {
  return [
    {
      field: 'itemName',
      title: '材料名称',
      minWidth: 180,
    },
    {
      field: 'quantity',
      title: '消耗数量',
      minWidth: 110,
      ...createNumericColumnOptions(),
      formatter: 'formatAmount3',
    },
    {
      field: 'unit',
      title: '单位',
      width: 72,
    },
    {
      field: 'status',
      title: '状态',
      width: 95,
      cellRender: {
        name: 'CellDict',
        props: { type: DICT_TYPE.ERP_CONSUMPTION_STATUS },
      },
    },
    {
      field: 'ownerType',
      title: '货主',
      width: 90,
      cellRender: {
        name: 'CellDict',
        props: { type: DICT_TYPE.ERP_STOCK_OWNER_TYPE },
      },
    },
    {
      field: 'sourceType',
      title: '来源类型',
      width: 110,
      cellRender: {
        name: 'CellDict',
        props: { type: DICT_TYPE.ERP_STOCK_SOURCE_TYPE },
      },
    },
    {
      field: 'remark',
      title: '备注',
      minWidth: 150,
      showOverflow: 'tooltip',
    },
    {
      field: 'itemCode',
      title: '材料编码',
      minWidth: 120,
    },
    {
      field: 'sourceId',
      title: '来源单据',
      width: 105,
    },
    {
      field: 'sourceItemId',
      title: '来源行',
      width: 95,
    },
    {
      field: 'warehouseId',
      title: '现场仓',
      minWidth: 135,
      showOverflow: 'tooltip',
      formatter: ({ row }) => warehouseNames.value[row.warehouseId] || '-',
    },
    {
      field: 'projectId',
      title: '项目',
      minWidth: 150,
      showOverflow: 'tooltip',
      formatter: ({ row }) => projectNames.value[row.projectId] || '-',
    },
    {
      field: 'postingVersion',
      title: '过账版本',
      width: 90,
    },
    {
      field: 'createTime',
      title: '创建时间',
      minWidth: 155,
      formatter: 'formatDate',
    },
    {
      title: '操作',
      width: 80,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

const [CorrectModal, correctModalApi] = useVbenModal({
  connectedComponent: CorrectForm,
  destroyOnClose: true,
});

/** 更正已审定计量的消耗行 */
function handleCorrect(row: ErpStockLedgerApi.Consumption) {
  correctModalApi.setData({ row }).open();
}

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

const [Grid, gridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useGridFormSchema(),
  },
  gridOptions: {
    columns: useGridColumns(),
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          return await getConsumptionPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
          });
        },
      },
    },
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpStockLedgerApi.Consumption>,
});
</script>

<template>
  <Page auto-content-height>
    <CorrectModal @success="handleRefresh" />
    <Grid table-title="消耗台账">
      <template #actions="{ row }">
        <TableAction
          :actions="[
            {
              label: '更正',
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:measurement:update-consumption'],
              ifShow: () =>
                row.status === 20 && row.sourceType === 'MEASUREMENT',
              onClick: handleCorrect.bind(null, row),
            },
          ]"
        />
      </template>
    </Grid>
  </Page>
</template>
