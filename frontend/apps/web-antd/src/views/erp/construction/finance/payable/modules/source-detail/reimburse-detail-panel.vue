<script lang="ts" setup>
import type { PayableSourceDetailPayload } from './types';

import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, onMounted, ref, watch } from 'vue';

import { Descriptions, Image, message, Tag } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  getReimburse,
  getReimburseAttachmentList,
} from '#/api/erp/construction/finance';

import { formatMoney } from '../../../constants';
import { toDateString } from '../../../owner-constants';
import { getReimburseClaimantTypeLabel } from '../../../reimburse/claimant';
import {
  getReimburseStatusColor,
  getReimburseStatusLabel,
} from '../../../reimburse/data';
import { buildStaticGridOptions, getErrorMessage, reloadGrid } from './types';

const props = defineProps<{
  payload?: PayableSourceDetailPayload;
  sourceId: number;
}>();

const emit = defineEmits<{
  loadingChange: [loading: boolean];
}>();

const reimburse = ref<ErpConstructionFinanceApi.Reimburse>();
const reimburseAttachments = ref<
  ErpConstructionFinanceApi.ReimburseAttachment[]
>([]);

const proofImages = computed(() => reimburse.value?.proofImages ?? []);
const reimburseItems = computed(() => reimburse.value?.items ?? []);

const reimburseItemColumns: VxeTableGridOptions<ErpConstructionFinanceApi.ReimburseItem>['columns'] =
  [
    { type: 'seq', title: '序号', width: 60 },
    { field: 'expenseCategory', title: '费用类型', minWidth: 130 },
    { field: 'projectName', title: '项目', minWidth: 150 },
    { field: 'costCodeName', title: '成本科目', minWidth: 120 },
    {
      field: 'amount',
      title: '金额',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    { field: 'description', title: '说明', minWidth: 180 },
    { field: 'remark', title: '备注', minWidth: 140 },
  ];

const [ReimburseItemGrid, reimburseItemGridApi] = useVbenVxeGrid({
  gridOptions: buildStaticGridOptions(reimburseItemColumns),
});

async function load(id: number) {
  emit('loadingChange', true);
  try {
    const [detail, attachments] = await Promise.all([
      getReimburse(id),
      getReimburseAttachmentList(id).catch(() => []),
    ]);
    reimburse.value = detail;
    reimburseAttachments.value = attachments ?? [];
    await reloadGrid(reimburseItemGridApi, detail.items ?? []);
  } catch (error) {
    message.error(getErrorMessage(error, '加载来源单据失败'));
  } finally {
    emit('loadingChange', false);
  }
}

onMounted(() => load(props.sourceId));
watch(
  () => props.sourceId,
  (id) => {
    void load(id);
  },
);
</script>

<template>
  <div v-if="reimburse" class="flex flex-col gap-3">
    <Descriptions bordered :column="3" size="small">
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
      <Descriptions.Item label="金额">
        {{ formatMoney(reimburse.amount ?? reimburse.totalAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="审批金额">
        {{ formatMoney(reimburse.approvedAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="已付金额">
        {{ formatMoney(reimburse.paidAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="摘要/事由" :span="3">
        {{ reimburse.summary || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="备注" :span="3">
        {{ reimburse.remark || '-' }}
      </Descriptions.Item>
    </Descriptions>

    <div v-if="proofImages.length">
      <div class="mb-2 text-sm font-medium">支付截图/票据</div>
      <Image.PreviewGroup>
        <div class="flex flex-wrap gap-3">
          <Image
            v-for="url in proofImages"
            :key="url"
            :src="url"
            :width="168"
            :height="168"
            class="rounded-md border border-border object-cover"
          />
        </div>
      </Image.PreviewGroup>
    </div>

    <div
      v-if="reimburseAttachments.length"
      class="rounded-md border border-border bg-muted/40 p-3"
    >
      <div class="mb-2 text-sm font-medium">其他附件</div>
      <div class="flex flex-wrap gap-3">
        <a
          v-for="attachment in reimburseAttachments"
          :key="attachment.id ?? attachment.fileUrl"
          :href="attachment.fileUrl"
          target="_blank"
          rel="noopener noreferrer"
          class="text-primary hover:underline"
        >
          {{ attachment.fileName || '查看附件' }}
        </a>
      </div>
    </div>

    <ReimburseItemGrid v-if="reimburseItems.length" table-title="报销明细" />
  </div>
</template>
