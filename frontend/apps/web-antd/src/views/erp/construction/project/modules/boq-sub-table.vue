<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { nextTick, ref, watch } from 'vue';

import { erpCountInputFormatter } from '@vben/utils';

import { Select } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getBoqItemPage } from '#/api/erp/construction/owner-finance';
import { getContractListByProjectId } from '#/api/erp/construction/project';

import { BOQ_CATEGORIES, formatMoney } from '../constants';

defineOptions({ name: 'ProjectBoqSubTable' });

const props = defineProps<{ projectId?: number }>();

type BoqItem = ErpConstructionOwnerFinanceApi.BoqItem;

interface ContractOption {
  label: string;
  value: number;
}

const selectedContractId = ref<number | undefined>(undefined);
const selectedCategory = ref<string | undefined>(undefined);
const contractOptions = ref<ContractOption[]>([]);
let contractLoadSeq = 0;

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
    { field: 'itemCode', title: '编码', minWidth: 200 },
    {
      field: 'category',
      title: '分类',
      minWidth: 95,
      formatter: ({ cellValue }) => categoryLabel(cellValue),
    },
    { field: 'itemName', title: '设备名称', minWidth: 190 },
    { field: 'spec', title: '配件规格', minWidth: 220 },
    { field: 'material', title: '材质', minWidth: 95 },
    { field: 'unit', title: '单位', minWidth: 68 },
    {
      field: 'quantity',
      title: '数量',
      minWidth: 95,
      align: 'right',
      formatter: formatQuantityCell,
    },
    {
      field: 'ext1',
      title: '单重(t)',
      minWidth: 95,
      align: 'right',
      formatter: formatPlainCell,
    },
    {
      field: 'ext2',
      title: '楼层',
      minWidth: 78,
      align: 'center',
      formatter: formatPlainCell,
    },
    {
      field: 'unitPrice',
      title: '单价',
      minWidth: 105,
      align: 'right',
      formatter: formatMoneyCell,
    },
    {
      field: 'amount',
      title: '合价',
      minWidth: 115,
      align: 'right',
      formatter: formatMoneyCell,
    },
    { field: 'remark', title: '备注', minWidth: 150 },
  ];
}

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: buildBoqColumns(),
    height: 'auto',
    keepSource: true,
    pagerConfig: {
      enabled: true,
      pageSizes: [10, 20, 50, 100],
    },
    proxyConfig: {
      autoLoad: false,
      ajax: {
        query: async ({ page }) => {
          if (!props.projectId) {
            return { list: [], total: 0 };
          }
          return await getBoqItemPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            category: selectedCategory.value,
            itemType: 'WORK',
            materialSource: 'CONTRACT',
            projectId: props.projectId,
            contractId: selectedContractId.value,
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
      zoom: false,
      search: false,
    },
  } as VxeTableGridOptions<BoqItem>,
});

async function loadContracts(projectId?: number) {
  const seq = ++contractLoadSeq;
  if (!projectId) {
    contractOptions.value = [];
    return;
  }
  const contracts = await getContractListByProjectId(projectId).catch(() => []);
  if (seq !== contractLoadSeq) {
    return;
  }
  contractOptions.value = contracts.flatMap((c) =>
    c.id === undefined
      ? []
      : [{ label: `${c.no ? `${c.no} · ` : ''}${c.name}`, value: c.id }],
  );
}

function handleContractChange(val: unknown) {
  selectedContractId.value = typeof val === 'number' ? val : undefined;
  void gridApi.reload();
}

function handleCategorySelect(category?: string) {
  if (selectedCategory.value === category) {
    return;
  }
  selectedCategory.value = category;
  void gridApi.reload();
}

watch(
  () => props.projectId,
  async (val) => {
    selectedContractId.value = undefined;
    await nextTick();
    void loadContracts(val);
    if (!val) {
      await gridApi.grid?.loadData([]);
      return;
    }
    await gridApi.reload();
  },
  { immediate: true },
);
</script>

<template>
  <div class="flex h-full min-h-0 flex-col gap-2">
    <!-- 轻量筛选条：合同选择 + 6 分类导航 -->
    <div
      class="flex shrink-0 flex-wrap items-center gap-2 rounded-md border border-border bg-card px-3 py-2"
    >
      <Select
        :value="selectedContractId"
        :options="contractOptions"
        :disabled="!projectId"
        allow-clear
        show-search
        option-filter-prop="label"
        placeholder="全部合同"
        size="small"
        class="w-56"
        @change="handleContractChange"
      />
      <span class="text-xs font-medium text-muted-foreground">分类：</span>
      <button
        type="button"
        class="cursor-pointer rounded-md px-2.5 py-0.5 text-xs font-medium transition-colors"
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
        class="cursor-pointer rounded-md px-2.5 py-0.5 text-xs font-medium transition-colors"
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

    <div class="min-h-0 flex-1">
      <Grid table-title="合同清单">
        <template #empty>
          <div class="py-10 text-center text-gray-500">
            {{ projectId ? '暂无合同清单' : '请先选择项目' }}
          </div>
        </template>
      </Grid>
    </div>
  </div>
</template>
