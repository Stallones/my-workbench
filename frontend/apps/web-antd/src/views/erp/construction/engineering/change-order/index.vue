<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionEngineeringApi } from '#/api/erp/construction/engineering';

import { ref } from 'vue';
import { useRouter } from 'vue-router';

import { useAccess } from '@vben/access';
import { Page, useVbenDrawer } from '@vben/common-ui';

import { Button, Image, message, Segmented, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  confirmEngChangeOrder,
  deleteEngChangeOrder,
  getEngChangeOrderPage,
  unconfirmEngChangeOrder,
} from '#/api/erp/construction/engineering';
import { $t } from '#/locales';

import {
  formatSignedMoney,
  getAmountClass,
  getChangeStatusTag,
  getErrorMessage,
  getMeasurementTag,
  useGridColumns,
  useGridFormSchema,
} from './data';
import Form from './modules/form.vue';

const router = useRouter();
const { hasAccessByCodes } = useAccess();

type ChangeOrderStage = 'ALL' | 'DRAFT' | 'MEASURED' | 'WAIT_MEASURE';

const STAGE_OPTIONS = [
  { label: '待确认', value: 'DRAFT' },
  { label: '待月度计量', value: 'WAIT_MEASURE' },
  { label: '已入计量', value: 'MEASURED' },
  { label: '全部', value: 'ALL' },
];

const activeStage = ref<ChangeOrderStage>('DRAFT');

function buildStageParams(): Partial<ErpConstructionEngineeringApi.ChangeOrderPageParam> {
  switch (activeStage.value) {
    case 'DRAFT': {
      return { status: 0 };
    }
    case 'MEASURED': {
      return { status: 10, measured: true };
    }
    case 'WAIT_MEASURE': {
      return { status: 10, measured: false };
    }
    default: {
      return {};
    }
  }
}

function handleStageChange(value: number | string) {
  activeStage.value =
    typeof value === 'string' ? (value as ChangeOrderStage) : 'DRAFT';
  void gridApi.reload();
}

function goMeasurement() {
  void router.push('/erp/engineering/measurement');
}

const [FormDrawer, formDrawerApi] = useVbenDrawer({
  connectedComponent: Form,
  destroyOnClose: true,
});

function handleRefresh() {
  void gridApi.query();
}

function handleCreate() {
  formDrawerApi.setData({ mode: 'create' }).open();
}

function handleDetail(row: ErpConstructionEngineeringApi.ChangeOrder) {
  formDrawerApi.setData({ mode: 'detail', record: row }).open();
}

function handleEdit(row: ErpConstructionEngineeringApi.ChangeOrder) {
  formDrawerApi.setData({ mode: 'edit', record: row }).open();
}

async function handleConfirm(row: ErpConstructionEngineeringApi.ChangeOrder) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: '确认中...',
    duration: 0,
  });
  try {
    await confirmEngChangeOrder(row.id);
    message.success('每日签证已确认，进入月度待计量池');
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '确认每日签证失败'));
  } finally {
    hideLoading();
  }
}

async function handleUnconfirm(row: ErpConstructionEngineeringApi.ChangeOrder) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: '退回草稿中...',
    duration: 0,
  });
  try {
    await unconfirmEngChangeOrder(row.id);
    message.success('已退回草稿，可继续修改');
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '退回每日签证失败'));
  } finally {
    hideLoading();
  }
}

async function handleDelete(row: ErpConstructionEngineeringApi.ChangeOrder) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no ?? '']),
    duration: 0,
  });
  try {
    await deleteEngChangeOrder(row.id);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no ?? '']));
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '删除每日签证草稿失败'));
  } finally {
    hideLoading();
  }
}

function isConfirmedUnmeasured(row: ErpConstructionEngineeringApi.ChangeOrder) {
  return row.status === 10 && !row.measurementId;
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
          return await getEngChangeOrderPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
            ...buildStageParams(),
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
  } as VxeTableGridOptions<ErpConstructionEngineeringApi.ChangeOrder>,
});
</script>

