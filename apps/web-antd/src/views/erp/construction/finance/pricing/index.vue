<script lang="ts" setup>
import type { PricingTabKey } from './data';
import type { PricingSavedPayload } from './modules/inline-add-bar.vue';
import type { PricingTreeSelection } from './modules/pricing-tree.vue';

import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionPricingApi } from '#/api/erp/construction/pricing';

import { computed, nextTick, reactive, ref } from 'vue';

import { useAccess } from '@vben/access';
import { Page } from '@vben/common-ui';

import {
  Button,
  Card,
  Input,
  message,
  Select,
  Tabs,
  Tag,
} from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deletePricingItem,
  getPricingFacets,
  getPricingItemPage,
  syncPricingFromBoq,
} from '#/api/erp/construction/pricing';

import {
  getErrorMessage,
  getPricingCategoryLabel,
  getPricingScopeTag,
  getPricingSpecModeTag,
  getPricingStatusTag,
  parseDnNumber,
  PRICING_STATUS_OPTIONS,
  PRICING_TAB_OPTIONS,
  useGridColumns,
} from './data';
import InlineAddBar from './modules/inline-add-bar.vue';
import PricingTree from './modules/pricing-tree.vue';

/** 统一口径计价清单（左侧三级分类树 + 右侧 0 卡顿双向联动筛选 + 底部对照单行新增/编辑） */
defineOptions({ name: 'ErpConstructionFinancePricing' });

type PricingItem = ErpConstructionPricingApi.PricingItem;
type PricingFacet = ErpConstructionPricingApi.PricingFacet;
type FacetFieldKey =
  | 'connMethod'
  | 'dn'
  | 'material'
  | 'materialGrade'
  | 'name';

const FACET_FIELDS: FacetFieldKey[] = [
  'name',
  'material',
  'materialGrade',
  'connMethod',
  'dn',
];

const { hasAccessByCodes } = useAccess();

const treeRef = ref<InstanceType<typeof PricingTree>>();
const inlineAddRef = ref<InstanceType<typeof InlineAddBar>>();
const inlineAddVisible = ref(false);
const editUnlocked = ref(false);
const creatingNew = ref(false);
const editingId = ref<number | undefined>();
const treeSelection = ref<PricingTreeSelection>({});
const activeTab = ref<PricingTabKey>('ALL');
const syncing = ref(false);
const facets = ref<PricingFacet[]>([]);
let loadedFacetScopeKey = '';

const filters = reactive({
  connMethod: undefined as string | undefined,
  dn: undefined as string | undefined,
  keyword: '',
  material: undefined as string | undefined,
  materialGrade: undefined as string | undefined,
  name: undefined as string | undefined,
  status: undefined as number | undefined,
});

const tabFilterParams = computed(() => {
  switch (activeTab.value) {
    case 'CONTRACT_IN_CUSTOM': {
      return { scopeType: 'CONTRACT_IN', specMode: 'CUSTOM' };
    }
    case 'CONTRACT_IN_STANDARD': {
      return { scopeType: 'CONTRACT_IN', specMode: 'STANDARD' };
    }
    case 'CONTRACT_OUT': {
      return { scopeType: 'CONTRACT_OUT' };
    }
    default: {
      return {};
    }
  }
});

/** 按树选分类与当前页签预过滤本地 Facet 元组 */
const baseFacets = computed(() =>
  facets.value.filter((item) => {
    if (
      treeSelection.value.category &&
      item.category !== treeSelection.value.category
    ) {
      return false;
    }
    const { scopeType, specMode } = tabFilterParams.value;
    if (scopeType && item.scopeType !== scopeType) {
      return false;
    }
    if (specMode && item.specMode !== specMode) {
      return false;
    }
    return true;
  }),
);

