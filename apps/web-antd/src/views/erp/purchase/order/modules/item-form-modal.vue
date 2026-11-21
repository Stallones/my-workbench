<script lang="ts" setup>
import type { ErpPurchaseCatalogApi } from '#/api/erp/purchase/catalog';
import type { ErpPurchaseOrderApi } from '#/api/erp/purchase/order';

import { computed, reactive, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';
import { erpNumberFormatter } from '@vben/utils';

import { Input, InputNumber, message, Select, Tabs } from 'ant-design-vue';

import { getPurchaseCatalogSimpleList } from '#/api/erp/purchase/catalog';
import {
  createPurchaseOrderItem,
  updatePurchaseOrderItem,
} from '#/api/erp/purchase/order';

import { getCategoryOptions } from '../../catalog/data';

type ItemMode = 'catalog' | 'manual';

const emit = defineEmits(['success']);

const order = ref<ErpPurchaseOrderApi.PurchaseOrder>();
const editingItem = ref<ErpPurchaseOrderApi.PurchaseOrderItem>();
const mode = ref<ItemMode>('catalog');
const catalogOptions = ref<ErpPurchaseCatalogApi.CatalogSimple[]>([]);
const catalogLoading = ref(false);

const form = reactive({
  catalogId: undefined as number | undefined,
  category: 'OTHER',
  itemName: '',
  spec: '',
  unit: '',
  count: 1,
  taxPercent: 0,
  purchasePrice: 0,
  grossUnitPrice: 0,
  remark: '',
});

const title = computed(() =>
  editingItem.value ? '编辑采购明细' : '新增采购明细',
);

/** 采购清单下拉：含当前明细可能已被停用的历史项 */
const catalogSelectOptions = computed(() => {
  const result = catalogOptions.value
    .filter((item) => item.id !== undefined)
    .map((item) => ({
      label: `${item.name}${item.spec ? ` / ${item.spec}` : ''}（${item.unit}）`,
      value: item.id as number,
    }));
  const current = editingItem.value;
  if (
    current?.catalogId &&
    !result.some((item) => item.value === current.catalogId)
  ) {
    result.unshift({
      label: `${current.itemName ?? '历史清单项'}${
        current.spec ? ` / ${current.spec}` : ''
      }（${current.unit ?? '-'}）`,
      value: current.catalogId,
    });
  }
  return result;
});

/** 未税金额 */
const netAmount = computed(() =>
  round2(Number(form.purchasePrice || 0) * Number(form.count || 0)),
);

/** 含税金额 */
const grossAmount = computed(() =>
  round2(Number(form.grossUnitPrice || 0) * Number(form.count || 0)),
);

function round2(value: number) {
  return Number(value.toFixed(2));
}

function round6(value: number) {
  return Number(value.toFixed(6));
}

/** 未税价 → 含税价 */
function syncGrossFromNet() {
  const net = Number(form.purchasePrice || 0);
  form.grossUnitPrice = round6(net * (1 + Number(form.taxPercent || 0) / 100));
}

/** 含税价 → 未税价 */
function syncNetFromGross() {
  const gross = Number(form.grossUnitPrice || 0);
  const divisor = 1 + Number(form.taxPercent || 0) / 100;
  form.purchasePrice = round6(gross / divisor);
}

/** 税率变化时，以未税价为锚重算含税价 */
function handleTaxChange() {
  syncGrossFromNet();
}

function handleCatalogChange(rawValue: unknown) {
  const value =
    rawValue === null || rawValue === undefined || rawValue === ''
      ? undefined
      : Number(rawValue);
  form.catalogId = value;
  const catalog = catalogOptions.value.find((item) => item.id === value);
  if (!catalog) {
    return;
  }
  form.category = catalog.category ?? 'OTHER';
  form.itemName = catalog.name;
  form.spec = catalog.spec ?? '';
  form.unit = catalog.unit;
  form.purchasePrice = Number(catalog.refUnitPrice ?? 0);
  form.taxPercent = Number(catalog.defaultTaxPercent ?? 0);
  syncGrossFromNet();
}

function resetForm() {
  form.catalogId = undefined;
  form.category = 'OTHER';
  form.itemName = '';
  form.spec = '';
  form.unit = '';
  form.count = 1;
  form.taxPercent = 0;
  form.purchasePrice = 0;
  form.grossUnitPrice = 0;
  form.remark = '';
}

function getErrorMessage(error: unknown) {
  if (
    error !== null &&
    typeof error === 'object' &&
    'message' in error &&
    typeof error.message === 'string' &&
    error.message
  ) {
    return error.message;
  }
  return '保存采购明细失败';
}

const [Modal, modalApi] = useVbenModal({
  async onConfirm() {
    if (!order.value?.id) {
      return;
    }
    if (mode.value === 'catalog' && !form.catalogId) {
      message.warning('请选择采购清单材料');
      return;
    }
    if (mode.value === 'manual' && !form.itemName.trim()) {
      message.warning('请输入材料名称');
      return;
    }
    if (!form.unit.trim()) {
      message.warning('请输入单位');
      return;
    }
    if (!form.count || form.count <= 0) {
      message.warning('请输入大于 0 的数量');
      return;
    }
    const data: ErpPurchaseOrderApi.PurchaseOrderItemSaveReq = {
      id: editingItem.value?.id,
      orderId: order.value.id,
      catalogId: mode.value === 'catalog' ? form.catalogId : undefined,
      category: form.category || 'OTHER',
      itemName: form.itemName || undefined,
      spec: form.spec || undefined,
      unit: form.unit,
      count: form.count,
      purchasePrice: Number(form.purchasePrice || 0),
      taxPercent: Number(form.taxPercent || 0),
      remark: form.remark || undefined,
    };
    modalApi.lock();
    try {
      await (editingItem.value?.id
        ? updatePurchaseOrderItem(data)
        : createPurchaseOrderItem(data));
      await modalApi.close();
      emit('success');
      message.success('采购明细已保存');
    } catch (error: unknown) {
      message.error(getErrorMessage(error));
    } finally {
      modalApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      order.value = undefined;
      editingItem.value = undefined;
      catalogOptions.value = [];
      return;
    }
    const data = modalApi.getData() as {
      order: ErpPurchaseOrderApi.PurchaseOrder;
      item?: ErpPurchaseOrderApi.PurchaseOrderItem;
    };
    order.value = data.order;
    editingItem.value = data.item;
    resetForm();
    mode.value = data.item?.catalogId ? 'catalog' : 'manual';
    if (data.item) {
      form.catalogId = data.item.catalogId;
      form.category = data.item.category ?? 'OTHER';
      form.itemName = data.item.itemName ?? '';
      form.spec = data.item.spec ?? '';
      form.unit = data.item.unit ?? '';
      form.count = Number(data.item.count ?? 1);
      form.taxPercent = Number(data.item.taxPercent ?? 0);
      form.purchasePrice = Number(data.item.purchasePrice ?? 0);
      syncGrossFromNet();
      form.remark = data.item.remark ?? '';
    }
    if (!data.order.supplierId) {
      catalogOptions.value = [];
      return;
    }
    catalogLoading.value = true;
    try {
      catalogOptions.value = await getPurchaseCatalogSimpleList({
        supplierId: data.order.supplierId,
        status: 0,
      });
    } catch {
      catalogOptions.value = [];
    } finally {
      catalogLoading.value = false;
    }
  },
});
</script>

<template>
  <Modal :title="title" class="w-[720px]">
    <div class="mx-4">
      <div class="text-muted-foreground mb-2 text-xs">
        订单 {{ order?.no }} ·
        选择采购清单会自动带出供应商历史价与默认票税；手工录入将自动沉淀采购清单。
      </div>
      <Tabs v-model:active-key="mode" size="small">
        <Tabs.TabPane key="catalog" tab="从采购清单选择">
          <div class="grid grid-cols-[100px_1fr] items-center gap-2">
            <span class="text-sm">采购清单材料</span>
            <Select
              v-model:value="form.catalogId"
              :options="catalogSelectOptions"
              :loading="catalogLoading"
              show-search
              option-filter-prop="label"
              allow-clear
              placeholder="请选择该供应商的采购清单材料"
              @change="handleCatalogChange"
            />
          </div>
          <div class="text-muted-foreground mt-2 text-xs">
            清单按供应商隔离；跨供应商选择时，订单保存后会自动复制到当前供应商。
          </div>
        </Tabs.TabPane>
        <Tabs.TabPane key="manual" tab="手工录入">
          <div class="grid grid-cols-2 gap-x-4 gap-y-2">
            <div>
              <span class="text-muted-foreground mb-1 block text-xs">
                材料分类
              </span>
              <Select
                v-model:value="form.category"
                :options="getCategoryOptions()"
                class="w-full"
                placeholder="请选择分类"
              />
            </div>
            <div>
              <span class="text-muted-foreground mb-1 block text-xs">
                材料名称
              </span>
              <Input
                v-model:value="form.itemName"
                class="w-full"
                placeholder="如：焊条 J422"
                :maxlength="255"
              />
            </div>
            <div>
              <span class="text-muted-foreground mb-1 block text-xs">
                规格型号
              </span>
              <Input
                v-model:value="form.spec"
                class="w-full"
                placeholder="如：φ3.2"
                :maxlength="128"
              />
            </div>
            <div>
              <span class="text-muted-foreground mb-1 block text-xs">单位</span>
              <Input
                v-model:value="form.unit"
                class="w-full"
                placeholder="如：kg、个、m"
                :maxlength="32"
              />
            </div>
          </div>
        </Tabs.TabPane>
      </Tabs>
      <div class="mt-3 grid grid-cols-2 gap-x-4 gap-y-2">
        <div>
          <span class="text-muted-foreground mb-1 block text-xs">数量</span>
          <InputNumber
            v-model:value="form.count"
            class="w-full"
            :min="0"
            :precision="3"
          />
        </div>
        <div>
          <span class="text-muted-foreground mb-1 block text-xs">税率(%)</span>
          <InputNumber
            v-model:value="form.taxPercent"
            class="w-full"
            :min="0"
            :max="100"
            :precision="2"
            @change="handleTaxChange"
          />
        </div>
        <div>
          <span class="text-muted-foreground mb-1 block text-xs">
            未税单价
          </span>
          <InputNumber
            v-model:value="form.purchasePrice"
            class="w-full"
            :min="0"
            :precision="6"
            @change="syncGrossFromNet"
          />
        </div>
        <div>
          <span class="text-muted-foreground mb-1 block text-xs">
            含税单价（联动换算）
          </span>
          <InputNumber
            v-model:value="form.grossUnitPrice"
            class="w-full"
            :min="0"
            :precision="6"
            @change="syncNetFromGross"
          />
        </div>
        <div>
          <span class="text-muted-foreground mb-1 block text-xs">
            未税金额
          </span>
          <div class="h-8 leading-8">
            ¥{{ erpNumberFormatter(netAmount, 2) }}
          </div>
        </div>
        <div>
          <span class="text-muted-foreground mb-1 block text-xs">
            含税金额
          </span>
          <div class="h-8 leading-8">
            ¥{{ erpNumberFormatter(grossAmount, 2) }}
          </div>
        </div>
        <div class="col-span-2">
          <span class="text-muted-foreground mb-1 block text-xs">备注</span>
          <Input
            v-model:value="form.remark"
            class="w-full"
            placeholder="请输入备注"
            :maxlength="500"
          />
        </div>
      </div>
    </div>
  </Modal>
</template>
