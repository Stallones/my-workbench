<script lang="ts" setup>
import type { UploadRequestOption } from 'ant-design-vue/es/vc-upload/interface';

import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Alert, Button, Image, message, Upload } from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm } from '#/adapter/form';
import { extractReimburseFromImage } from '#/api/erp/ai';
import {
  createReimburse,
  getReimburse,
  getReimburseAttachmentList,
  updateReimburse,
} from '#/api/erp/construction/finance';
import {
  getTeamSimpleList,
  getWorkerSimpleList,
} from '#/api/erp/construction/labor';
import { uploadFile } from '#/api/infra/file';
import { getSimpleUserList } from '#/api/system/user';
import { $t } from '#/locales';
import { applyDefaultProjectToForm } from '#/views/erp/construction/shared/use-default-project';

import { toDateString } from '../../owner-constants';
import {
  getExpenseCategoryOptions,
  isMachineExpenseCategory,
  useReimburseFormSchema,
} from '../data';

interface ReimburseFormData {
  defaultClaimantName?: string;
  defaultPayWithSalary?: boolean;
  defaultProjectId?: number;
  fixedExpenseCategory?: string;
  id?: number;
  unassignedProject?: boolean;
}

const emit = defineEmits(['success']);
const formData = ref<ErpConstructionFinanceApi.Reimburse>();
const config = ref<ReimburseFormData>({});
const initializing = ref(false);
// 支付截图/票据：保存时以 proofImages 一次性提交，编辑时兼容历史 attachments
const proofImages = ref<string[]>([]);
// 非图片历史附件（PDF 等）随单保留，避免编辑时丢失
const legacyAttachments = ref<ErpConstructionFinanceApi.ReimburseAttachment[]>(
  [],
);
const uploading = ref(false);
const extracting = ref(false);
const aiWarnings = ref<string[]>([]);
const workerNameToId = ref<Map<string, number>>(new Map());

/** 加载工人/班组/员工候选姓名供 AutoComplete 快速选择 */
async function loadClaimantCandidates() {
  const [workers, teams, users] = await Promise.all([
    getWorkerSimpleList().catch(() => []),
    getTeamSimpleList().catch(() => []),
    getSimpleUserList().catch(() => []),
  ]);
  const workerMap = new Map<string, number>();
  const seen = new Set<string>();
  const options: Array<{ label: string; value: string }> = [];

  for (const w of workers) {
    const name = w.name?.trim();
    if (!name) {
      continue;
    }
    if (w.id && !workerMap.has(name)) {
      workerMap.set(name, w.id);
    }
    if (!seen.has(name)) {
      seen.add(name);
      options.push({ label: `${name}（工人）`, value: name });
    }
  }
  for (const u of users) {
    const name = u.nickname?.trim();
    if (name && !seen.has(name)) {
      seen.add(name);
      options.push({ label: `${name}（员工）`, value: name });
    }
  }
  for (const t of teams) {
    const name = t.name?.trim();
    if (name && !seen.has(name)) {
      seen.add(name);
      options.push({ label: `${name}（班组）`, value: name });
    }
  }
  workerNameToId.value = workerMap;
  formApi.updateSchema([
    {
      fieldName: 'claimantName',
      componentProps: {
        options,
      },
    },
  ]);
}

function isWorkerClaimant(name?: string) {
  const trimmed = name?.trim();
  return Boolean(trimmed && workerNameToId.value.has(trimmed));
}

/** 根据文件名/URL 判断是否图片附件 */
function isImageAttachment(fileName?: string, fileUrl?: string) {
  const target = fileName || fileUrl || '';
  return /\.(png|jpe?g|gif|webp|bmp|svg)(\?.*)?$/i.test(target);
}

/** 上传支付截图（先传 OSS，保存时随单提交 URL 列表） */
async function handleUpload(options: UploadRequestOption) {
  const file = options.file as File;
  uploading.value = true;
  try {
    const res: any = await uploadFile({ file });
    const fileUrl = typeof res === 'string' ? res : res?.url || res?.data;
    if (!fileUrl) {
      throw new Error('上传失败：未返回文件地址');
    }
    proofImages.value.push(fileUrl);
    options.onSuccess?.(res);
  } catch (error) {
    message.error((error as Error).message || '上传失败');
    options.onError?.(error as Error);
  } finally {
    uploading.value = false;
  }
}

/** 仅从当前编辑列表移除截图，确认保存后再同步后端 */
function removeProofImage(index: number) {
  proofImages.value.splice(index, 1);
}

