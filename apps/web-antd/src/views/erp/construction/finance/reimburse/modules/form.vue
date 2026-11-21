<script lang="ts" setup>
import type { UploadRequestOption } from 'ant-design-vue/es/vc-upload/interface';

import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Image, message, Upload } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm } from '#/adapter/form';
import {
  createReimburse,
  deleteReimburseAttachment,
  getReimburse,
  getReimburseAttachmentList,
  updateReimburse,
} from '#/api/erp/construction/finance';
import { uploadFile } from '#/api/infra/file';
import { $t } from '#/locales';

import { toDateString } from '../../owner-constants';
import { useReimburseFormSchema } from '../data';
import ItemGrid from './item-grid.vue';

interface ReimburseFormData {
  defaultPayWithSalary?: boolean;
  fixedExpenseCategory?: string;
  id?: number;
}

const emit = defineEmits(['success']);
const formData = ref<ErpConstructionFinanceApi.Reimburse>();
const config = ref<ReimburseFormData>({});
const initializing = ref(false);
const payWithSalary = ref(false);
const initialItems = ref<ErpConstructionFinanceApi.ReimburseItem[]>([]);
const itemGridRef = ref<InstanceType<typeof ItemGrid>>();
// 付款截图凭证：id 存在表示已落库附件，保存时只提交新增（无 id）的附件
const attachments = ref<ErpConstructionFinanceApi.ReimburseAttachment[]>([]);
const uploading = ref(false);

/** 上传付款截图凭证（先传 OSS，随单保存附件记录） */
async function handleUpload(options: UploadRequestOption) {
  const file = options.file as File;
  uploading.value = true;
  try {
    const res = await uploadFile({ file });
    if (!res?.url) {
      throw new Error('上传失败：未返回文件地址');
    }
    attachments.value.push({
      fileId: res.id,
      fileUrl: res.url,
      fileName: res.name || file.name,
      fileSize: res.size > 0 ? res.size : file.size,
    });
    options.onSuccess?.(res);
  } catch (error) {
    message.error((error as Error).message || '上传失败');
    options.onError?.(error as Error);
  } finally {
    uploading.value = false;
  }
}

/** 移除附件：已落库的草稿附件立即删除，新增附件仅从列表移除 */
async function removeAttachment(index: number) {
  const item = attachments.value[index];
  if (!item) {
    return;
  }
  if (item.id) {
    try {
      await deleteReimburseAttachment(item.id);
    } catch {
      return;
    }
  }
  attachments.value.splice(index, 1);
}

