<script lang="ts" setup>
import type { VNode } from 'vue';

import { computed, h, onMounted, ref, watch } from 'vue';

import { IconifyIcon } from '@vben/icons';

import { Input, Spin, Tree } from 'ant-design-vue';

import { getOwnerContractsByProjectId } from '#/api/erp/construction/owner-finance';
import { getPricingCategoryCounts } from '#/api/erp/construction/pricing';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import {
  getWorkspaceFilterProjectId,
  rememberWorkspaceProject,
  resolveDefaultProjectId,
} from '#/views/erp/construction/shared/use-default-project';

import { PRICING_CATEGORY_OPTIONS } from '../data';

defineOptions({ name: 'PricingTree' });

const emit = defineEmits<{
  select: [selection: PricingTreeSelection];
}>();

export interface PricingTreeSelection {
  category?: string;
  contractId?: number;
  contractName?: string;
  projectId?: number;
  projectName?: string;
}

interface PricingTreeNode {
  category?: string;
  children?: PricingTreeNode[];
  contractId?: number;
  contractName?: string;
  isLeaf?: boolean;
  key: string;
  level: 'category' | 'contract' | 'project';
  projectId: number;
  projectName: string;
  searchText: string;
  title: () => VNode;
}

const rawNodes = ref<PricingTreeNode[]>([]);
const loading = ref(false);
const searchValue = ref('');
const expandedKeys = ref<string[]>([]);
const selectedKeys = ref<string[]>([]);

function createTitle(displayText: string, tooltip: string, count?: number) {
  return () =>
    h(
      'div',
      {
        class: 'flex items-center justify-between gap-1 overflow-hidden pr-1',
        title: tooltip,
      },
      [
        h('span', { class: 'truncate' }, displayText),
        count !== undefined && count > 0
          ? h(
              'span',
              { class: 'shrink-0 text-xs text-muted-foreground' },
              `${count}`,
            )
          : null,
      ],
    );
}

