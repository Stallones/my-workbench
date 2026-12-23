<script lang="ts" setup>
import type { UploadRequestOption } from 'ant-design-vue/es/vc-upload/interface';

import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, ref } from 'vue';

import { useVbenDrawer } from '@vben/common-ui';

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
  buildReimburseClaimantPayload,
  DEFAULT_REIMBURSE_CLAIMANT_TYPE,
  normalizeReimburseClaimantType,
  THIRD_PARTY_CLAIMANT_TYPE,
} from '../claimant';
import {
  getExpenseCategoryOptions,
  isMachineExpenseCategory,
  useReimburseFormSchema,
} from '../data';

interface ReimburseFormData {
  defaultClaimantId?: number;
  defaultClaimantName?: string;
  defaultClaimantType?: string;
  defaultPayWithSalary?: boolean;
  defaultProjectId?: number;
  fixedExpenseCategory?: string;
  id?: number;
  unassignedProject?: boolean;
}

interface ClaimantOption {
  label: string;
  value: number;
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
const claimantOptionsByType = ref<Record<string, ClaimantOption[]>>({
  EMPLOYEE: [],
  OTHER: [],
  TEAM: [],
  WORKER: [],
});

function getClaimantOptions(type?: string): ClaimantOption[] {
  const normalized = normalizeReimburseClaimantType(type);
  return claimantOptionsByType.value[normalized] ?? [];
}

/** 加载工人/班组/员工候选档案，档案报销人始终按编号提交 */
async function loadClaimantCandidates() {
  const [workers, teams, users] = await Promise.all([
    getWorkerSimpleList().catch(() => []),
    getTeamSimpleList().catch(() => []),
    getSimpleUserList().catch(() => []),
  ]);
  const options: Record<string, ClaimantOption[]> = {
    EMPLOYEE: [],
    OTHER: [],
    TEAM: [],
    WORKER: [],
  };
  const appendOptions = (
    type: string,
    items: Array<{ id?: number; name?: string; no?: string }>,
  ) => {
    const seenIds = new Set<number>();
    for (const item of items) {
      const id = Number(item.id);
      const name = item.name?.trim();
      if (!Number.isFinite(id) || id <= 0 || !name || seenIds.has(id)) {
        continue;
      }
      seenIds.add(id);
      const no = item.no?.trim();
      options[type]?.push({
        label: no ? `${name}（${no}）` : name,
        value: id,
      });
    }
  };
  appendOptions(
    'WORKER',
    workers.map((item) => ({
      id: item.id,
      name: item.name,
      no: item.no,
    })),
  );
  appendOptions(
    'TEAM',
    teams.map((item) => ({
      id: item.id,
      name: item.name,
    })),
  );
  appendOptions(
    'EMPLOYEE',
    users.map((item) => ({
      id: item.id,
      name: item.nickname,
    })),
  );
  claimantOptionsByType.value = options;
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
  schema: useReimburseFormSchema(),
  showDefaultActions: false,
  handleValuesChange: (values, changedFields) => {
    if (initializing.value) {
      return;
    }
    if (changedFields.includes('claimantType')) {
      syncClaimantOptions(values.claimantType);
      const patch: Record<string, any> = {};
      if (values.claimantId !== undefined) {
        patch.claimantId = undefined;
      }
      if (values.claimantType !== 'WORKER' && values.payWithSalary) {
        patch.payWithSalary = false;
      }
      if (Object.keys(patch).length > 0) {
        void setValuesSilently(patch);
      }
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

function syncClaimantOptions(type?: string) {
  formApi.updateSchema([
    {
      fieldName: 'claimantId',
      componentProps: {
        options: getClaimantOptions(type),
      },
    },
  ]);
}

const [Drawer, drawerApi] = useVbenDrawer({
  appendToMain: false,
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    const values = await formApi.getValues();
    const claimantResult = buildReimburseClaimantPayload(
      values.claimantType,
      values.claimantId,
      values.claimantName,
    );
    if (!claimantResult.success) {
      message.error(claimantResult.error);
      return;
    }
    const { claimantId, claimantName, claimantType } =
      claimantResult.payload;
    const payWithSalary =
      claimantType === 'WORKER' ? Boolean(values.payWithSalary) : false;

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
    drawerApi.lock();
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
        reimburseDate: values.expenseDate,
      };
      if (formData.value?.id) {
        data.id = formData.value.id;
        await updateReimburse(data);
      } else {
        await createReimburse(data);
      }
      await drawerApi.close();
      emit('success');
      message.success($t('ui.actionMessage.operationSuccess'));
    } finally {
      drawerApi.unlock();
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
    const data = drawerApi.getData() as ReimburseFormData;
    config.value = data ?? {};
    await loadClaimantCandidates();
    if (!data?.id) {
      formData.value = undefined;
      const defaultClaimantType = data?.defaultClaimantType
        ? normalizeReimburseClaimantType(data.defaultClaimantType)
        : DEFAULT_REIMBURSE_CLAIMANT_TYPE;
      initializing.value = true;
      try {
        await formApi.reset();
        await formApi.setValues({
          claimantType: defaultClaimantType,
          claimantId:
            defaultClaimantType === THIRD_PARTY_CLAIMANT_TYPE
              ? undefined
              : data?.defaultClaimantId,
          claimantName:
            defaultClaimantType === THIRD_PARTY_CLAIMANT_TYPE
              ? (data?.defaultClaimantName ?? '')
              : undefined,
          expenseDate: dayjs().format('YYYY-MM-DD'),
          expenseCategory: data?.fixedExpenseCategory ?? 'OTHER',
          machineId: undefined,
          allowIncludedOverride: false,
          payWithSalary:
            defaultClaimantType === 'WORKER' &&
            Boolean(data?.defaultPayWithSalary),
          projectId: data?.unassignedProject
            ? undefined
            : data?.defaultProjectId,
        });
        syncClaimantOptions(defaultClaimantType);
        if (!data?.unassignedProject && !data?.defaultProjectId) {
          await applyDefaultProjectToForm(formApi);
        }
      } finally {
        initializing.value = false;
      }
      proofImages.value = [];
      return;
    }
    drawerApi.lock();
    try {
      const detail = await getReimburse(data.id);
      formData.value = detail;
      const primaryItem = detail.items?.[0];
      const claimantType = normalizeReimburseClaimantType(
        detail.claimantType || detail.applicantType,
      );
      initializing.value = true;
      await formApi.setValues({
        ...detail,
        claimantType,
        claimantId:
          claimantType === THIRD_PARTY_CLAIMANT_TYPE
            ? undefined
            : (detail.claimantId ?? detail.applicantId),
        claimantName:
          claimantType === THIRD_PARTY_CLAIMANT_TYPE
            ? (detail.claimantName || detail.applicantName || '')
            : undefined,
        expenseDate:
          toDateString(detail.expenseDate) ??
          toDateString(detail.reimburseDate) ??
          dayjs().format('YYYY-MM-DD'),
        expenseCategory: detail.expenseCategory ?? 'OTHER',
        machineId: primaryItem?.machineId ?? undefined,
        allowIncludedOverride: Boolean(primaryItem?.allowIncludedOverride),
        summary: detail.summary,
        amount: detail.amount,
        payWithSalary:
          claimantType === 'WORKER' && Boolean(detail.payWithSalary),
        remark: detail.remark || primaryItem?.remark || '',
      });
      syncClaimantOptions(claimantType);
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
      drawerApi.unlock();
    }
  },
});
</script>

<template>
  <Drawer :title="getTitle" class="w-[780px] max-w-[92vw]">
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
      流水账式录入：选日期、选报销人类型并填写报销人、选分类、写摘要和金额即可；第三方人员切到「第三方人员」后手写姓名。零星采购选「采购」，机械维修/机械用油选「机械」，车辆或一般加油选「加油/车辆」，审批后统一进入应付台账付款。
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
  </Drawer>
</template>
