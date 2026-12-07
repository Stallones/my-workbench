<script lang="ts" setup>
import type { VNode } from 'vue';

import { computed, h, onMounted, ref, watch } from 'vue';

import { IconifyIcon } from '@vben/icons';

import { Input, Spin, Tree } from 'ant-design-vue';

import { getOwnerContractsByProjectId } from '#/api/erp/construction/owner-finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { resolveDefaultProjectId } from '#/views/erp/construction/shared/use-default-project';

defineOptions({ name: 'ProjectContractTree' });

const emit = defineEmits<{
  select: [selection: TreeSelection];
}>();

interface TreeSelection {
  projectId?: number;
  contractId?: number;
}

interface ProjectContractTreeNode {
  key: string;
  title: () => VNode;
  searchText: string;
  projectId: number;
  contractId?: number;
  isProject: boolean;
  children?: ProjectContractTreeNode[];
}

const projectNodes = ref<ProjectContractTreeNode[]>([]);
const loading = ref(false);
const searchValue = ref('');
const expandedKeys = ref<string[]>([]);
const selectedKeys = ref<string[]>([]);

/** 节点只展示名称；完整“编号 名称”放在原生 title 属性中作为 hover 提示 */
function createTitle(displayText: string, tooltip: string) {
  return () =>
    h(
      'span',
      {
        class: 'block overflow-hidden text-ellipsis whitespace-nowrap',
        title: tooltip,
      },
      displayText,
    );
}

/** 搜索：同时匹配项目名、合同编号、合同名；合同命中时保留父节点 */
function filterTree(keyword: string): ProjectContractTreeNode[] {
  if (!keyword) {
    return projectNodes.value;
  }
  return projectNodes.value.flatMap((projectNode) => {
    if (projectNode.searchText.toLowerCase().includes(keyword)) {
      return [projectNode];
    }
    const children =
      projectNode.children?.filter((contractNode) =>
        contractNode.searchText.toLowerCase().includes(keyword),
      ) ?? [];
    return children.length > 0 ? [{ ...projectNode, children }] : [];
  });
}

const treeData = computed(() =>
  filterTree(searchValue.value.trim().toLowerCase()),
);

/** 搜索值变化时展开所有可见父节点，清空即恢复全量并展开 */
watch(searchValue, () => {
  expandedKeys.value = treeData.value.map((node) => node.key);
});

/** 点击项目 → 项目筛选；点击合同 → 合同筛选；再次点击已选节点 → 取消筛选 */
function handleSelect(_selectedKeys: any[], info: any) {
  if (!info.selected) {
    emit('select', {});
    return;
  }
  const node = (info.node.dataRef ?? info.node) as ProjectContractTreeNode;
  emit(
    'select',
    node.isProject
      ? { projectId: node.projectId }
      : { projectId: node.projectId, contractId: node.contractId },
  );
}

async function loadProjects() {
  loading.value = true;
  try {
    const allProjects = await getProjectSimpleList();
    const projects = allProjects.filter((project) => project.id !== undefined);
    // 并行加载每个项目的业主/补充合同
    const contractsByProject = await Promise.all(
      projects.map((project) => getOwnerContractsByProjectId(project.id)),
    );
    const nodes: ProjectContractTreeNode[] = projects.map((project, index) => {
      const children = (contractsByProject[index] ?? []).flatMap((contract) => {
        if (contract.id === undefined) {
          return [];
        }
        const fullTitle = [contract.no, contract.name]
          .filter(Boolean)
          .join(' ');
        return [
          {
            key: `contract-${contract.id}`,
            title: createTitle(contract.name || fullTitle, fullTitle),
            searchText: fullTitle,
            projectId: project.id!,
            contractId: contract.id,
            isProject: false,
          },
        ];
      });
      return {
        key: `project-${project.id}`,
        title: createTitle(project.name, project.name),
        searchText: project.name,
        projectId: project.id!,
        isProject: true,
        children,
      };
    });
    projectNodes.value = nodes;
    expandedKeys.value = nodes.map((node) => node.key);
    // 首次加载完成后默认选中默认项目（若无默认项目则选中第一个项目）
    const defaultProjectId = resolveDefaultProjectId(projects);
    const firstProject =
      (defaultProjectId
        ? nodes.find((node) => node.projectId === defaultProjectId)
        : undefined) ?? nodes[0];
    if (firstProject) {
      selectedKeys.value = [firstProject.key];
      emit('select', { projectId: firstProject.projectId });
    }
  } finally {
    loading.value = false;
  }
}

onMounted(loadProjects);
</script>

<template>
  <div>
    <Input
      v-model:value="searchValue"
      allow-clear
      class="w-full"
      placeholder="搜索项目 / 合同"
    >
      <template #prefix>
        <IconifyIcon class="size-4" icon="lucide:search" />
      </template>
    </Input>
    <Spin :spinning="loading" wrapper-class-name="w-full">
      <Tree
        v-if="treeData.length > 0"
        v-model:expanded-keys="expandedKeys"
        v-model:selected-keys="selectedKeys"
        :block-node="true"
        class="mt-3 [&_.ant-tree-node-content-wrapper]:min-w-0 [&_.ant-tree-title]:block [&_.ant-tree-title]:overflow-hidden [&_.ant-tree-title]:text-ellipsis [&_.ant-tree-title]:whitespace-nowrap"
        :default-expand-all="true"
        :tree-data="treeData"
        @select="handleSelect"
      />
      <div v-else-if="!loading" class="py-4 text-center text-gray-500">
        暂无数据
      </div>
    </Spin>
  </div>
</template>