/** 递归关键字过滤：父节点命中则整支保留；子节点命中则保留路径并展开 */
function filterNodes(
  nodes: PricingTreeNode[],
  keyword: string,
): PricingTreeNode[] {
  if (!keyword) {
    return nodes;
  }
  return nodes.flatMap((node) => {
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

function collectExpandKeys(nodes: PricingTreeNode[]): string[] {
  const keys: string[] = [];
  nodes.forEach((node) => {
    if (node.children && node.children.length > 0) {
      keys.push(node.key);
      if (node.level === 'contract') {
        keys.push(...collectExpandKeys(node.children));
      }
    }
  });
  return keys;
}

const treeData = computed(() =>
  filterNodes(rawNodes.value, searchValue.value.trim().toLowerCase()),
);

watch(searchValue, (val) => {
  if (val.trim()) {
    const keys: string[] = [];
    const walk = (list: PricingTreeNode[]) => {
      list.forEach((n) => {
        if (n.children && n.children.length > 0) {
          keys.push(n.key);
          walk(n.children);
        }
      });
    };
    walk(treeData.value);
    expandedKeys.value = keys;
  } else {
    expandedKeys.value = collectExpandKeys(rawNodes.value);
  }
});

function findNodeByKey(
  nodes: PricingTreeNode[],
  key: string,
): PricingTreeNode | undefined {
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

function toSelection(node: PricingTreeNode): PricingTreeSelection {
  if (node.level === 'category') {
    return {
      projectId: node.projectId,
      projectName: node.projectName,
      contractId: node.contractId,
      contractName: node.contractName,
      category: node.category,
    };
  }
  if (node.level === 'contract') {
    return {
      projectId: node.projectId,
      projectName: node.projectName,
      contractId: node.contractId,
      contractName: node.contractName,
    };
  }
  return {
    projectId: node.projectId,
    projectName: node.projectName,
  };
}

function handleSelect(_keys: unknown[], info: any) {
  if (!info.selected) {
    selectedKeys.value = [];
    emit('select', {});
    return;
  }
  const node = (info.node.dataRef ?? info.node) as PricingTreeNode;
  selectedKeys.value = [node.key];
  if (node.projectId !== undefined) {
    rememberWorkspaceProject(node.projectId);
  }
  emit('select', toSelection(node));
}

/** 外部清除分类筛选时同步高亮回合同节点 */
function selectContract(projectId?: number, contractId?: number) {
  if (!projectId) {
    selectedKeys.value = [];
    return;
  }
  selectedKeys.value = contractId
    ? [`contract-${contractId}`]
    : [`project-${projectId}`];
}

async function loadTree(
  preserveSelection = false,
  options?: { selectKey?: string; silent?: boolean },
) {
  loading.value = true;
  try {
    const targetKey =
      options?.selectKey ??
      (preserveSelection ? selectedKeys.value[0] : undefined);
    const [allProjects, counts] = await Promise.all([
      getProjectSimpleList(),
      getPricingCategoryCounts(),
    ]);
    const projects = allProjects.filter((p) => p.id !== undefined);
    const contractsByProject = await Promise.all(
      projects.map((p) => getOwnerContractsByProjectId(p.id)),
    );

    // 建索引：(contractId -> (category -> count)) 与 (contractId -> total)
    const countMap = new Map<number, Map<string, number>>();
    counts.forEach((row) => {
      const cMap = countMap.get(row.contractId) ?? new Map<string, number>();
      cMap.set(row.category, (cMap.get(row.category) ?? 0) + Number(row.count));
      countMap.set(row.contractId, cMap);
    });

    const nodes: PricingTreeNode[] = projects.map((project, idx) => {
      let projectTotal = 0;
      const contractNodes: PricingTreeNode[] = (
        contractsByProject[idx] ?? []
      ).flatMap((contract) => {
        if (contract.id === undefined) {
          return [];
        }
        const fullTitle = [contract.no, contract.name]
          .filter(Boolean)
          .join(' ');
        const contractDisplayName = contract.name || fullTitle;
        const catCounts = countMap.get(contract.id);
        let contractTotal = 0;
        const categoryNodes: PricingTreeNode[] = [];
        if (catCounts) {
          PRICING_CATEGORY_OPTIONS.forEach((cat) => {
            const cnt = catCounts.get(cat.value) ?? 0;
            if (cnt > 0) {
              contractTotal += cnt;
              categoryNodes.push({
                key: `cat-${contract.id}-${cat.value}`,
                level: 'category',
                isLeaf: true,
                projectId: project.id!,
                projectName: project.name,
                contractId: contract.id,
                contractName: contractDisplayName,
                category: cat.value,
                searchText: `${project.name} ${contract.name} ${cat.label}`,
                title: createTitle(cat.label, `${cat.label}（${cnt} 项）`, cnt),
              });
            }
          });
        }
        projectTotal += contractTotal;
        return [
          {
            key: `contract-${contract.id}`,
            level: 'contract',
            isLeaf: categoryNodes.length === 0,
            projectId: project.id!,
            projectName: project.name,
            contractId: contract.id,
            contractName: contractDisplayName,
            searchText: fullTitle,
            title: createTitle(
              contractDisplayName,
              `${fullTitle}（${contractTotal} 项）`,
              contractTotal,
            ),
            children: categoryNodes,
          },
        ];
      });

      return {
        key: `project-${project.id}`,
        level: 'project',
        isLeaf: contractNodes.length === 0,
        projectId: project.id!,
        projectName: project.name,
        searchText: project.name,
        title: createTitle(
          project.name,
          `${project.name}（${projectTotal} 项）`,
          projectTotal,
        ),
        children: contractNodes,
      };
    });

    rawNodes.value = nodes;
    expandedKeys.value = nodes.flatMap((proj) => [
      proj.key,
      ...(proj.children?.map((c) => c.key) ?? []),
    ]);

    if (targetKey) {
      const kept = findNodeByKey(nodes, targetKey);
      if (kept) {
        selectedKeys.value = [kept.key];
        if (!options?.silent) {
          emit('select', toSelection(kept));
        }
        return;
      }
    }

    // 首次默认选中全局记忆/默认项目（若无则第一个项目）下的第一个合同（如无合同则选中该项目）
    const workspaceProjectId = await getWorkspaceFilterProjectId();
    const defaultProjectId =
      workspaceProjectId ?? resolveDefaultProjectId(projects);
    const firstProject =
      (defaultProjectId
        ? nodes.find((node) => node.projectId === defaultProjectId)
        : undefined) ?? nodes[0];
    const firstContract = firstProject?.children?.[0];
    const defaultNode = firstContract ?? firstProject;
    if (defaultNode) {
      selectedKeys.value = [defaultNode.key];
      emit('select', toSelection(defaultNode));
    }
  } finally {
    loading.value = false;
  }
}

defineExpose({
  reload: (options?: { selectKey?: string; silent?: boolean }) =>
    loadTree(true, options),
  selectContract,
});

onMounted(() => {
  void loadTree(false);
});
</script>

<template>
  <div class="flex h-full flex-col">
    <div class="mb-2">
      <Input
        v-model:value="searchValue"
        allow-clear
        placeholder="搜索项目 / 合同 / 分类"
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
        :show-line="{ showLeafIcon: false }"
        :tree-data="treeData as any"
        block-node
        @select="handleSelect"
      />
      <div
        v-else-if="!loading"
        class="py-6 text-center text-xs text-muted-foreground"
      >
        暂无项目或合同
      </div>
    </Spin>
  </div>
</template>
