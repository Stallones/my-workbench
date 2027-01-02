<script lang="ts" setup>
import type { UploadRequestOption } from 'ant-design-vue/es/vc-upload/interface';

import type { ErpAccountApi } from '#/api/erp/finance/account';

import { computed, reactive, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import {
  AutoComplete,
  Button,
  DatePicker,
  Form,
  FormItem,
  Image,
  Input,
  InputNumber,
  message,
  RadioButton,
  RadioGroup,
  Select,
  Tag,
  Textarea,
  Upload,
} from 'ant-design-vue';
import dayjs from 'dayjs';

import {
  createAccountTransfer,
  getAccountBalanceList,
  getAccountSimpleList,
} from '#/api/erp/finance/account';
import { uploadFile } from '#/api/infra/file';
import { formatMoney } from '#/views/erp/construction/finance/constants';
import SensitiveText from '#/views/erp/shared/sensitive-text.vue';

import {
  amountToChineseUpper,
  formatAccountBankSubtitle,
  formatBankAccountNo,
  getTransferFlowTag,
  inferCrossBank,
  isReceiptImageUrl,
  TRANSFER_PURPOSE_OPTIONS,
} from '../bank-helpers';

const emit = defineEmits(['success']);

const accounts = ref<ErpAccountApi.Account[]>([]);
const balanceMap = ref<Record<number, number>>({});
const loadingAccounts = ref(false);
const uploading = ref(false);
const receiptUrls = ref<string[]>([]);
/** 用户是否手动指定了同行/跨行（未指定时按双方开户行自动推导） */
const crossBankOverride = ref<boolean | undefined>(undefined);

const formState = reactive<{
  amount?: number;
  bankTxnNo?: string;
  feeAmount?: number;
  fromAccountId?: number;
  purpose?: string;
  remark?: string;
  toAccountId?: number;
  transferDate: string;
}>({
  fromAccountId: undefined,
  toAccountId: undefined,
  transferDate: dayjs().format('YYYY-MM-DD'),
  amount: undefined,
  feeAmount: undefined,
  purpose: undefined,
  bankTxnNo: undefined,
  remark: undefined,
});

const accountMap = computed(() => {
  const map: Record<number, ErpAccountApi.Account> = {};
  for (const item of accounts.value) {
    if (item.id !== undefined) {
      map[item.id] = item;
    }
  }
  return map;
});

const fromAccount = computed(() =>
  formState.fromAccountId ? accountMap.value[formState.fromAccountId] : undefined,
);
const toAccount = computed(() =>
  formState.toAccountId ? accountMap.value[formState.toAccountId] : undefined,
);
const fromBalance = computed(() =>
  formState.fromAccountId !== undefined
    ? (balanceMap.value[formState.fromAccountId] ?? 0)
    : undefined,
);

const flowTag = computed(() =>
  getTransferFlowTag(fromAccount.value?.accountType, toAccount.value?.accountType),
);

const inferredCrossBank = computed(() =>
  inferCrossBank(fromAccount.value?.bankName, toAccount.value?.bankName),
);

const effectiveCrossBank = computed<boolean | undefined>({
  get: () =>
    crossBankOverride.value === undefined
      ? inferredCrossBank.value
      : crossBankOverride.value,
  set: (val) => {
    crossBankOverride.value = val;
  },
});

const upperAmount = computed(() => amountToChineseUpper(formState.amount));
const totalDeduct = computed(() => {
  const amt = Number(formState.amount ?? 0);
  const fee = Number(formState.feeAmount ?? 0);
  return amt + (Number.isFinite(fee) && fee > 0 ? fee : 0);
});

const isPublicBalanceInsufficient = computed(
  () =>
    fromAccount.value?.accountType !== 'PRIVATE' &&
    fromBalance.value !== undefined &&
    totalDeduct.value > 0 &&
    totalDeduct.value > fromBalance.value,
);

const accountOptions = computed(() =>
  accounts.value.map((account) => {
    const typeLabel = account.accountType === 'PRIVATE' ? '私户' : '公户';
    const sub = formatAccountBankSubtitle(account);
    const label = sub
      ? `${account.name}（${typeLabel} · ${sub}）`
      : `${account.name}（${typeLabel}）`;
    return {
      label,
      value: account.id!,
    };
  }),
);

function filterOption(input: string, option?: { label?: string }) {
  return String(option?.label ?? '')
    .toLowerCase()
    .includes(input.toLowerCase());
}

function filterPurposeOption(input: string, option?: any) {
  return String(option?.value ?? '')
    .toLowerCase()
    .includes(input.toLowerCase());
}

function handleAccountChanged() {
  crossBankOverride.value = undefined;
}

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

async function handleUploadReceipt(options: UploadRequestOption) {
  const file = options.file as File;
  uploading.value = true;
  try {
    const res: any = await uploadFile({ file });
    const fileUrl = typeof res === 'string' ? res : res?.url || res?.data;
    if (!fileUrl) {
      throw new Error('上传失败：未返回文件地址');
    }
    receiptUrls.value.push(fileUrl);
    options.onSuccess?.(res);
    message.success('回单上传成功');
  } catch (error) {
    message.error((error as Error).message || '回单上传失败');
    options.onError?.(error as Error);
  } finally {
    uploading.value = false;
  }
}

function removeReceipt(index: number) {
  receiptUrls.value.splice(index, 1);
}

function resetForm() {
  formState.fromAccountId = undefined;
  formState.toAccountId = undefined;
  formState.transferDate = dayjs().format('YYYY-MM-DD');
  formState.amount = undefined;
  formState.feeAmount = undefined;
  formState.purpose = undefined;
  formState.bankTxnNo = undefined;
  formState.remark = undefined;
  crossBankOverride.value = undefined;
  receiptUrls.value = [];
}

async function loadAccounts() {
  loadingAccounts.value = true;
  try {
    const [list, balances] = await Promise.all([
      getAccountSimpleList(),
      getAccountBalanceList().catch(() => []),
    ]);
    accounts.value = list ?? [];
    const nextBalanceMap: Record<number, number> = {};
    for (const item of balances ?? []) {
      nextBalanceMap[item.accountId] = Number(item.balance ?? 0);
    }
    balanceMap.value = nextBalanceMap;
    // 默认预选默认公户为转出账户
    const defaultPublic = accounts.value.find(
      (item) => item.defaultStatus && item.accountType !== 'PRIVATE',
    );
    if (defaultPublic?.id) {
      formState.fromAccountId = defaultPublic.id;
    }
  } finally {
    loadingAccounts.value = false;
  }
}

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    if (!formState.fromAccountId) {
      message.warning('请选择转出账户');
      return;
    }
    if (!formState.toAccountId) {
      message.warning('请选择转入账户');
      return;
    }
    if (formState.fromAccountId === formState.toAccountId) {
      message.warning('转入账户不能与转出账户相同');
      return;
    }
    if (!formState.transferDate) {
      message.warning('请选择转账日期');
      return;
    }
    if (!formState.amount || Number(formState.amount) <= 0) {
      message.warning('请输入大于 0 的转账金额');
      return;
    }
    if (formState.feeAmount !== undefined && Number(formState.feeAmount) < 0) {
      message.warning('手续费不能为负数');
      return;
    }
    modalApi.lock();
    try {
      await createAccountTransfer({
        fromAccountId: formState.fromAccountId,
        toAccountId: formState.toAccountId,
        transferDate: formState.transferDate,
        amount: Number(formState.amount),
        feeAmount:
          formState.feeAmount !== undefined ? Number(formState.feeAmount) : undefined,
        purpose: formState.purpose?.trim() || undefined,
        bankTxnNo: formState.bankTxnNo?.trim() || undefined,
        crossBank: effectiveCrossBank.value,
        receiptUrls: receiptUrls.value.length > 0 ? [...receiptUrls.value] : undefined,
        remark: formState.remark?.trim() || undefined,
      });
      await modalApi.close();
      emit('success');
      message.success('转账登记成功');
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      return;
    }
    resetForm();
    await loadAccounts();
  },
});
</script>

