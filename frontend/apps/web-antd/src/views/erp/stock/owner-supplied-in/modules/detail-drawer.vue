<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';
import type { Dayjs } from 'dayjs';

import type { ErpOwnerSuppliedInApi } from '#/api/erp/stock/owner-supplied-in';
import type { ErpWarehouseApi } from '#/api/erp/stock/warehouse';
import type { SelectOptionItem } from '#/views/erp/stock/shared/owner-workbench';

import { computed, reactive, ref } from 'vue';

import { useVbenDrawer } from '@vben/common-ui';
import { erpCountInputFormatter } from '@vben/utils';

import { Button, Descriptions, Table, Tag } from 'ant-design-vue';

import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getCustomerSimpleList } from '#/api/erp/customer';
import { getOwnerSuppliedIn } from '#/api/erp/stock/owner-supplied-in';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import { toDateString } from '#/views/erp/construction/shared/date';
import {
  ensureWarehouseOption,
  formatDateTimeDisplay,
  getBoqCategoryLabel,
  loadProjectContractOptions,
  loadProjectWarehouseOptions,
  toDayjs,
} from '#/views/erp/stock/shared/owner-workbench';

const detailRecord = ref<ErpOwnerSuppliedInApi.OwnerSuppliedIn>();
const loading = ref(false);

const header = reactive<{
  arrivalDate?: string;
  contractId?: number;
  customerId?: number;
  fileUrl: string;
  inTime?: Dayjs;
  no?: string;
  projectId?: number;
  remark: string;
  status?: number;
  truckNo: string;
  warehouseId?: number;
}>({
  no: undefined,
  status: undefined,
  projectId: undefined,
  contractId: undefined,
  warehouseId: undefined,
  customerId: undefined,
  arrivalDate: undefined,
  inTime: undefined,
  truckNo: '',
  remark: '',
  fileUrl: '',
});

const items = ref<ErpOwnerSuppliedInApi.OwnerSuppliedInItem[]>([]);
const projectOptions = ref<SelectOptionItem[]>([]);
const contractOptions = ref<SelectOptionItem[]>([]);
const warehouseOptions = ref<SelectOptionItem[]>([]);
const customerOptions = ref<SelectOptionItem[]>([]);

const drawerTitle = computed(() => {
  const noSuffix = header.no ? `（${header.no}）` : '';
  return `甲供入库单详情${noSuffix}`;
});

const totalCount = computed(() =>
  items.value.reduce((sum, item) => sum + Number(item.count || 0), 0),
);

const detailColumns: TableColumnsType<ErpOwnerSuppliedInApi.OwnerSuppliedInItem> =
  [
    {
      title: '序号',
      key: 'seq',
      width: 60,
      align: 'center',
    },
    {
      title: '编码',
      dataIndex: 'itemCode',
      key: 'itemCode',
      width: 130,
    },
    {
      title: '名称',
      key: 'name',
      width: 200,
    },
    {
      title: '规格型号',
      dataIndex: 'spec',
      key: 'spec',
      width: 160,
    },
    {
      title: '材质',
      dataIndex: 'material',
      key: 'material',
      width: 110,
    },
    {
      title: '专业分类',
      key: 'category',
      width: 110,
    },
    {
      title: '单位',
      dataIndex: 'unit',
      key: 'unit',
      width: 80,
      align: 'center',
    },
    {
      title: '数量',
      key: 'count',
      width: 110,
      align: 'right',
    },
    {
      title: '位号',
      dataIndex: 'positionNo',
      key: 'positionNo',
      width: 110,
    },
    {
      title: '质量证明文件',
      key: 'qualityCertStatus',
      width: 110,
      align: 'center',
    },
    {
      title: '变更说明',
      dataIndex: 'changeNote',
      key: 'changeNote',
      width: 130,
    },
    {
      title: '备注',
      dataIndex: 'remark',
      key: 'remark',
      width: 160,
    },
  ];

function resolveOptionLabel(options: SelectOptionItem[], id?: number): string {
  if (!id) {
    return '-';
  }
  return options.find((item) => item.value === id)?.label || `#${id}`;
}

function resetState() {
  detailRecord.value = undefined;
  header.no = undefined;
  header.status = undefined;
  header.projectId = undefined;
  header.contractId = undefined;
  header.warehouseId = undefined;
  header.customerId = undefined;
  header.arrivalDate = undefined;
  header.inTime = undefined;
  header.truckNo = '';
  header.remark = '';
  header.fileUrl = '';
  items.value = [];
  contractOptions.value = [];
  warehouseOptions.value = [];
}

