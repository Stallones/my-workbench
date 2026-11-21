<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionEngineeringApi } from '#/api/erp/construction/engineering';

import { ref, watch } from 'vue';

import { Page, useVbenModal } from '@vben/common-ui';

import { message, Tabs, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  confirmEngRework,
  deleteEngRework,
  getEngReworkPage,
  unconfirmEngRework,
  voidEngRework,
} from '#/api/erp/construction/engineering';
import { $t } from '#/locales';
import { formatMoney } from '#/views/erp/construction/finance/constants';

import {
  getErrorMessage,
  getLiabilityTag,
  getReworkMeasurementTag,
  getReworkStatusTag,
  getUndeductedAmount,
  LIABILITY_TAB_OPTIONS,
  useGridColumns,
  useGridFormSchema,
} from './data';
import Form from './modules/form.vue';
import LinkDeduct from './modules/link-deduct.vue';

/** 返工管理 */
defineOptions({ name: 'ErpConstructionEngineeringRework' });

/** 责任归属快捷筛选（ALL = 全部） */
const activeLiability = ref('ALL');

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

const [LinkDeductModal, linkDeductModalApi] = useVbenModal({
  connectedComponent: LinkDeduct,
  destroyOnClose: true,
});

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

/** 新增返工单 */
function handleCreate() {
  formModalApi.setData({}).open();
}

/** 编辑返工单草稿 */
function handleEdit(row: ErpConstructionEngineeringApi.Rework) {
  formModalApi.setData({ id: row.id }).open();
}

/** 查看返工单详情（只读） */
function handleDetail(row: ErpConstructionEngineeringApi.Rework) {
  formModalApi.setData({ id: row.id, readonly: true }).open();
}

/** 关联扣款/追偿 */
function handleLinkDeduct(row: ErpConstructionEngineeringApi.Rework) {
  linkDeductModalApi.setData(row).open();
}

/** 确认返工单 */
async function handleConfirm(row: ErpConstructionEngineeringApi.Rework) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: '确认中...',
    duration: 0,
  });
  try {
    await confirmEngRework(row.id);
    message.success(
      row.liabilityType === 'OWNER'
        ? '返工单已确认，可导入月度计量'
        : '返工单已确认，已纳入质量台账',
    );
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '确认返工单失败'));
  } finally {
    hideLoading();
  }
}

/** 反确认返工单 */
async function handleUnconfirm(row: ErpConstructionEngineeringApi.Rework) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: '反确认中...',
    duration: 0,
  });
  try {
    await unconfirmEngRework(row.id);
    message.success('已反确认，返工单回到草稿状态');
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '反确认返工单失败'));
  } finally {
    hideLoading();
  }
}

/** 作废返工单 */
async function handleVoid(row: ErpConstructionEngineeringApi.Rework) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: '作废中...',
    duration: 0,
  });
  try {
    await voidEngRework(row.id);
    message.success('返工单已作废');
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '作废返工单失败'));
  } finally {
    hideLoading();
  }
}

/** 删除返工单草稿 */
async function handleDelete(row: ErpConstructionEngineeringApi.Rework) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no ?? '']),
    duration: 0,
  });
  try {
    await deleteEngRework(row.id);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no ?? '']));
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '删除返工单草稿失败'));
  } finally {
    hideLoading();
  }
}

/** 已确认且尚未导入计量单时允许反确认 / 作废 */
function isConfirmedUnmeasured(row: ErpConstructionEngineeringApi.Rework) {
  return row.status === 10 && !row.measurementId;
}

/** 已确认的非甲方责任返工可登记追偿/扣款 */
function canLinkDeduct(row: ErpConstructionEngineeringApi.Rework) {
  return row.liabilityType !== 'OWNER' && row.status === 10;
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
          return await getEngReworkPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
            liabilityType:
              activeLiability.value === 'ALL'
                ? undefined
                : activeLiability.value,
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
  } as VxeTableGridOptions<ErpConstructionEngineeringApi.Rework>,
});

