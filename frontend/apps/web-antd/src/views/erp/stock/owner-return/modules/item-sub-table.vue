<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpOwnerReturnApi } from '#/api/erp/stock/owner-return';

import { computed, ref, watch } from 'vue';

import { useAccess } from '@vben/access';
import { erpCountInputFormatter } from '@vben/utils';

import { Button, Empty, Table, Tag } from 'ant-design-vue';

import { getOwnerReturn } from '#/api/erp/stock/owner-return';
import {
  formatDateTimeDisplay,
  getBoqCategoryLabel,
} from '#/views/erp/stock/shared/owner-workbench';

defineOptions({ name: 'ErpOwnerReturnItemSubTable' });

const props = defineProps<{
  doc?: ErpOwnerReturnApi.OwnerReturn;
  projectName?: string;
  refreshKey?: number;
  warehouseName?: string;
}>();

const emit = defineEmits<{
  edit: [doc: ErpOwnerReturnApi.OwnerReturn];
}>();

const { hasAccessByCodes } = useAccess();

const loading = ref(false);
const detail = ref<ErpOwnerReturnApi.OwnerReturn | undefined>(undefined);
let requestSeq = 0;

/** 加载甲供退回单明细（带递增序号防并发覆盖） */
async function loadDetail() {
  const id = props.doc?.id;
  const seq = ++requestSeq;
  if (!id) {
    detail.value = undefined;
    loading.value = false;
    return;
  }
  loading.value = true;
  try {
    const res = await getOwnerReturn(id);
    if (seq !== requestSeq) {
      return;
    }
    detail.value = res;
  } catch {
    if (seq === requestSeq) {
      detail.value = undefined;
    }
  } finally {
    if (seq === requestSeq) {
      loading.value = false;
    }
  }
}

watch(
  [() => props.doc?.id, () => props.refreshKey],
  () => {
    void loadDetail();
  },
  { immediate: true },
);

const displayDoc = computed(() => detail.value ?? props.doc);
const items = computed(() => detail.value?.items ?? []);
const isApproved = computed(() => displayDoc.value?.status === 20);
const canEdit = computed(
  () =>
    Boolean(props.doc?.id) &&
    !isApproved.value &&
    hasAccessByCodes(['erp:owner-return:update']),
);

const totalCount = computed(() => {
  if (
    detail.value?.totalCount !== undefined &&
    detail.value?.totalCount !== null
  ) {
    return Number(detail.value.totalCount);
  }
  if (props.doc?.totalCount !== undefined && props.doc?.totalCount !== null) {
    return Number(props.doc.totalCount);
  }
  return items.value.reduce((sum, item) => sum + Number(item.count ?? 0), 0);
});

const columns: TableColumnsType<ErpOwnerReturnApi.OwnerReturnItem> = [
  {
    title: '序号',
    key: 'seq',
    width: 60,
    align: 'center',
  },
  {
    title: '材料名称',
    dataIndex: 'itemName',
    key: 'itemName',
    width: 220,
    ellipsis: true,
  },
  {
    title: '规格型号',
    dataIndex: 'spec',
    key: 'spec',
    width: 170,
    ellipsis: true,
  },
  {
    title: '单位',
    dataIndex: 'unit',
    key: 'unit',
    width: 80,
    align: 'center',
  },
  {
    title: '退回数量',
    key: 'count',
    width: 120,
    align: 'right',
  },
  {
    title: '材质',
    dataIndex: 'material',
    key: 'material',
    width: 110,
    ellipsis: true,
  },
  {
    title: '专业分类',
    key: 'category',
    width: 110,
  },
  {
    title: '备注',
    dataIndex: 'remark',
    key: 'remark',
    width: 180,
    ellipsis: true,
  },
  {
    title: '材料编码',
    dataIndex: 'itemCode',
    key: 'itemCode',
    width: 130,
  },
];
</script>

