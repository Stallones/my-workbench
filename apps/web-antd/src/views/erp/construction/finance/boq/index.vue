<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { ref } from 'vue';

import { Page } from '@vben/common-ui';
import { erpCountInputFormatter } from '@vben/utils';

import { Card } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getBoqItemPage } from '#/api/erp/construction/owner-finance';

import { formatMoney } from '../owner-constants';
import { BOQ_CATEGORIES } from './data';
import ProjectContractTree from './modules/project-contract-tree.vue';

/** 合同清单（左侧项目/合同树 + 右侧六分类导航与服务端分页列表） */
defineOptions({ name: 'ErpConstructionFinanceBoq' });

type BoqItem = ErpConstructionOwnerFinanceApi.BoqItem;

interface TreeSelection {
  projectId?: number;
  contractId?: number;
}

const treeSelection = ref<TreeSelection>({});
const selectedCategory = ref<string | undefined>(undefined);

function categoryLabel(value?: string) {
  return (
    BOQ_CATEGORIES.find((category) => category.value === value)?.label ?? ''
  );
}

/** "其他"类 parent_id 子行：数量/单价为 0 时展示 "/" */
function isOtherChildRow(row?: BoqItem) {
  return (
    (row?.category ?? 'OTHER') === 'OTHER' && Number(row?.parentId ?? 0) > 0
  );
}

function formatQuantityCell({ cellValue, row }: any) {
  if (isOtherChildRow(row) && Number(cellValue ?? 0) === 0) {
    return '/';
  }
  const value = Number(cellValue);
  return Number.isFinite(value) ? erpCountInputFormatter(value) : '-';
}

function formatMoneyCell({ cellValue, row }: any) {
  if (isOtherChildRow(row) && Number(cellValue ?? 0) === 0) {
    return '/';
  }
  return formatMoney(cellValue);
}

function formatPlainCell({ cellValue }: any) {
  return cellValue ?? '';
}

function buildBoqColumns(): VxeTableGridOptions<BoqItem>['columns'] {
  return [
    { field: 'itemCode', title: '编码', minWidth: 220 },
    {
      field: 'category',
      title: '分类',
      minWidth: 100,
      formatter: ({ cellValue }) => categoryLabel(cellValue),
    },
    { field: 'itemName', title: '设备名称', minWidth: 200 },
    { field: 'spec', title: '配件规格', minWidth: 240 },
    { field: 'material', title: '材质', minWidth: 100 },
    { field: 'unit', title: '单位', minWidth: 70 },
    {
      field: 'quantity',
      title: '数量',
      minWidth: 100,
      align: 'right',
      formatter: formatQuantityCell,
    },
    {
      field: 'ext1',
      title: '单重(t)',
      minWidth: 100,
      align: 'right',
      formatter: formatPlainCell,
    },
    {
      field: 'ext2',
      title: '楼层',
      minWidth: 80,
      align: 'center',
      formatter: formatPlainCell,
    },
    {
      field: 'unitPrice',
      title: '单价',
      minWidth: 110,
      align: 'right',
      formatter: formatMoneyCell,
    },
    {
      field: 'amount',
      title: '合价',
      minWidth: 120,
      align: 'right',
      formatter: formatMoneyCell,
    },
    { field: 'remark', title: '备注', minWidth: 160 },
  ];
}

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: buildBoqColumns(),
    emptyText: '暂无数据',
    height: 'auto',
    keepSource: true,
    pagerConfig: {
      enabled: true,
      pageSizes: [10, 20, 50, 100],
    },
    proxyConfig: {
      ajax: {
        query: async ({ page }) => {
          return await getBoqItemPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            category: selectedCategory.value,
            itemType: 'WORK',
            materialSource: 'CONTRACT',
            projectId: treeSelection.value.projectId,
            contractId: treeSelection.value.contractId,
          });
        },
      },
    },
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    showFooter: true,
    footerMethod: ({ columns, data }) => {
      let total = 0;
      for (const row of data) {
        const value = Number(row.amount ?? 0);
        if (Number.isFinite(value)) {
          total += value;
        }
      }
      return [
        columns.map((_column, index) => {
          return index === 0 ? `本页合计：￥${formatMoney(total)}` : null;
        }),
      ];
    },
    toolbarConfig: {
      refresh: true,
      custom: true,
      zoom: true,
    },
  } as VxeTableGridOptions<BoqItem>,
});

/** 切换左侧树节点：项目/合同筛选后回到第一页查询 */
function handleTreeSelect(selection: TreeSelection) {
  treeSelection.value = selection;
  void gridApi.reload();
}

/** 切换 6 分类导航面包屑 */
function handleCategorySelect(category?: string) {
  if (selectedCategory.value === category) {
    return;
  }
  selectedCategory.value = category;
  void gridApi.reload();
}
</script>

<template>
  <Page auto-content-height>
    <div class="flex h-full gap-4">
      <!-- 左侧项目/合同树 -->
      <Card class="h-full w-72 shrink-0 overflow-auto" size="small">
        <ProjectContractTree @select="handleTreeSelect" />
      </Card>
      <!-- 右侧分类导航 + 合同清单 -->
      <div class="flex min-w-0 flex-1 flex-col gap-3">
        <Card class="shrink-0" size="small">
          <div class="flex flex-wrap items-center gap-2">
            <span class="text-xs font-medium text-muted-foreground">
              分类导航：
            </span>
            <button
              type="button"
              class="cursor-pointer rounded-md px-3 py-1 text-xs font-medium transition-colors"
              :class="
                selectedCategory === undefined
                  ? 'bg-primary text-primary-foreground'
                  : 'bg-muted/60 text-foreground hover:bg-muted'
              "
              @click="handleCategorySelect(undefined)"
            >
              全部
            </button>
            <button
              v-for="item in BOQ_CATEGORIES"
              :key="item.value"
              type="button"
              class="cursor-pointer rounded-md px-3 py-1 text-xs font-medium transition-colors"
              :class="
                selectedCategory === item.value
                  ? 'bg-primary text-primary-foreground'
                  : 'bg-muted/60 text-foreground hover:bg-muted'
              "
              @click="handleCategorySelect(item.value)"
            >
              {{ item.label }}
            </button>
          </div>
        </Card>
        <div class="min-h-0 flex-1">
          <Grid table-title="合同清单" />
        </div>
      </div>
    </div>
  </Page>
</template>