/** AI 识别支付截图/票据并自动回填报销表单 */
async function handleAiExtract(options: UploadRequestOption) {
  const file = options.file as File;
  extracting.value = true;
  aiWarnings.value = [];
  try {
    const currentValues = await formApi
      .getValues<Record<string, any>>()
      .catch(() => undefined);
    const projectId =
      typeof currentValues?.projectId === 'number'
        ? currentValues.projectId
        : undefined;
    const res = await extractReimburseFromImage(file, projectId);

    const patch: Record<string, any> = {};
    if (res.expenseDate) {
      patch.expenseDate = res.expenseDate;
    }
    if (
      res.amount !== undefined &&
      res.amount !== null &&
      Number(res.amount) > 0
    ) {
      patch.amount = Number(res.amount);
    }
    if (res.summary) {
      patch.summary = res.summary;
    }
    if (res.remark) {
      patch.remark = res.remark;
    }
    if (!config.value.fixedExpenseCategory && res.expenseCategory) {
      const validCategories = new Set(
        getExpenseCategoryOptions().map((option) => option.value),
      );
      if (validCategories.has(res.expenseCategory)) {
        patch.expenseCategory = res.expenseCategory;
      }
    }
    if (Object.keys(patch).length > 0) {
      await setValuesSilently(patch);
    }
    if (res.fileUrl && !proofImages.value.includes(res.fileUrl)) {
      proofImages.value.push(res.fileUrl);
    }
    aiWarnings.value = res.warnings ?? [];
    message.success(
      `AI 识图填表完成（模型：${res.modelName || '默认视觉模型'}），请核对回填信息`,
    );
    options.onSuccess?.(res);
  } catch (error) {
    if (!(error as any)?.isAxiosError) {
      message.error((error as Error).message || 'AI 识图失败');
    }
    options.onError?.(error as Error);
  } finally {
    extracting.value = false;
  }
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
  schema: useReimburseFormSchema({ isWorkerClaimant }),
  showDefaultActions: false,
  handleValuesChange: (values, changedFields) => {
    if (initializing.value) {
      return;
    }
    if (
      changedFields.includes('claimantName') &&
      !isWorkerClaimant(values.claimantName) &&
      values.payWithSalary
    ) {
      void setValuesSilently({ payWithSalary: false });
    }
    if (
      values.allowIncludedOverride &&
      ((changedFields.includes('machineId') && !values.machineId) ||
        (changedFields.includes('expenseCategory') &&
          !isMachineExpenseCategory(values.expenseCategory)))
    ) {
      void setValuesSilently({ allowIncludedOverride: false });
    }
  },
});

