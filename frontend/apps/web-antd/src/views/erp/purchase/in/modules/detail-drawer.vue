<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpPurchaseInApi } from '#/api/erp/purchase/in';

import { computed, ref } from 'vue';

import { useVbenDrawer } from '@vben/common-ui';

import { Button, Checkbox, Descriptions, message, Table, Tag } from 'ant-design-vue';

import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getPurchaseIn } from '#/api/erp/purchase/in';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import { toDateString } from '#/views/erp/construction/shared/date';
import DocFlowTimeline from '#/views/erp/construction/shared/doc-flow-timeline.vue';
import {
  formatDateTimeDisplay,
  getErrorMessage,
} from '#/views/erp/stock/shared/owner-workbench';

import { formatPurchaseCount } from '../../order/data';

const detailRecord = ref<ErpPurchaseInApi.PurchaseIn>();
const showInKey = ref(false);
const projectNameMap = ref<Record<number, string>>({});
const warehouseNameMap = ref<Record<number, string>>({});

const isApproved = computed(() => detailRecord.value?.status === 20);

const getTitle = computed(() =>
  detailRecord.value?.no
    ? `采购入库详情（${detailRecord.value.no}）`
    : '采购入库详情',
);

function resolveInKey(record: ErpPurchaseInApi.PurchaseInItem): string {
  if (record.inKey) {
    return record.inKey;
  }
  if (detailRecord.value?.no && record.itemCode) {
    return `${detailRecord.value.no}-${record.itemCode}`;
  }
  return '-';
}

const detailItems = computed(() => detailRecord.value?.items ?? []);

const detailColumns = computed<
  TableColumnsType<ErpPurchaseInApi.PurchaseInItem>
>(() => {
  const cols: TableColumnsType<ErpPurchaseInApi.PurchaseInItem> = [
    { title: '序号', key: 'seq', width: 55, align: 'center' },
    {
      title: '材料名称',
      dataIndex: 'itemName',
      key: 'itemName',
      width: 190,
      ellipsis: true,
    },
    {
      title: '规格型号',
      dataIndex: 'spec',
      key: 'spec',
      width: 160,
      ellipsis: true,
    },
    { title: '单位', dataIndex: 'unit', key: 'unit', width: 70, align: 'center' },
    { title: '入库数量', key: 'count', width: 105, align: 'right' },
    {
      title: '备注',
      dataIndex: 'remark',
      key: 'remark',
      width: 170,
      ellipsis: true,
    },
    { title: '物料编码', dataIndex: 'itemCode', key: 'itemCode', width: 145 },
  ];
  if (showInKey.value) {
    cols.push({ title: '入库唯一Key', key: 'inKey', width: 210 });
  }
  return cols;
});

function resolveName(map: Record<number, string>, id?: number): string {
  if (!id) {
    return '-';
  }
  return map[id] || `#${id}`;
}

const [Drawer, drawerApi] = useVbenDrawer({
  appendToMain: true,
  class: 'w-1/2! min-w-[680px]! max-w-none!',
  closeOnClickModal: true,
  contentClass: 'flex flex-col overflow-hidden p-3',
  showCancelButton: false,
  showConfirmButton: false,
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      detailRecord.value = undefined;
      showInKey.value = false;
      return;
    }
    detailRecord.value = undefined;
    showInKey.value = false;
    const data = drawerApi.getData() as undefined | { id?: number };
    if (!data?.id) {
      return;
    }
    drawerApi.lock();
    try {
      const [projects, warehouses, doc] = await Promise.all([
        getProjectSimpleList().catch(() => []),
        getWarehouseSimpleList().catch(() => []),
        getPurchaseIn(data.id),
      ]);
      projectNameMap.value = Object.fromEntries(
        projects.flatMap((p) => (p.id ? [[p.id, p.name]] : [])),
      );
      warehouseNameMap.value = Object.fromEntries(
        warehouses.flatMap((w) => (w.id ? [[w.id, w.name]] : [])),
      );
      detailRecord.value = doc;
    } catch (error: unknown) {
      message.error(getErrorMessage(error, '加载采购入库详情失败'));
      await drawerApi.close();
    } finally {
      drawerApi.unlock();
    }
  },
});

