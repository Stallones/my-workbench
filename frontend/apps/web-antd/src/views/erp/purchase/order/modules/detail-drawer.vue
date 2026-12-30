<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpPurchaseOrderApi } from '#/api/erp/purchase/order';
import type { ErpWarehouseApi } from '#/api/erp/stock/warehouse';
import type { SelectOptionItem } from '#/views/erp/stock/shared/owner-workbench';

import { computed, reactive, ref } from 'vue';

import { useAccess } from '@vben/access';
import { useVbenDrawer } from '@vben/common-ui';
import { erpNumberFormatter } from '@vben/utils';

import { Button, Descriptions, message, Table, Tag } from 'ant-design-vue';

import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getAccountSimpleList } from '#/api/erp/finance/account';
import {
  getPurchaseOrder,
  getPurchaseOrderItemList,
} from '#/api/erp/purchase/order';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import { toDateString } from '#/views/erp/construction/shared/date';
import {
  ensureWarehouseOption,
  formatDateTimeDisplay,
  getErrorMessage,
  loadProjectContractOptions,
  loadProjectWarehouseOptions,
} from '#/views/erp/stock/shared/owner-workbench';

import {
  getCategoryOptions,
  MATERIAL_CATEGORY_FALLBACK,
} from '../../catalog/data';
import ProofImagePreview from '../../shared/proof-image-preview.vue';
import { formatPurchaseCount, getInvoiceTypeOptions } from '../data';

const emit = defineEmits<{
  edit: [order: ErpPurchaseOrderApi.PurchaseOrder];
}>();

const INVOICE_TYPE_FALLBACK: Array<{
  label: string;
  value: ErpPurchaseOrderApi.InvoiceType;
}> = [
  { label: '不开票', value: 'NONE' },
  { label: '普通发票', value: 'NORMAL' },
  { label: '专用发票', value: 'SPECIAL' },
];

const INVOICE_DEFAULT_TAX: Record<ErpPurchaseOrderApi.InvoiceType, number> = {
  NONE: 0,
  NORMAL: 3,
  SPECIAL: 13,
};

const { hasAccessByCodes } = useAccess();

const detailRecord = ref<ErpPurchaseOrderApi.PurchaseOrder>();
const items = ref<ErpPurchaseOrderApi.PurchaseOrderItem[]>([]);
const canEditOrder = computed(
  () =>
    header.status === 10 &&
    Boolean(detailRecord.value?.id) &&
    hasAccessByCodes(['erp:purchase-order:update']),
);

function handleEditOrder() {
  const order = detailRecord.value;
  if (!order) {
    return;
  }
  void drawerApi.close().then(() => {
    emit('edit', order);
  });
}

const header = reactive<{
  accountId?: number;
  arrivalDate?: string;
  contractId?: number;
  defaultTaxPercent: number;
  depositPrice: number;
  discountPercent: number;
  fileUrl: string;
  invoiceType: ErpPurchaseOrderApi.InvoiceType;
  no?: string;
  orderTime?: Date | string;
  projectId?: number;
  proofImages: string[];
  remark: string;
  status?: number;
  supplierName?: string;
  truckNo: string;
  warehouseId?: number;
}>({
  invoiceType: 'NONE',
  defaultTaxPercent: 0,
  discountPercent: 0,
  depositPrice: 0,
  truckNo: '',
  remark: '',
  fileUrl: '',
  proofImages: [],
});

const projectOptions = ref<SelectOptionItem[]>([]);
const contractOptions = ref<SelectOptionItem[]>([]);
const warehouseOptions = ref<SelectOptionItem[]>([]);
const accountOptions = ref<SelectOptionItem[]>([]);
const allWarehouses = ref<ErpWarehouseApi.Warehouse[]>([]);

function round2(value: number) {
  return Number(value.toFixed(2));
}

function round6(value: number) {
  return Number(value.toFixed(6));
}

const categoryOptions = computed(() => {
  const dict = getCategoryOptions();
  if (dict && dict.length > 0) {
    return dict.map((item) => ({ label: item.label, value: item.value }));
  }
  return [...MATERIAL_CATEGORY_FALLBACK];
});

function getCategoryLabel(category?: string): string {
  if (!category) {
    return '-';
  }
  return (
    categoryOptions.value.find((item) => item.value === category)?.label ||
    category
  );
}

