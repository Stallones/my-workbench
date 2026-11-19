<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { computed, nextTick, ref } from 'vue';

import { useAccess } from '@vben/access';
import { useVbenModal } from '@vben/common-ui';

import {
  Descriptions,
  Input,
  InputNumber,
  message,
  Switch,
} from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getPayroll, updatePayroll } from '#/api/erp/construction/labor';
import { DictTag } from '#/components/dict-tag';
import { $t } from '#/locales';

import {
  ERP_LABOR_DICT,
  formatMoney,
  getOptionLabel,
  PAYROLL_SCOPE_TYPE_OPTIONS,
} from '../../constants';
import { usePayrollItemColumns } from '../data';

const emit = defineEmits(['success']);

const payroll = ref<ErpConstructionLaborApi.Payroll>();
const rows = ref<ErpConstructionLaborApi.PayrollItem[]>([]);
const taxEnabled = ref(false);
const headerRemark = ref('');

const isDraft = computed(() => payroll.value?.status === 0);
const { hasAccessByCodes } = useAccess();
/** 草稿且具备工资更新权限时才允许编辑、保存 */
const canUpdate = computed(
  () => isDraft.value && hasAccessByCodes(['erp:payroll:update']),
);

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: usePayrollItemColumns(),
    data: rows.value,
    minHeight: 260,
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
  } as VxeTableGridOptions<ErpConstructionLaborApi.PayrollItem>,
});

/** 同步明细到表格 */
async function syncGrid() {
  await nextTick();
  if (gridApi.grid) {
    await gridApi.grid.reloadData(rows.value);
  }
}

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    if (!payroll.value?.id || !canUpdate.value) {
      await modalApi.close();
      return;
    }
    modalApi.lock();
    try {
      await updatePayroll({
        id: payroll.value.id,
        taxEnabled: taxEnabled.value,
        remark: headerRemark.value,
        items: rows.value.map((item) => ({
          id: item.id,
          loanOffsetAmount: item.loanOffsetAmount ?? 0,
          deductionAmount: item.deductionAmount ?? 0,
          taxAmount: item.taxAmount ?? 0,
          remark: item.remark,
        })),
      });
      await modalApi.close();
      emit('success');
      message.success($t('ui.actionMessage.operationSuccess'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      payroll.value = undefined;
      rows.value = [];
      taxEnabled.value = false;
      headerRemark.value = '';
      return;
    }
    const data = modalApi.getData() as ErpConstructionLaborApi.Payroll;
    if (!data || !data.id) {
      return;
    }
    modalApi.lock();
    try {
      payroll.value = await getPayroll(data.id);
      rows.value = payroll.value.items ?? [];
      taxEnabled.value = Boolean(payroll.value.taxEnabled);
      headerRemark.value = payroll.value.remark ?? '';
      await syncGrid();
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal
    :title="payroll ? `工资单详情 - ${payroll.no}` : '工资单详情'"
    class="w-3/4"
    confirm-text="保存"
    :show-confirm-button="canUpdate"
  >
    <Descriptions v-if="payroll" :column="3" bordered size="small" class="mb-4">
      <Descriptions.Item label="工资单号">
        {{ payroll.no }}
      </Descriptions.Item>
      <Descriptions.Item label="工资月份">
        {{ payroll.periodYm }}
      </Descriptions.Item>
      <Descriptions.Item label="状态">
        <DictTag
          :type="ERP_LABOR_DICT.PAYROLL_STATUS"
          :value="payroll.status"
        />
      </Descriptions.Item>
      <Descriptions.Item label="范围类型">
        {{ getOptionLabel(PAYROLL_SCOPE_TYPE_OPTIONS, payroll.scopeType) }}
      </Descriptions.Item>
      <Descriptions.Item label="范围对象">
        {{ payroll.scopeName || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="是否扣税">
        <Switch v-if="canUpdate" v-model:checked="taxEnabled" />
        <span v-else>{{ taxEnabled ? '是' : '否' }}</span>
      </Descriptions.Item>
      <Descriptions.Item label="应发合计">
        {{ formatMoney(payroll.totalGrossAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="税额合计">
        {{ formatMoney(payroll.totalTaxAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="实发合计">
        {{ formatMoney(payroll.totalNetAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="备注" :span="3">
        <Input
          v-if="canUpdate"
          v-model:value="headerRemark"
          placeholder="请输入备注"
        />
        <span v-else>{{ payroll.remark || '-' }}</span>
      </Descriptions.Item>
    </Descriptions>

    <Grid table-title="工资明细">
      <template #loanOffsetAmount="{ row }">
        <InputNumber
          v-if="canUpdate"
          v-model:value="row.loanOffsetAmount"
          :min="0"
          :precision="2"
          :step="0.01"
          class="w-full"
        />
        <span v-else>{{ formatMoney(row.loanOffsetAmount) }}</span>
      </template>
      <template #deductionAmount="{ row }">
        <InputNumber
          v-if="canUpdate"
          v-model:value="row.deductionAmount"
          :min="0"
          :precision="2"
          :step="0.01"
          class="w-full"
        />
        <span v-else>{{ formatMoney(row.deductionAmount) }}</span>
      </template>
      <template #taxAmount="{ row }">
        <InputNumber
          v-if="canUpdate"
          v-model:value="row.taxAmount"
          :min="0"
          :precision="2"
          :step="0.01"
          class="w-full"
        />
        <span v-else>{{ formatMoney(row.taxAmount) }}</span>
      </template>
      <template #remark="{ row }">
        <Input
          v-if="canUpdate"
          v-model:value="row.remark"
          class="w-full"
          placeholder="备注"
        />
        <span v-else>{{ row.remark || '-' }}</span>
      </template>
    </Grid>
  </Modal>
</template>
