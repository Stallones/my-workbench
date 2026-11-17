<script lang="ts" setup>
import type { WorkbenchUserProfile } from '#/api/workbench';

import { computed, onMounted, ref } from 'vue';

import { Page } from '@vben/common-ui';

import { Card, Col, Row, Spin, Tag } from 'ant-design-vue';

import { getUserProfile } from '#/api/workbench';

/** 工作台（v1 空白骨架） */
defineOptions({ name: 'Workbench' });

const loading = ref(false);
const profile = ref<WorkbenchUserProfile>();

const roleNames = computed(
  () =>
    profile.value?.roles
      ?.map((role: { name?: string }) => role.name)
      .filter(Boolean)
      .join('、') || '—',
);

const placeholders = [
  {
    title: '待办事项',
    description: '后续汇总采购、销售、库存的待处理单据。',
    tag: '阶段五接入',
  },
  {
    title: '快捷入口',
    description: '后续放置常用 ERP 页面的快捷跳转。',
    tag: '阶段五接入',
  },
  {
    title: '指标卡',
    description: '后续展示采购、销售、库存的关键指标。',
    tag: '阶段五接入',
  },
];

onMounted(async () => {
  loading.value = true;
  try {
    profile.value = await getUserProfile();
  } finally {
    loading.value = false;
  }
});
</script>

<template>
  <Page
    title="工作台"
    description="个人工作台骨架：验证路由、权限与请求链路，业务功能后续接入。"
  >
    <Spin :spinning="loading">
      <div class="flex flex-col gap-4 py-4">
        <Card title="当前登录用户">
          <div v-if="profile" class="flex flex-wrap items-center gap-3">
            <span class="text-lg font-medium">{{ profile.nickname }}</span>
            <Tag color="blue">{{ profile.username }}</Tag>
            <span class="text-muted-foreground text-sm">
              角色：{{ roleNames }}
            </span>
          </div>
          <span v-else class="text-muted-foreground text-sm">
            未获取到登录用户信息
          </span>
        </Card>

        <Row :gutter="[16, 16]">
          <Col v-for="card in placeholders" :key="card.title" :md="8" :xs="24">
            <Card :title="card.title">
              <p class="text-muted-foreground m-0">{{ card.description }}</p>
              <Tag class="mt-3">{{ card.tag }}</Tag>
            </Card>
          </Col>
        </Row>
      </div>
    </Spin>
  </Page>
</template>
