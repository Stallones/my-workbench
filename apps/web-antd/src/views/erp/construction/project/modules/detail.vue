<script lang="ts" setup>
import type { ErpConstructionProjectApi } from '#/api/erp/construction/project';

import { ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Descriptions, Tabs } from 'ant-design-vue';

import { getProject } from '#/api/erp/construction/project';
import { DictTag } from '#/components/dict-tag';

import { ERP_PROJECT_DICT, formatMoney, toDateString } from '../constants';
import ContractTab from './contract-tab.vue';
import MemberTab from './member-tab.vue';
import ProjectDocTab from './project-doc-tab.vue';
import WarehouseTab from './warehouse-tab.vue';

const project = ref<ErpConstructionProjectApi.Project>();
const currentProjectId = ref(0);
const activeTab = ref('contract');

const [Modal, modalApi] = useVbenModal({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      project.value = undefined;
      currentProjectId.value = 0;
      return;
    }
    const data = modalApi.getData() as ErpConstructionProjectApi.Project;
    if (!data || !data.id) {
      return;
    }
    modalApi.lock();
    try {
      project.value = await getProject(data.id);
      currentProjectId.value = project.value.id as number;
      activeTab.value = 'contract';
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal
    :title="project ? `项目详情 - ${project.name}` : '项目详情'"
    class="w-3/4"
    :show-cancel-button="false"
    :show-confirm-button="false"
  >
    <Descriptions v-if="project" :column="2" bordered size="small" class="mb-4">
      <Descriptions.Item label="项目编号">
        {{ project.no }}
      </Descriptions.Item>
      <Descriptions.Item label="项目名称">
        {{ project.name }}
      </Descriptions.Item>
      <Descriptions.Item label="客户">
        {{ project.customerName || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="状态">
        <DictTag
          :type="ERP_PROJECT_DICT.PROJECT_STATUS"
          :value="project.status"
        />
      </Descriptions.Item>
      <Descriptions.Item label="项目经理">
        {{ project.managerUserName || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="项目地点">
        {{ project.location || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="开工日期">
        {{ toDateString(project.startDate) || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="完工日期">
        {{ toDateString(project.endDate) || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="合同金额">
        {{ formatMoney(project.contractAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="备注">
        {{ project.remark || '-' }}
      </Descriptions.Item>
    </Descriptions>

    <Tabs v-if="currentProjectId > 0" v-model:active-key="activeTab">
      <Tabs.TabPane key="contract" tab="合同">
        <ContractTab :project-id="currentProjectId" />
      </Tabs.TabPane>
      <Tabs.TabPane key="member" tab="成员">
        <MemberTab :project-id="currentProjectId" />
      </Tabs.TabPane>
      <Tabs.TabPane key="warehouse" tab="项目仓">
        <WarehouseTab :project-id="currentProjectId" />
      </Tabs.TabPane>
      <Tabs.TabPane key="project-doc" tab="项目单据">
        <ProjectDocTab :project-id="currentProjectId" />
      </Tabs.TabPane>
    </Tabs>
  </Modal>
</template>
