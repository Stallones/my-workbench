<script lang="ts" setup>
import { computed } from 'vue';

import { getNumericToneClass } from '#/adapter/vxe-table';

interface Props {
  digits?: number;
  positiveColor?: boolean;
  prefix?: string;
  value?: null | number | string;
}

const props = withDefaults(defineProps<Props>(), {
  digits: 2,
  positiveColor: false,
  prefix: '',
  value: undefined,
});

const parsedValue = computed<number | undefined>(() => {
  const raw = props.value;
  if (raw === null || raw === undefined || raw === '') {
    return undefined;
  }
  const num =
    typeof raw === 'string'
      ? raw.trim() === ''
        ? Number.NaN
        : Number(raw.replaceAll(',', '').trim())
      : Number(raw);
  return Number.isFinite(num) ? num : undefined;
});

const toneClass = computed(() =>
  getNumericToneClass(parsedValue.value, {
    positiveColor: props.positiveColor,
  }),
);

const displayText = computed(() => {
  const num = parsedValue.value;
  if (num === undefined) {
    return '-';
  }
  const formatter = new Intl.NumberFormat('zh-CN', {
    minimumFractionDigits: props.digits,
    maximumFractionDigits: props.digits,
  });
  if (num < 0) {
    return `-${props.prefix}${formatter.format(Math.abs(num))}`;
  }
  return `${props.prefix}${formatter.format(num)}`;
});
</script>

<template>
  <span :class="toneClass">{{ displayText }}</span>
</template>