<template>
  <Page auto-content-height>
    <FormDrawer @success="handleRefresh" />
    <Grid table-title="每日签证">
      <template #toolbar-actions>
        <div class="ml-3 flex flex-wrap items-center gap-3">
          <Segmented
            :options="STAGE_OPTIONS"
            :value="activeStage"
            size="small"
            @change="handleStageChange"
          />
          <span class="text-xs font-normal text-muted-foreground">
            确认后待
            <Button
              class="!h-auto !px-1 text-xs"
              size="small"
              type="link"
              @click="goMeasurement"
            >
              月度计量
            </Button>
            引用汇总
          </span>
        </div>
      </template>
      <template #no="{ row }">
        <Button
          v-if="hasAccessByCodes(['erp:change-order:query'])"
          class="!px-0"
          size="small"
          type="link"
          @click.stop="handleDetail(row)"
        >
          {{ row.no }}
        </Button>
        <span v-else>{{ row.no }}</span>
      </template>
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: $t('ui.actionTitle.create', ['每日签证']),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:change-order:create'],
              onClick: handleCreate,
            },
          ]"
        />
      </template>
      <template #workContent="{ row }">
        <span class="line-clamp-2" :title="row.workContent || row.title || '-'">
          {{ row.workContent || row.title || '-' }}
        </span>
      </template>
      <template #images="{ row }">
        <div
          v-if="row.imageUrls && row.imageUrls.length > 0"
          class="flex items-center gap-1"
        >
          <Image.PreviewGroup>
            <Image
              v-for="(url, idx) in row.imageUrls.slice(0, 3)"
              :key="idx"
              :height="28"
              :src="url"
              :width="28"
              class="rounded object-cover"
            />
          </Image.PreviewGroup>
          <span
            v-if="row.imageUrls.length > 3"
            class="text-xs text-muted-foreground"
          >
            +{{ row.imageUrls.length - 3 }}
          </span>
        </div>
        <span v-else class="text-xs text-muted-foreground">-</span>
      </template>
      <template #totalAmount="{ row }">
        <span
          v-if="Number(row.totalAmount ?? 0) === 0"
          class="text-xs text-muted-foreground"
        >
          待月度审定定价
        </span>
        <span v-else :class="getAmountClass(row.totalAmount)">
          {{ formatSignedMoney(row.totalAmount) }}
        </span>
      </template>
      <template #status="{ row }">
        <Tag :color="getChangeStatusTag(row.status).color">
          {{ getChangeStatusTag(row.status).label }}
        </Tag>
      </template>
      <template #measurement="{ row }">
        <Tag :color="getMeasurementTag(row).color">
          {{ getMeasurementTag(row).label }}
        </Tag>
      </template>
      <template #actions="{ row }">
        <TableAction
          :actions="[
            {
              label: $t('common.edit'),
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:change-order:update'],
              ifShow: () => row.status === 0,
              onClick: handleEdit.bind(null, row),
            },
            {
              label: '确认',
              type: 'link',
              icon: ACTION_ICON.AUDIT,
              auth: ['erp:change-order:confirm'],
              ifShow: () => row.status === 0,
              popConfirm: {
                title: `确认 ${row.no ?? ''} 后进入待月度计量池，继续吗？`,
                confirm: handleConfirm.bind(null, row),
              },
            },
            {
              label: '退回',
              type: 'link',
              danger: true,
              icon: ACTION_ICON.REFRESH,
              auth: ['erp:change-order:confirm'],
              ifShow: () => isConfirmedUnmeasured(row),
              popConfirm: {
                title: `确认退回 ${row.no ?? ''} 到草稿继续修改吗？`,
                confirm: handleUnconfirm.bind(null, row),
              },
            },
          ]"
          :drop-down-actions="[
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:change-order:delete'],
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