<template>
  <div class="flex h-full min-h-0 flex-col rounded-md border border-border bg-card p-3">
    <div v-if="!doc?.id" class="flex flex-1 items-center justify-center">
      <Empty description="请在上方列表点击一条甲供退回单查看明细" />
    </div>

    <template v-else>
      <!-- 顶部单据摘要栏 -->
      <div
        class="mb-2.5 flex shrink-0 flex-wrap items-center justify-between gap-2 border-b border-border pb-2"
      >
        <div class="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs">
          <span class="text-sm font-medium text-foreground">
            退回明细 · {{ displayDoc?.no || '-' }}
          </span>
          <Tag :color="isApproved ? 'success' : 'default'" class="!mr-0">
            {{ isApproved ? '已审核' : '草稿' }}
          </Tag>
          <span class="text-muted-foreground">
            项目：<strong class="font-normal text-foreground">{{
              projectName || '-'
            }}</strong>
          </span>
          <span class="text-muted-foreground">
            现场仓：<strong class="font-normal text-foreground">{{
              warehouseName || '-'
            }}</strong>
          </span>
          <span class="text-muted-foreground">
            退回时间：<strong class="font-normal text-foreground">{{
              formatDateTimeDisplay(displayDoc?.outTime)
            }}</strong>
          </span>
          <span v-if="displayDoc?.customerName" class="text-muted-foreground">
            甲方：<strong class="font-normal text-foreground">{{
              displayDoc.customerName
            }}</strong>
          </span>
          <span v-if="displayDoc?.remark" class="text-muted-foreground">
            备注：<strong class="font-normal text-foreground">{{
              displayDoc.remark
            }}</strong>
          </span>
          <a
            v-if="displayDoc?.fileUrl"
            :href="displayDoc.fileUrl"
            target="_blank"
            rel="noopener noreferrer"
            class="text-primary underline"
          >
            查看附件
          </a>
          <span class="text-muted-foreground">
            合计 <strong class="text-foreground">{{ items.length }}</strong> 项
            ｜ 退回总数
            <strong class="text-primary">{{
              erpCountInputFormatter(totalCount)
            }}</strong>
          </span>
        </div>

        <Button
          v-if="canEdit"
          size="small"
          type="primary"
          @click="emit('edit', doc)"
        >
          编辑明细
        </Button>
      </div>

      <!-- 只读明细表 -->
      <div class="min-h-0 flex-1 overflow-auto">
        <Table
          size="small"
          bordered
          :loading="loading"
          :row-key="(record: any, idx?: number) => record.id ?? idx"
          :columns="columns"
          :data-source="items"
          :pagination="false"
          :scroll="{ x: 'max-content' }"
        >
          <template #bodyCell="{ column, record, index }">
            <template v-if="column.key === 'seq'">
              {{ index + 1 }}
            </template>
            <template v-else-if="column.key === 'itemCode'">
              <span class="font-mono text-xs">{{
                record.itemCode || '-'
              }}</span>
            </template>
            <template v-else-if="column.key === 'itemName'">
              <span>{{ record.itemName || '-' }}</span>
              <Tag
                v-if="record.scopeType === 'CONTRACT_OUT'"
                color="orange"
                class="ml-1 mr-0! px-1! text-[11px]! leading-4"
              >
                合同外
              </Tag>
              <Tag
                v-else-if="record.scopeType === 'CONTRACT_IN'"
                color="blue"
                class="ml-1 mr-0! px-1! text-[11px]! leading-4"
              >
                合同内
              </Tag>
            </template>
            <template v-else-if="column.key === 'spec'">
              {{ record.spec || '-' }}
            </template>
            <template v-else-if="column.key === 'material'">
              {{ record.material || '-' }}
            </template>
            <template v-else-if="column.key === 'category'">
              {{ getBoqCategoryLabel(record.category) }}
            </template>
            <template v-else-if="column.key === 'unit'">
              {{ record.unit || '-' }}
            </template>
            <template v-else-if="column.key === 'count'">
              {{ erpCountInputFormatter(record.count) }}
            </template>
            <template v-else-if="column.key === 'remark'">
              {{ record.remark || '-' }}
            </template>
          </template>
        </Table>
      </div>
    </template>
  </div>
</template>
