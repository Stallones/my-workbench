<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionMachineApi } from '#/api/erp/construction/machine';

import { computed, nextTick, ref } from 'vue';

import { Page, useVbenModal } from '@vben/common-ui';

import { DatePicker, Descriptions, message, Select, Tag } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deleteMachine,
  getMachineCostSummary,
  getMachinePage,
  updateMachineStatus,
} from '#/api/erp/construction/machine';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { $t } from '#/locales';
import { formatMoney } from '#/views/erp/construction/finance/constants';

import {
  getErrorMessage,
  getMachineStatusTag,
  getOwnershipShortLabel,
  useCostSummaryColumns,
  useGridColumns,
  useGridFormSchema,
} from './data';
import Form from './modules/form.vue';

/** 机械目录 */
defineOptions({ name: 'ErpConstructionMachineCatalog' });

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: Form,
  destroyOnClose: true,
});

// ==================== 单机成本统计 ====================

const costMachine = ref<ErpConstructionMachineApi.Machine>();
const costProjectId = ref<number>();
const costPeriodYm = ref<string>();
const costRows = ref<ErpConstructionMachineApi.MachineCostSummary[]>([]);
const projectOptions = ref<Array<{ label: string; value: number }>>([]);
const costTotal = computed(() =>
  costRows.value.reduce((sum, row) => sum + Number(row.totalAmount ?? 0), 0),
);
let costRequestSeq = 0;

const [CostGrid, costGridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: useCostSummaryColumns(),
    data: [],
    minHeight: 260,
    border: true,
    rowConfig: {
      isHover: true,
    },
    rowClassName: ({ row }) => {
      if (row.publicExpense) {
        return 'machine-cost-public-row';
      }
      if (costMachine.value?.id && row.machineId === costMachine.value.id) {
        return 'machine-cost-current-row';
      }
      return '';
    },
    pagerConfig: {
      enabled: false,
    },
    toolbarConfig: {
      enabled: false,
    },
  } as VxeTableGridOptions<ErpConstructionMachineApi.MachineCostSummary>,
});

const [CostModal, costModalApi] = useVbenModal({
  class: 'w-4/5',
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      costMachine.value = undefined;
      costProjectId.value = undefined;
      costPeriodYm.value = undefined;
      costRows.value = [];
      return;
    }
    costMachine.value =
      (costModalApi.getData() as ErpConstructionMachineApi.Machine) ??
      undefined;
    costProjectId.value = undefined;
    costPeriodYm.value = undefined;
    costModalApi.lock();
    try {
      if (projectOptions.value.length === 0) {
        const projects = await getProjectSimpleList();
        projectOptions.value = projects
          .filter(
            (project): project is typeof project & { id: number } =>
              project.id !== undefined,
          )
          .map((project) => ({ label: project.name, value: project.id }));
        const defaultProject = projects.find(
          (project) => project.defaultStatus,
        );
        if (defaultProject?.id) {
          costProjectId.value = defaultProject.id;
        }
      } else {
        const projects = await getProjectSimpleList();
        const defaultProject = projects.find(
          (project) => project.defaultStatus,
        );
        if (defaultProject?.id) {
          costProjectId.value = defaultProject.id;
        }
      }
      await loadCostSummary();
    } catch (error: unknown) {
      message.error(getErrorMessage(error, '加载项目列表失败'));
    } finally {
      costModalApi.unlock();
    }
  },
});

async function syncCostGrid() {
  await nextTick();
  await costGridApi.grid?.reloadData(costRows.value);
}

async function loadCostSummary() {
  const requestSeq = ++costRequestSeq;
  costGridApi.setLoading(true);
  try {
    const rows = await getMachineCostSummary({
      projectId: costProjectId.value,
      periodYm: costPeriodYm.value,
    });
    if (requestSeq !== costRequestSeq) {
      return;
    }
    costRows.value = rows;
    await syncCostGrid();
  } catch (error: unknown) {
    if (requestSeq === costRequestSeq) {
      costRows.value = [];
      await syncCostGrid();
      message.error(getErrorMessage(error, '加载成本统计失败'));
    }
  } finally {
    if (requestSeq === costRequestSeq) {
      costGridApi.setLoading(false);
    }
  }
}

function handleCostSummary(row: ErpConstructionMachineApi.Machine) {
  costModalApi.setData(row).open();
}

// ==================== 机械目录 ====================

/** 刷新表格 */
function handleRefresh() {
  gridApi.query();
}

/** 新增机械 */
function handleCreate() {
  formModalApi.setData(null).open();
}

/** 编辑机械 */
function handleEdit(row: ErpConstructionMachineApi.Machine) {
  formModalApi.setData(row).open();
}

/** 启用 / 停用 */
async function handleToggleStatus(row: ErpConstructionMachineApi.Machine) {
  if (!row.id) {
    return;
  }
  const nextStatus = row.status === 0 ? 1 : 0;
  const actionLabel = nextStatus === 0 ? '启用' : '停用';
  const hideLoading = message.loading({
    content: `${actionLabel}中...`,
    duration: 0,
  });
  try {
    await updateMachineStatus(row.id, nextStatus);
    message.success(`${actionLabel}成功`);
    handleRefresh();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, `${actionLabel}失败`));
  } finally {
    hideLoading();
  }
}