/** 按除 targetKey 外的其余 4 个已选字段交叉过滤，生成有效候选及命中条数 */
function computeFieldOptions(targetKey: FacetFieldKey) {
  const countMap = new Map<string, number>();
  baseFacets.value.forEach((facet) => {
    const val = facet[targetKey];
    if (!val) {
      return;
    }
    for (const key of FACET_FIELDS) {
      if (key === targetKey) {
        continue;
      }
      const selectedVal = filters[key];
      if (selectedVal && facet[key] !== selectedVal) {
        return;
      }
    }
    countMap.set(val, (countMap.get(val) ?? 0) + Number(facet.count ?? 0));
  });

  const entries = [...countMap.entries()];
  entries.sort((a, b) => {
    if (targetKey === 'dn') {
      const diff = parseDnNumber(a[0]) - parseDnNumber(b[0]);
      if (diff !== 0) {
        return diff;
      }
    }
    return a[0].localeCompare(b[0], 'zh-Hans-CN');
  });

  return entries.map(([value, count]) => ({
    label: `${value} (${count})`,
    value,
  }));
}

const nameOptions = computed(() => computeFieldOptions('name'));
const materialOptions = computed(() => computeFieldOptions('material'));
const materialGradeOptions = computed(() =>
  computeFieldOptions('materialGrade'),
);
const connMethodOptions = computed(() => computeFieldOptions('connMethod'));
const dnOptions = computed(() => computeFieldOptions('dn'));

function getFieldOptionsByKey(key: FacetFieldKey) {
  switch (key) {
    case 'connMethod': {
      return connMethodOptions.value;
    }
    case 'dn': {
      return dnOptions.value;
    }
    case 'material': {
      return materialOptions.value;
    }
    case 'materialGrade': {
      return materialGradeOptions.value;
    }
    case 'name': {
      return nameOptions.value;
    }
  }
}

/** 清理因交叉联动或切换树/页签而失效的已选项 */
function pruneInvalidFilters(keepKey?: FacetFieldKey) {
  for (const key of FACET_FIELDS) {
    if (key === keepKey || !filters[key]) {
      continue;
    }
    const valid = getFieldOptionsByKey(key).some(
      (opt) => opt.value === filters[key],
    );
    if (!valid) {
      filters[key] = undefined;
    }
  }
}

async function loadFacets(force = false) {
  if (!treeSelection.value.projectId) {
    facets.value = [];
    loadedFacetScopeKey = '';
    return;
  }
  const scopeKey = `${treeSelection.value.projectId}:${treeSelection.value.contractId ?? 0}`;
  if (!force && scopeKey === loadedFacetScopeKey) {
    return;
  }
  try {
    facets.value = await getPricingFacets({
      projectId: treeSelection.value.projectId,
      contractId: treeSelection.value.contractId,
    });
    loadedFacetScopeKey = scopeKey;
  } catch {
    facets.value = [];
  }
}

function handleQuery() {
  void gridApi.query();
}

function handleReload() {
  void gridApi.reload();
}

function clearIncompatibleFilters(payload: PricingSavedPayload) {
  if (filters.name && filters.name !== payload.name) {
    filters.name = undefined;
  }
  if (filters.material && filters.material !== payload.material) {
    filters.material = undefined;
  }
  if (
    filters.materialGrade &&
    filters.materialGrade !== payload.materialGrade
  ) {
    filters.materialGrade = undefined;
  }
  if (filters.connMethod && filters.connMethod !== payload.connMethod) {
    filters.connMethod = undefined;
  }
  if (filters.dn && filters.dn !== payload.dn) {
    filters.dn = undefined;
  }
  if (filters.status !== undefined && filters.status !== payload.status) {
    filters.status = undefined;
  }
}