const [Drawer, drawerApi] = useVbenDrawer({
  appendToMain: true,
  class: 'w-1/2! min-w-[680px]! max-w-none!',
  closeOnClickModal: true,
  contentClass: 'flex flex-col overflow-hidden p-3',
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      resetState();
      return;
    }
    resetState();
    const data = drawerApi.getData() as { id?: number };
    if (!data?.id) {
      return;
    }
    loading.value = true;
    drawerApi.lock();
    try {
      const [projects, customers, warehouses, detail] = await Promise.all([
        getProjectSimpleList().catch(() => []),
        getCustomerSimpleList().catch(() => []),
        getWarehouseSimpleList().catch(() => [] as ErpWarehouseApi.Warehouse[]),
        getOwnerSuppliedIn(data.id),
      ]);
      projectOptions.value = projects.flatMap((item) =>
        item.id === undefined ? [] : [{ label: item.name, value: item.id }],
      );
      customerOptions.value = customers.flatMap((item) =>
        item.id === undefined ? [] : [{ label: item.name, value: item.id }],
      );
      detailRecord.value = detail;
      header.no = detail.no;
      header.status = detail.status;
      header.projectId = detail.projectId;
      header.contractId = detail.contractId;
      header.warehouseId = detail.warehouseId;
      header.customerId = detail.customerId;
      header.arrivalDate = toDateString(detail.arrivalDate);
      header.inTime = toDayjs(detail.inTime);
      header.truckNo = detail.truckNo || '';
      header.remark = detail.remark || '';
      header.fileUrl = detail.fileUrl || '';
      items.value = detail.items || [];

      if (detail.projectId) {
        const [contracts, warehouseRes] = await Promise.all([
          loadProjectContractOptions(detail.projectId),
          loadProjectWarehouseOptions(detail.projectId, warehouses),
        ]);
        contractOptions.value = contracts;
        warehouseOptions.value = ensureWarehouseOption(
          warehouseRes.options,
          detail.warehouseId,
          warehouses,
        );
      } else {
        const warehouseRes = await loadProjectWarehouseOptions(
          undefined,
          warehouses,
        );
        warehouseOptions.value = ensureWarehouseOption(
          warehouseRes.options,
          detail.warehouseId,
          warehouses,
        );
      }
    } finally {
      loading.value = false;
      drawerApi.unlock();
    }
  },
});
</script>

<template>
  <Drawer :title="drawerTitle">
    <div class="flex min-h-0 flex-1 flex-col gap-3 overflow-y-auto pr-1">
      <Descriptions size="small" bordered :column="2">
        <Descriptions.Item label="入库单号">
          {{ header.no || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="状态">
          <Tag :color="header.status === 20 ? 'success' : 'default'">
            {{ header.status === 20 ? '已审核' : '草稿' }}
          </Tag>
        </Descriptions.Item>
        <Descriptions.Item label="合计数量">
          <span class="font-semibold text-primary">
            {{ erpCountInputFormatter(detailRecord?.totalCount ?? totalCount) }}
          </span>
        </Descriptions.Item>
        <Descriptions.Item label="项目">
          {{ resolveOptionLabel(projectOptions, header.projectId) }}
        </Descriptions.Item>
        <Descriptions.Item label="合同">
          {{ resolveOptionLabel(contractOptions, header.contractId) }}
        </Descriptions.Item>
        <Descriptions.Item label="现场仓">
          {{ resolveOptionLabel(warehouseOptions, header.warehouseId) }}
        </Descriptions.Item>
        <Descriptions.Item label="到场日">
          {{ header.arrivalDate || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="入库时间">
          {{ formatDateTimeDisplay(detailRecord?.inTime ?? header.inTime) }}
        </Descriptions.Item>
        <Descriptions.Item label="车号">
          {{ header.truckNo || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="甲方">
          {{
            detailRecord?.customerName ||
            resolveOptionLabel(customerOptions, header.customerId)
          }}
        </Descriptions.Item>
        <Descriptions.Item label="备注" :span="2">
          {{ header.remark || '-' }}
        </Descriptions.Item>
        <Descriptions.Item v-if="header.fileUrl" label="附件" :span="2">
          <a
            :href="header.fileUrl"
            target="_blank"
            rel="noopener noreferrer"
            class="text-primary underline"
          >
            查看 / 下载附件
          </a>
        </Descriptions.Item>
      </Descriptions>

      <Table
        size="small"
        bordered
        :loading="loading"
        :row-key="(record: any, idx?: number) => record.id ?? idx"
        :columns="detailColumns"
        :data-source="detailRecord?.items || items"
        :pagination="false"
        :scroll="{ x: 'max-content' }"
      >
        <template #bodyCell="{ column, record, index }">
          <template v-if="column.key === 'seq'">
            {{ index + 1 }}
          </template>
          <template v-else-if="column.key === 'itemCode'">
            {{ record.itemCode || '-' }}
          </template>
          <template v-else-if="column.key === 'name'">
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
          <template v-else-if="column.key === 'count'">
            <span :class="record.strikethrough ? 'text-red-600 line-through' : ''">
              {{ erpCountInputFormatter(record.count) }}
            </span>
          </template>
          <template v-else-if="column.key === 'positionNo'">
            <span :class="record.strikethrough ? 'text-red-600 line-through' : ''">
              {{ record.positionNo || '-' }}
            </span>
          </template>
          <template v-else-if="column.key === 'qualityCertStatus'">
            <span
              :class="
                record.strikethrough
                  ? 'text-red-600 line-through'
                  : record.qualityCertStatus === '有'
                    ? 'font-medium text-red-600'
                    : ''
              "
            >
              {{ record.qualityCertStatus || '-' }}
            </span>
          </template>
          <template v-else-if="column.key === 'changeNote'">
            <span :class="record.strikethrough ? 'text-red-600' : ''">
              {{ record.changeNote || '-' }}
            </span>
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