/** 删除机械 */
async function handleDelete(row: ErpConstructionMachineApi.Machine) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.name]),
    duration: 0,
  });
  try {
    await deleteMachine(row.id);
    message.success($t('ui.actionMessage.deleteSuccess', [row.name]));
    handleRefresh();
  } catch (error: unknown) {
    message.error(
      getErrorMessage(error, '删除失败，请确认机械未被台班或报销引用'),
    );
  } finally {
    hideLoading();
  }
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
          return await getMachinePage({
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
  } as VxeTableGridOptions<ErpConstructionMachineApi.Machine>,
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <CostModal :title="`单机成本统计 - ${costMachine?.name ?? ''}`">
      <div class="mx-3 flex flex-col gap-3">
        <div class="flex flex-wrap items-center gap-3">
          <Select
            v-model:value="costProjectId"
            :options="projectOptions"
            allow-clear
            show-search
            option-filter-prop="label"
            class="w-60"
            placeholder="全部项目"
            @change="loadCostSummary"
          />
          <DatePicker
            v-model:value="costPeriodYm"
            picker="month"
            value-format="YYYY-MM"
            format="YYYY-MM"
            allow-clear
            class="w-40"
            placeholder="全部账期"
            @change="loadCostSummary"
          />
          <span class="text-xs text-muted-foreground">
            公共行为未指定机械的调整/油修/其他成本：Σ单机 + 公共 =
            项目机械总成本
          </span>
        </div>
        <CostGrid>
          <template #machine="{ row }">
            <span
              v-if="row.publicExpense"
              class="font-semibold text-orange-600"
            >
              <Tag color="orange">公共</Tag>未指定机械公共成本
            </span>
            <span v-else> {{ row.machineNo }} {{ row.machineName }} </span>
          </template>
        </CostGrid>
        <Descriptions :column="3" bordered size="small">
          <Descriptions.Item label="机械行数">
            {{ costRows.length }}
          </Descriptions.Item>
          <Descriptions.Item label="台账合计">
            {{ formatMoney(costTotal) }}
          </Descriptions.Item>
          <Descriptions.Item label="当前机械">
            {{ costMachine?.name || '-' }}
          </Descriptions.Item>
        </Descriptions>
        <div class="text-xs text-muted-foreground">
          橙色行为「未指定机械公共成本」兜底行，蓝色行为当前点击的机械。
        </div>
      </div>
    </CostModal>
    <Grid table-title="机械目录">
      <template #toolbar-tools>
        <TableAction
          :actions="[
            {
              label: $t('ui.actionTitle.create', ['机械']),
              type: 'primary',
              icon: ACTION_ICON.ADD,
              auth: ['erp:machine:create'],
              onClick: handleCreate,
            },
          ]"
        />
      </template>
      <template #ownershipType="{ row }">
        <Tag :color="row.ownershipType === 'LEASED' ? 'blue' : 'default'">
          {{ getOwnershipShortLabel(row.ownershipType) }}
        </Tag>
      </template>
      <template #fuelIncluded="{ row }">
        <Tag :color="row.fuelIncluded ? 'orange' : 'default'">
          {{ row.fuelIncluded ? '含油' : '不含油' }}
        </Tag>
      </template>
      <template #repairIncluded="{ row }">
        <Tag :color="row.repairIncluded ? 'cyan' : 'default'">
          {{ row.repairIncluded ? '含修' : '不含修' }}
        </Tag>
      </template>
      <template #status="{ row }">
        <Tag :color="getMachineStatusTag(row.status).color">
          {{ getMachineStatusTag(row.status).label }}
        </Tag>
      </template>
      <template #actions="{ row }">
        <TableAction
          :actions="[
            {
              label: $t('common.edit'),
              type: 'link',
              icon: ACTION_ICON.EDIT,
              auth: ['erp:machine:update'],
              onClick: handleEdit.bind(null, row),
            },
            {
              label: row.status === 0 ? '停用' : '启用',
              type: 'link',
              auth: ['erp:machine:update'],
              ifShow: () => row.status === 0 || row.status === 1,
              popConfirm: {
                title:
                  row.status === 0
                    ? `停用后该机械不可再新增台班，确认停用 ${row.name} 吗？`
                    : `确认启用 ${row.name} 吗？`,
                confirm: handleToggleStatus.bind(null, row),
              },
            },
            {
              label: '成本统计',
              type: 'link',
              auth: ['erp:machine:query'],
              onClick: handleCostSummary.bind(null, row),
            },
            {
              label: $t('common.delete'),
              type: 'link',
              danger: true,
              icon: ACTION_ICON.DELETE,
              auth: ['erp:machine:delete'],
              popConfirm: {
                title: $t('ui.actionMessage.deleteConfirm', [row.name]),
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
:deep(.machine-cost-public-row) {
  font-weight: 600;
  background-color: hsl(38 92% 50% / 12%) !important;
}

:deep(.machine-cost-current-row) {
  background-color: hsl(var(--primary) / 10%) !important;
}
</style>
