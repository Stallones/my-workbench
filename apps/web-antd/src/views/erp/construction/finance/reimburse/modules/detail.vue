<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { nextTick, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Descriptions } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getReimburse } from '#/api/erp/construction/finance';
import { DictTag } from '#/components/dict-tag';

import {
  ERP_FINANCE_DICT,
  EXPENSE_CATEGORY_OPTIONS,
  formatMoney,
  getOptionLabel,
  REIMBURSE_APPLICANT_TYPE_OPTIONS,
} from '../../constants';
import { toDateString } from '../../owner-constants';
import Attachment from './attachment.vue';

const reimburse = ref<ErpConstructionFinanceApi.Reimburse>();

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      { type: 'seq', title: '序号', width: 60 },
      {
        field: 'expenseCategory',
        title: '费用类型',
        minWidth: 160,
        formatter: ({ cellValue }) =>
          getOptionLabel(EXPENSE_CATEGORY_OPTIONS, cellValue),
      },
      {
        field: 'amount',
        title: '金额',
        minWidth: 110,
        align: 'right',
        formatter: ({ cellValue }) => formatMoney(cellValue),
      },
      {
        field: 'taxAmount',
        title: '税额',
        minWidth: 100,
        align: 'right',
        formatter: ({ cellValue }) => formatMoney(cellValue),
      },
      { field: 'workerName', title: '工人', minWidth: 120 },
      { field: 'teamName', title: '班组', minWidth: 120 },
      { field: 'projectName', title: '项目', minWidth: 160 },
      { field: 'costCodeName', title: '成本科目', minWidth: 130 },
      { field: 'description', title: '说明', minWidth: 180 },
    ],
    data: [],
    minHeight: 220,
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
  } as VxeTableGridOptions<ErpConstructionFinanceApi.ReimburseItem>,
});

const [Modal, modalApi] = useVbenModal({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      reimburse.value = undefined;
      return;
    }
    const data = modalApi.getData() as ErpConstructionFinanceApi.Reimburse;
    if (!data?.id) {
      return;
    }
    modalApi.lock();
    try {
      reimburse.value = await getReimburse(data.id);
      await nextTick();
      if (gridApi.grid) {
        await gridApi.grid.reloadData(reimburse.value.items ?? []);
      }
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal
    :title="reimburse ? `报销单详情 - ${reimburse.no}` : '报销单详情'"
    class="w-3/4"
    :show-cancel-button="false"
    :show-confirm-button="false"
  >
    <template v-if="reimburse">
      <Descriptions :column="3" bordered size="small" class="mb-4">
        <Descriptions.Item label="报销单号">
          {{ reimburse.no }}
        </Descriptions.Item>
        <Descriptions.Item label="项目">
          {{ reimburse.projectName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="状态">
          <DictTag
            :type="ERP_FINANCE_DICT.REIMBURSE_STATUS"
            :value="reimburse.status"
          />
        </Descriptions.Item>
        <Descriptions.Item label="申请人类型">
          {{
            getOptionLabel(
              REIMBURSE_APPLICANT_TYPE_OPTIONS,
              reimburse.applicantType,
            )
          }}
        </Descriptions.Item>
        <Descriptions.Item label="申请人">
          {{ reimburse.applicantName || reimburse.applicantId }}
        </Descriptions.Item>
        <Descriptions.Item label="报销日期">
          {{ toDateString(reimburse.reimburseDate) || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="报销金额">
          {{ formatMoney(reimburse.totalAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="审批金额">
          {{ formatMoney(reimburse.approvedAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="冲借支金额">
          {{ formatMoney(reimburse.loanOffsetAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="已付金额">
          {{ formatMoney(reimburse.paidAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="随工资发放">
          {{ reimburse.payWithSalary ? '是' : '否' }}
        </Descriptions.Item>
        <Descriptions.Item label="付款单编号">
          {{ reimburse.paymentId || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="备注" :span="3">
          {{ reimburse.remark || '-' }}
        </Descriptions.Item>
      </Descriptions>

      <Grid table-title="报销明细" />

      <div class="mt-4">
        <div class="mb-2 text-base font-medium">附件</div>
        <Attachment :reimburse-id="reimburse.id || 0" />
      </div>
    </template>
  </Modal>
</template>
