<script lang="ts" setup>
import type { ErpAccountApi } from '#/api/erp/finance/account';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import {
  Descriptions,
  Image,
  ImagePreviewGroup,
  message,
  Spin,
  Tag,
} from 'ant-design-vue';

import { getAccountTransfer } from '#/api/erp/finance/account';
import { formatMoney } from '#/views/erp/construction/finance/constants';
import { toDateString } from '#/views/erp/construction/finance/owner-constants';

import {
  amountToChineseUpper,
  formatBankAccountNo,
  getTransferFlowTag,
  isReceiptImageUrl,
} from '../bank-helpers';

const loading = ref(false);
const detail = ref<ErpAccountApi.AccountTransfer>();

const flowTag = computed(() =>
  getTransferFlowTag(detail.value?.fromAccountType, detail.value?.toAccountType),
);
const feeAmount = computed(() => Number(detail.value?.feeAmount ?? 0));
const totalDeduct = computed(
  () => Number(detail.value?.amount ?? 0) + feeAmount.value,
);
const upperAmount = computed(() => amountToChineseUpper(detail.value?.amount));
const imageUrls = computed(() =>
  (detail.value?.receiptUrls ?? []).filter((url) => isReceiptImageUrl(url)),
);
const fileUrls = computed(() =>
  (detail.value?.receiptUrls ?? []).filter((url) => !isReceiptImageUrl(url)),
);

async function copyText(text?: string, label = '内容') {
  if (!text) {
    return;
  }
  try {
    await navigator.clipboard.writeText(text);
    message.success(`已复制${label}`);
  } catch {
    message.warning('复制失败，请手动选中复制');
  }
}

const [Modal, modalApi] = useVbenModal({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      detail.value = undefined;
      return;
    }
    const data = modalApi.getData() as
      | ErpAccountApi.AccountTransfer
      | { id?: number }
      | undefined;
    if (!data?.id) {
      detail.value = undefined;
      return;
    }
    loading.value = true;
    try {
      detail.value = await getAccountTransfer(data.id);
    } finally {
      loading.value = false;
    }
  },
});
</script>

