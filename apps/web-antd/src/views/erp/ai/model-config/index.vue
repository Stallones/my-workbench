<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpAiApi } from '#/api/erp/ai';

import { ref } from 'vue';

import { Page, useVbenModal } from '@vben/common-ui';
import { formatDateTime } from '@vben/utils';

import { Button, message, Tag, Tooltip } from 'ant-design-vue';

import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  deleteModelConfig,
  getModelConfigPage,
  setDefaultModelConfig,
  testModelConnection,
} from '#/api/erp/ai';
import { $t } from '#/locales';

import {
  getProviderMeta,
  getStatusMeta,
  getTestStatusMeta,
  useGridColumns,
  useGridFormSchema,
} from './data';
import FormModalComponent from './modules/form.vue';
import TestChatPanel from './modules/test-chat-panel.vue';

defineOptions({ name: 'ErpAiModelConfig' });

const showTestPanel = ref(true);
const chatPanelRef = ref<InstanceType<typeof TestChatPanel>>();

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: FormModalComponent,
  destroyOnClose: true,
});

function handleRefresh() {
  void gridApi.query();
  void chatPanelRef.value?.refreshMenu();
}

function handleCreate() {
  formModalApi.setData(undefined).open();
}

function handleEdit(row: ErpAiApi.ModelConfig) {
  if (!row.id) {
    return;
  }
  formModalApi.setData({ id: row.id }).open();
}

async function handleTest(row: ErpAiApi.ModelConfig) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: `正在测试 ${row.name} 连通性...`,
    duration: 0,
  });
  try {
    const result = await testModelConnection(row.id);
    if (result.success) {
      message.success(
        `连通成功（${result.latencyMs ?? 0}ms）：${result.message || '响应正常'}`,
      );
    } else {
      message.error(
        `连接失败（${result.latencyMs ?? 0}ms）：${result.message || '请检查地址或密钥'}`,
      );
    }
    handleRefresh();
  } finally {
    hideLoading();
  }
}

async function handleSetDefault(row: ErpAiApi.ModelConfig) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: `正在设置 ${row.name} 为默认模型...`,
    duration: 0,
  });
  try {
    await setDefaultModelConfig(row.id);
    message.success('已设为全局默认模型（同时服务文本对话与图片识图）');
    handleRefresh();
  } finally {
    hideLoading();
  }
}

async function handleDelete(row: ErpAiApi.ModelConfig) {
  if (!row.id) {
    return;
  }
  const hideLoading = message.loading({
    content: $t('ui.actionMessage.deleting', [row.name]),
    duration: 0,
  });
  try {
    await deleteModelConfig(row.id);
    message.success($t('ui.actionMessage.deleteSuccess', [row.name]));
    handleRefresh();
  } finally {
    hideLoading();
  }
}

const [Grid, gridApi] = useVbenVxeGrid({
  formOptions: {
    schema: useGridFormSchema(),
  },
  gridOptions: {
    columns: useGridColumns(),
    height: 'auto',
    keepSource: true,
    proxyConfig: {
      ajax: {
        query: async ({ page }, formValues) => {
          return await getModelConfigPage({
            pageNo: page.currentPage,
            pageSize: page.pageSize,
            ...formValues,
          });
        },
      },
    },
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    toolbarConfig: {
      refresh: true,
      search: true,
    },
  } as VxeTableGridOptions<ErpAiApi.ModelConfig>,
});
</script>

<template>
  <Page auto-content-height>
    <FormModal @success="handleRefresh" />
    <div class="flex h-full gap-3 overflow-hidden">
      <div class="h-full min-w-0 flex-1">
        <Grid table-title="AI 模型配置">
          <template #toolbar-tools>
            <div class="flex items-center gap-2">
              <TableAction
                :actions="[
                  {
                    label: $t('ui.actionTitle.create', ['模型配置']),
                    type: 'primary',
                    icon: ACTION_ICON.ADD,
                    auth: ['erp:ai-model:create'],
                    onClick: handleCreate,
                  },
                ]"
              />
              <Button @click="showTestPanel = !showTestPanel">
                {{ showTestPanel ? '收起测试台' : '展开测试台' }}
              </Button>
            </div>
          </template>

          <template #provider="{ row }">
            <Tag :color="getProviderMeta(row.provider).color">
              {{ getProviderMeta(row.provider).label }}
            </Tag>
          </template>

          <template #isDefault="{ row }">
            <Tag v-if="row.isDefault" color="gold">默认模型</Tag>
            <span v-else class="text-xs text-muted-foreground">-</span>
          </template>

          <template #status="{ row }">
            <Tag :color="getStatusMeta(row.status).color">
              {{ getStatusMeta(row.status).label }}
            </Tag>
          </template>

          <template #lastTest="{ row }">
            <div class="flex flex-col gap-0.5 py-1">
              <div class="flex items-center gap-1.5">
                <Tag :color="getTestStatusMeta(row.lastTestStatus).color">
                  {{ getTestStatusMeta(row.lastTestStatus).label }}
                </Tag>
                <span
                  v-if="row.lastTestTime"
                  class="text-xs text-muted-foreground"
                >
                  {{ formatDateTime(row.lastTestTime) }}
                </span>
              </div>
              <Tooltip v-if="row.lastTestMessage" :title="row.lastTestMessage">
                <span class="max-w-56 truncate text-xs text-muted-foreground">
                  {{ row.lastTestMessage }}
                </span>
              </Tooltip>
            </div>
          </template>

          <template #actions="{ row }">
            <TableAction
              :actions="[
                {
                  label: '测试连通',
                  type: 'link',
                  auth: ['erp:ai-model:test'],
                  onClick: handleTest.bind(null, row),
                },
                {
                  label: '设为默认',
                  type: 'link',
                  auth: ['erp:ai-model:update'],
                  ifShow: () => !row.isDefault,
                  popConfirm: {
                    title: `确认将「${row.name}」设为全局默认模型吗？`,
                    confirm: handleSetDefault.bind(null, row),
                  },
                },
                {
                  label: $t('common.edit'),
                  type: 'link',
                  icon: ACTION_ICON.EDIT,
                  auth: ['erp:ai-model:update'],
                  onClick: handleEdit.bind(null, row),
                },
                {
                  label: $t('common.delete'),
                  type: 'link',
                  danger: true,
                  icon: ACTION_ICON.DELETE,
                  auth: ['erp:ai-model:delete'],
                  popConfirm: {
                    title: $t('ui.actionMessage.deleteConfirm', [row.name]),
                    confirm: handleDelete.bind(null, row),
                  },
                },
              ]"
            />
          </template>
        </Grid>
      </div>

      <div
        v-show="showTestPanel"
        class="h-full w-[420px] shrink-0 xl:w-[460px]"
      >
        <TestChatPanel ref="chatPanelRef" />
      </div>
    </div>
  </Page>
</template>
