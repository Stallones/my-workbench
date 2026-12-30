<script lang="ts" setup>
import type { UploadRequestOption } from 'ant-design-vue/es/vc-upload/interface';

import { computed, ref } from 'vue';

import { Image, message, Upload } from 'ant-design-vue';

import { uploadFile } from '#/api/infra/file';

defineOptions({ name: 'PurchaseProofImageUpload' });

const props = withDefaults(
  defineProps<{
    disabled?: boolean;
    hint?: string;
    modelValue?: string[];
  }>(),
  {
    disabled: false,
    hint: '选填，支持多张图片，点击缩略图预览',
    modelValue: () => [],
  },
);

const emit = defineEmits<{
  'update:modelValue': [urls: string[]];
}>();

const uploading = ref(false);

const urls = computed(() => props.modelValue ?? []);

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
    return '附件';
  }
  try {
    return decodeURIComponent(seg);
  } catch {
    return seg;
  }
}

async function handleUpload(options: UploadRequestOption) {
  const file = options.file as File;
  uploading.value = true;
  try {
    const res: any = await uploadFile({ file });
    const fileUrl = typeof res === 'string' ? res : res?.url || res?.data;
    if (!fileUrl) {
      throw new Error('上传失败：未返回文件地址');
    }
    const next = urls.value.includes(fileUrl)
      ? [...urls.value]
      : [...urls.value, fileUrl];
    emit('update:modelValue', next);
    options.onSuccess?.(res);
  } catch (error) {
    message.error((error as Error).message || '上传失败');
    options.onError?.(error as Error);
  } finally {
    uploading.value = false;
  }
}

function removeUrl(index: number) {
  const next = [...urls.value];
  next.splice(index, 1);
  emit('update:modelValue', next);
}

const imageItems = computed(() =>
  urls.value
    .map((url, index) => ({ url, index }))
    .filter((item) => isImageUrl(item.url)),
);

const fileItems = computed(() =>
  urls.value
    .map((url, index) => ({ url, index }))
    .filter((item) => !isImageUrl(item.url)),
);
</script>

<template>
  <div class="flex flex-col gap-1.5">
    <div v-if="hint" class="text-[11px] text-muted-foreground">
      {{ hint }}
    </div>
    <div class="flex flex-wrap items-center gap-2">
      <Image.PreviewGroup v-if="imageItems.length > 0">
        <div
          v-for="item in imageItems"
          :key="`${item.url}-${item.index}`"
          class="relative h-20 w-20 overflow-hidden rounded-md border border-border bg-muted/20"
        >
          <Image
            :height="80"
            :src="item.url"
            :width="80"
            class="h-full w-full object-cover"
          />
          <button
            v-if="!disabled"
            type="button"
            title="删除"
            class="absolute right-1 top-1 z-10 rounded bg-black/60 px-1 text-xs leading-tight text-white hover:bg-red-500"
            @click.stop="removeUrl(item.index)"
          >
            ×
          </button>
        </div>
      </Image.PreviewGroup>

      <div
        v-for="item in fileItems"
        :key="`file-${item.url}-${item.index}`"
        class="flex h-20 max-w-[180px] flex-col justify-between rounded-md border border-border bg-muted/20 p-2 text-xs"
      >
        <a
          :href="item.url"
          target="_blank"
          rel="noopener noreferrer"
          class="line-clamp-2 break-all text-primary underline"
          :title="getFileLabel(item.url)"
        >
          {{ getFileLabel(item.url) }}
        </a>
        <button
          v-if="!disabled"
          type="button"
          class="self-end text-[11px] text-destructive hover:underline"
          @click="removeUrl(item.index)"
        >
          删除
        </button>
      </div>

      <Upload
        v-if="!disabled"
        accept="image/*"
        :custom-request="handleUpload"
        :disabled="uploading"
        :show-upload-list="false"
      >
        <div
          class="flex h-20 w-20 cursor-pointer flex-col items-center justify-center rounded-md border border-dashed border-border text-muted-foreground transition-colors hover:border-primary hover:text-primary"
        >
          <span class="text-2xl leading-none">+</span>
          <span class="mt-1 text-xs">{{ uploading ? '上传中' : '上传' }}</span>
        </div>
      </Upload>
    </div>
  </div>
</template>