defineExpose({ drawerApi });
</script>

<template>
  <Drawer :title="getTitle">
    <div class="flex min-h-0 flex-1 flex-col gap-3 overflow-y-auto pr-1">
      <DocFlowTimeline
        v-if="detailRecord?.id"
        :doc-id="detailRecord.id"
        doc-type="PURCHASE_IN"
        @navigate="drawerApi.close()"
      />
      <Descriptions size="small" bordered :column="2">
        <Descriptions.Item label="入库单号">
          <span class="font-mono">{{ detailRecord?.no || '-' }}</span>
        </Descriptions.Item>
        <Descriptions.Item label="入库状态">
          <Tag :color="isApproved ? 'success' : 'default'">
            {{ isApproved ? '已入库' : '待入库' }}
          </Tag>
        </Descriptions.Item>
        <Descriptions.Item label="关联采购订单">
          <span class="font-mono">{{ detailRecord?.orderNo || '-' }}</span>
        </Descriptions.Item>
        <Descriptions.Item label="合计数量">
          <span class="font-semibold tabular-nums">
            {{ formatPurchaseCount(detailRecord?.totalCount ?? 0) }}
          </span>
        </Descriptions.Item>
        <Descriptions.Item label="所属项目">
          {{ resolveName(projectNameMap, detailRecord?.projectId) }}
        </Descriptions.Item>
        <Descriptions.Item label="现场仓">
          {{ resolveName(warehouseNameMap, detailRecord?.warehouseId) }}
        </Descriptions.Item>
        <Descriptions.Item label="供应商" :span="2">
          {{ detailRecord?.supplierName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="入库时间">
          {{ formatDateTimeDisplay(detailRecord?.inTime) }}
        </Descriptions.Item>
        <Descriptions.Item label="到场日 / 车号">
          {{ toDateString(detailRecord?.arrivalDate) || '-' }} /
          {{ detailRecord?.truckNo || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="备注" :span="2">
          {{ detailRecord?.remark || '-' }}
        </Descriptions.Item>
      </Descriptions>

      <div class="flex items-center justify-between">
        <span class="text-sm font-medium text-foreground">入库明细</span>
        <Checkbox v-model:checked="showInKey" class="text-xs">
          显示入库唯一Key
        </Checkbox>
      </div>

      <Table
        size="small"
        bordered
        :row-key="(record: any, idx?: number) => record.id ?? idx"
        :columns="detailColumns"
        :data-source="detailItems"
        :pagination="false"
        :scroll="{ x: 'max-content' }"
      >
        <template #bodyCell="{ column, record, index }">
          <template v-if="column.key === 'inKey'">
            <Tag color="blue" class="!mr-0 font-mono text-xs">
              {{ resolveInKey(record) }}
            </Tag>
          </template>
          <template v-else-if="column.key === 'seq'">
            {{ index + 1 }}
          </template>
          <template v-else-if="column.key === 'itemCode'">
            <span class="font-mono text-xs">{{ record.itemCode || '-' }}</span>
          </template>
          <template v-else-if="column.key === 'spec'">
            {{ record.spec || '-' }}
          </template>
          <template v-else-if="column.key === 'unit'">
            {{ record.unit || '-' }}
          </template>
          <template v-else-if="column.key === 'count'">
            {{ formatPurchaseCount(record.count ?? 0) }}
          </template>
          <template v-else-if="column.key === 'remark'">
            {{ record.remark || '-' }}
          </template>
        </template>
      </Table>
    </div>

    <template #footer>
      <div class="flex justify-end">
        <Button @click="drawerApi.close()">关闭</Button>
      </div>
    </template>
  </Drawer>
</template>
