<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed, nextTick, ref } from 'vue';

import { useAccess } from '@vben/access';
import { useVbenModal } from '@vben/common-ui';

import {
  Button,
  DatePicker,
  Descriptions,
  Input,
  InputNumber,
  message,
  Select,
} from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  addReconciliationAdjustmentItem,
  generateReconciliation,
  getReconciliation,
  updateReconciliationItems,
} from '#/api/erp/construction/owner-finance';
import { DictTag } from '#/components/dict-tag';

import {
  ERP_OWNER_DICT,
  formatMoney,
  getOptionLabel,
  RECONCILIATION_DIRECTION_OPTIONS,
  RECONCILIATION_STATUS,
  toDateString,
} from '../../owner-constants';

const emit = defineEmits(['success']);
const reconciliation = ref<ErpConstructionOwnerFinanceApi.Reconciliation>();
const rows = ref<ErpConstructionOwnerFinanceApi.ReconciliationItem[]>([]);
const saving = ref(false);

const adjustment = ref({
  direction: 1,
  ourAmount: 0,
  theirAmount: 0,
  bizDate: dayjs().format('YYYY-MM-DD'),
  description: '',
});

const isDraft = computed(
  () => reconciliation.value?.status === RECONCILIATION_STATUS.DRAFT,
);

const { hasAccessByCodes } = useAccess();

const canEdit = computed(
  () => isDraft.value && hasAccessByCodes(['erp:reconciliation:update']),
);

const adjustmentDirections = RECONCILIATION_DIRECTION_OPTIONS.filter(
  (option) => option.value !== 0,
);

const columns: VxeTableGridOptions<ErpConstructionOwnerFinanceApi.ReconciliationItem>['columns'] =
  [
    {
      field: 'bizType',
      title: '业务类型',
      minWidth: 110,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_OWNER_DICT.RECONCILIATION_BIZ_TYPE },
      },
    },
    { field: 'bizNo', title: '单号', minWidth: 150 },
    {
      field: 'bizDate',
      title: '日期',
      minWidth: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '',
    },
    {
      field: 'direction',
      title: '方向',
      minWidth: 100,
      formatter: ({ cellValue }) =>
        getOptionLabel(RECONCILIATION_DIRECTION_OPTIONS, cellValue),
    },
    {
      field: 'ourAmount',
      title: '我方金额',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'theirAmount',
      title: '甲方金额',
      minWidth: 150,
      align: 'right',
      slots: { default: 'theirAmount' },
    },
    {
      field: 'differenceAmount',
      title: '差异',
      minWidth: 120,
      align: 'right',
      slots: { default: 'difference' },
    },
    {
      field: 'description',
      title: '说明',
      minWidth: 180,
      slots: { default: 'description' },
    },
  ];

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns,
    data: [],
    minHeight: 240,
    border: true,
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    pagerConfig: {
      enabled: false,
    },
    toolbarConfig: {
      enabled: false,
    },
  } as VxeTableGridOptions<ErpConstructionOwnerFinanceApi.ReconciliationItem>,
});

async function syncGrid() {
  await nextTick();
  if (gridApi.grid) {
    await gridApi.grid.reloadData(rows.value);
  }
}

function formatRowDifference(
  row: ErpConstructionOwnerFinanceApi.ReconciliationItem,
) {
  return formatMoney(Number(row.ourAmount ?? 0) - Number(row.theirAmount ?? 0));
}

async function reload() {
  if (!reconciliation.value?.id) {
    return;
  }
  reconciliation.value = await getReconciliation(reconciliation.value.id);
  rows.value = reconciliation.value.items ?? [];
  await syncGrid();
}

/** 生成/重算明细 */
async function handleGenerate() {
  if (!reconciliation.value?.id) {
    return;
  }
  modalApi.lock();
  try {
    await generateReconciliation(reconciliation.value.id);
    await reload();
    emit('success');
    message.success('明细已生成/重算');
  } finally {
    modalApi.unlock();
  }
}

/** 保存明细甲方金额/说明 */
async function handleSaveItems() {
  if (!reconciliation.value?.id) {
    return;
  }
  const items = rows.value
    .filter((row) => row.id !== undefined)
    .map((row) => ({
      id: row.id as number,
      theirAmount: Number(row.theirAmount ?? 0),
      description: row.description,
    }));
  if (items.length === 0) {
    message.warning('暂无可保存的明细，请先生成明细');
    return;
  }
  saving.value = true;
  modalApi.lock();
  try {
    await updateReconciliationItems({
      reconciliationId: reconciliation.value.id,
      items,
    });
    await reload();
    emit('success');
    message.success('明细已保存');
  } finally {
    saving.value = false;
    modalApi.unlock();
  }
}

/** 新增调整行 */
async function handleAddAdjustment() {
  if (!reconciliation.value?.id) {
    return;
  }
  if (!adjustment.value.description) {
    message.warning('请填写调整行说明');
    return;
  }
  const ourAmount = Number(adjustment.value.ourAmount ?? 0);
  const theirAmount = Number(adjustment.value.theirAmount ?? 0);
  if (!Number.isFinite(ourAmount) || !Number.isFinite(theirAmount)) {
    message.warning('调整金额必须为数字');
    return;
  }
  if (ourAmount === 0 && theirAmount === 0) {
    message.warning('调整金额不能全为 0');
    return;
  }
  modalApi.lock();
  try {
    await addReconciliationAdjustmentItem({
      reconciliationId: reconciliation.value.id,
      direction: Number(adjustment.value.direction ?? 1),
      ourAmount,
      theirAmount,
      bizDate: adjustment.value.bizDate,
      description: adjustment.value.description,
    });
    await reload();
    adjustment.value = {
      direction: 1,
      ourAmount: 0,
      theirAmount: 0,
      bizDate: dayjs().format('YYYY-MM-DD'),
      description: '',
    };
    emit('success');
    message.success('调整行已新增');
  } finally {
    modalApi.unlock();
  }
}