/** 责任归属 Tab 切换：重置分页并刷新 */
watch(activeLiability, () => {
  gridApi.reload();
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <LinkDeductModal @success="handleRefresh" />
    <div class="engineering-rework-tabs px-2 pt-2">
      <Tabs v-model:active-key="activeLiability">
        <Tabs.TabPane
          v-for="tab in LIABILITY_TAB_OPTIONS"
          :key="tab.value"
          :tab="tab.label"
        />
      </Tabs>
    </div>
    <Grid table-title="返工管理">
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: $t('ui.actionTitle.create', ['返工单']),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:rework:create'],
              onClick: handleCreate,
            },
          ]"
        />
      </template>
      <template #liabilityType="{ row }">
        <Tag :color="getLiabilityTag(row.liabilityType).color">
          {{ getLiabilityTag(row.liabilityType).label }}
        </Tag>
      </template>
      <template #deduct="{ row }">
        <span class="text-gray-500">
          已扣 {{ formatMoney(row.deductAmount) }}
        </span>
        <span class="mx-1 text-gray-300">/</span>
        <span :class="getUndeductedAmount(row) > 0 ? 'text-orange-600' : ''">
          未扣 {{ formatMoney(getUndeductedAmount(row)) }}
        </span>
      </template>
      <template #status="{ row }">
        <Tag :color="getReworkStatusTag(row.status).color">
          {{ getReworkStatusTag(row.status).label }}
        </Tag>
      </template>
      <template #measurement="{ row }">
        <Tag :color="getReworkMeasurementTag(row).color">
          {{ getReworkMeasurementTag(row).label }}
        </Tag>
      </template>
      <template #actions="{ row }">
        <TableAction
          :actions="[
            {
              label: '详情',
              type: 'link',
              icon: ACTION_ICON.VIEW,
              auth: ['erp:rework:query'],
              onClick: handleDetail.bind(null, row),
            },
            {
              label: $t('common.edit'),
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:rework:update'],
              ifShow: () => row.status === 0,
              onClick: handleEdit.bind(null, row),
            },
            {
              label: '确认',
              type: 'link',
              icon: ACTION_ICON.AUDIT,
              auth: ['erp:rework:confirm'],
              ifShow: () => row.status === 0,
              popConfirm: {
                title:
                  row.liabilityType === 'OWNER'
                    ? `确认 ${row.no ?? ''} 后进入甲方返工待计量池，确认继续吗？`
                    : `确认 ${row.no ?? ''} 后仅做质量台账与扣款闭环，不会进入计量，确认继续吗？`,
                confirm: handleConfirm.bind(null, row),
              },
            },
            {
              label: '反确认',
              type: 'link',
              auth: ['erp:rework:confirm'],
              ifShow: () => isConfirmedUnmeasured(row),
              popConfirm: {
                title: `确认反确认 ${row.no ?? ''} 吗？反确认后单据回到草稿状态。`,
                confirm: handleUnconfirm.bind(null, row),
              },
            },
            {
              label: '关联扣款',
              type: 'link',
              auth: ['erp:rework:update'],
              ifShow: () => canLinkDeduct(row),
              onClick: handleLinkDeduct.bind(null, row),
            },
            {
              label: '作废',
              type: 'link',
              danger: true,
              icon: ACTION_ICON.CLOSE,
              auth: ['erp:rework:void'],
              ifShow: () => isConfirmedUnmeasured(row),
              popConfirm: {
                title: `确认作废 ${row.no ?? ''} 吗？作废后不可再导入计量单。`,
                confirm: handleVoid.bind(null, row),
              },
            },
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:rework:delete'],
              ifShow: () => row.status === 0,
              popConfirm: {
                title: $t('ui.actionMessage.deleteConfirm', [row.no ?? '']),
                confirm: handleDelete.bind(null, row),
              },
            },
          ]"
        />
      </template>
    </Grid>
  </Page>
</template>

<style scoped>
.engineering-rework-tabs :deep(.ant-tabs-nav) {
  margin-bottom: 0;
}

.engineering-rework-tabs :deep(.ant-tabs-content-holder) {
  display: none;
}
</style>