const getTitle = computed(() => {
  return formData.value?.id
    ? $t('ui.actionTitle.edit', ['报销单'])
    : $t('ui.actionTitle.create', ['报销单']);
});

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    labelWidth: 100,
  },
  wrapperClass: 'grid-cols-2',
  layout: 'horizontal',
  schema: useReimburseFormSchema(),
  showDefaultActions: false,
  handleValuesChange: (values, changedFields) => {
    if (changedFields.includes('payWithSalary')) {
      payWithSalary.value = Boolean(values.payWithSalary);
    }
    if (initializing.value) {
      return;
    }
    if (changedFields.includes('applicantType')) {
      formApi.setValues({
        applicantId: undefined,
        applicantIdOther: undefined,
      });
    }
  },
});

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    const values = await formApi.getValues();
    if (values.payWithSalary) {
      if (values.applicantType !== 'WORKER') {
        message.error('随工资发放时，申请人类型必须为工人');
        return;
      }
      if (!values.projectId) {
        message.error('随工资发放时，项目必填');
        return;
      }
    }
    try {
      itemGridRef.value?.validate();
    } catch (error: any) {
      message.error(error.message || '报销明细校验失败');
      return;
    }
    modalApi.lock();
    try {
      const items = itemGridRef.value?.getItems() ?? [];
      const data: ErpConstructionFinanceApi.ReimburseSaveReq = {
        applicantType: values.applicantType,
        applicantId:
          values.applicantType === 'OTHER'
            ? values.applicantIdOther
            : values.applicantId,
        projectId: values.projectId,
        reimburseDate: values.reimburseDate,
        payWithSalary: Boolean(values.payWithSalary),
        loanOffsetAmount: 0,
        remark: values.remark,
        items,
        // 已落库附件不重复提交，仅提交本次新上传的截图
        attachments: attachments.value
          .filter((item) => !item.id)
          .map((item) => ({
            fileId: item.fileId,
            fileUrl: item.fileUrl,
            fileName: item.fileName,
            fileSize: item.fileSize,
          })),
      };
      if (formData.value?.id) {
        data.id = formData.value.id;
        await updateReimburse(data);
      } else {
        await createReimburse(data);
      }
      await modalApi.close();
      emit('success');
      message.success($t('ui.actionMessage.operationSuccess'));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      formData.value = undefined;
      config.value = {};
      initialItems.value = [];
      attachments.value = [];
      payWithSalary.value = false;
      return;
    }
    const data = modalApi.getData() as ReimburseFormData;
    config.value = data ?? {};
    if (!data?.id) {
      formData.value = undefined;
      initializing.value = true;
      try {
        await formApi.reset();
        await formApi.setValues({
          payWithSalary: Boolean(data?.defaultPayWithSalary),
          reimburseDate: dayjs().format('YYYY-MM-DD'),
        });
      } finally {
        initializing.value = false;
      }
      payWithSalary.value = Boolean(data?.defaultPayWithSalary);
      initialItems.value = [
        {
          expenseCategory: data?.fixedExpenseCategory ?? 'MISC',
          amount: 0,
          taxAmount: 0,
          costCodeId: 0,
        },
      ];
      return;
    }
    modalApi.lock();
    try {
      formData.value = await getReimburse(data.id);
      initializing.value = true;
      await formApi.setValues({
        ...formData.value,
        applicantIdOther:
          formData.value.applicantType === 'OTHER'
            ? formData.value.applicantId
            : undefined,
        // 后端 LocalDate 为数组，DatePicker 需要 YYYY-MM-DD 字符串
        reimburseDate: toDateString(formData.value.reimburseDate),
      });
      initialItems.value = formData.value.items ?? [];
      attachments.value = await getReimburseAttachmentList(data.id);
      payWithSalary.value = Boolean(formData.value.payWithSalary);
    } finally {
      initializing.value = false;
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-3/4">
    <Form class="mx-3">
      <template #items>
        <ItemGrid
          ref="itemGridRef"
          :fixed-expense-category="config.fixedExpenseCategory"
          :items="initialItems"
          :pay-with-salary="payWithSalary"
        />
      </template>
    </Form>
    <div class="mx-3 mt-2">
      <div class="mb-2 text-sm font-medium">
        付款截图凭证<span class="ml-1 text-red-500">*</span>
        <span class="ml-1 text-xs font-normal text-gray-400">
          审批前必传，支持多张
        </span>
      </div>
      <div class="flex flex-wrap items-center gap-2">
        <Image.PreviewGroup>
          <div
            v-for="(item, index) in attachments"
            :key="item.id ?? item.fileUrl"
            class="group relative h-20 w-20 overflow-hidden rounded-md border border-gray-200"
          >
            <Image
              :height="80"
              :src="item.fileUrl"
              :width="80"
              class="object-cover"
            />
            <div
              class="absolute inset-0 hidden items-center justify-center bg-black/40 group-hover:flex"
            >
              <a
                class="text-xs text-white"
                @click.stop="removeAttachment(index)"
              >
                删除
              </a>
            </div>
          </div>
        </Image.PreviewGroup>
        <Upload
          accept="image/*"
          :custom-request="handleUpload"
          :disabled="uploading"
          :show-upload-list="false"
        >
          <div
            class="flex h-20 w-20 cursor-pointer flex-col items-center justify-center rounded-md border border-dashed border-gray-300 text-gray-400 hover:border-primary hover:text-primary"
          >
            <span class="text-2xl leading-none">+</span>
            <span class="mt-1 text-xs">{{
              uploading ? '上传中' : '上传'
            }}</span>
          </div>
        </Upload>
      </div>
    </div>
  </Modal>
</template>
