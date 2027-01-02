<script lang="ts" setup>
import type { SensitiveBizType } from '../../../api/erp/sensitive';

import { computed, ref, watch } from 'vue';

import { message } from 'ant-design-vue';

import { revealSensitiveField } from '../../../api/erp/sensitive';
import {
  formatBankCodeForDisplay,
  stripBankCodeSpaces,
} from './bank-code-format';
import {
  maskBankAccountForDisplay,
  maskIdCardForDisplay,
  maskMobileForDisplay,
} from './sensitive-mask';

defineOptions({ name: 'SensitiveText' });

const props = withDefaults(
  defineProps<{
    bizId?: number;
    bizType: SensitiveBizType;
    canReveal?: boolean;
    copyLabel?: string;
    field: string;
    kind: 'bankAccount' | 'idCard' | 'mobile';
    value?: null | string;
  }>(),
  {
    bizId: undefined,
    canReveal: true,
    copyLabel: undefined,
    value: undefined,
  },
);

const revealed = ref(false);
const loading = ref(false);
const plainValue = ref<null | string>(null);

watch(
  () => [props.bizType, props.bizId, props.field, props.value] as const,
  () => {
    revealed.value = false;
    plainValue.value = null;
    loading.value = false;
  },
);

const hasValue = computed(() => Boolean(props.value && props.value.trim()));
const canOperate = computed(
  () => hasValue.value && props.canReveal && Boolean(props.bizId),
);

const displayText = computed(() => {
  if (!hasValue.value) {
    return '-';
  }
  if (revealed.value && plainValue.value) {
    return props.kind === 'bankAccount'
      ? formatBankCodeForDisplay(plainValue.value)
      : plainValue.value;
  }
  if (props.kind === 'bankAccount') {
    return maskBankAccountForDisplay(props.value);
  }
  if (props.kind === 'idCard') {
    return maskIdCardForDisplay(props.value);
  }
  return maskMobileForDisplay(props.value);
});

async function fetchPlainValue(): Promise<null | string> {
  if (plainValue.value !== null) {
    return plainValue.value;
  }
  if (!props.bizId) {
    return null;
  }
  loading.value = true;
  try {
    const res = await revealSensitiveField({
      bizType: props.bizType,
      bizId: props.bizId,
      field: props.field,
    });
    const next = res?.value ?? null;
    plainValue.value = next;
    return next;
  } finally {
    loading.value = false;
  }
}

async function handleToggleReveal() {
  if (loading.value) {
    return;
  }
  if (revealed.value) {
    revealed.value = false;
    return;
  }
  try {
    const val = await fetchPlainValue();
    if (!val) {
      message.warning('暂无可查看的内容');
      return;
    }
    revealed.value = true;
  } catch {
    message.error('无权查看或获取失败');
  }
}

async function handleCopy() {
  if (loading.value) {
    return;
  }
  try {
    const val = await fetchPlainValue();
    if (!val) {
      message.warning('暂无可复制的内容');
      return;
    }
    const raw =
      props.kind === 'bankAccount' ? stripBankCodeSpaces(val) : val.trim();
    await navigator.clipboard.writeText(raw);
    message.success(`已复制${props.copyLabel ?? '内容'}`);
  } catch {
    message.error('复制失败或无权限');
  }
}
</script>

<template>
  <span class="inline-flex items-center gap-1.5">
    <span class="tabular-nums">{{ displayText }}</span>
    <template v-if="canOperate">
      <a
        class="cursor-pointer whitespace-nowrap text-xs text-primary"
        :class="{ 'pointer-events-none opacity-60': loading }"
        @click="handleToggleReveal"
      >
        {{ revealed ? '隐藏' : '查看' }}
      </a>
      <a
        class="cursor-pointer whitespace-nowrap text-xs text-primary"
        :class="{ 'pointer-events-none opacity-60': loading }"
        @click="handleCopy"
      >
        复制
      </a>
    </template>
  </span>
</template>
