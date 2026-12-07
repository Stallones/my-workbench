<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpAiApi } from '#/api/erp/ai';

import { computed, onMounted, reactive, ref } from 'vue';

import { useAccess } from '@vben/access';
import { confirm, Page, useVbenDrawer } from '@vben/common-ui';
import { formatDateTime } from '@vben/utils';

import {
  Alert,
  Badge,
  Button,
  Empty,
  Form,
  Input,
  List,
  message,
  Modal,
  Popconfirm,
  Segmented,
  Select,
  Spin,
  Table,
  Tag,
} from 'ant-design-vue';
import dayjs from 'dayjs';

import {
  getMemoryContent,
  getMemoryScopes,
  saveMemoryContent,
} from '#/api/erp/ai';

import {
  MEMORY_SECTION_CONFIGS,
  parseMemoryMarkdown,
  replaceMemorySectionsInMarkdown,
} from './markdown-helper';
import HistoryDrawer from './modules/history-drawer.vue';

defineOptions({ name: 'ErpAiMemory' });

const { hasAccessByCodes } = useAccess();
const canEdit = computed(() => hasAccessByCodes(['erp:ai-memory:update']));

const scopesLoading = ref(false);
const contentLoading = ref(false);
const saving = ref(false);
const scopeKeyword = ref('');
const scopes = ref<ErpAiApi.MemoryScope[]>([]);
const currentScope = ref('global');
const viewMode = ref<'raw' | 'structured'>('structured');

const currentMeta = ref<{
  exists: boolean;
  lastUpdated: string;
  title: string;
  updatedBy: string;
}>({
  exists: false,
  lastUpdated: '',
  title: '',
  updatedBy: '',
});

const savedRawContent = ref('');
const rawContent = ref('');

const isDirty = computed(() => rawContent.value !== savedRawContent.value);

const parsedSections = computed(() => parseMemoryMarkdown(rawContent.value));

const filteredScopes = computed(() => {
  const kw = scopeKeyword.value.trim().toLowerCase();
  const list = scopes.value.filter((item) => {
    if (!kw) {
      return true;
    }
    return (
      item.scope.toLowerCase().includes(kw) ||
      item.label.toLowerCase().includes(kw) ||
      (item.projectNo && item.projectNo.toLowerCase().includes(kw))
    );
  });
  return list.toSorted((a, b) => {
    if (a.scope === 'global') {
      return -1;
    }
    if (b.scope === 'global') {
      return 1;
    }
    return 0;
  });
});

const activeScopeInfo = computed(() =>
  scopes.value.find((item) => item.scope === currentScope.value),
);

const [HistoryDrawerComp, historyDrawerApi] = useVbenDrawer({
  connectedComponent: HistoryDrawer,
  destroyOnClose: true,
});

function applyMemoryContent(content: ErpAiApi.MemoryContent) {
  currentMeta.value = {
    exists: Boolean(content.exists),
    lastUpdated: content.lastUpdated || '',
    title: content.title || '',
    updatedBy: content.updatedBy || '',
  };
  savedRawContent.value = content.rawContent || '';
  rawContent.value = content.rawContent || '';
}

async function loadScopes() {
  scopesLoading.value = true;
  try {
    const list = await getMemoryScopes();
    scopes.value = list;
    if (!list.some((item) => item.scope === currentScope.value) && list[0]) {
      currentScope.value = list[0].scope;
    }
  } finally {
    scopesLoading.value = false;
  }
}

async function loadContent(scope: string) {
  contentLoading.value = true;
  try {
    const content = await getMemoryContent(scope);
    currentScope.value = content.scope || scope;
    applyMemoryContent(content);
  } finally {
    contentLoading.value = false;
  }
}

async function handleSelectScope(scope: string) {
  if (scope === currentScope.value) {
    return;
  }
  if (isDirty.value) {
    try {
      await confirm(
        '当前记忆内容有未保存的修改，切换作用域将丢失未保存变更，是否继续？',
      );
    } catch {
      return;
    }
  }
  await loadContent(scope);
}

