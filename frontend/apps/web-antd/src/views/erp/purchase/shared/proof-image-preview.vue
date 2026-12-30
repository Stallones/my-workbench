<script lang="ts" setup>
import { computed } from 'vue';

import { Image } from 'ant-design-vue';

defineOptions({ name: 'PurchaseProofImagePreview' });

const props = withDefaults(
  defineProps<{
    fallbackUrl?: string;
    maxVisible?: number;
    size?: number;
    urls?: string[];
  }>(),
  {
    fallbackUrl: undefined,
    maxVisible: undefined,
    size: 72,
    urls: () => [],
  },
);

function isImageUrl(url?: string) {
  if (!url) {
    return false;
  }
  return /\.(png|jpe?g|gif|webp|bmp|svg)(\?.*)?(#.*)?$/i.test(url);
}

function getFileLabel(url: string) {
  const path = url.split('?')[0]?.split('#')[0] ?? url;
  const seg = path.split('/').pop();
  if (!seg) {
    return '查看附件';
  }
  try {
    return decodeURIComponent(seg);
  } catch {
    return seg;
  }
}

const mergedUrls = computed(() => {
  const list = (props.urls ?? []).map((u) => u?.trim()).filter(Boolean) as string[];
  if (list.length > 0) {
    return [...new Set(list)];
  }
  const fallback = props.fallbackUrl?.trim();
  return fallback ? [fallback] : [];
});

const imageUrls = computed(() => mergedUrls.value.filter((url) => isImageUrl(url)));
const visibleImageUrls = computed(() => {
  if (
    props.maxVisible !== undefined &&
    props.maxVisible >= 0 &&
    imageUrls.value.length > props.maxVisible
  ) {
    return imageUrls.value.slice(0, props.maxVisible);
  }
  return imageUrls.value;
});
const hiddenImageUrls = computed(() => {
  if (
    props.maxVisible !== undefined &&
    props.maxVisible >= 0 &&
    imageUrls.value.length > props.maxVisible
  ) {
    return imageUrls.value.slice(props.maxVisible);
  }
  return [];
});
const fileUrls = computed(() => mergedUrls.value.filter((url) => !isImageUrl(url)));
</script>

<template>
  <div v-if="mergedUrls.length > 0" class="flex flex-wrap items-center gap-1.5">
    <Image.PreviewGroup v-if="imageUrls.length > 0">
      <Image
        v-for="url in visibleImageUrls"
        :key="url"
        :src="url"
        :width="size"
        :height="size"
        class="rounded-md border border-border object-cover"
      />
      <Image
        v-for="url in hiddenImageUrls"
        :key="url"
        :src="url"
        class="hidden"
      />
    </Image.PreviewGroup>
    <span
      v-if="hiddenImageUrls.length > 0"
      class="text-xs text-muted-foreground tabular-nums"
    >
      +{{ hiddenImageUrls.length }}
    </span>
    <a
      v-for="url in fileUrls"
      :key="url"
      :href="url"
      target="_blank"
      rel="noopener noreferrer"
      class="text-xs text-primary underline"
    >
      {{ getFileLabel(url) }}
    </a>
  </div>
  <span v-else class="text-muted-foreground">-</span>
</template>
