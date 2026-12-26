<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { nextTick, watch } from 'vue';

import { useAccess } from '@vben/access';
import { useVbenModal } from '@vben/common-ui';

import { Button, message } from 'ant-design-vue';

import {
  ACTION_ICON,
  createNumericColumnOptions,
  TableAction,
  useVbenVxeGrid,
} from '#/adapter/vxe-table';
import {
  deleteContract,
  getContractListByProjectId,
} from '#/api/erp/construction/project';
import { $t } from '#/locales';

import {
  ERP_PROJECT_DICT,
  formatPercent,
  toDateString,
} from '../constants';
import ContractDetail from './contract-detail.vue';
import ContractForm from './contract-form.vue';
import ContractPreview from './contract-preview.vue';

const props = defineProps<{ projectId?: number }>();

const { hasAccessByCodes } = useAccess();

const [ContractFormModal, contractFormModalApi] = useVbenModal({
  connectedComponent: ContractForm,
  destroyOnClose: true,
});

const [ContractDetailModal, contractDetailModalApi] = useVbenModal({
  connectedComponent: ContractDetail,
  destroyOnClose: true,
});

const [ContractPreviewModal, contractPreviewModalApi] = useVbenModal({
  connectedComponent: ContractPreview,
  destroyOnClose: true,
});

/** 业主/补充合同：甲方即本项目主体 */
function isOwnerPartyContract(contract: Record<string, any>) {
  return (
    contract.contractType === 'OWNER' || contract.contractType === 'SUPPLEMENT'
  );
}

/** 对方类型展示：业主/补充 → 甲方，采购/租赁 → 供应商，其余 → - */
function getPartyTypeName(contract: Record<string, any>) {
  if (isOwnerPartyContract(contract)) {
    return '甲方';
  }
  if (
    contract.contractType === 'SUPPLIER' ||
    contract.contractType === 'LEASE'
  ) {
    return '供应商';
  }
  return '-';
}

/** 合同对方展示：业主/补充显示甲方（本项目），采购/租赁显示供应商名称，其余不显示 */
function getPartyName(contract: Record<string, any>) {
  if (isOwnerPartyContract(contract)) {
    return '甲方（本项目）';
  }
  if (
    contract.contractType === 'SUPPLIER' ||
    contract.contractType === 'LEASE'
  ) {
    return contract.partyName || '-';
  }
  return '-';
}

const gridColumns: VxeTableGridOptions<ErpConstructionProjectApi.Contract>['columns'] =
  [
    {
      field: 'no',
      title: '合同编号',
      width: 130,
      slots: { default: 'no' },
    },
    {
      field: 'name',
      title: '合同名称',
      minWidth: 170,
    },
    {
      field: 'contractType',
      title: '合同类型',
      width: 85,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_PROJECT_DICT.CONTRACT_TYPE },
      },
    },
    {
      field: 'partyType',
      title: '对方类型',
      width: 80,
      formatter: ({ row }) => getPartyTypeName(row),
    },
    {
      field: 'partyName',
      title: '合同对方',
      minWidth: 105,
      formatter: ({ row }) => getPartyName(row),
    },
    {
      field: 'contractAmount',
      title: '合同金额（元）',
      width: 125,
      ...createNumericColumnOptions(),
      formatter: 'formatAmount2',
    },
    {
      field: 'retentionRate',
      title: '质保金比例',
      width: 90,
      align: 'right',
      headerAlign: 'right',
      className: 'tabular-nums',
      formatter: ({ cellValue }) => formatPercent(cellValue),
    },
    {
      field: 'startDate',
      title: '开始日期',
      width: 100,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    {
      field: 'endDate',
      title: '结束日期',
      width: 100,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
    },
    {
      field: 'status',
      title: '状态',
      width: 80,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_PROJECT_DICT.CONTRACT_STATUS },
      },
    },
    {
      title: '操作',
      width: 210,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: gridColumns,
    height: 'auto',
    pagerConfig: {
      enabled: false,
    },
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    toolbarConfig: {
      refresh: true,
      custom: true,
      zoom: false,
      search: false,
    },
  } as VxeTableGridOptions<ErpConstructionProjectApi.Contract>,
});

/** 刷新表格 */
async function handleRefresh() {
  if (!props.projectId) {
    await gridApi.grid.loadData([]);
    return;
  }
  await gridApi.grid.loadData(
    await getContractListByProjectId(props.projectId),
  );
}

function handleCreate() {
  contractFormModalApi.setData({ projectId: props.projectId }).open();
}

function handleDetail(row: ErpConstructionProjectApi.Contract) {
  if (!row.id) {
    return;
  }
  contractDetailModalApi.setData(row).open();
}

function handlePreview(row: ErpConstructionProjectApi.Contract) {
  if (!row.id) {
    return;
  }
  contractPreviewModalApi.setData(row).open();
}

function handleEdit(row: ErpConstructionProjectApi.Contract) {
  contractFormModalApi
    .setData({ projectId: props.projectId, contract: row })
    .open();
}

async function handleDelete(row: ErpConstructionProjectApi.Contract) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.name]),
    duration: 0,
  });
  try {
    await deleteContract(row.id);
    message.success($t('ui.actionMessage.deleteSuccess', [row.name]));
    await handleRefresh();
  } finally {
    hideLoading();
  }
}

/** 监听主表的关联字段变化，加载对应子表数据 */
watch(
  () => props.projectId,
  async (val) => {
    await nextTick();
    if (!val) {
      await gridApi.grid.loadData([]);
      return;
    }
    await handleRefresh();
  },
  { immediate: true },
);
</script>

<template>
  <div class="flex h-full min-h-0 flex-col">
    <ContractFormModal @success="handleRefresh" />
    <ContractDetailModal />
    <ContractPreviewModal />
    <div class="min-h-0 flex-1">
      <Grid table-title="合同">
        <template #no="{ row }">
          <Button
            v-if="hasAccessByCodes(['erp:contract:query'])"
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
                label: '新增合同',
                type: 'primary',
                icon: ACTION_ICON.ADD,
                auth: ['erp:contract:create'],
                onClick: handleCreate,
              },
            ]"
          />
        </template>
        <template #empty>
          <div class="py-10 text-center text-muted-foreground">
            {{ projectId ? '暂无合同' : '请先选择项目' }}
          </div>
        </template>
        <template #actions="{ row }">
          <TableAction
            :actions="[
              {
                label: '合同预览',
                type: 'link',
                auth: ['erp:contract:query'],
                onClick: handlePreview.bind(null, row),
              },
              {
                label: '修改',
                type: 'link',
                icon: ACTION_ICON.EDIT,
                auth: ['erp:contract:update'],
                onClick: handleEdit.bind(null, row),
              },
              {
                label: $t('common.delete'),
                type: 'link',
                danger: true,
                icon: ACTION_ICON.DELETE,
                auth: ['erp:contract:delete'],
                popConfirm: {
                  title: $t('ui.actionMessage.deleteConfirm', [row.name]),
                  confirm: handleDelete.bind(null, row),
                },
              },
            ]"
          />
        </template>
      </Grid>
    </div>
  </div>
</template>