async function handleAfterMutation(payload?: PricingSavedPayload) {
  let targetTreeKey: string | undefined;

  if (payload) {
    if (
      treeSelection.value.category &&
      treeSelection.value.category !== payload.category
    ) {
      treeSelection.value = {
        ...treeSelection.value,
        category: payload.category,
      };
      if (treeSelection.value.contractId) {
        targetTreeKey = `cat-${treeSelection.value.contractId}-${payload.category}`;
      }
    }

    if (payload.mode === 'create') {
      activeTab.value = 'CONTRACT_OUT';
      if (filters.keyword.trim()) {
        filters.keyword = '';
      }
      clearIncompatibleFilters(payload);
    } else {
      if (payload.scopeType === 'CONTRACT_IN') {
        if (
          activeTab.value === 'CONTRACT_OUT' ||
          (activeTab.value === 'CONTRACT_IN_STANDARD' &&
            payload.specMode !== 'STANDARD') ||
          (activeTab.value === 'CONTRACT_IN_CUSTOM' &&
            payload.specMode !== 'CUSTOM')
        ) {
          activeTab.value =
            payload.specMode === 'STANDARD'
              ? 'CONTRACT_IN_STANDARD'
              : 'CONTRACT_IN_CUSTOM';
        }
      } else if (
        activeTab.value === 'CONTRACT_IN_STANDARD' ||
        activeTab.value === 'CONTRACT_IN_CUSTOM'
      ) {
        activeTab.value = 'CONTRACT_OUT';
      }
      clearIncompatibleFilters(payload);
    }
  }

  await Promise.all([
    loadFacets(true),
    treeRef.value?.reload({ selectKey: targetTreeKey, silent: true }),
  ]);

  if (payload?.mode === 'create') {
    handleReload();
  } else {
    handleQuery();
  }
}

async function handleTreeSelect(selection: PricingTreeSelection) {
  treeSelection.value = selection;
  await loadFacets(false);
  pruneInvalidFilters();
  handleReload();
}

function handleClearTreeCategory() {
  const { projectId, projectName, contractId, contractName } =
    treeSelection.value;
  treeSelection.value = { projectId, projectName, contractId, contractName };
  treeRef.value?.selectContract(projectId, contractId);
  pruneInvalidFilters();
  handleReload();
}

function handleTabChange() {
  pruneInvalidFilters();
  handleReload();
}

function handleFacetChange(changedKey: FacetFieldKey) {
  pruneInvalidFilters(changedKey);
  handleReload();
}

function handleResetFilters() {
  filters.name = undefined;
  filters.material = undefined;
  filters.materialGrade = undefined;
  filters.connMethod = undefined;
  filters.dn = undefined;
  filters.keyword = '';
  filters.status = undefined;
  handleReload();
}

async function handleSyncFromBoq() {
  if (!treeSelection.value.contractId) {
    message.warning('请先在左侧选择具体业主合同，再从合同清单同步');
    return;
  }
  syncing.value = true;
  try {
    const res = await syncPricingFromBoq(treeSelection.value.contractId);
    message.success(
      `同步完成：新增 ${res.createdCount} 条，已存在跳过 ${res.skippedCount} 条`,
    );
    await handleAfterMutation();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '同步合同清单失败'));
  } finally {
    syncing.value = false;
  }
}

function handleCreate() {
  if (!treeSelection.value.contractId) {
    message.warning('请先在左侧选择具体业主合同，再新增合同外项');
    return;
  }
  editingId.value = undefined;
  creatingNew.value = true;
  inlineAddVisible.value = true;
  void nextTick(() => {
    inlineAddRef.value?.prefillFromFilters(
      treeSelection.value.category,
      filters,
    );
  });
}

function handleToggleEditLock() {
  if (!editUnlocked.value) {
    editUnlocked.value = true;
    inlineAddVisible.value = true;
    return;
  }
  editUnlocked.value = false;
  if (!creatingNew.value) {
    inlineAddVisible.value = false;
    editingId.value = undefined;
    inlineAddRef.value?.clearEditingSelection();
  }
}

function handleEdit(row: PricingItem) {
  if (!row.id) {
    return;
  }
  creatingNew.value = false;
  editingId.value = row.id;
  inlineAddVisible.value = true;
  void nextTick(() => {
    void inlineAddRef.value?.openEdit(row.id!);
  });
}

function handleCloseInlineBar() {
  inlineAddVisible.value = false;
  creatingNew.value = false;
  editUnlocked.value = false;
  editingId.value = undefined;
}