const invoiceTypeOptions = computed(() => {
  const dict = getInvoiceTypeOptions();
  if (dict && dict.length > 0) {
    return dict.map((item) => ({
      label: item.label,
      value: item.value as ErpPurchaseOrderApi.InvoiceType,
    }));
  }
  return [...INVOICE_TYPE_FALLBACK];
});

function getInvoiceTypeLabel(
  invoiceType?: ErpPurchaseOrderApi.InvoiceType,
): string {
  if (!invoiceType) {
    return '-';
  }
  return (
    invoiceTypeOptions.value.find((item) => item.value === invoiceType)
      ?.label || invoiceType
  );
}

const getTitle = computed(() =>
  header.no ? `采购订单详情（${header.no}）` : '采购订单详情',
);

const orderTotals = computed(() => {
  let totalNet = 0;
  let totalTax = 0;
  for (const item of items.value) {
    const net = round2(
      Number(item.purchasePrice || 0) * Number(item.count || 0),
    );
    const tax = round2(net * (Number(item.taxPercent || 0) / 100));
    totalNet = round2(totalNet + net);
    totalTax = round2(totalTax + tax);
  }
  const totalGross = round2(totalNet + totalTax);
  const discountPrice =
    detailRecord.value?.discountPrice !== undefined &&
    detailRecord.value?.discountPrice !== null
      ? round2(Number(detailRecord.value.discountPrice))
      : round2(totalGross * (Number(header.discountPercent || 0) / 100));
  const payable = round2(totalGross - discountPrice);
  return {
    totalNet,
    totalTax,
    totalGross,
    discountPrice,
    payable,
  };
});

const detailItems = computed(() => {
  const source = detailRecord.value?.items ?? items.value;
  return source.map((item) => {
    const net =
      item.totalProductPrice ??
      item.totalPrice ??
      round2(Number(item.purchasePrice || 0) * Number(item.count || 0));
    const tax =
      item.taxPrice ?? round2(net * (Number(item.taxPercent || 0) / 100));
    const gross = item.totalPriceTaxIncl ?? round2(net + tax);
    const grossUnit =
      item.grossUnitPrice ??
      round6(
        Number(item.purchasePrice || 0) *
          (1 + Number(item.taxPercent || 0) / 100),
      );
    return {
      ...item,
      totalProductPrice: net,
      taxPrice: tax,
      totalPriceTaxIncl: gross,
      grossUnitPrice: grossUnit,
    };
  });
});

const detailColumns: TableColumnsType<ErpPurchaseOrderApi.PurchaseOrderItem> = [
  { title: '序号', key: 'seq', width: 55, align: 'center' },
  { title: '材料编码', dataIndex: 'itemCode', key: 'itemCode', width: 140 },
  { title: '材料名称', dataIndex: 'itemName', key: 'itemName', width: 180 },
  { title: '规格型号', dataIndex: 'spec', key: 'spec', width: 150 },
  { title: '分类', key: 'category', width: 100 },
  { title: '单位', dataIndex: 'unit', key: 'unit', width: 75, align: 'center' },
  { title: '数量', key: 'count', width: 95, align: 'right' },
  { title: '未税单价', key: 'purchasePrice', width: 105, align: 'right' },
  { title: '含税单价', key: 'grossUnitPrice', width: 105, align: 'right' },
  { title: '税率(%)', key: 'taxPercent', width: 85, align: 'right' },
  { title: '未税金额', key: 'totalProductPrice', width: 110, align: 'right' },
  { title: '税额', key: 'taxPrice', width: 100, align: 'right' },
  { title: '含税金额', key: 'totalPriceTaxIncl', width: 110, align: 'right' },
  { title: '备注', dataIndex: 'remark', key: 'remark', width: 140 },
];

function resolveOptionLabel(options: SelectOptionItem[], id?: number): string {
  if (!id) {
    return '-';
  }
  return options.find((item) => item.value === id)?.label || `#${id}`;
}

