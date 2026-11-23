<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, nextTick, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Descriptions, Image, Tag } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  getReimburse,
  getReimburseAttachmentList,
} from '#/api/erp/construction/finance';

import {
  formatMoney,
  getOptionLabel,
  REIMBURSE_APPLICANT_TYPE_OPTIONS,
} from '../../constants';
import { toDateString } from '../../owner-constants';
import {
  getExpenseCategoryLabel,
  getPayChannelLabel,
  getReimburseStatusColor,
  getReimburseStatusLabel,
  getSettlementModeLabel,
} from '../data';
import Attachment from './attachment.vue';

const reimburse = ref<ErpConstructionFinanceApi.Reimburse>();
const attachments = ref<ErpConstructionFinanceApi.ReimburseAttachment[]>([]);

const proofImageList = computed(() => reimburse.value?.proofImages ?? []);
/** 仅展示未被 proofImages 收录的历史附件，避免同一张截图重复出现 */
const otherAttachments = computed(() => {
  const proofUrls = new Set(proofImageList.value);
  return attachments.value.filter(
    (item) => item.fileUrl && !proofUrls.has(item.fileUrl),
  );
});

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      { type: 'seq', title: '序号', width: 60 },
      {
        field: 'expenseCategory',
        title: '费用类型',
        minWidth: 160,
        formatter: ({ cellValue }) => getExpenseCategoryLabel(cellValue),
      },
      {
        field: 'amount',
        title: '金额',
        minWidth: 110,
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
    minHeight: 160,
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
      attachments.value = [];
      return;
    }
    const data = modalApi.getData() as ErpConstructionFinanceApi.Reimburse;
    if (!data?.id) {
      return;
    }
    modalApi.lock();
    try {
      reimburse.value = await getReimburse(data.id);
      attachments.value = await getReimburseAttachmentList(data.id).catch(
        () => [],
      );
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
    class="w-4/5"
    :show-cancel-button="false"
    :show-confirm-button="false"
  >
    <template v-if="reimburse">
      <Descriptions :column="3" bordered size="small" class="mb-4">
        <Descriptions.Item label="报销单号">
          {{ reimburse.no }}
        </Descriptions.Item>
        <Descriptions.Item label="状态">
          <Tag :color="getReimburseStatusColor(reimburse.status)">
            {{ getReimburseStatusLabel(reimburse.status) }}
          </Tag>
        </Descriptions.Item>
        <Descriptions.Item label="消费日期">
          {{
            toDateString(reimburse.expenseDate) ||
            toDateString(reimburse.reimburseDate) ||
            '-'
          }}
        </Descriptions.Item>
        <Descriptions.Item label="报销人类型">
          {{
            getOptionLabel(
              REIMBURSE_APPLICANT_TYPE_OPTIONS,
              reimburse.claimantType ?? reimburse.applicantType,
            )
          }}
        </Descriptions.Item>
        <Descriptions.Item label="报销人">
          {{ reimburse.claimantName || reimburse.applicantName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="项目">
          {{ reimburse.projectName || '公司公共费用' }}
        </Descriptions.Item>
        <Descriptions.Item label="费用类别">
          {{ getExpenseCategoryLabel(reimburse.expenseCategory) || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="金额">
          {{ formatMoney(reimburse.amount ?? reimburse.totalAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="原支付方式">
          {{ getPayChannelLabel(reimburse.originalPayChannel) }}
        </Descriptions.Item>
        <Descriptions.Item label="摘要/事由" :span="3">
          {{ reimburse.summary || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="随工资发放">
          {{ reimburse.payWithSalary ? '是' : '否' }}
        </Descriptions.Item>
        <Descriptions.Item label="核销方式">
          {{ getSettlementModeLabel(reimburse.settlementMode) }}
        </Descriptions.Item>
        <Descriptions.Item label="核销时间">
          {{ toDateString(reimburse.settledTime) || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="审批金额">
          {{ formatMoney(reimburse.approvedAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="冲借支">
          {{ formatMoney(reimburse.loanOffsetAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="已付金额">
          {{ formatMoney(reimburse.paidAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="付款单编号">
          {{ reimburse.paymentId || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="工资单编号">
          {{ reimburse.payrollId || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="备注">
          {{ reimburse.remark || '-' }}
        </Descriptions.Item>
        <Descriptions.Item
          v-if="reimburse.purchaseIns?.length"
          label="关联采购入库"
          :span="3"
        >
          <div class="flex flex-col gap-1">
            <div
              v-for="item in reimburse.purchaseIns"
              :key="item.purchaseInId"
              class="text-sm"
            >
              {{ item.purchaseInNo }} · {{ item.supplierName || '-' }} · 本次核销
              {{ formatMoney(item.amount) }} / 可核销
              {{ formatMoney(item.remainingAmount) }}
            </div>
          </div>
        </Descriptions.Item>
      </Descriptions>

      <Grid table-title="报销明细" />

      <div v-if="proofImageList.length" class="mt-4">
        <div class="mb-2 text-base font-medium">支付截图/票据</div>
        <Image.PreviewGroup>
          <div class="flex flex-wrap gap-2">
            <Image
              v-for="url in proofImageList"
              :key="url"
              :src="url"
              :width="88"
              :height="88"
              class="rounded-md border border-border object-cover"
            />
          </div>
        </Image.PreviewGroup>
      </div>

      <div v-if="otherAttachments.length" class="mt-4">
        <div class="mb-2 text-base font-medium">其他附件</div>
        <Attachment
          :reimburse-id="reimburse.id || 0"
          :status="reimburse.status"
        />
      </div>
    </template>
  </Modal>
</template>