<template>
  <Modal title="新增账户转账" class="w-[760px] max-w-[94vw]">
    <Form layout="horizontal" :label-col="{ style: { width: '104px' } }">
      <!-- ① 付款人（转出账户） -->
      <div class="mb-4 rounded-lg border border-border overflow-hidden">
        <div
          class="flex items-center justify-between bg-muted/40 px-3 py-2 text-sm font-medium"
        >
          <div class="flex items-center gap-2">
            <span
              class="flex size-5 items-center justify-center rounded-full bg-primary text-xs text-primary-foreground"
            >
              1
            </span>
            <span>请选择付款账户（转出）</span>
          </div>
          <span
            v-if="fromBalance !== undefined"
            class="text-xs font-normal tabular-nums"
            :class="
              isPublicBalanceInsufficient
                ? 'text-destructive font-medium'
                : 'text-muted-foreground'
            "
          >
            当前可用余额：{{ formatMoney(fromBalance) }} 元
          </span>
        </div>
        <div class="p-3">
          <FormItem label="转出账户" required class="!mb-2">
            <Select
              v-model:value="formState.fromAccountId"
              :options="accountOptions"
              :loading="loadingAccounts"
              :filter-option="filterOption"
              allow-clear
              show-search
              placeholder="请选择转出账户"
              @change="handleAccountChanged"
            />
          </FormItem>
          <div
            v-if="fromAccount"
            class="ml-[104px] rounded-md bg-muted/30 px-3 py-2 text-xs text-muted-foreground"
          >
            <div class="flex flex-wrap gap-x-4 gap-y-1">
              <span v-if="fromAccount.accountHolderName">
                户名：{{ fromAccount.accountHolderName }}
              </span>
              <span v-if="fromAccount.bankAccountNo" class="inline-flex items-center gap-1">
                <span>账号：</span>
                <SensitiveText
                  biz-type="ACCOUNT"
                  :biz-id="fromAccount.id"
                  field="bankAccountNo"
                  kind="bankAccount"
                  :value="fromAccount.bankAccountNo"
                  copy-label="付款账号"
                />
              </span>
              <span v-if="fromAccount.bankName">
                开户行：{{ fromAccount.bankName }}
              </span>
              <span v-if="fromAccount.bankBranchName">
                支行：{{ fromAccount.bankBranchName }}
              </span>
              <span v-if="fromAccount.bankProvince || fromAccount.bankCity">
                省市：{{
                  [fromAccount.bankProvince, fromAccount.bankCity]
                    .filter(Boolean)
                    .join(' ')
                }}
              </span>
              <span v-if="fromAccount.bankUnionNo" class="tabular-nums">
                联行号：{{ formatBankAccountNo(fromAccount.bankUnionNo) }}
              </span>
              <span
                v-if="
                  !fromAccount.bankAccountNo &&
                  !fromAccount.bankName &&
                  fromAccount.holderName
                "
              >
                持有人：{{ fromAccount.holderName }}
              </span>
            </div>
          </div>
        </div>
      </div>

      <!-- ② 收款人（转入账户） -->
      <div class="mb-4 rounded-lg border border-border overflow-hidden">
        <div
          class="flex items-center justify-between bg-muted/40 px-3 py-2 text-sm font-medium"
        >
          <div class="flex items-center gap-2">
            <span
              class="flex size-5 items-center justify-center rounded-full bg-primary text-xs text-primary-foreground"
            >
              2
            </span>
            <span>请选择收款账户（转入）</span>
          </div>
          <div class="flex items-center gap-1">
            <Tag v-if="flowTag" :color="flowTag.color" class="!mr-0">
              {{ flowTag.label }}
            </Tag>
          </div>
        </div>
        <div class="p-3">
          <FormItem label="转入账户" required class="!mb-2">
            <Select
              v-model:value="formState.toAccountId"
              :options="accountOptions"
              :loading="loadingAccounts"
              :filter-option="filterOption"
              allow-clear
              show-search
              placeholder="请选择转入账户"
              @change="handleAccountChanged"
            />
          </FormItem>
          <FormItem label="同行/跨行" class="!mb-2">
            <RadioGroup v-model:value="effectiveCrossBank" size="small">
              <RadioButton :value="false">同行</RadioButton>
              <RadioButton :value="true">跨行</RadioButton>
            </RadioGroup>
            <span
              v-if="inferredCrossBank !== undefined"
              class="ml-2 text-xs text-muted-foreground"
            >
              已按双方开户行自动识别
            </span>
          </FormItem>
          <div
            v-if="toAccount"
            class="ml-[104px] rounded-md bg-muted/30 px-3 py-2 text-xs text-muted-foreground"
          >
            <div class="flex flex-wrap items-center gap-x-4 gap-y-1">
              <span v-if="toAccount.accountHolderName">
                户名：{{ toAccount.accountHolderName }}
                <a
                  class="ml-1 text-primary"
                  @click="copyText(toAccount.accountHolderName, '收款户名')"
                >
                  复制
                </a>
              </span>
              <span v-if="toAccount.bankAccountNo" class="inline-flex items-center gap-1">
                <span>账号：</span>
                <SensitiveText
                  biz-type="ACCOUNT"
                  :biz-id="toAccount.id"
                  field="bankAccountNo"
                  kind="bankAccount"
                  :value="toAccount.bankAccountNo"
                  copy-label="收款账号"
                />
              </span>
              <span v-if="toAccount.bankName">
                开户行：{{ toAccount.bankName }}
              </span>
              <span v-if="toAccount.bankBranchName">
                支行：{{ toAccount.bankBranchName }}
              </span>
              <span v-if="toAccount.bankProvince || toAccount.bankCity">
                省市：{{
                  [toAccount.bankProvince, toAccount.bankCity]
                    .filter(Boolean)
                    .join(' ')
                }}
              </span>
              <span v-if="toAccount.bankUnionNo" class="tabular-nums">
                联行号：{{ formatBankAccountNo(toAccount.bankUnionNo) }}
              </span>
              <span
                v-if="
                  !toAccount.bankAccountNo &&
                  !toAccount.bankName &&
                  toAccount.holderName
                "
              >
                持有人：{{ toAccount.holderName }}
              </span>
            </div>
          </div>
        </div>
      </div>

      <!-- ③ 交易金额及网银要素 -->
      <div class="rounded-lg border border-border overflow-hidden">
        <div
          class="flex items-center gap-2 bg-muted/40 px-3 py-2 text-sm font-medium"
        >
          <span
            class="flex size-5 items-center justify-center rounded-full bg-primary text-xs text-primary-foreground"
          >
            3
          </span>
          <span>请填写交易金额及网银信息</span>
        </div>
        <div class="grid grid-cols-1 gap-x-4 p-3 md:grid-cols-2">
          <FormItem label="转账金额" required class="!mb-2">
            <InputNumber
              v-model:value="formState.amount"
              class="!w-full"
              :precision="2"
              :step="100"
              :min="0.01"
              placeholder="单位：元"
            />
          </FormItem>
          <FormItem label="手续费" class="!mb-2">
            <InputNumber
              v-model:value="formState.feeAmount"
              class="!w-full"
              :precision="2"
              :step="1"
              :min="0"
              placeholder="选填，默认 0"
            />
          </FormItem>
          <div class="col-span-full mb-3 ml-[104px] flex flex-wrap gap-x-6 text-xs">
            <span v-if="upperAmount" class="text-primary font-medium">
              大写金额：{{ upperAmount }}
            </span>
            <span v-if="totalDeduct > 0 && Number(formState.feeAmount ?? 0) > 0" class="text-muted-foreground tabular-nums">
              转出账户实扣合计：{{ formatMoney(totalDeduct) }} 元
            </span>
            <span
              v-if="isPublicBalanceInsufficient"
              class="text-destructive"
            >
              余额不足（含手续费）
            </span>
          </div>
          <FormItem label="转账日期" required class="!mb-3">
            <DatePicker
              v-model:value="formState.transferDate"
              class="!w-full"
              value-format="YYYY-MM-DD"
              format="YYYY-MM-DD"
              placeholder="请选择转账日期"
            />
          </FormItem>
          <FormItem label="用途" class="!mb-3">
            <AutoComplete
              v-model:value="formState.purpose"
              :options="TRANSFER_PURPOSE_OPTIONS"
              :filter-option="filterPurposeOption"
              allow-clear
              placeholder="如：劳务费 / 备用金"
            />
          </FormItem>
          <FormItem label="银行流水号" class="col-span-full !mb-3">
            <Input
              v-model:value="formState.bankTxnNo"
              allow-clear
              placeholder="选填：企业网银回单号或客户方流水号"
            />
          </FormItem>
          <FormItem label="电子回单" class="col-span-full !mb-3">
            <div class="flex flex-wrap items-center gap-2">
              <div
                v-for="(url, index) in receiptUrls"
                :key="url"
                class="group relative flex items-center gap-1 rounded border border-border p-1"
              >
                <Image
                  v-if="isReceiptImageUrl(url)"
                  :src="url"
                  :width="56"
                  :height="56"
                  class="rounded object-cover"
                />
                <a
                  v-else
                  :href="url"
                  target="_blank"
                  rel="noopener noreferrer"
                  class="max-w-[160px] truncate px-2 text-xs text-primary"
                >
                  {{ url.split('/').pop()?.split('?')[0] || '回单文件' }}
                </a>
                <Button
                  type="text"
                  danger
                  size="small"
                  @click="removeReceipt(index)"
                >
                  删除
                </Button>
              </div>
              <Upload
                :custom-request="handleUploadReceipt"
                :disabled="uploading"
                :show-upload-list="false"
                accept="image/*,.pdf"
              >
                <Button :loading="uploading" size="small">
                  上传回单/截图
                </Button>
              </Upload>
            </div>
          </FormItem>
          <FormItem label="备注" class="col-span-full !mb-0">
            <Textarea
              v-model:value="formState.remark"
              :rows="2"
              placeholder="选填"
            />
          </FormItem>
        </div>
      </div>
    </Form>
  </Modal>
</template>