const [Modal, modalApi] = useVbenModal({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      reconciliation.value = undefined;
      rows.value = [];
      return;
    }
    const data =
      modalApi.getData() as ErpConstructionOwnerFinanceApi.Reconciliation;
    if (!data?.id) {
      return;
    }
    modalApi.lock();
    try {
      reconciliation.value = await getReconciliation(data.id);
      rows.value = reconciliation.value.items ?? [];
      await syncGrid();
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal
    :title="reconciliation ? `对账单详情 - ${reconciliation.no}` : '对账单详情'"
    class="w-4/5"
    :show-cancel-button="false"
    :show-confirm-button="false"
  >
    <template v-if="reconciliation">
      <Descriptions :column="4" bordered size="small" class="mb-4">
        <Descriptions.Item label="对账号">
          {{ reconciliation.no }}
        </Descriptions.Item>
        <Descriptions.Item label="项目">
          {{ reconciliation.projectName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="合同">
          {{ reconciliation.contractName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="客户">
          {{ reconciliation.customerName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="期间">
          {{ toDateString(reconciliation.periodStart) || '-' }} ~
          {{ toDateString(reconciliation.periodEnd) || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="状态">
          <DictTag
            :type="ERP_OWNER_DICT.RECONCILIATION_STATUS"
            :value="reconciliation.status"
          />
        </Descriptions.Item>
        <Descriptions.Item label="期初余额">
          {{ formatMoney(reconciliation.openingBalance) }}
        </Descriptions.Item>
        <Descriptions.Item label="期末余额">
          {{ formatMoney(reconciliation.closingBalance) }}
        </Descriptions.Item>
        <Descriptions.Item label="本期我方">
          {{ formatMoney(reconciliation.ourAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="本期甲方">
          {{ formatMoney(reconciliation.theirAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="差异">
          {{ formatMoney(reconciliation.differenceAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="备注">
          {{ reconciliation.remark || '-' }}
        </Descriptions.Item>
      </Descriptions>

      <div v-if="canEdit" class="mb-2 flex justify-end gap-2">
        <Button @click="handleGenerate">生成/重算明细</Button>
        <Button type="primary" :loading="saving" @click="handleSaveItems">
          保存明细
        </Button>
      </div>

      <Grid table-title="对账明细">
        <template #theirAmount="{ row }">
          <InputNumber
            v-if="canEdit"
            v-model:value="row.theirAmount"
            :min="0"
            :precision="2"
            :step="0.01"
            class="w-full"
            placeholder="甲方金额"
          />
          <span v-else>{{ formatMoney(row.theirAmount) }}</span>
        </template>
        <template #difference="{ row }">
          <span
            :class="
              Number(formatRowDifference(row)) === 0 ? '' : 'text-red-500'
            "
          >
            {{ formatRowDifference(row) }}
          </span>
        </template>
        <template #description="{ row }">
          <Input
            v-if="canEdit"
            v-model:value="row.description"
            class="w-full"
            placeholder="说明"
          />
          <span v-else>{{ row.description || '-' }}</span>
        </template>
      </Grid>

      <div v-if="canEdit" class="mt-4 rounded border p-3">
        <div class="mb-2 font-medium">新增调整行</div>
        <div class="flex flex-wrap items-end gap-2">
          <div class="w-32">
            <div class="mb-1 text-xs text-gray-500">方向</div>
            <Select
              v-model:value="adjustment.direction"
              :options="adjustmentDirections"
              class="w-full"
            />
          </div>
          <div class="w-40">
            <div class="mb-1 text-xs text-gray-500">我方金额</div>
            <InputNumber
              v-model:value="adjustment.ourAmount"
              :min="0"
              :precision="2"
              :step="0.01"
              class="w-full"
              placeholder="方向决定增减"
            />
          </div>
          <div class="w-40">
            <div class="mb-1 text-xs text-gray-500">甲方金额</div>
            <InputNumber
              v-model:value="adjustment.theirAmount"
              :min="0"
              :precision="2"
              :step="0.01"
              class="w-full"
              placeholder="方向决定增减"
            />
          </div>
          <div class="w-40">
            <div class="mb-1 text-xs text-gray-500">业务日期</div>
            <DatePicker
              v-model:value="adjustment.bizDate"
              format="YYYY-MM-DD"
              value-format="YYYY-MM-DD"
              class="w-full"
            />
          </div>
          <div class="min-w-60 flex-1">
            <div class="mb-1 text-xs text-gray-500">说明</div>
            <Input
              v-model:value="adjustment.description"
              class="w-full"
              placeholder="调整原因/说明"
            />
          </div>
          <Button type="primary" @click="handleAddAdjustment">
            添加调整行
          </Button>
        </div>
      </div>
    </template>
  </Modal>
</template>
