<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, nextTick, ref } from 'vue';

import { useVbenDrawer } from '@vben/common-ui';

import { Button, Descriptions, Image, Tag } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  getReimburse,
  getReimburseAttachmentList,
} from '#/api/erp/construction/finance';

import DocFlowTimeline from '../../../shared/doc-flow-timeline.vue';
import { formatMoney } from '../../constants';
import { toDateString } from '../../owner-constants';
import { getReimburseClaimantTypeLabel } from '../claimant';
import {
  getExpenseCategoryLabel,
  getReimburseStatusColor,
  getReimburseStatusLabel,
} from '../data';
import Attachment from './attachment.vue';

const currentReimburseId = ref<number>();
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

const [Drawer, drawerApi] = useVbenDrawer({
  appendToMain: true,
  class: 'w-1/2! min-w-[640px]! max-w-[960px]!',
  closeOnClickModal: true,
  contentClass: 'overflow-y-auto p-4',
  showCancelButton: false,
  showConfirmButton: false,
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      currentReimburseId.value = undefined;
      reimburse.value = undefined;
      attachments.value = [];
      gridApi.setGridOptions({ data: [] });
      return;
    }
    const data = drawerApi.getData() as ErpConstructionFinanceApi.Reimburse;
    if (!data?.id) {
      return;
    }
    currentReimburseId.value = data.id;
    drawerApi.lock();
    try {
      const [detailData, attachmentList] = await Promise.all([
        getReimburse(data.id),
        getReimburseAttachmentList(data.id).catch(() => []),
      ]);
      reimburse.value = detailData;
      attachments.value = attachmentList;
      gridApi.setGridOptions({ data: reimburse.value.items ?? [] });
      await nextTick();
      if (typeof gridApi.grid?.reloadData === 'function') {
        await gridApi.grid.reloadData(reimburse.value.items ?? []);
      }
    } finally {
      drawerApi.unlock();
    }
  },
});
</script>

<template>
  <Drawer :title="reimburse ? `报销单详情 - ${reimburse.no}` : '报销单详情'">
    <DocFlowTimeline
      v-if="currentReimburseId"
      :doc-id="currentReimburseId"
      doc-type="REIMBURSE"
      @navigate="drawerApi.close()"
    />
    <template v-if="reimburse">
      <Descriptions :column="2" bordered size="small" class="mb-4">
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
        <Descriptions.Item label="报销人">
          {{ reimburse.claimantName || reimburse.applicantName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="报销人类型">
          {{
            getReimburseClaimantTypeLabel(
              reimburse.claimantType || reimburse.applicantType,
            )
          }}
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
        <Descriptions.Item label="随工资发放">
          {{ reimburse.payWithSalary ? '是' : '否' }}
        </Descriptions.Item>
        <Descriptions.Item label="摘要/事由" :span="2">
          {{ reimburse.summary || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="审批金额">
          {{ formatMoney(reimburse.approvedAmount) }}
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
        <Descriptions.Item label="备注" :span="2">
          {{ reimburse.remark || '-' }}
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

    <template #footer>
      <div class="flex justify-end">
        <Button @click="drawerApi.close()">关闭</Button>
      </div>
    </template>
  </Drawer>
</template>