const inlineBarMode = computed<'awaiting' | 'create' | 'edit'>(() => {
  if (editingId.value) {
    return 'edit';
  }
  if (creatingNew.value) {
    return 'create';
  }
  return 'awaiting';
});

async function handleDeleteById(id: number) {
  await deletePricingItem(id);
  if (id === editingId.value) {
    editingId.value = undefined;
    inlineAddRef.value?.clearEditingSelection();
    if (!editUnlocked.value && !creatingNew.value) {
      inlineAddVisible.value = false;
    }
  }
  message.success('删除成功');
  await handleAfterMutation();
}

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: useGridColumns(),
    emptyText:
      '暂无计价清单数据，可选择具体合同点击「从合同清单同步」或「新增合同外项」',
    height: 'auto',
    keepSource: true,
    rowClassName: ({ row }) =>
      row.id && row.id === editingId.value ? 'bg-primary/10' : '',
    proxyConfig: {
      autoLoad: false,
      ajax: {
        query: async ({ page }) => {
          if (!treeSelection.value.projectId) {
            return { list: [], total: 0 };
          }
          return await getPricingItemPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...tabFilterParams.value,
            projectId: treeSelection.value.projectId,
            contractId: treeSelection.value.contractId,
            category: treeSelection.value.category,
            name: filters.name,
            material: filters.material,
            materialGrade: filters.materialGrade,
            connMethod: filters.connMethod,
            dn: filters.dn,
            keyword: filters.keyword.trim() || undefined,
            status: filters.status,
          });
        },
      },
    },
    rowConfig: {
      keyField: 'id',
      isHover: true,
      isCurrent: true,
    },
    toolbarConfig: {
      refresh: true,
    },
  } as VxeTableGridOptions<PricingItem>,
  gridEvents: {
    cellClick: ({ row }: { row: PricingItem }) => {
      if (!editUnlocked.value || !row.id) {
        return;
      }
      handleEdit(row);
    },
  },
});
</script>