<template>
  <Modal
    title="转账详情"
    class="w-[820px] max-w-[94vw]"
    :show-confirm-button="false"
    cancel-text="关闭"
  >
    <Spin :spinning="loading">
      <div v-if="detail" class="space-y-4">
        <div
          class="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-border bg-muted/20 px-4 py-3"
        >
          <div class="flex flex-wrap items-center gap-2">
            <span class="font-semibold">{{ detail.no }}</span>
            <Tag :color="detail.status === 40 ? 'default' : 'green'">
              {{ detail.status === 40 ? '已作废' : '已生效' }}
            </Tag>
            <Tag v-if="flowTag" :color="flowTag.color">{{ flowTag.label }}</Tag>
            <Tag v-if="detail.crossBank === true" color="purple">跨行</Tag>
            <Tag v-else-if="detail.crossBank === false" color="geekblue">
              同行
            </Tag>
          </div>
          <div class="text-right">
            <div class="text-lg font-semibold tabular-nums">
              {{ formatMoney(detail.amount) }} 元
            </div>
            <div v-if="upperAmount" class="text-xs text-muted-foreground">
              {{ upperAmount }}
            </div>
          </div>
        </div>

        <div class="grid grid-cols-1 gap-3 md:grid-cols-2">
          <div class="rounded-lg border border-border p-3">
            <div class="mb-2 flex items-center gap-2 text-sm font-medium">
              <span class="size-2 rounded-full bg-blue-500"></span>
              <span>付款方（转出）</span>
            </div>
            <Descriptions :column="1" size="small">
              <Descriptions.Item label="账户简称">
                {{ detail.fromAccountName || '-' }}
              </Descriptions.Item>
              <Descriptions.Item label="开户户名">
                {{ detail.fromAccountHolderName || '-' }}
              </Descriptions.Item>
              <Descriptions.Item label="银行账号">
                <span class="tabular-nums">
                  {{ formatBankAccountNo(detail.fromBankAccountNo) || '-' }}
                </span>
                <a
                  v-if="detail.fromBankAccountNo"
                  class="ml-2 text-xs text-primary"
                  @click="copyText(detail.fromBankAccountNo, '付款账号')"
                >
                  复制
                </a>
              </Descriptions.Item>
              <Descriptions.Item label="开户行">
                {{ detail.fromBankName || '-' }}
              </Descriptions.Item>
              <Descriptions.Item label="开户支行">
                {{ detail.fromBankBranchName || '-' }}
              </Descriptions.Item>
              <Descriptions.Item label="省市 / 联行号">
                {{
                  [
                    [detail.fromBankProvince, detail.fromBankCity]
                      .filter(Boolean)
                      .join(' '),
                    formatBankAccountNo(detail.fromBankUnionNo),
                  ]
                    .filter(Boolean)
                    .join(' · ') || '-'
                }}
              </Descriptions.Item>
            </Descriptions>
          </div>

          <div class="rounded-lg border border-border p-3">
            <div class="mb-2 flex items-center gap-2 text-sm font-medium">
              <span class="size-2 rounded-full bg-orange-500"></span>
              <span>收款方（转入）</span>
            </div>
            <Descriptions :column="1" size="small">
              <Descriptions.Item label="账户简称">
                {{ detail.toAccountName || '-' }}
              </Descriptions.Item>
              <Descriptions.Item label="开户户名">
                {{ detail.toAccountHolderName || '-' }}
              </Descriptions.Item>
              <Descriptions.Item label="银行账号">
                <span class="tabular-nums">
                  {{ formatBankAccountNo(detail.toBankAccountNo) || '-' }}
                </span>
                <a
                  v-if="detail.toBankAccountNo"
                  class="ml-2 text-xs text-primary"
                  @click="copyText(detail.toBankAccountNo, '收款账号')"
                >
                  复制
                </a>
              </Descriptions.Item>
              <Descriptions.Item label="开户行">
                {{ detail.toBankName || '-' }}
              </Descriptions.Item>
              <Descriptions.Item label="开户支行">
                {{ detail.toBankBranchName || '-' }}
              </Descriptions.Item>
              <Descriptions.Item label="省市 / 联行号">
                {{
                  [
                    [detail.toBankProvince, detail.toBankCity]
                      .filter(Boolean)
                      .join(' '),
                    formatBankAccountNo(detail.toBankUnionNo),
                  ]
                    .filter(Boolean)
                    .join(' · ') || '-'
                }}
              </Descriptions.Item>
            </Descriptions>
          </div>
        </div>

        <Descriptions bordered :column="2" size="small">
          <Descriptions.Item label="转账日期">
            {{ toDateString(detail.transferDate) || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="转账用途">
            {{ detail.purpose || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="手续费（元）">
            <span class="tabular-nums">{{ formatMoney(feeAmount) }}</span>
          </Descriptions.Item>
          <Descriptions.Item label="转出实扣（元）">
            <span class="font-medium tabular-nums">
              {{ formatMoney(totalDeduct) }}
            </span>
          </Descriptions.Item>
          <Descriptions.Item label="银行/客户方流水号" :span="2">
            <span>{{ detail.bankTxnNo || '-' }}</span>
            <a
              v-if="detail.bankTxnNo"
              class="ml-2 text-xs text-primary"
              @click="copyText(detail.bankTxnNo, '流水号')"
            >
              复制
            </a>
          </Descriptions.Item>
          <Descriptions.Item label="备注" :span="2">
            {{ detail.remark || '-' }}
          </Descriptions.Item>
        </Descriptions>

        <div
          v-if="imageUrls.length > 0 || fileUrls.length > 0"
          class="rounded-lg border border-border p-3"
        >
          <div class="mb-2 text-sm font-medium">电子回单 / 转账凭证</div>
          <ImagePreviewGroup v-if="imageUrls.length > 0">
            <div class="flex flex-wrap gap-2">
              <Image
                v-for="url in imageUrls"
                :key="url"
                :src="url"
                :width="96"
                :height="96"
                class="rounded border border-border object-cover"
              />
            </div>
          </ImagePreviewGroup>
          <div v-if="fileUrls.length > 0" class="mt-2 flex flex-col gap-1">
            <a
              v-for="(url, index) in fileUrls"
              :key="url"
              :href="url"
              target="_blank"
              rel="noopener noreferrer"
              class="text-sm text-primary hover:underline"
            >
              回单附件 {{ index + 1 }}：{{ url.split('/').pop()?.split('?')[0] || url }}
            </a>
          </div>
        </div>
      </div>
    </Spin>
  </Modal>
</template>
