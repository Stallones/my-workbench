<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpPurchaseInApi } from '#/api/erp/purchase/in';

import { computed, ref } from 'vue';

import { useAccess } from '@vben/access';
import { useVbenDrawer } from '@vben/common-ui';
import { erpNumberFormatter } from '@vben/utils';

import { Button, Descriptions, message, Table, Tag } from 'ant-design-vue';

import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getAccountSimpleList } from '#/api/erp/finance/account';
import { getPurchaseIn } from '#/api/erp/purchase/in';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import { DictTag } from '#/components/dict-tag';
import { toDateString } from '#/views/erp/construction/shared/date';
import {
  formatDateTimeDisplay,
  getErrorMessage,
} from '#/views/erp/stock/shared/owner-workbench';

import { formatPurchaseCount } from '../../order/data';
import ProofImagePreview from '../../shared/proof-image-preview.vue';
import {
  PURCHASE_INVOICE_STATUS_DICT,
  PURCHASE_INVOICE_TYPE_DICT,
} from '../data';
import DocFlowTimeline from '#/views/erp/construction/shared/doc-flow-timeline.vue';

const emit = defineEmits<{
  registerInvoice: [doc: ErpPurchaseInApi.PurchaseIn];
}>();

const { hasAccessByCodes } = useAccess();

const detailRecord = ref<ErpPurchaseInApi.PurchaseIn>();
const projectNameMap = ref<Record<number, string>>({});
const warehouseNameMap = ref<Record<number, string>>({});
const accountNameMap = ref<Record<number, string>>({});

const isApproved = computed(() => detailRecord.value?.status === 20);
const canRegisterInvoice = computed(
  () =>
    Boolean(detailRecord.value?.id) &&
    isApproved.value &&
    detailRecord.value?.invoiceStatus !== 'RECEIVED' &&
    hasAccessByCodes(['erp:purchase-in:register-invoice']),
);

const getTitle = computed(() =>
  detailRecord.value?.no
    ? `采购入库详情（${detailRecord.value.no}）`
    : '采购入库详情',
);

function round2(value: number) {
  return Number(value.toFixed(2));
}

function resolveItemGross(record: ErpPurchaseInApi.PurchaseInItem): number {
  if (record.totalPrice !== undefined && record.totalPrice !== null) {
    return Number(record.totalPrice);
  }
  const net =
    record.totalProductPrice !== undefined && record.totalProductPrice !== null
      ? Number(record.totalProductPrice)
      : round2(Number(record.purchasePrice ?? 0) * Number(record.count ?? 0));
  const tax =
    record.taxPrice !== undefined && record.taxPrice !== null
      ? Number(record.taxPrice)
      : round2(net * (Number(record.taxPercent ?? 0) / 100));
  return round2(net + tax);
}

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