<template>
  <Page auto-content-height>
    <div class="flex h-full gap-4">
      <Card class="h-full w-72 shrink-0 overflow-auto" size="small">
        <PricingTree ref="treeRef" @select="handleTreeSelect" />
      </Card>
      <div class="flex min-w-0 flex-1 flex-col gap-3">
        <Card size="small" class="shrink-0">
          <div class="flex flex-wrap items-center gap-2">
            <Tag
              v-if="treeSelection.category"
              closable
              color="blue"
              class="mr-1 py-0.5 text-xs"
              @close="handleClearTreeCategory"
            >
              分类：{{ getPricingCategoryLabel(treeSelection.category) }}
            </Tag>
            <Select
              v-model:value="filters.name"
              :options="nameOptions"
              allow-clear
              show-search
              option-filter-prop="label"
              class="w-44"
              placeholder="名称（联动）"
              @change="handleFacetChange('name')"
            />
            <Select
              v-model:value="filters.material"
              :options="materialOptions"
              allow-clear
              show-search
              option-filter-prop="label"
              class="w-36"
              placeholder="材质（联动）"
              @change="handleFacetChange('material')"
            />
            <Select
              v-model:value="filters.materialGrade"
              :options="materialGradeOptions"
              allow-clear
              show-search
              option-filter-prop="label"
              class="w-32"
              placeholder="牌号（联动）"
              @change="handleFacetChange('materialGrade')"
            />
            <Select
              v-model:value="filters.connMethod"
              :options="connMethodOptions"
              allow-clear
              show-search
              option-filter-prop="label"
              class="w-36"
              placeholder="连接方式（联动）"
              @change="handleFacetChange('connMethod')"
            />
            <Select
              v-model:value="filters.dn"
              :options="dnOptions"
              allow-clear
              show-search
              option-filter-prop="label"
              class="w-32"
              placeholder="DN（联动）"
              @change="handleFacetChange('dn')"
            />
            <Input
              v-model:value="filters.keyword"
              allow-clear
              class="w-48"
              placeholder="编号 / 名称 / 描述关键字"
              @press-enter="handleQuery"
            />
            <Select
              v-model:value="filters.status"
              :options="PRICING_STATUS_OPTIONS"
              allow-clear
              class="w-24"
              placeholder="状态"
              @change="handleQuery"
            />
            <Button type="primary" @click="handleQuery">查询</Button>
            <Button @click="handleResetFilters">重置</Button>
          </div>
        </Card>
        <div class="min-h-0 flex-1">
          <Grid table-title="计价清单">
            <template #toolbar-tools>
              <div class="flex flex-wrap items-center gap-2">
                <Tabs
                  v-model:active-key="activeTab"
                  size="small"
                  class="pricing-tabs mr-2"
                  @change="handleTabChange"
                >
                  <Tabs.TabPane
                    v-for="tab in PRICING_TAB_OPTIONS"
                    :key="tab.key"
                    :tab="tab.label"
                  />
                </Tabs>
                <Button
                  v-access:code="['erp:pricing:sync']"
                  :disabled="!treeSelection.contractId"
                  :loading="syncing"
                  @click="handleSyncFromBoq"
                >
                  从合同清单同步
                </Button>
                <Button
                  v-access:code="['erp:pricing:create']"
                  type="primary"
                  @click="handleCreate"
                >
                  新增合同外项
                </Button>
                <Button
                  v-access:code="['erp:pricing:update']"
                  :type="editUnlocked ? 'primary' : 'default'"
                  :ghost="editUnlocked"
                  @click="handleToggleEditLock"
                >
                  {{ editUnlocked ? '锁定编辑' : '解锁编辑' }}
                </Button>
              </div>
            </template>
            <template #scopeType="{ row }">
              <Tag :color="getPricingScopeTag(row.scopeType).color">
                {{ getPricingScopeTag(row.scopeType).label }}
              </Tag>
            </template>
            <template #specMode="{ row }">
              <Tag :color="getPricingSpecModeTag(row.specMode).color">
                {{ getPricingSpecModeTag(row.specMode).label }}
              </Tag>
            </template>
            <template #status="{ row }">
              <Tag :color="getPricingStatusTag(row.status).color">
                {{ getPricingStatusTag(row.status).label }}
              </Tag>
            </template>
            <template #empty>
              <div
                class="flex flex-col items-center justify-center gap-2 py-8 text-gray-400"
              >
                <span>
                  {{
                    treeSelection.contractId
                      ? '当前筛选条件下暂无计价清单数据，可对照条件在下方新增合同外项'
                      : '暂无计价清单数据，可选择具体合同点击「从合同清单同步」或「新增合同外项」'
                  }}
                </span>
                <Button
                  v-if="treeSelection.contractId"
                  v-access:code="['erp:pricing:create']"
                  size="small"
                  type="primary"
                  ghost
                  @click="handleCreate"
                >
                  按当前筛选在下方新增合同外项
                </Button>
              </div>
            </template>
          </Grid>
        </div>
        <InlineAddBar
          v-if="
            inlineAddVisible &&
            (editUnlocked ||
              Boolean(editingId) ||
              Boolean(treeSelection.contractId))
          "
          ref="inlineAddRef"
          class="shrink-0"
          :project-id="treeSelection.projectId"
          :project-name="treeSelection.projectName"
          :contract-id="treeSelection.contractId"
          :contract-name="treeSelection.contractName"
          :facets="facets"
          :default-category="treeSelection.category"
          :current-filters="filters"
          :mode="inlineBarMode"
          :edit-unlocked="editUnlocked"
          :can-update="hasAccessByCodes(['erp:pricing:update'])"
          :can-delete="hasAccessByCodes(['erp:pricing:delete'])"
          @saved="handleAfterMutation"
          @editing-change="(id) => (editingId = id)"
          @switch-create="creatingNew = true"
          @delete="handleDeleteById"
          @close="handleCloseInlineBar"
        />
      </div>
    </div>
  </Page>
</template>

<style scoped>
.pricing-tabs :deep(.ant-tabs-nav) {
  margin-bottom: 0;
}
</style>