async function handleSave() {
  if (!currentScope.value) {
    return;
  }
  saving.value = true;
  try {
    const saved = await saveMemoryContent({
      scope: currentScope.value,
      rawContent: rawContent.value,
    });
    applyMemoryContent(saved);
    message.success('记忆已保存，变更前快照已自动备份');
    await loadScopes();
  } finally {
    saving.value = false;
  }
}

function openHistory() {
  historyDrawerApi
    .setData({
      scope: currentScope.value,
      label: activeScopeInfo.value?.label || currentScope.value,
    })
    .open();
}

async function handleRollbackSuccess(content: ErpAiApi.MemoryContent) {
  applyMemoryContent(content);
  await loadScopes();
}

// ==================== 结构化视图快捷新增/删除条目 ====================

const addRowModalOpen = ref(false);
const addRowSection = ref<1 | 2 | 3>(1);
const addRowForm = reactive<ErpAiApi.MemoryTableRow>({
  key: '',
  type: '',
  targetId: '',
  standardName: '',
  remark: '',
  updateDate: dayjs().format('YYYY-MM-DD'),
});

const addRuleModalOpen = ref(false);
const addRuleCategory = ref('报销');
const addRuleText = ref('');

function openAddRowModal(section: 1 | 2 | 3) {
  addRowSection.value = section;
  const cfg = MEMORY_SECTION_CONFIGS[section];
  addRowForm.key = '';
  addRowForm.type = cfg.typeOptions[0]?.value ?? '';
  addRowForm.targetId = '';
  addRowForm.standardName = '';
  addRowForm.remark = '';
  addRowForm.updateDate = dayjs().format('YYYY-MM-DD');
  addRowModalOpen.value = true;
}

function getSectionRows(
  sections: ReturnType<typeof parseMemoryMarkdown>,
  section: 1 | 2 | 3,
): ErpAiApi.MemoryTableRow[] {
  if (section === 1) {
    return sections.section1Rows;
  }
  if (section === 2) {
    return sections.section2Rows;
  }
  return sections.section3Rows;
}

function confirmAddRow() {
  const key = addRowForm.key.trim();
  if (!key) {
    message.warning('请输入别名 / 简称作为唯一键');
    return;
  }
  const sections = parseMemoryMarkdown(rawContent.value);
  const newRow: ErpAiApi.MemoryTableRow = {
    key,
    type: addRowForm.type.trim(),
    targetId: addRowForm.targetId.trim(),
    standardName: addRowForm.standardName.trim(),
    remark: addRowForm.remark.trim(),
    updateDate: addRowForm.updateDate.trim() || dayjs().format('YYYY-MM-DD'),
  };
  const targetList = getSectionRows(sections, addRowSection.value);
  const existIdx = targetList.findIndex((item) => item.key === key);
  if (existIdx === -1) {
    targetList.push(newRow);
  } else {
    targetList[existIdx] = newRow;
  }
  rawContent.value = replaceMemorySectionsInMarkdown(
    rawContent.value,
    currentScope.value,
    currentMeta.value.title || activeScopeInfo.value?.label || '',
    sections,
  );
  addRowModalOpen.value = false;
  message.info('已插入到当前记忆草稿，请点击右上角「保存变更」落盘');
}

function handleRemoveRow(section: 1 | 2 | 3, index: number) {
  const sections = parseMemoryMarkdown(rawContent.value);
  const targetList = getSectionRows(sections, section);
  targetList.splice(index, 1);
  rawContent.value = replaceMemorySectionsInMarkdown(
    rawContent.value,
    currentScope.value,
    currentMeta.value.title || activeScopeInfo.value?.label || '',
    sections,
  );
  message.info('已从草稿移除，请点击「保存变更」落盘');
}

function openAddRuleModal() {
  addRuleCategory.value = '报销';
  addRuleText.value = '';
  addRuleModalOpen.value = true;
}

function confirmAddRule() {
  const content = addRuleText.value.trim();
  if (!content) {
    message.warning('请输入规则内容');
    return;
  }
  const category = addRuleCategory.value.trim();
  const formatted =
    category && !content.startsWith('[') ? `[${category}] ${content}` : content;
  const sections = parseMemoryMarkdown(rawContent.value);
  if (!sections.section4Rules.includes(formatted)) {
    sections.section4Rules.push(formatted);
  }
  rawContent.value = replaceMemorySectionsInMarkdown(
    rawContent.value,
    currentScope.value,
    currentMeta.value.title || activeScopeInfo.value?.label || '',
    sections,
  );
  addRuleModalOpen.value = false;
  message.info('已插入到规则草稿，请点击「保存变更」落盘');
}