const detailColumns: TableColumnsType<ErpPurchaseInApi.PurchaseInItem> = [
  { title: '入库唯一Key', key: 'inKey', width: 210, fixed: 'left' },
  { title: '序号', key: 'seq', width: 55, align: 'center' },
  { title: '物料编码', dataIndex: 'itemCode', key: 'itemCode', width: 135 },
  {
    title: '材料名称',
    dataIndex: 'itemName',
    key: 'itemName',
    width: 170,
    ellipsis: true,
  },
  {
    title: '规格型号',
    dataIndex: 'spec',
    key: 'spec',
    width: 140,
    ellipsis: true,
  },
  { title: '单位', dataIndex: 'unit', key: 'unit', width: 70, align: 'center' },
  { title: '入库数量', key: 'count', width: 95, align: 'right' },
  { title: '未税单价', key: 'purchasePrice', width: 105, align: 'right' },
  { title: '税率(%)', key: 'taxPercent', width: 80, align: 'right' },
  { title: '税额', key: 'taxPrice', width: 100, align: 'right' },
  { title: '含税小计', key: 'totalPrice', width: 110, align: 'right' },
  {
    title: '备注',
    dataIndex: 'remark',
    key: 'remark',
    width: 140,
    ellipsis: true,
  },
];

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
      return;
    }
    detailRecord.value = undefined;
    const data = drawerApi.getData() as undefined | { id?: number };
    if (!data?.id) {
      return;
    }
    drawerApi.lock();
    try {
      const [projects, warehouses, accounts, doc] = await Promise.all([
        getProjectSimpleList().catch(() => []),
        getWarehouseSimpleList().catch(() => []),
        getAccountSimpleList().catch(() => []),
        getPurchaseIn(data.id),
      ]);
      projectNameMap.value = Object.fromEntries(
        projects.flatMap((p) => (p.id ? [[p.id, p.name]] : [])),
      );
      warehouseNameMap.value = Object.fromEntries(
        warehouses.flatMap((w) => (w.id ? [[w.id, w.name]] : [])),
      );
      accountNameMap.value = Object.fromEntries(
        accounts.flatMap((a) => (a.id ? [[a.id, a.name]] : [])),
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

function handleRegisterInvoice() {
  const doc = detailRecord.value;
  if (!doc) {
    return;
  }
  void drawerApi.close().then(() => {
    emit('registerInvoice', doc);
  });
}

defineExpose({ drawerApi });
</script>

<template>
  <Drawer :title="getTitle">
    <template #extra>
      <Button
        v-if="canRegisterInvoice"
        size="small"
        type="primary"
        @click="handleRegisterInvoice"
      >
        登记收票
      </Button>
    </template>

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
        <Descriptions.Item label="实付 / 含税总额">
          <span class="font-semibold text-primary">
            ¥{{ erpNumberFormatter(detailRecord?.totalPrice ?? 0, 2) }}
          </span>
          <span
            v-if="Number(detailRecord?.discountPrice ?? 0) > 0"
            class="ml-2 text-xs text-amber-600"
          >
            (已抹零 ¥{{ erpNumberFormatter(detailRecord?.discountPrice ?? 0, 2) }})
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
        <Descriptions.Item label="发票类型">
          <DictTag
            v-if="detailRecord?.invoiceType"
            :type="PURCHASE_INVOICE_TYPE_DICT"
            :value="detailRecord.invoiceType"
          />
          <span v-else>-</span>
        </Descriptions.Item>
        <Descriptions.Item label="收票状态">
          <DictTag
            v-if="detailRecord?.invoiceStatus"
            :type="PURCHASE_INVOICE_STATUS_DICT"
            :value="detailRecord.invoiceStatus"
          />
          <span v-else>-</span>
        </Descriptions.Item>
        <Descriptions.Item label="发票号 / 开票日期">
          {{ detailRecord?.invoiceNo || '-' }} /
          {{ toDateString(detailRecord?.invoiceDate) || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="结算账户">
          {{ resolveName(accountNameMap, detailRecord?.accountId) }}
        </Descriptions.Item>
        <Descriptions.Item label="未税 / 税额">
          ¥{{ erpNumberFormatter(detailRecord?.totalProductPrice ?? 0, 2) }} /
          ¥{{ erpNumberFormatter(detailRecord?.totalTaxPrice ?? 0, 2) }}
        </Descriptions.Item>
        <Descriptions.Item label="已付 / 待付">
          ¥{{ erpNumberFormatter(detailRecord?.paymentPrice ?? 0, 2) }} / ¥{{
            erpNumberFormatter(detailRecord?.remainingPayableAmount ?? 0, 2)
          }}
        </Descriptions.Item>
        <Descriptions.Item label="入库时间">
          {{ formatDateTimeDisplay(detailRecord?.inTime) }}
        </Descriptions.Item>
        <Descriptions.Item label="到场日 / 车号">
          {{ toDateString(detailRecord?.arrivalDate) || '-' }} /
          {{ detailRecord?.truckNo || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="合计数量">
          {{ formatPurchaseCount(detailRecord?.totalCount ?? 0) }}
        </Descriptions.Item>
        <Descriptions.Item label="备注">
          {{ detailRecord?.remark || '-' }}
        </Descriptions.Item>
        <Descriptions.Item
          v-if="detailRecord?.paymentProofImages?.length"
          label="支付截图"
          :span="2"
        >
          <ProofImagePreview
            :urls="detailRecord.paymentProofImages"
            :size="72"
          />
        </Descriptions.Item>
        <Descriptions.Item
          v-if="detailRecord?.proofImages?.length || detailRecord?.fileUrl"
          label="收据 / 货单"
        >
          <ProofImagePreview
            :urls="detailRecord?.proofImages"
            :fallback-url="detailRecord?.fileUrl"
            :size="72"
          />
        </Descriptions.Item>
        <Descriptions.Item v-if="detailRecord?.invoiceFileUrl" label="发票附件">
          <ProofImagePreview
            :fallback-url="detailRecord?.invoiceFileUrl"
            :size="72"
          />
        </Descriptions.Item>
      </Descriptions>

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
          <template v-else-if="column.key === 'purchasePrice'">
            ¥{{ erpNumberFormatter(record.purchasePrice ?? 0, 2) }}
          </template>
          <template v-else-if="column.key === 'taxPercent'">
            {{ Number(record.taxPercent ?? 0) }}%
          </template>
          <template v-else-if="column.key === 'taxPrice'">
            ¥{{ erpNumberFormatter(record.taxPrice ?? 0, 2) }}
          </template>
          <template v-else-if="column.key === 'totalPrice'">
            <span class="font-medium">
              ¥{{ erpNumberFormatter(resolveItemGross(record), 2) }}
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
