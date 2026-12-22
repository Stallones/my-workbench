<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionEngineeringApi } from '#/api/erp/construction/engineering';

import { ref } from 'vue';
import { useRouter } from 'vue-router';

import { Page, useVbenDrawer } from '@vben/common-ui';

import { Button, message, Segmented, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  confirmEngDailyMeasure,
  deleteEngDailyMeasure,
  getEngDailyMeasurePage,
  unconfirmEngDailyMeasure,
} from '#/api/erp/construction/engineering';
import { $t } from '#/locales';
import { createDetailCellClickHandler } from '#/views/erp/construction/shared/detail-link';

import {
  getDailyMeasureMeasurementTag,
  getDailyMeasureStatusTag,
  getErrorMessage,
  useGridColumns,
  useGridFormSchema,
} from './data';
import Form from './modules/form.vue';

const [FormDrawer, formDrawerApi] = useVbenDrawer({
  connectedComponent: Form,
  destroyOnClose: true,
});

type DailyMeasureStage = 'ALL' | 'DRAFT' | 'MEASURED' | 'WAIT_MEASURE';

const STAGE_OPTIONS = [
  { label: '待确认', value: 'DRAFT' },
  { label: '待月度计量', value: 'WAIT_MEASURE' },
  { label: '已入计量', value: 'MEASURED' },
  { label: '全部', value: 'ALL' },
];

const router = useRouter();
const activeStage = ref<DailyMeasureStage>('DRAFT');

function buildStageParams(): Partial<ErpConstructionEngineeringApi.DailyMeasurePageParam> {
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
    typeof value === 'string' ? (value as DailyMeasureStage) : 'DRAFT';
  void gridApi.reload();
}

function goMeasurement() {
  void router.push('/erp/engineering/measurement');
}

function handleRefresh() {
  void gridApi.query();
}

function handleCreate() {
  formDrawerApi.setData({ mode: 'create' }).open();
}

function handleDetail(row: ErpConstructionEngineeringApi.DailyMeasure) {
  formDrawerApi.setData({ mode: 'detail', record: row }).open();
}

function handleEdit(row: ErpConstructionEngineeringApi.DailyMeasure) {
  formDrawerApi.setData({ mode: 'edit', record: row }).open();
}

async function handleConfirm(row: ErpConstructionEngineeringApi.DailyMeasure) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: '确认并扣减甲供库存中...',
    duration: 0,
  });
  try {
    await confirmEngDailyMeasure(row.id);
    message.success('已确认，装新项已实时扣减甲供库存');
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '确认每日计量单失败'));
  } finally {
    hideLoading();
  }
}

async function handleUnconfirm(
  row: ErpConstructionEngineeringApi.DailyMeasure,
) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: '退回草稿并回库中...',
    duration: 0,
  });
  try {
    await unconfirmEngDailyMeasure(row.id);
    message.success('已退回草稿，装新耗料已红冲回甲供库存');
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '退回每日计量单失败'));
  } finally {
    hideLoading();
  }
}

async function handleDelete(row: ErpConstructionEngineeringApi.DailyMeasure) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.no ?? '']),
    duration: 0,
  });
  try {
    await deleteEngDailyMeasure(row.id);
    message.success($t('ui.actionMessage.deleteSuccess', [row.no ?? '']));
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '删除每日计量单草稿失败'));
  } finally {
    hideLoading();
  }
}

function isConfirmedUnmeasured(
  row: ErpConstructionEngineeringApi.DailyMeasure,
) {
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
          return await getEngDailyMeasurePage({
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
  } as VxeTableGridOptions<ErpConstructionEngineeringApi.DailyMeasure>,
  gridEvents: {
    cellClick: createDetailCellClickHandler(handleDetail),
  },
});
</script>

<template>
  <Page auto-content-height>
    <FormDrawer @success="handleRefresh" />
    <Grid table-title="每日计量">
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
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: $t('ui.actionTitle.create', ['每日计量']),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:daily-measure:create'],
              onClick: handleCreate,
            },
          ]"
        />
      </template>
      <template #no="{ row }">
        <Button
          class="!px-0"
          size="small"
          type="link"
          @click.stop="handleDetail(row)"
        >
          {{ row.no }}
        </Button>
      </template>
      <template #status="{ row }">
        <Tag :color="getDailyMeasureStatusTag(row.status).color">
          {{ getDailyMeasureStatusTag(row.status).label }}
        </Tag>
      </template>
      <template #measurement="{ row }">
        <Tag :color="getDailyMeasureMeasurementTag(row).color">
          {{ getDailyMeasureMeasurementTag(row).label }}
        </Tag>
      </template>
      <template #actions="{ row }">
        <TableAction
          :actions="[
            {
              label: $t('common.edit'),
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:daily-measure:update'],
              ifShow: () => row.status === 0,
              onClick: handleEdit.bind(null, row),
            },
            {
              label: '确认',
              type: 'link',
              icon: ACTION_ICON.AUDIT,
              auth: ['erp:daily-measure:confirm'],
              ifShow: () => row.status === 0,
              popConfirm: {
                title: `确认 ${row.no ?? ''} 后将实时扣减甲供库存并进入待月度计量池，继续吗？`,
                confirm: handleConfirm.bind(null, row),
              },
            },
            {
              label: '退回',
              type: 'link',
              danger: true,
              icon: ACTION_ICON.REFRESH,
              auth: ['erp:daily-measure:confirm'],
              ifShow: () => isConfirmedUnmeasured(row),
              popConfirm: {
                title: `确认退回 ${row.no ?? ''} 到草稿吗？装新耗料将红冲回甲供库存。`,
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
              auth: ['erp:daily-measure:delete'],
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