function handleRemoveRule(index: number) {
  const sections = parseMemoryMarkdown(rawContent.value);
  sections.section4Rules.splice(index, 1);
  rawContent.value = replaceMemorySectionsInMarkdown(
    rawContent.value,
    currentScope.value,
    currentMeta.value.title || activeScopeInfo.value?.label || '',
    sections,
  );
  message.info('已从草稿移除，请点击「保存变更」落盘');
}

function buildSectionColumns(
  section: 1 | 2 | 3,
): TableColumnsType<ErpAiApi.MemoryTableRow> {
  const headers = MEMORY_SECTION_CONFIGS[section].headers;
  const cols: TableColumnsType<ErpAiApi.MemoryTableRow> = [
    { title: headers[0], dataIndex: 'key', width: 150, ellipsis: true },
    { title: headers[1], dataIndex: 'type', width: 120 },
    { title: headers[2], dataIndex: 'targetId', width: 95 },
    {
      title: headers[3],
      dataIndex: 'standardName',
      width: 190,
      ellipsis: true,
    },
    { title: headers[4], dataIndex: 'remark', ellipsis: true },
    { title: headers[5], dataIndex: 'updateDate', width: 115 },
  ];
  if (canEdit.value) {
    cols.push({
      title: '操作',
      key: 'action',
      width: 72,
      align: 'center',
    });
  }
  return cols;
}

onMounted(async () => {
  await loadScopes();
  await loadContent(currentScope.value);
});
</script>