/** 程序化赋值时不触发表单联动 */
async function setValuesSilently(values: Record<string, any>) {
  initializing.value = true;
  try {
    await formApi.setValues(values);
  } finally {
    initializing.value = false;
  }
}

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    const values = await formApi.getValues();
    const claimantName = String(values.claimantName ?? '').trim();
    if (!claimantName) {
      message.error('请输入报销人姓名');
      return;
    }
    const matchedWorkerId = workerNameToId.value.get(claimantName);
    const claimantType = matchedWorkerId ? 'WORKER' : 'OTHER';
    const claimantId = matchedWorkerId;
    const payWithSalary = matchedWorkerId
      ? Boolean(values.payWithSalary)
      : false;

    if (payWithSalary && !values.projectId) {
      message.error('随工资发放时，项目必填');
      return;
    }
    if (!values.amount || Number(values.amount) <= 0) {
      message.error('金额必须大于 0');
      return;
    }
    const expenseCategory =
      config.value.fixedExpenseCategory ??
      values.expenseCategory ??
      formData.value?.expenseCategory ??
      'OTHER';
    const rawMachineId = Number(values.machineId);
    const machineId =
      isMachineExpenseCategory(expenseCategory) &&
      Number.isFinite(rawMachineId) &&
      rawMachineId > 0
        ? rawMachineId
        : undefined;
    const allowIncludedOverride = Boolean(
      machineId && values.allowIncludedOverride,
    );
    if (allowIncludedOverride && !String(values.remark ?? '').trim()) {
      message.error('覆盖机械含油/含修冲突时必须在备注中填写原因');
      return;
    }
    modalApi.lock();
    try {
      const data: ErpConstructionFinanceApi.ReimburseSaveReq = {
        expenseDate: values.expenseDate,
        claimantType,
        claimantId,
        claimantName,
        projectId: values.projectId,
        expenseCategory,
        machineId,
        allowIncludedOverride,
        summary: values.summary,
        amount: values.amount,
        proofImages: [...proofImages.value],
        purchaseInIds: [],
        payWithSalary,
        loanOffsetAmount: 0,
        remark: values.remark,
        // 快捷报销图片走 proofImages；非图片历史附件原样保留
        attachments: legacyAttachments.value.map((item) => ({
          fileId: item.fileId,
          fileUrl: item.fileUrl,
          fileName: item.fileName,
          fileSize: item.fileSize,
        })),
        // 兼容历史字段
        applicantType: claimantType,
        applicantId: claimantId ?? 0,
        reimburseDate: values.expenseDate,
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
      proofImages.value = [];
      legacyAttachments.value = [];
      aiWarnings.value = [];
      extracting.value = false;
      return;
    }
    aiWarnings.value = [];
    const data = modalApi.getData() as ReimburseFormData;
    config.value = data ?? {};
    await loadClaimantCandidates();
    if (!data?.id) {
      formData.value = undefined;
      initializing.value = true;
      try {
        await formApi.reset();
        await formApi.setValues({
          claimantName: data?.defaultClaimantName ?? '',
          expenseDate: dayjs().format('YYYY-MM-DD'),
          expenseCategory: data?.fixedExpenseCategory ?? 'OTHER',
          machineId: undefined,
          allowIncludedOverride: false,
          payWithSalary: Boolean(data?.defaultPayWithSalary),
          projectId: data?.unassignedProject
            ? undefined
            : data?.defaultProjectId,
        });
        if (!data?.unassignedProject && !data?.defaultProjectId) {
          await applyDefaultProjectToForm(formApi);
        }
      } finally {
        initializing.value = false;
      }
      proofImages.value = [];
      return;
    }
    modalApi.lock();
    try {
      const detail = await getReimburse(data.id);
      formData.value = detail;
      const primaryItem = detail.items?.[0];
      initializing.value = true;
      await formApi.setValues({
        ...detail,
        claimantName: detail.claimantName || detail.applicantName || '',
        expenseDate:
          toDateString(detail.expenseDate) ??
          toDateString(detail.reimburseDate) ??
          dayjs().format('YYYY-MM-DD'),
        expenseCategory: detail.expenseCategory ?? 'OTHER',
        machineId: primaryItem?.machineId ?? undefined,
        allowIncludedOverride: Boolean(primaryItem?.allowIncludedOverride),
        summary: detail.summary,
        amount: detail.amount,
        payWithSalary: Boolean(detail.payWithSalary),
        remark: detail.remark || primaryItem?.remark || '',
      });
      const attached = await getReimburseAttachmentList(data.id);
      legacyAttachments.value = attached.filter(
        (item) => !isImageAttachment(item.fileName, item.fileUrl),
      );
      proofImages.value = [
        ...new Set([
          ...(detail.proofImages ?? []),
          ...attached
            .filter((item) => isImageAttachment(item.fileName, item.fileUrl))
            .map((item) => item.fileUrl),
        ]),
      ].filter((url): url is string => Boolean(url));
    } finally {
      initializing.value = false;
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal :title="getTitle" class="w-3/4">
    <Alert
      v-if="aiWarnings.length > 0"
      type="warning"
      show-icon
      closable
      class="mx-3 mb-2"
      message="AI 识图提示：请人工核对以下事项"
      @close="aiWarnings = []"
    >
      <template #description>
        <ul class="m-0 list-disc pl-4 text-xs">
          <li v-for="(warn, idx) in aiWarnings" :key="idx">{{ warn }}</li>
        </ul>
      </template>
    </Alert>
    <div
      class="mx-3 mb-2 rounded-md bg-muted/40 px-3 py-2 text-xs text-muted-foreground"
    >
      流水账式录入：选日期、填报销人、选分类、写摘要和金额即可。零星采购选「采购」，机械维修/机械用油选「机械」，车辆或一般加油选「加油/车辆」，审批后统一进入应付台账付款。
    </div>
    <Form class="mx-3" />
    <div class="mx-3 mt-2">
      <div class="mb-2 flex items-center justify-between gap-2">
        <div class="text-sm font-medium">
          支付截图/票据
          <span class="ml-1 text-xs font-normal text-muted-foreground">
            建议上传，审批前必须上传（支持多张）
          </span>
        </div>
        <Upload
          accept="image/*"
          :custom-request="handleAiExtract"
          :disabled="extracting || uploading"
          :show-upload-list="false"
        >
          <Button
            size="small"
            type="primary"
            ghost
            :loading="extracting"
            :disabled="uploading"
          >
            {{ extracting ? 'AI 识别中...' : 'AI 识图自动填表' }}
          </Button>
        </Upload>
      </div>
      <div class="flex flex-wrap items-center gap-2">
        <Image.PreviewGroup>
          <div
            v-for="(url, index) in proofImages"
            :key="url"
            class="relative h-20 w-20 overflow-hidden rounded-md border border-border"
          >
            <Image
              :height="80"
              :src="url"
              :width="80"
              class="h-full w-full object-cover"
            />
            <button
              type="button"
              title="删除"
              class="absolute right-1 top-1 z-10 rounded bg-black/60 px-1 text-xs text-white hover:bg-red-500"
              @click.stop="removeProofImage(index)"
            >
              ×
            </button>
          </div>
        </Image.PreviewGroup>
        <Upload
          accept="image/*"
          :custom-request="handleUpload"
          :disabled="uploading"
          :show-upload-list="false"
        >
          <div
            class="flex h-20 w-20 cursor-pointer flex-col items-center justify-center rounded-md border border-dashed border-border text-muted-foreground hover:border-primary hover:text-primary"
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
