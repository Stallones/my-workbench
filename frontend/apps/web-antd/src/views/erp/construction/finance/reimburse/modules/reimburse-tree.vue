<script lang="ts" setup>
import type { VNode } from 'vue';

import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, h, onMounted, ref, watch } from 'vue';

import { IconifyIcon } from '@vben/icons';

import { Input, Spin, Tree } from 'ant-design-vue';

import { getReimburseTree } from '#/api/erp/construction/finance';

import { getReimburseClaimantTypeLabel } from '../claimant';

defineOptions({ name: 'ReimburseTree' });

const props = withDefaults(
  defineProps<{
    expenseCategory?: string;
    expenseDate?: string[];
    rootLabel?: string;
    status?: number;
  }>(),
  {
    status: undefined,
    expenseCategory: undefined,
    expenseDate: undefined,
    rootLabel: '全部项目',
  },
);

const emit = defineEmits<{
  select: [selection: ReimburseTreeSelection];
}>();

export interface ReimburseTreeSelection {
  claimantId?: number;
  claimantName?: string;
  claimantType?: string;
  mode: 'all' | 'claimant' | 'project';
  projectId?: number;
  projectName?: string;
  unassignedProject?: boolean;
}

interface ReimburseTreeNode {
  children?: ReimburseTreeNode[];
  claimantId?: number;
  claimantName?: string;
  claimantType?: string;
  count: number;
  isLeaf?: boolean;
  key: string;
  level: 'all' | 'claimant' | 'project';
  projectId?: number;
  projectName?: string;
  searchText: string;
  title: () => VNode;
  unassignedProject?: boolean;
}

const rawNodes = ref<ReimburseTreeNode[]>([]);
const loading = ref(false);
const searchValue = ref('');
const expandedKeys = ref<string[]>([]);
const selectedKeys = ref<string[]>(['__ALL__']);

function createTitle(label: string, tooltip: string, count: number) {
  return () =>
    h(
      'div',
      {
        class: 'flex items-center justify-between gap-1 overflow-hidden pr-1',
        title: tooltip,
      },
      [
        h('span', { class: 'truncate' }, label),
        count > 0
          ? h(
              'span',
              { class: 'shrink-0 text-xs text-muted-foreground' },
              `${count}`,
            )
          : null,
      ],
    );
}

function filterNodes(
  nodes: ReimburseTreeNode[],
  keyword: string,
): ReimburseTreeNode[] {
  if (!keyword) {
    return nodes;
  }
  return nodes.flatMap((node) => {
    if (node.level === 'all') {
      return [node];
    }
    if (node.searchText.toLowerCase().includes(keyword)) {
      return [node];
    }
    const filteredChildren = node.children
      ? filterNodes(node.children, keyword)
      : [];
    if (filteredChildren.length > 0) {
      return [{ ...node, children: filteredChildren }];
    }
    return [];
  });
}

const treeData = computed(() =>
  filterNodes(rawNodes.value, searchValue.value.trim().toLowerCase()),
);

watch(searchValue, (val) => {
  if (val.trim()) {
    expandedKeys.value = treeData.value
      .filter((node) => node.children && node.children.length > 0)
      .map((node) => node.key);
  }
});

function buildTreeNodes(
  list: ErpConstructionFinanceApi.ReimburseTreeProject[],
): ReimburseTreeNode[] {
  let totalCount = 0;
  const projectNodes: ReimburseTreeNode[] = list.map((project) => {
    const projKey = project.unassignedProject
      ? 'project:unassigned'
      : `project:${project.projectId}`;
    const children: ReimburseTreeNode[] = (project.children ?? []).map(
      (child) => {
        const displayName =
          child.claimantType && child.claimantType !== 'WORKER'
            ? `${child.claimantName}（${getReimburseClaimantTypeLabel(child.claimantType)}）`
            : child.claimantName;
        return {
          key: child.claimantId
            ? `${projKey}:claimant:${child.claimantType}:id:${child.claimantId}`
            : `${projKey}:claimant:${child.claimantType}:name:${child.claimantName}`,
          level: 'claimant',
          isLeaf: true,
          projectId: project.projectId,
          projectName: project.projectName,
          unassignedProject: project.unassignedProject,
          claimantType: child.claimantType,
          claimantId: child.claimantId,
          claimantName: child.claimantName,
          count: child.count,
          searchText: `${project.projectName} ${child.claimantName} ${displayName}`,
          title: createTitle(
            displayName,
            `${project.projectName} · ${displayName}（${child.count} 笔）`,
            child.count,
          ),
        };
      },
    );
    totalCount += project.count ?? 0;
    return {
      key: projKey,
      level: 'project',
      isLeaf: children.length === 0,
      projectId: project.projectId,
      projectName: project.projectName,
      unassignedProject: project.unassignedProject,
      count: project.count ?? 0,
      children,
      searchText: project.projectName,
      title: createTitle(
        project.projectName,
        `${project.projectName}（${project.count ?? 0} 笔）`,
        project.count ?? 0,
      ),
    };
  });

  const rootLabel = props.rootLabel || '全部项目';
  return [
    {
      key: '__ALL__',
      level: 'all',
      isLeaf: true,
      count: totalCount,
      searchText: rootLabel,
      title: createTitle(
        rootLabel,
        `${rootLabel}（${totalCount} 笔）`,
        totalCount,
      ),
    },
    ...projectNodes,
  ];
}

