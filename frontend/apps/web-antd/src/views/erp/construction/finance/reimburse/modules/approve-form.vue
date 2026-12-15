<script lang="ts" setup>
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Image, message } from 'ant-design-vue';

import { useVbenForm, z } from '#/adapter/form';
import {
  approveReimburse,
  getReimburse,
  getReimburseAttachmentList,
} from '#/api/erp/construction/finance';

import { formatMoney } from '../../constants';

const emit = defineEmits(['success']);
const reimburse = ref<ErpConstructionFinanceApi.Reimburse>();
const attachments = ref<ErpConstructionFinanceApi.ReimburseAttachment[]>([]);

/** 图片类附件（png/jpg/webp/gif 等），其余按普通文件展示下载 */
const imageAttachments = computed(() =>
  attachments.value.filter((item) => isImageUrl(item.fileUrl, item.fileName)),
);
const fileAttachments = computed(() =>
  attachments.value.filter((item) => !isImageUrl(item.fileUrl, item.fileName)),
);

function isImageUrl(url?: string, fileName?: string) {
  const text = `${url ?? ''} ${fileName ?? ''}`.toLowerCase();
  return /\.(bmp|gif|jpe?g|png|svg|webp)(\?|#|\s|$)/i.test(text);
}

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 110,
  },
  wrapperClass: 'grid-cols-1',
  layout: 'horizontal',
  schema: [
    {
      fieldName: 'approvedAmount',
      label: '审批金额',
      component: 'InputNumber',
      componentProps: {
        class: '!w-full',
        min: 0,
        precision: 2,
        step: 0.01,
        placeholder: '请输入审批金额，单位：元',
      },
      rules: z
        .number({ message: '审批金额不能为空' })
        .min(0, '审批金额不能小于 0'),
    },
    {
      fieldName: 'comment',
      label: '审批意见',
      component: 'Textarea',
      componentProps: {
        placeholder: '请输入审批意见',
        rows: 3,
      },
    },
  ],
  showDefaultActions: false,
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    if (attachments.value.length === 0) {
      message.error('请先在编辑页补传付款截图凭证后再审批');
      return;
    }
    const { valid } = await formApi.validate();
    if (!valid || !reimburse.value?.id) {
      return;
    }
    const values = await formApi.getValues();
    const approvedAmount = Number(values.approvedAmount);
    const totalAmount = Number(reimburse.value.totalAmount ?? 0);
    if (approvedAmount > totalAmount) {
      message.error(`审批金额不能超过报销金额 ${formatMoney(totalAmount)}`);
      return;
    }
    modalApi.lock();
    try {
      await approveReimburse({
        id: reimburse.value.id,
        approvedAmount,
        loanOffsetAmount: 0,
        comment: values.comment,
      });
      const payWithSalary = Boolean(reimburse.value.payWithSalary);
      await modalApi.close();
      emit('success');
      message.success(
        payWithSalary
          ? '审批成功，已进入待工资归集'
          : '审批成功，已流转至应付台账',
      );
    } finally {
      modalApi.unlock();
    }
  },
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
      attachments.value = await getReimburseAttachmentList(data.id);
      // 无付款截图凭证时禁止审批（后端同样强校验）
      modalApi.setState({ confirmDisabled: attachments.value.length === 0 });
      await formApi.reset();
      await formApi.setValues({
        approvedAmount: Number(reimburse.value.totalAmount ?? 0),
        comment: '',
      });
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal
    :title="reimburse ? `审批报销单 - ${reimburse.no}` : '审批报销单'"
    class="w-1/2"
  >
    <div v-if="reimburse" class="mx-3 mb-3 text-sm text-muted-foreground">
      申请人：{{ reimburse.applicantName || '-' }}；报销金额：
      {{ formatMoney(reimburse.totalAmount) }}；随工资发放：
      {{ reimburse.payWithSalary ? '是' : '否' }}
    </div>
    <div class="mx-3 mb-3">
      <div class="mb-2 text-sm font-medium">付款截图凭证</div>
      <template v-if="attachments.length > 0">
        <Image.PreviewGroup v-if="imageAttachments.length > 0">
          <div class="flex flex-wrap gap-2">
            <Image
              v-for="item in imageAttachments"
              :key="item.id ?? item.fileUrl"
              :height="80"
              :src="item.fileUrl"
              :width="80"
              class="rounded-md border border-border object-cover"
            />
          </div>
        </Image.PreviewGroup>
        <div
          v-if="fileAttachments.length > 0"
          class="mt-2 flex flex-wrap gap-3"
        >
          <a
            v-for="item in fileAttachments"
            :key="item.id ?? item.fileUrl"
            :href="item.fileUrl"
            class="text-sm"
            rel="noopener noreferrer"
            target="_blank"
          >
            {{ item.fileName || '查看附件' }}
          </a>
        </div>
      </template>
      <div
        v-else
        class="rounded border border-destructive/30 bg-destructive/10 p-2 text-sm text-destructive"
      >
        该报销单没有付款截图凭证，请先在编辑页补传后再审批。
      </div>
    </div>
    <Form class="mx-3" />
  </Modal>
</template>
