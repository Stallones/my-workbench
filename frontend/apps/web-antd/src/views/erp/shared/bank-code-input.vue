<script lang="ts" setup>
import { computed, nextTick, ref } from 'vue';

import { Input } from 'ant-design-vue';

import {
  computeFormattedCaretPos,
  formatBankCodeForDisplay,
  stripBankCodeSpaces,
} from './bank-code-format';

defineOptions({ name: 'BankCodeInput', inheritAttrs: false });

const props = withDefaults(
  defineProps<{
    allowClear?: boolean;
    disabled?: boolean;
    maxlength?: number;
    modelValue?: null | string;
    placeholder?: string;
    value?: null | string;
  }>(),
  {
    allowClear: true,
    disabled: false,
    maxlength: undefined,
    modelValue: undefined,
    placeholder: '',
    value: undefined,
  },
);

const emit = defineEmits<{
  blur: [event: FocusEvent];
  change: [value: string];
  'update:modelValue': [value: string];
  'update:value': [value: string];
}>();

const inputRef = ref<InstanceType<typeof Input>>();

const currentValue = computed(() =>
  props.modelValue === undefined ? props.value : props.modelValue,
);

const displayValue = computed(() =>
  formatBankCodeForDisplay(currentValue.value),
);

function emitRaw(raw: string): void {
  emit('update:modelValue', raw);
  emit('update:value', raw);
  emit('change', raw);
}

async function handleInput(event: Event): Promise<void> {
  const el = event.target as HTMLInputElement | null;
  if (!el) {
    return;
  }
  const currentText = el.value ?? '';
  const caretPos = el.selectionStart ?? currentText.length;
  const nonSpaceBeforeCaret = currentText
    .slice(0, caretPos)
    .replaceAll(/\s+/g, '').length;

  let raw = stripBankCodeSpaces(currentText);
  let boundedBeforeCaret = nonSpaceBeforeCaret;
  if (props.maxlength && props.maxlength > 0 && raw.length > props.maxlength) {
    raw = raw.slice(0, props.maxlength);
    boundedBeforeCaret = Math.min(nonSpaceBeforeCaret, props.maxlength);
  }

  emitRaw(raw);

  await nextTick();
  const formatted = formatBankCodeForDisplay(raw);
  const nativeInput =
    ((inputRef.value as { input?: HTMLInputElement } | undefined)?.input) ?? el;
  if (nativeInput.value !== formatted) {
    nativeInput.value = formatted;
  }
  if (document.activeElement === nativeInput) {
    const nextCaret = computeFormattedCaretPos(boundedBeforeCaret);
    nativeInput.setSelectionRange(nextCaret, nextCaret);
  }
}

function handleChange(event: Event): void {
  // 处理点击 allowClear 清空按钮（不触发 input 事件）
  const el = event.target as HTMLInputElement | null;
  if (el && el.value === '' && stripBankCodeSpaces(currentValue.value) !== '') {
    emitRaw('');
  }
}

function handleBlur(event: FocusEvent): void {
  emit('blur', event);
}
</script>

<template>
  <Input
    ref="inputRef"
    v-bind="$attrs"
    :allow-clear="allowClear"
    :disabled="disabled"
    :placeholder="placeholder"
    :value="displayValue"
    class="w-full tabular-nums"
    @blur="handleBlur"
    @change="handleChange"
    @input="handleInput"
  />
</template>
