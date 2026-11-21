<script lang="ts" setup>
import type { ActionItem, VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpStockMaterialItemApi } from '#/api/erp/stock/material-item';

import { onMounted, ref } from 'vue';

import { Page, useVbenModal } from '@vben/common-ui';

import { message, Radio } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import {
  deleteMaterialItem,
  getMaterialItemPage,
  updateMaterialItemStatus,
} from '#/api/erp/stock/material-item';
import { $t } from '#/locales';

import {
  MATERIAL_SOURCE_OPTIONS,
  useGridColumns,
  useGridFormSchema,
} from './data';
import Form from './modules/form.vue';

/** 材料清单（项目物料总目录：合同清单 + 采购辅材 + 合同外甲供） */
defineOptions({ name: 'ErpStockMaterialList' });

const projectNames = ref<Record<number, string>>({});
/** 来源页签：空串表示全部 */
const materialSource = ref('');

onMounted(async () => {
  const projects = await getProjectSimpleList();
  projectNames.value = Object.fromEntries(
    projects.map((item) => [item.id!, item.name]),
  );
});

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

/** 新增材料 */
function handleCreate() {
  formModalApi.setData({}).open();
}

/** 编辑材料 */
function handleEdit(row: ErpStockMaterialItemApi.MaterialItem) {
  formModalApi.setData({ id: row.id }).open();
}

/** 删除材料（仅 OWNER_EXTRA） */
async function handleDelete(row: ErpStockMaterialItemApi.MaterialItem) {
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.itemName]),
    duration: 0,
  });
  try {
    await deleteMaterialItem(row.id as number);
    message.success($t('ui.actionMessage.deleteSuccess', [row.itemName]));
    handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 启用/停用（合同清单只读；采购辅材仅允许启停） */
async function handleToggleStatus(row: ErpStockMaterialItemApi.MaterialItem) {
  const nextStatus = row.status === 0 ? 20 : 0;
  await updateMaterialItemStatus(row.id as number, nextStatus);
  message.success(nextStatus === 0 ? '已启用' : '已停用');
  handleRefresh();
}

/** 行操作：合同清单只读；采购辅材仅启停；合同外甲供可编辑/删除 */
function getRowActions(
  row: ErpStockMaterialItemApi.MaterialItem,
): ActionItem[] {
  if (row.materialSource === 'CONTRACT') {
    return [];
  }
  const toggleAction: ActionItem = {
    label: row.status === 0 ? '停用' : '启用',
    type: 'link',
    auth: ['erp:material-item:update'],
    popConfirm: {
      title: row.status === 0 ? '确认停用该物料吗？' : '确认启用该物料吗？',
      confirm: handleToggleStatus.bind(null, row),
    },
  };
  if (row.materialSource === 'PURCHASE') {
    return [toggleAction];
  }
  return [
    {
      label: $t('common.edit'),
      type: 'link',
      icon: ACTION_ICON.EDIT,
      auth: ['erp:material-item:update'],
      onClick: handleEdit.bind(null, row),
    },
    toggleAction,
    {
      label: $t('common.delete'),
      type: 'link',
      danger: true,
      icon: ACTION_ICON.DELETE,
      auth: ['erp:material-item:delete'],
      popConfirm: {
        title: $t('ui.actionMessage.deleteConfirm', [row.itemName]),
        confirm: handleDelete.bind(null, row),
      },
    },
  ];
}

/** 切换来源页签 */
function handleSourceChange(event: any) {
  materialSource.value = event.target.value;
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
          const result = await getMaterialItemPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            materialSource: materialSource.value || undefined,
            ...formValues,
          });
          // 后端未回填名称时用项目简单列表兜底
          return {
            ...result,
            list: (result.list ?? []).map((item) => ({
              ...item,
              projectName:
                item.projectName ||
                projectNames.value[item.projectId] ||
                (item.projectId ? `项目#${item.projectId}` : '-'),
            })),
          };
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
  } as VxeTableGridOptions<ErpStockMaterialItemApi.MaterialItem>,
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <Grid table-title="材料清单（项目物料总目录）">
      <template #toolbar-tools>
        <div class="flex items-center gap-3">
          <Radio.Group
            v-model:value="materialSource"
            size="small"
            button-style="solid"
            @change="handleSourceChange"
          >
            <Radio.Button value="">全部</Radio.Button>
            <Radio.Button
              v-for="option in MATERIAL_SOURCE_OPTIONS"
              :key="option.value"
              :value="option.value"
            >
              {{ option.label }}
            </Radio.Button>
          </Radio.Group>
          <TableAction
            :actions="[
              {
                label: '新增合同外甲供物料',
                type: 'primary',
                icon: ACTION_ICON.ADD,
                auth: ['erp:material-item:create'],
                onClick: handleCreate,
              },
            ]"
          />
        </div>
      </template>
      <template #actions="{ row }">
        <TableAction :actions="getRowActions(row)" />
      </template>
    </Grid>
  </Page>
</template>
