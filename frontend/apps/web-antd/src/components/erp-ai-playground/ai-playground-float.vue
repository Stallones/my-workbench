<script lang="ts" setup>
import { computed, ref, watch } from 'vue';

import { useAccess } from '@vben/access';

import { Button, Drawer, Tooltip } from 'ant-design-vue';

import TestChatPanel from '#/views/erp/ai/model-config/modules/test-chat-panel.vue';

defineOptions({ name: 'AiPlaygroundFloat' });

const { hasAccessByCodes } = useAccess();
const canUsePlayground = computed(
  () =>
    hasAccessByCodes(['erp:ai-model:test']) ||
    hasAccessByCodes(['erp:ai-model:query']),
);

const open = ref(false);
const hasOpened = ref(false);
const chatPanelRef = ref<InstanceType<typeof TestChatPanel>>();

watch(open, (val) => {
  if (val) {
    hasOpened.value = true;
    void chatPanelRef.value?.refreshMenu();
  }
});
</script>

<template>
  <template v-if="canUsePlayground">
    <Tooltip
      v-if="!open"
      placement="left"
      title="打开 AI 链路测试台（仅测试环境显示，上线后隐藏）"
    >
      <Button
        type="primary"
        shape="round"
        size="large"
        class="!fixed right-5 bottom-8 z-[1000] shadow-lg"
        @click="open = true"
      >
        AI 测试台
      </Button>
    </Tooltip>

    <Drawer
      v-model:open="open"
      placement="right"
      :width="460"
      :mask="false"
      :closable="false"
      :destroy-on-close="false"
      :header-style="{ display: 'none' }"
      :body-style="{ padding: '0', height: '100%' }"
    >
      <TestChatPanel
        v-if="hasOpened"
        ref="chatPanelRef"
        show-close
        @close="open = false"
      />
    </Drawer>
  </template>
</template>