<template>
  <Page auto-content-height>
    <HistoryDrawerComp @rollback="handleRollbackSuccess" />

    <div class="flex h-full min-h-0 gap-4">
      <!-- 左侧作用域面板 -->
      <div
        class="flex w-80 shrink-0 flex-col rounded-md border border-border bg-card"
      >
        <div class="border-b border-border p-3">
          <div class="mb-2 flex items-center justify-between">
            <span class="text-sm font-medium text-foreground">记忆作用域</span>
            <Button size="small" type="link" @click="loadScopes">刷新</Button>
          </div>
          <Input.Search
            v-model:value="scopeKeyword"
            allow-clear
            placeholder="搜索项目名称 / 编码 / scope"
          />
        </div>

        <div class="min-h-0 flex-1 overflow-y-auto p-2">
          <Spin :spinning="scopesLoading">
            <div v-if="filteredScopes.length === 0" class="py-12">
              <Empty description="无匹配作用域" />
            </div>
            <div v-else class="flex flex-col gap-1.5">
              <div
                v-for="item in filteredScopes"
                :key="item.scope"
                class="cursor-pointer rounded-md border px-3 py-2.5 transition-colors"
                :class="
                  currentScope === item.scope
                    ? 'border-primary bg-primary/5'
                    : 'border-transparent hover:border-border hover:bg-muted/40'
                "
                @click="handleSelectScope(item.scope)"
              >
                <div class="flex items-center justify-between gap-2">
                  <div class="flex min-w-0 items-center gap-1.5">
                    <Tag
                      v-if="item.scope === 'global'"
                      color="purple"
                      class="mr-0 shrink-0"
                    >
                      全局
                    </Tag>
                    <span class="truncate text-sm font-medium text-foreground">
                      {{ item.label }}
                    </span>
                  </div>
                  <Badge
                    :count="item.itemCount"
                    :show-zero="true"
                    :number-style="{
                      backgroundColor:
                        item.itemCount > 0 ? '#1677ff' : '#d9d9d9',
                      color: item.itemCount > 0 ? '#fff' : '#666',
                    }"
                  />
                </div>
                <div
                  class="mt-1.5 flex items-center justify-between gap-2 text-xs text-muted-foreground"
                >
                  <span class="truncate font-mono">
                    {{ item.projectNo ? `${item.projectNo} · ` : ''
                    }}{{ item.scope }}
                  </span>
                  <Tag
                    :color="item.exists ? 'success' : 'default'"
                    class="mr-0 text-[11px]"
                  >
                    {{ item.exists ? '已落盘' : '未初始化' }}
                  </Tag>
                </div>
                <div
                  v-if="item.lastModifiedTime"
                  class="mt-1 text-[11px] text-muted-foreground"
                >
                  更新于 {{ formatDateTime(item.lastModifiedTime) }}
                </div>
              </div>
            </div>
          </Spin>
        </div>
      </div>

      <!-- 右侧记忆编辑与结构化查看区 -->
      <div
        class="flex min-w-0 flex-1 flex-col rounded-md border border-border bg-card"
      >
        <!-- 顶部状态栏与操作按钮 -->
        <div
          class="flex flex-wrap items-center justify-between gap-3 border-b border-border px-4 py-3"
        >
          <div class="flex flex-wrap items-center gap-2">
            <span class="text-base font-medium text-foreground">
              {{ activeScopeInfo?.label || currentScope }}
            </span>
            <Tag color="blue" class="font-mono">{{ currentScope }}</Tag>
            <Tag :color="currentMeta.exists ? 'success' : 'default'">
              {{ currentMeta.exists ? '文件已落盘' : '新建模板（保存后落盘）' }}
            </Tag>
            <Tag v-if="isDirty" color="warning">有未保存变更</Tag>
            <span class="text-xs text-muted-foreground">
              最后更新：{{ currentMeta.lastUpdated || '-' }} ｜ 更新人：{{
                currentMeta.updatedBy || '-'
              }}
            </span>
          </div>

          <div class="flex flex-wrap items-center gap-2">
            <Segmented
              v-model:value="viewMode"
              :options="[
                { label: '结构化视图', value: 'structured' },
                { label: 'Markdown 原文', value: 'raw' },
              ]"
            />
            <Button @click="openHistory">历史版本</Button>
            <Button
              v-access:code="['erp:ai-memory:update']"
              type="primary"
              :loading="saving"
              @click="handleSave"
            >
              保存变更
            </Button>
          </div>
        </div>

        <!-- 主体内容区 -->
        <div class="min-h-0 flex-1 overflow-y-auto p-4">
          <Spin :spinning="contentLoading">
            <!-- 结构化视图 -->
            <div v-if="viewMode === 'structured'" class="flex flex-col gap-5">
              <Alert
                v-if="isDirty"
                type="warning"
                show-icon
                message="当前结构化视图包含未保存草稿变更，确认无误后请点击右上角「保存变更」落盘并生成历史快照。"
              />

              <!-- 第 1~3 节表格 -->
              <div
                v-for="sec in [1, 2, 3] as const"
                :key="sec"
                class="rounded-md border border-border"
              >
                <div
                  class="flex items-center justify-between border-b border-border bg-muted/30 px-3 py-2"
                >
                  <span class="text-sm font-medium">
                    {{ MEMORY_SECTION_CONFIGS[sec].title }}
                  </span>
                  <Button
                    v-access:code="['erp:ai-memory:update']"
                    size="small"
                    type="primary"
                    ghost
                    @click="openAddRowModal(sec)"
                  >
                    + 新增条目
                  </Button>
                </div>
                <Table
                  size="small"
                  :pagination="false"
                  :row-key="(record: ErpAiApi.MemoryTableRow) => record.key"
                  :columns="buildSectionColumns(sec)"
                  :data-source="getSectionRows(parsedSections, sec)"
                >
                  <template #bodyCell="{ column, index }">
                    <template v-if="column.key === 'action'">
                      <Popconfirm
                        title="确认从草稿中移除该条目吗？"
                        @confirm="handleRemoveRow(sec, index)"
                      >
                        <Button type="link" danger size="small">移除</Button>
                      </Popconfirm>
                    </template>
                  </template>
                </Table>
              </div>

              <!-- 第 4 节业务规则列表 -->
              <div class="rounded-md border border-border">
                <div
                  class="flex items-center justify-between border-b border-border bg-muted/30 px-3 py-2"
                >
                  <span class="text-sm font-medium">4. 业务规则与习惯</span>
                  <Button
                    v-access:code="['erp:ai-memory:update']"
                    size="small"
                    type="primary"
                    ghost
                    @click="openAddRuleModal"
                  >
                    + 新增规则
                  </Button>
                </div>
                <List
                  size="small"
                  :data-source="parsedSections.section4Rules"
                  :locale="{ emptyText: '暂无业务规则记录' }"
                >
                  <template #renderItem="{ item, index }">
                    <List.Item>
                      <div
                        class="flex w-full items-center justify-between gap-2"
                      >
                        <span class="text-sm text-foreground">{{ item }}</span>
                        <Popconfirm
                          v-if="canEdit"
                          title="确认从草稿中移除该条规则吗？"
                          @confirm="handleRemoveRule(index)"
                        >
                          <Button type="link" danger size="small">移除</Button>
                        </Popconfirm>
                      </div>
                    </List.Item>
                  </template>
                </List>
              </div>
            </div>

            <!-- Markdown 原文编辑器 -->
            <div v-else class="flex h-full flex-col gap-3">
              <Alert
                :type="isDirty ? 'warning' : 'info'"
                show-icon
                :message="
                  isDirty
                    ? '检测到未保存修改：请点击右上角「保存变更」写回文件，保存前将自动生成历史快照。'
                    : '请保持 ## 1. ~ ## 4. 标准标题与 Markdown 表格列格式，确保 AI 工具按行原子解析。'
                "
              />
              <Input.TextArea
                v-model:value="rawContent"
                :readonly="!canEdit"
                :auto-size="{ minRows: 22 }"
                class="font-mono text-xs leading-relaxed"
                placeholder="请输入项目记忆 Markdown 内容"
              />
            </div>
          </Spin>
        </div>
      </div>
    </div>

    <!-- 快捷新增表格条目弹窗 -->
    <Modal
      v-model:open="addRowModalOpen"
      :title="`新增条目 - ${MEMORY_SECTION_CONFIGS[addRowSection].title}`"
      @ok="confirmAddRow"
    >
      <Form layout="vertical" class="mt-3">
        <Form.Item
          :label="MEMORY_SECTION_CONFIGS[addRowSection].headers[0]"
          required
        >
          <Input
            v-model:value="addRowForm.key"
            placeholder="如：老王 / 12#铁丝 / 室外穿线（同名键将更新原行）"
          />
        </Form.Item>
        <div class="grid grid-cols-2 gap-3">
          <Form.Item :label="MEMORY_SECTION_CONFIGS[addRowSection].headers[1]">
            <Select
              v-model:value="addRowForm.type"
              :options="MEMORY_SECTION_CONFIGS[addRowSection].typeOptions"
            />
          </Form.Item>
          <Form.Item :label="MEMORY_SECTION_CONFIGS[addRowSection].headers[2]">
            <Input v-model:value="addRowForm.targetId" placeholder="如：1024" />
          </Form.Item>
        </div>
        <Form.Item :label="MEMORY_SECTION_CONFIGS[addRowSection].headers[3]">
          <Input
            v-model:value="addRowForm.standardName"
            placeholder="如：王建国 / 镀锌铁丝 DN12"
          />
        </Form.Item>
        <Form.Item :label="MEMORY_SECTION_CONFIGS[addRowSection].headers[4]">
          <Input
            v-model:value="addRowForm.remark"
            placeholder="习惯口径、换算关系或说明"
          />
        </Form.Item>
      </Form>
    </Modal>

    <!-- 快捷新增规则弹窗 -->
    <Modal
      v-model:open="addRuleModalOpen"
      title="新增业务规则与习惯"
      @ok="confirmAddRule"
    >
      <Form layout="vertical" class="mt-3">
        <Form.Item label="规则分类">
          <Select
            v-model:value="addRuleCategory"
            :options="[
              { label: '报销', value: '报销' },
              { label: '采购', value: '采购' },
              { label: '劳务', value: '劳务' },
              { label: '机械', value: '机械' },
              { label: '工程', value: '工程' },
              { label: '通用', value: '通用' },
            ]"
          />
        </Form.Item>
        <Form.Item label="规则内容" required>
          <Input.TextArea
            v-model:value="addRuleText"
            :rows="3"
            placeholder="如：刘工买柴油默认归类 FUEL，关联机械由其指定或挂公共机械"
          />
        </Form.Item>
      </Form>
    </Modal>
  </Page>
</template>