function resetState() {
  detailRecord.value = undefined;
  items.value = [];
  header.no = undefined;
  header.status = undefined;
  header.projectId = undefined;
  header.contractId = undefined;
  header.warehouseId = undefined;
  header.supplierName = undefined;
  header.orderTime = undefined;
  header.invoiceType = 'NONE';
  header.defaultTaxPercent = 0;
  header.accountId = undefined;
  header.discountPercent = 0;
  header.depositPrice = 0;
  header.arrivalDate = undefined;
  header.truckNo = '';
  header.remark = '';
  header.fileUrl = '';
  header.proofImages = [];
  contractOptions.value = [];
  warehouseOptions.value = [];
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
      resetState();
      return;
    }
    resetState();
    const data = drawerApi.getData() as undefined | { id?: number };
    if (!data?.id) {
      return;
    }
    drawerApi.lock();
    try {
      const [projects, accounts, warehouses, order] = await Promise.all([
        getProjectSimpleList().catch(() => []),
        getAccountSimpleList().catch(() => []),
        getWarehouseSimpleList().catch(() => []),
        getPurchaseOrder(data.id),
      ]);
      projectOptions.value = projects.flatMap((item) =>
        item.id === undefined ? [] : [{ label: item.name, value: item.id }],
      );
      accountOptions.value = accounts.flatMap((item) =>
        item.id === undefined ? [] : [{ label: item.name, value: item.id }],
      );
      allWarehouses.value = warehouses;

      const orderItems =
        order.items && order.items.length > 0
          ? order.items
          : await getPurchaseOrderItemList(data.id).catch(() => []);
      detailRecord.value = { ...order, items: orderItems };
      items.value = orderItems;

      header.no = order.no;
      header.status = order.status;
      header.projectId = order.projectId;
      header.contractId =
        order.contractId && order.contractId > 0 ? order.contractId : undefined;
      header.warehouseId = order.warehouseId;
      header.supplierName = order.supplierName;
      header.orderTime = order.orderTime;
      header.invoiceType = (order.invoiceType ??
        'NONE') as ErpPurchaseOrderApi.InvoiceType;
      header.defaultTaxPercent =
        order.defaultTaxPercent !== undefined &&
        order.defaultTaxPercent !== null
          ? Number(order.defaultTaxPercent)
          : (INVOICE_DEFAULT_TAX[header.invoiceType] ?? 0);
      header.accountId = order.accountId;
      header.discountPercent = Number(order.discountPercent ?? 0);
      header.depositPrice = Number(order.depositPrice ?? 0);
      header.arrivalDate = toDateString(order.arrivalDate);
      header.truckNo = order.truckNo || '';
      header.remark = order.remark || '';
      header.fileUrl = order.fileUrl || '';
      header.proofImages =
        order.proofImages && order.proofImages.length > 0
          ? [...order.proofImages]
          : order.fileUrl
            ? [order.fileUrl]
            : [];

      if (order.projectId) {
        const [contracts, warehouseRes] = await Promise.all([
          loadProjectContractOptions(order.projectId),
          loadProjectWarehouseOptions(order.projectId, allWarehouses.value),
        ]);
        contractOptions.value = contracts;
        warehouseOptions.value = ensureWarehouseOption(
          warehouseRes.options,
          header.warehouseId,
          allWarehouses.value,
        );
      }
    } catch (error: unknown) {
      message.error(getErrorMessage(error, '加载采购订单详情失败'));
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
    <template #extra>
      <Button
        v-if="canEditOrder"
        size="small"
        type="primary"
        @click="handleEditOrder"
      >
        编辑
      </Button>
    </template>
    <div class="flex min-h-0 flex-1 flex-col gap-3 overflow-y-auto pr-1">
      <Descriptions size="small" bordered :column="2">
        <Descriptions.Item label="订单单号">
          {{ header.no || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="状态">
          <Tag :color="header.status === 20 ? 'success' : 'default'">
            {{ header.status === 20 ? '已审批' : '草稿' }}
          </Tag>
        </Descriptions.Item>
        <Descriptions.Item label="实付总额（折后应付）">
          <span class="font-semibold text-primary">
            ¥{{
              erpNumberFormatter(
                detailRecord?.totalPrice ?? orderTotals.payable,
                2,
              )
            }}
          </span>
        </Descriptions.Item>
        <Descriptions.Item label="项目">
          {{ resolveOptionLabel(projectOptions, header.projectId) }}
        </Descriptions.Item>
        <Descriptions.Item label="合同">
          {{
            header.contractId
              ? resolveOptionLabel(contractOptions, header.contractId)
              : '项目级（无合同）'
          }}
        </Descriptions.Item>
        <Descriptions.Item label="现场仓">
          {{ resolveOptionLabel(warehouseOptions, header.warehouseId) }}
        </Descriptions.Item>
        <Descriptions.Item label="供应商">
          {{ detailRecord?.supplierName || header.supplierName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="采购时间">
          {{
            formatDateTimeDisplay(detailRecord?.orderTime ?? header.orderTime)
          }}
        </Descriptions.Item>
        <Descriptions.Item label="发票类型 / 默认税率">
          {{ getInvoiceTypeLabel(header.invoiceType) }}（{{
            header.defaultTaxPercent
          }}%）
        </Descriptions.Item>
        <Descriptions.Item label="未税 / 税额">
          ¥{{
            erpNumberFormatter(
              detailRecord?.totalProductPrice ?? orderTotals.totalNet,
              2,
            )
          }}
          / ¥{{
            erpNumberFormatter(
              detailRecord?.totalTaxPrice ?? orderTotals.totalTax,
              2,
            )
          }}
        </Descriptions.Item>
        <Descriptions.Item label="含税原价 / 抹零优惠">
          ¥{{ erpNumberFormatter(orderTotals.totalGross, 2) }} /
          <span
            :class="
              Number(detailRecord?.discountPrice ?? 0) > 0
                ? 'font-medium text-amber-600'
                : ''
            "
          >
            ¥{{
              erpNumberFormatter(
                detailRecord?.discountPrice ?? orderTotals.discountPrice,
                2,
              )
            }}
          </span>
        </Descriptions.Item>
        <Descriptions.Item label="定金 / 结算账户">
          ¥{{ erpNumberFormatter(header.depositPrice, 2) }} /
          {{ resolveOptionLabel(accountOptions, header.accountId) }}
        </Descriptions.Item>
        <Descriptions.Item label="到场日 / 车号">
          {{ header.arrivalDate || '-' }} / {{ header.truckNo || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="备注">
          {{ header.remark || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="支付截图" :span="2">
          <ProofImagePreview
            v-if="detailRecord?.paymentProofImages?.length"
            :urls="detailRecord.paymentProofImages"
            :size="72"
          />
          <Tag v-else color="warning">未上传</Tag>
        </Descriptions.Item>
        <Descriptions.Item
          v-if="header.proofImages.length > 0 || header.fileUrl"
          label="收据 / 货单"
          :span="2"
        >
          <ProofImagePreview
            :urls="header.proofImages"
            :fallback-url="header.fileUrl"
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
          <template v-if="column.key === 'seq'">
            {{ index + 1 }}
          </template>
          <template v-else-if="column.key === 'itemCode'">
            <span class="font-mono text-xs">{{ record.itemCode || '-' }}</span>
          </template>
          <template v-else-if="column.key === 'spec'">
            {{ record.spec || '-' }}
          </template>
          <template v-else-if="column.key === 'category'">
            {{ getCategoryLabel(record.category) }}
          </template>
          <template v-else-if="column.key === 'count'">
            {{ formatPurchaseCount(record.count) }}
          </template>
          <template v-else-if="column.key === 'purchasePrice'">
            ¥{{ erpNumberFormatter(record.purchasePrice, 2) }}
          </template>
          <template v-else-if="column.key === 'grossUnitPrice'">
            ¥{{ erpNumberFormatter(record.grossUnitPrice, 2) }}
          </template>
          <template v-else-if="column.key === 'taxPercent'">
            {{ Number(record.taxPercent ?? 0) }}%
          </template>
          <template v-else-if="column.key === 'totalProductPrice'">
            ¥{{ erpNumberFormatter(record.totalProductPrice, 2) }}
          </template>
          <template v-else-if="column.key === 'taxPrice'">
            ¥{{ erpNumberFormatter(record.taxPrice, 2) }}
          </template>
          <template v-else-if="column.key === 'totalPriceTaxIncl'">
            <span class="font-medium">
              ¥{{ erpNumberFormatter(record.totalPriceTaxIncl, 2) }}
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
