<script lang="ts" setup>
import type { PayableSourceDetailPayload } from './source-detail/types';

import { computed, ref } from 'vue';

import { useVbenDrawer } from '@vben/common-ui';

import { Spin } from 'ant-design-vue';

import { getPayableSourceTypeLabel } from '../../payment-helpers';
import DocFlowTimeline from '../../../shared/doc-flow-timeline.vue';
import { resolveSourceDetailComponent } from './source-detail';

const payload = ref<PayableSourceDetailPayload>();
const loading = ref(false);

const sourceType = computed(() => payload.value?.sourceType ?? '');
const detailComponent = computed(() =>
  resolveSourceDetailComponent(sourceType.value),
);
const drawerTitle = computed(() => {
  const sourceName = getPayableSourceTypeLabel(sourceType.value) || '来源单据';
  return `${sourceName}详情${payload.value?.sourceNo ? ` - ${payload.value.sourceNo}` : ''}`;
});

const [Drawer, drawerApi] = useVbenDrawer({
  appendToMain: true,
  class: 'w-[min(1120px,94vw)]!',
  closeOnClickModal: true,
  showConfirmButton: false,
  contentClass: 'overflow-y-auto p-4',
  onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      payload.value = undefined;
      loading.value = false;
      drawerApi.unlock();
      return;
    }
    const data = drawerApi.getData() as PayableSourceDetailPayload | undefined;
    if (!data?.sourceId || !data.sourceType) {
      return;
    }
    payload.value = data;
  },
});

function handleLoadingChange(isLoading: boolean) {
  loading.value = isLoading;
  if (isLoading) {
    drawerApi.lock();
  } else {
    drawerApi.unlock();
  }
}
</script>

<template>
  <Drawer :title="drawerTitle">
    <Spin :spinning="loading">
      <DocFlowTimeline
        v-if="payload?.sourceId && payload?.sourceType"
        :doc-id="payload.sourceId"
        :doc-type="payload.sourceType"
        @navigate="drawerApi.close()"
      />
      <component
        :is="detailComponent"
        v-if="detailComponent && payload?.sourceId"
        :key="`${sourceType}:${payload.sourceId}`"
        :source-id="payload.sourceId"
        :payload="payload"
        @loading-change="handleLoadingChange"
      />
      <div
        v-else-if="!loading"
        class="rounded-md border border-border bg-muted/40 p-6 text-center text-muted-foreground"
      >
        暂无可展示的来源单据详情
      </div>
    </Spin>
  </Drawer>
</template>