function findNodeByKey(
  nodes: ReimburseTreeNode[],
  key: string,
): ReimburseTreeNode | undefined {
  for (const node of nodes) {
    if (node.key === key) {
      return node;
    }
    if (node.children) {
      const found = findNodeByKey(node.children, key);
      if (found) {
        return found;
      }
    }
  }
  return undefined;
}

function toSelection(node?: ReimburseTreeNode): ReimburseTreeSelection {
  if (!node || node.level === 'all') {
    return { mode: 'all' };
  }
  if (node.level === 'claimant') {
    return {
      mode: 'claimant',
      projectId: node.projectId,
      projectName: node.projectName,
      unassignedProject: node.unassignedProject,
      claimantType: node.claimantType,
      claimantId: node.claimantId,
      claimantName: node.claimantName,
    };
  }
  return {
    mode: 'project',
    projectId: node.projectId,
    projectName: node.projectName,
    unassignedProject: node.unassignedProject,
  };
}

function handleSelect(keys: (number | string)[]) {
  const key = String(keys[0] ?? '__ALL__');
  selectedKeys.value = [key];
  const node = findNodeByKey(rawNodes.value, key);
  emit('select', toSelection(node));
}

async function reload(
  preserveSelection = true,
  overrideParams?: ErpConstructionFinanceApi.ReimburseTreeParam,
) {
  loading.value = true;
  try {
    const params: ErpConstructionFinanceApi.ReimburseTreeParam = {
      status: overrideParams ? overrideParams.status : props.status,
      expenseCategory: overrideParams
        ? overrideParams.expenseCategory
        : props.expenseCategory,
      expenseDate: overrideParams
        ? overrideParams.expenseDate
        : props.expenseDate,
    };
    const list = await getReimburseTree(params);
    rawNodes.value = buildTreeNodes(list ?? []);
    if (!preserveSelection || !selectedKeys.value[0]) {
      selectedKeys.value = ['__ALL__'];
    } else if (!findNodeByKey(rawNodes.value, selectedKeys.value[0])) {
      selectedKeys.value = ['__ALL__'];
      emit('select', { mode: 'all' });
    }
    if (expandedKeys.value.length === 0) {
      expandedKeys.value = rawNodes.value
        .filter((node) => node.children && node.children.length > 0)
        .slice(0, 3)
        .map((node) => node.key);
    }
  } finally {
    loading.value = false;
  }
}

onMounted(() => {
  void reload(false);
});

defineExpose({
  reload,
});
</script>

<template>
  <div class="flex h-full flex-col">
    <div class="mb-2">
      <Input
        v-model:value="searchValue"
        allow-clear
        placeholder="搜索项目或报销人"
        size="small"
      >
        <template #prefix>
          <IconifyIcon icon="ant-design:search-outlined" />
        </template>
      </Input>
    </div>
    <Spin :spinning="loading" wrapper-class-name="flex-1 min-h-0 overflow-auto">
      <Tree
        v-if="treeData.length > 0"
        v-model:expanded-keys="expandedKeys"
        v-model:selected-keys="selectedKeys"
        block-node
        :show-line="{ showLeafIcon: false }"
        :tree-data="treeData as any"
        @select="handleSelect"
      />
    </Spin>
  </div>
</template>
