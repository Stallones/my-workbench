<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';
import type { Dayjs } from 'dayjs';

import type { FormType } from '../data';

import type { ErpPurchaseCatalogApi } from '#/api/erp/purchase/catalog';
import type { ErpPurchaseOrderApi } from '#/api/erp/purchase/order';
import type { ErpWarehouseApi } from '#/api/erp/stock/warehouse';
import type { SelectOptionItem } from '#/views/erp/stock/shared/owner-workbench';

import { computed, reactive, ref } from 'vue';

import { useAccess } from '@vben/access';
import { useVbenDrawer } from '@vben/common-ui';
import { $t } from '@vben/locales';
import { erpCountInputFormatter, erpNumberFormatter } from '@vben/utils';

import {
  Button,
  DatePicker,
  Descriptions,
  Empty,
  Input,
  InputNumber,
  message,
  Modal,
  Popconfirm,
  Select,
  Table,
  Tag,
} from 'ant-design-vue';
import dayjs from 'dayjs';

import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getAccountSimpleList } from '#/api/erp/finance/account';
import {
  createPurchaseOrder,
  getPurchaseOrder,
  getPurchaseOrderItemList,
  updatePurchaseOrder,
  updatePurchaseOrderStatus,
} from '#/api/erp/purchase/order';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import { FileUpload } from '#/components/upload';
import { toDateString } from '#/views/erp/construction/shared/date';
import SupplierSelect from '#/views/erp/purchase/supplier/modules/supplier-select.vue';
import {
  BOQ_CATEGORY_FALLBACK,
  ensureWarehouseOption,
  formatDateTimeDisplay,
  getErrorMessage,
  loadProjectContractOptions,
  loadProjectWarehouseOptions,
  OWNER_FILE_ACCEPT,
  toDayjs,
} from '#/views/erp/stock/shared/owner-workbench';

import { getCategoryOptions } from '../../catalog/data';
import { getInvoiceTypeOptions } from '../data';
import CatalogPicker from './catalog-picker.vue';

interface EditableOrderItem extends ErpPurchaseOrderApi.PurchaseOrderItem {
  _rowKey: string;
  entryMode: 'catalog' | 'manual';
}

interface ManualModalForm {
  itemName: string;
  spec: string;
  unit: string;
  category: string;
  count: number;
  purchasePrice: number;
  taxPercent: number;
  grossUnitPrice: number;
  remark: string;
}

const emit = defineEmits(['success']);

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
const canAudit = computed(() =>
  hasAccessByCodes(['erp:purchase-order:update-status']),
);

const formType = ref<FormType>('create');
const recordId = ref<number | undefined>(undefined);
const savedOnce = ref(false);
const emittedSuccess = ref(false);
const submitting = ref(false);
const submittingAction = ref<'audit' | 'draft' | null>(null);
const extraExpanded = ref(false);

const detailRecord = ref<ErpPurchaseOrderApi.PurchaseOrder | undefined>(
  undefined,
);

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
  orderTime?: Dayjs;
  projectId?: number;
  remark: string;
  status?: number;
  supplierId?: number;
  supplierName?: string;
  truckNo: string;
  warehouseId?: number;
}>({
  no: undefined,
  status: undefined,
  projectId: undefined,
  contractId: undefined,
  warehouseId: undefined,
  supplierId: undefined,
  supplierName: undefined,
  orderTime: undefined,
  invoiceType: 'NONE',
  defaultTaxPercent: 0,
  accountId: undefined,
  discountPercent: 0,
  depositPrice: 0,
  arrivalDate: undefined,
  truckNo: '',
  remark: '',
  fileUrl: '',
});

const items = ref<EditableOrderItem[]>([]);

const projectOptions = ref<SelectOptionItem[]>([]);
const contractOptions = ref<SelectOptionItem[]>([]);
const warehouseOptions = ref<SelectOptionItem[]>([]);
const accountOptions = ref<SelectOptionItem[]>([]);
const allWarehouses = ref<ErpWarehouseApi.Warehouse[]>([]);

let rowKeySeed = 0;
let projectDepSeq = 0;

function nextRowKey() {
  rowKeySeed += 1;
  return `purchase-order-row-${rowKeySeed}`;
}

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
  return [...BOQ_CATEGORY_FALLBACK];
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

const getTitle = computed(() => {
  const noSuffix = header.no ? `（${header.no}）` : '';
  if (formType.value === 'create') {
    return $t('ui.actionTitle.create', ['采购订单']);
  }
  if (formType.value === 'edit') {
    return `${$t('ui.actionTitle.edit', ['采购订单'])}${noSuffix}`;
  }
  return `采购订单详情${noSuffix}`;
});

const hasExtraFilled = computed(() =>
  Boolean(
    header.accountId ||
      Number(header.discountPercent || 0) > 0 ||
      Number(header.depositPrice || 0) > 0 ||
      header.arrivalDate ||
      header.truckNo.trim() ||
      header.remark.trim() ||
      header.fileUrl,
  ),
);

const selectedCatalogIds = computed(() =>
  items.value
    .map((item) => item.catalogId)
    .filter((id): id is number => typeof id === 'number' && id > 0),
);

/** 单行金额计算（与后端 MoneyUtils 精度对齐） */
function calcItemAmounts(item: {
  count?: number;
  purchasePrice?: number;
  taxPercent?: number;
}) {
  const net = round2(
    Number(item.purchasePrice || 0) * Number(item.count || 0),
  );
  const tax = round2(net * (Number(item.taxPercent || 0) / 100));
  const gross = round2(net + tax);
  return { net, tax, gross };
}

/** 订单实时汇总 */
const orderTotals = computed(() => {
  let totalCount = 0;
  let totalNet = 0;
  let totalTax = 0;
  for (const item of items.value) {
    totalCount += Number(item.count || 0);
    const { net, tax } = calcItemAmounts(item);
    totalNet = round2(totalNet + net);
    totalTax = round2(totalTax + tax);
  }
  const totalGross = round2(totalNet + totalTax);
  const discountRate = Number(header.discountPercent || 0);
  const discountPrice = round2(totalGross * (discountRate / 100));
  const payable = round2(totalGross - discountPrice);
  return {
    totalCount,
    totalNet,
    totalTax,
    totalGross,
    discountPrice,
    payable,
  };
});

/** 加载基础下拉（项目、结算账户、全量仓库） */
async function loadBaseOptions() {
  const [projects, accounts, warehouses] = await Promise.all([
    getProjectSimpleList().catch(() => []),
    getAccountSimpleList().catch(() => []),
    getWarehouseSimpleList().catch(() => []),
  ]);
  projectOptions.value = projects.flatMap((item) =>
    item.id === undefined ? [] : [{ label: item.name, value: item.id }],
  );
  accountOptions.value = accounts.flatMap((item) =>
    item.id === undefined ? [] : [{ label: item.name, value: item.id }],
  );
  allWarehouses.value = warehouses;
  return accounts;
}

/** 加载项目关联合同与现场仓 */
async function loadProjectDependencies(
  projectId: number | undefined,
  preserveSelection: boolean,
) {
  const seq = ++projectDepSeq;
  if (!projectId) {
    contractOptions.value = [];
    const { options } = await loadProjectWarehouseOptions(
      undefined,
      allWarehouses.value,
    );
    if (seq !== projectDepSeq) {
      return;
    }
    warehouseOptions.value = options;
    return;
  }
  const [contracts, warehouseRes] = await Promise.all([
    loadProjectContractOptions(projectId),
    loadProjectWarehouseOptions(projectId, allWarehouses.value),
  ]);
  if (seq !== projectDepSeq) {
    return;
  }
  contractOptions.value = contracts;
  warehouseOptions.value = preserveSelection
    ? ensureWarehouseOption(
        warehouseRes.options,
        header.warehouseId,
        allWarehouses.value,
      )
    : warehouseRes.options;
  if (!preserveSelection && warehouseRes.autoWarehouseId !== undefined) {
    header.warehouseId = warehouseRes.autoWarehouseId;
  }
}

function resetState() {
  formType.value = 'create';
  recordId.value = undefined;
  savedOnce.value = false;
  emittedSuccess.value = false;
  submitting.value = false;
  submittingAction.value = null;
  extraExpanded.value = false;
  detailRecord.value = undefined;
  header.no = undefined;
  header.status = undefined;
  header.projectId = undefined;
  header.contractId = undefined;
  header.warehouseId = undefined;
  header.supplierId = undefined;
  header.supplierName = undefined;
  header.orderTime = dayjs();
  header.invoiceType = 'NONE';
  header.defaultTaxPercent = 0;
  header.accountId = undefined;
  header.discountPercent = 0;
  header.depositPrice = 0;
  header.arrivalDate = undefined;
  header.truckNo = '';
  header.remark = '';
  header.fileUrl = '';
  items.value = [];
  contractOptions.value = [];
  warehouseOptions.value = [];
}

/** 切换项目时重置合同与现场仓并重新加载依赖 */
function handleProjectChange(val: unknown) {
  const nextId = typeof val === 'number' ? val : undefined;
  if (nextId === header.projectId) {
    return;
  }
  void applyProjectChange(nextId);
}

async function applyProjectChange(nextId?: number) {
  header.projectId = nextId;
  header.contractId = undefined;
  header.warehouseId = undefined;
  await loadProjectDependencies(nextId, false);
}

function handleSupplierChange(supplier?: { id: number; name: string }) {
  header.supplierName = supplier?.name;
}

/** 切换发票类型时同步默认税率 (NONE -> 0, NORMAL -> 3, SPECIAL -> 13) */
function handleInvoiceTypeChange(val: unknown) {
  const nextType = (val || 'NONE') as ErpPurchaseOrderApi.InvoiceType;
  header.invoiceType = nextType;
  header.defaultTaxPercent = INVOICE_DEFAULT_TAX[nextType] ?? 0;
}

/** 将默认税率批量应用到右侧全部已有明细 */
function applyDefaultTaxToAllRows() {
  const tax = Number(header.defaultTaxPercent ?? 0);
  for (const item of items.value) {
    item.taxPercent = tax;
    item.grossUnitPrice = round6(
      Number(item.purchasePrice || 0) * (1 + tax / 100),
    );
  }
  message.success(`已将默认税率 ${tax}% 应用到全部 ${items.value.length} 条明细`);
}

/** 未税单价 <-> 含税单价联动 */
function syncItemGrossFromNet(item: EditableOrderItem) {
  const net = Number(item.purchasePrice || 0);
  const tax = Number(item.taxPercent || 0);
  item.grossUnitPrice = round6(net * (1 + tax / 100));
}

function syncItemNetFromGross(item: EditableOrderItem) {
  const gross = Number(item.grossUnitPrice || 0);
  const divisor = 1 + Number(item.taxPercent || 0) / 100;
  item.purchasePrice = round6(gross / divisor);
}

/** 从左侧选材器加入订单明细（自动填充参考单价与税率，防止重复 catalogId） */
function handlePickerAdd(pickedItems: ErpPurchaseCatalogApi.CatalogSimple[]) {
  const existing = new Set(selectedCatalogIds.value);
  for (const picked of pickedItems) {
    if (!picked.id || existing.has(picked.id)) {
      continue;
    }
    existing.add(picked.id);
    const purchasePrice = Number(picked.refUnitPrice ?? 0);
    const taxPercent =
      picked.defaultTaxPercent !== undefined &&
      picked.defaultTaxPercent !== null
        ? Number(picked.defaultTaxPercent)
        : Number(header.defaultTaxPercent ?? 0);
    const grossUnitPrice = round6(purchasePrice * (1 + taxPercent / 100));
    items.value.push({
      _rowKey: nextRowKey(),
      entryMode: 'catalog',
      catalogId: picked.id,
      category: picked.category || 'OTHER',
      itemName: picked.name,
      spec: picked.spec || '',
      unit: picked.unit,
      count: 1,
      purchasePrice,
      taxPercent,
      grossUnitPrice,
      remark: '',
    });
  }
}

function handleRemoveItem(rowKey: string) {
  items.value = items.value.filter((item) => item._rowKey !== rowKey);
}

/** 手填新辅材弹窗（支持新增与编辑） */
const manualModalOpen = ref(false);
const editingManualRowKey = ref<string | undefined>(undefined);
const manualForm = reactive<ManualModalForm>({
  itemName: '',
  spec: '',
  unit: '',
  category: 'OTHER',
  count: 1,
  purchasePrice: 0,
  taxPercent: 0,
  grossUnitPrice: 0,
  remark: '',
});

function syncManualGrossFromNet() {
  const net = Number(manualForm.purchasePrice || 0);
  const tax = Number(manualForm.taxPercent || 0);
  manualForm.grossUnitPrice = round6(net * (1 + tax / 100));
}

function syncManualNetFromGross() {
  const gross = Number(manualForm.grossUnitPrice || 0);
  const divisor = 1 + Number(manualForm.taxPercent || 0) / 100;
  manualForm.purchasePrice = round6(gross / divisor);
}

function openAddManualModal() {
  editingManualRowKey.value = undefined;
  manualForm.itemName = '';
  manualForm.spec = '';
  manualForm.unit = '';
  manualForm.category = 'OTHER';
  manualForm.count = 1;
  manualForm.purchasePrice = 0;
  manualForm.taxPercent = Number(header.defaultTaxPercent ?? 0);
  manualForm.grossUnitPrice = 0;
  manualForm.remark = '';
  manualModalOpen.value = true;
}

function openEditManualModal(item: EditableOrderItem) {
  editingManualRowKey.value = item._rowKey;
  manualForm.itemName = item.itemName || '';
  manualForm.spec = item.spec || '';
  manualForm.unit = item.unit || '';
  manualForm.category = item.category || 'OTHER';
  manualForm.count = Number(item.count ?? 1);
  manualForm.purchasePrice = Number(item.purchasePrice ?? 0);
  manualForm.taxPercent = Number(
    item.taxPercent ?? header.defaultTaxPercent ?? 0,
  );
  syncManualGrossFromNet();
  manualForm.remark = item.remark || '';
  manualModalOpen.value = true;
}

function buildIdentityKey(name?: string, spec?: string, unit?: string) {
  return [
    (name ?? '').trim().toLowerCase(),
    (spec ?? '').trim().toLowerCase(),
    (unit ?? '').trim().toLowerCase(),
  ].join('||');
}

function handleConfirmManualModal() {
  const trimmedName = manualForm.itemName.trim();
  const trimmedSpec = manualForm.spec.trim();
  const trimmedUnit = manualForm.unit.trim();
  if (!trimmedName) {
    message.warning('请输入材料名称');
    return;
  }
  if (!trimmedUnit) {
    message.warning('请输入单位');
    return;
  }
  if (!manualForm.count || Number(manualForm.count) <= 0) {
    message.warning('采购数量必须大于 0');
    return;
  }
  const identityKey = buildIdentityKey(trimmedName, trimmedSpec, trimmedUnit);
  const duplicate = items.value.find(
    (item) =>
      item._rowKey !== editingManualRowKey.value &&
      buildIdentityKey(item.itemName, item.spec, item.unit) === identityKey,
  );
  if (duplicate) {
    message.warning('右侧明细中已存在相同名称、规格与单位的材料，请直接调整数量');
    return;
  }

  if (editingManualRowKey.value) {
    const target = items.value.find(
      (item) => item._rowKey === editingManualRowKey.value,
    );
    if (target) {
      target.itemName = trimmedName;
      target.spec = trimmedSpec;
      target.unit = trimmedUnit;
      target.category = manualForm.category || 'OTHER';
      target.count = Number(manualForm.count);
      target.purchasePrice = Number(manualForm.purchasePrice || 0);
      target.taxPercent = Number(manualForm.taxPercent || 0);
      target.grossUnitPrice = round6(
        Number(target.purchasePrice) * (1 + Number(target.taxPercent) / 100),
      );
      target.remark = manualForm.remark.trim();
    }
  } else {
    items.value.push({
      _rowKey: nextRowKey(),
      entryMode: 'manual',
      catalogId: undefined,
      category: manualForm.category || 'OTHER',
      itemName: trimmedName,
      spec: trimmedSpec,
      unit: trimmedUnit,
      count: Number(manualForm.count),
      purchasePrice: Number(manualForm.purchasePrice || 0),
      taxPercent: Number(manualForm.taxPercent || 0),
      grossUnitPrice: round6(
        Number(manualForm.purchasePrice || 0) *
          (1 + Number(manualForm.taxPercent || 0) / 100),
      ),
      remark: manualForm.remark.trim(),
    });
  }
  manualModalOpen.value = false;
}

function buildItemMeta(item: EditableOrderItem): string {
  const parts = [
    item.itemCode,
    item.spec,
    item.category ? getCategoryLabel(item.category) : undefined,
    item.unit,
  ].filter(Boolean);
  if (parts.length > 0) {
    return parts.join(' · ');
  }
  return item.entryMode === 'manual'
    ? '手填新辅材（保存后自动沉淀到物料清单）'
    : '-';
}

/** 校验并构造整单提交体 */
function buildSavePayload(): ErpPurchaseOrderApi.PurchaseOrderSaveReq {
  if (!header.projectId) {
    throw new Error('请选择项目');
  }
  if (!header.warehouseId) {
    throw new Error('请选择现场仓');
  }
  if (!header.supplierId) {
    throw new Error('请选择供应商');
  }
  if (!header.orderTime) {
    throw new Error('请选择采购时间');
  }
  if (items.value.length === 0) {
    throw new Error('请至少添加一条采购明细');
  }
  const seenCatalogIds = new Set<number>();
  const seenIdentities = new Set<string>();
  const reqItems: ErpPurchaseOrderApi.PurchaseOrderSaveItem[] = items.value.map(
    (item, idx) => {
      const prefix = `第 ${idx + 1} 项：`;
      const itemName = item.itemName?.trim() || '';
      const unit = item.unit?.trim() || '';
      if (!itemName) {
        throw new Error(`${prefix}材料名称不能为空`);
      }
      if (!unit) {
        throw new Error(`${prefix}单位不能为空`);
      }
      if (item.catalogId) {
        if (seenCatalogIds.has(item.catalogId)) {
          throw new Error(`${prefix}存在重复的物料清单项`);
        }
        seenCatalogIds.add(item.catalogId);
      }
      const identityKey = buildIdentityKey(itemName, item.spec, unit);
      if (seenIdentities.has(identityKey)) {
        throw new Error(`${prefix}存在重复材料（名称/规格/单位相同）`);
      }
      seenIdentities.add(identityKey);

      const count = Number(item.count || 0);
      if (!Number.isFinite(count) || count <= 0) {
        throw new Error(`${prefix}采购数量必须大于 0`);
      }
      const purchasePrice = Number(item.purchasePrice ?? 0);
      if (!Number.isFinite(purchasePrice) || purchasePrice < 0) {
        throw new Error(`${prefix}未税单价不能小于 0`);
      }
      const taxPercent = Number(item.taxPercent ?? header.defaultTaxPercent ?? 0);
      if (!Number.isFinite(taxPercent) || taxPercent < 0 || taxPercent > 100) {
        throw new Error(`${prefix}税率必须在 0~100 之间`);
      }
      return {
        id: formType.value === 'edit' ? item.id : undefined,
        catalogId: item.catalogId || undefined,
        category: item.category || 'OTHER',
        itemName,
        spec: item.spec?.trim() || undefined,
        unit,
        count,
        purchasePrice,
        taxPercent,
        remark: item.remark?.trim() || undefined,
      };
    },
  );

  return {
    id: formType.value === 'edit' ? recordId.value : undefined,
    projectId: header.projectId,
    contractId: header.contractId || undefined,
    warehouseId: header.warehouseId,
    supplierId: header.supplierId,
    accountId: header.accountId || undefined,
    orderTime: String(header.orderTime.valueOf()),
    invoiceType: header.invoiceType || 'NONE',
    defaultTaxPercent: Number(header.defaultTaxPercent ?? 0),
    discountPercent: Number(header.discountPercent ?? 0),
    depositPrice: Number(header.depositPrice ?? 0),
    arrivalDate: header.arrivalDate || undefined,
    truckNo: header.truckNo.trim() || undefined,
    fileUrl: header.fileUrl || undefined,
    remark: header.remark.trim() || undefined,
    items: reqItems,
  };
}

/** 保存草稿或保存并审批（新建后立即转 edit，防止审批失败重试产生重复草稿） */
async function handleSubmit(auditAfterSave: boolean) {
  let payload: ErpPurchaseOrderApi.PurchaseOrderSaveReq;
  try {
    payload = buildSavePayload();
  } catch (error: unknown) {
    message.warning(getErrorMessage(error, '表单校验失败'));
    return;
  }
  submitting.value = true;
  submittingAction.value = auditAfterSave ? 'audit' : 'draft';
  drawerApi.lock();
  try {
    if (formType.value === 'create' || !recordId.value) {
      const newId = await createPurchaseOrder(payload);
      recordId.value = newId;
      formType.value = 'edit';
      savedOnce.value = true;
    } else {
      await updatePurchaseOrder({ ...payload, id: recordId.value });
      savedOnce.value = true;
    }
    if (auditAfterSave && recordId.value) {
      await updatePurchaseOrderStatus(recordId.value, 20);
    }
    emittedSuccess.value = true;
    await drawerApi.close();
    emit('success');
    message.success(
      auditAfterSave ? '审批成功，已自动生成对应采购入库单' : '保存草稿成功',
    );
  } catch (error: unknown) {
    if (auditAfterSave && savedOnce.value) {
      message.error(
        `${getErrorMessage(error, '审批失败')}（草稿已保存，修改后可直接重试）`,
      );
    } else {
      message.error(getErrorMessage(error, '保存采购订单失败'));
    }
  } finally {
    submitting.value = false;
    submittingAction.value = null;
    drawerApi.unlock();
  }
}

const detailColumns: TableColumnsType<ErpPurchaseOrderApi.PurchaseOrderItem> = [
  {
    title: '序号',
    key: 'seq',
    width: 55,
    align: 'center',
  },
  {
    title: '材料编码',
    dataIndex: 'itemCode',
    key: 'itemCode',
    width: 140,
  },
  {
    title: '材料名称',
    dataIndex: 'itemName',
    key: 'itemName',
    width: 180,
  },
  {
    title: '规格型号',
    dataIndex: 'spec',
    key: 'spec',
    width: 150,
  },
  {
    title: '分类',
    key: 'category',
    width: 100,
  },
  {
    title: '单位',
    dataIndex: 'unit',
    key: 'unit',
    width: 75,
    align: 'center',
  },
  {
    title: '数量',
    key: 'count',
    width: 105,
    align: 'right',
  },
  {
    title: '未税单价',
    key: 'purchasePrice',
    width: 110,
    align: 'right',
  },
  {
    title: '含税单价',
    key: 'grossUnitPrice',
    width: 110,
    align: 'right',
  },
  {
    title: '税率(%)',
    key: 'taxPercent',
    width: 85,
    align: 'right',
  },
  {
    title: '未税金额',
    key: 'totalProductPrice',
    width: 115,
    align: 'right',
  },
  {
    title: '税额',
    key: 'taxPrice',
    width: 105,
    align: 'right',
  },
  {
    title: '含税金额',
    key: 'totalPriceTaxIncl',
    width: 115,
    align: 'right',
  },
  {
    title: '备注',
    dataIndex: 'remark',
    key: 'remark',
    width: 150,
  },
];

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
        Number(item.purchasePrice || 0) * (1 + Number(item.taxPercent || 0) / 100),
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

function resolveOptionLabel(
  options: SelectOptionItem[],
  id?: number,
): string {
  if (!id) {
    return '-';
  }
  return options.find((item) => item.value === id)?.label || `#${id}`;
}

const [Drawer, drawerApi] = useVbenDrawer({
  appendToMain: true,
  class: 'w-full! max-w-none!',
  closeOnClickModal: true,
  contentClass: 'flex flex-col overflow-hidden p-3',
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      if (savedOnce.value && !emittedSuccess.value) {
        emit('success');
      }
      resetState();
      return;
    }
    resetState();
    const data = drawerApi.getData() as { formType: FormType; id?: number };
    formType.value = data.formType;
    recordId.value = data.id;
    drawerApi.lock();
    try {
      const accounts = await loadBaseOptions();
      if (!data.id) {
        const defaultAccount = accounts.find((item) => item.defaultStatus);
        if (defaultAccount?.id) {
          header.accountId = defaultAccount.id;
        }
        await loadProjectDependencies(undefined, false);
        return;
      }
      const order = await getPurchaseOrder(data.id);
      const orderItems =
        order.items && order.items.length > 0
          ? order.items
          : await getPurchaseOrderItemList(data.id).catch(() => []);
      detailRecord.value = { ...order, items: orderItems };

      header.no = order.no;
      header.status = order.status;
      header.projectId = order.projectId;
      header.contractId =
        order.contractId && order.contractId > 0 ? order.contractId : undefined;
      header.warehouseId = order.warehouseId;
      header.supplierId = order.supplierId;
      header.supplierName = order.supplierName;
      header.orderTime = toDayjs(order.orderTime) ?? dayjs();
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
      extraExpanded.value = Boolean(
        order.accountId ||
          Number(order.discountPercent || 0) > 0 ||
          Number(order.depositPrice || 0) > 0 ||
          order.arrivalDate ||
          order.truckNo ||
          order.remark ||
          order.fileUrl,
      );
      items.value = orderItems.map((item) => {
        const purchasePrice = Number(item.purchasePrice ?? 0);
        const taxPercent = Number(
          item.taxPercent ?? header.defaultTaxPercent ?? 0,
        );
        return {
          ...item,
          _rowKey: nextRowKey(),
          entryMode: item.catalogId ? 'catalog' : 'manual',
          purchasePrice,
          taxPercent,
          grossUnitPrice: round6(purchasePrice * (1 + taxPercent / 100)),
        };
      });
      await loadProjectDependencies(order.projectId, true);
    } catch (error: unknown) {
      message.error(getErrorMessage(error, '加载采购订单失败'));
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
    <!-- 详情只读视图 -->
    <div
      v-if="formType === 'detail'"
      class="flex min-h-0 flex-1 flex-col gap-3 overflow-y-auto pr-1"
    >
      <Descriptions size="small" bordered :column="3">
        <Descriptions.Item label="订单单号">
          {{ header.no || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="状态">
          <Tag :color="header.status === 20 ? 'success' : 'default'">
            {{ header.status === 20 ? '已审批' : '草稿' }}
          </Tag>
        </Descriptions.Item>
        <Descriptions.Item label="价税合计（折后应付）">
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
          {{ formatDateTimeDisplay(detailRecord?.orderTime ?? header.orderTime) }}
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
        <Descriptions.Item label="优惠率 / 定金">
          {{ header.discountPercent }}% / ¥{{
            erpNumberFormatter(header.depositPrice, 2)
          }}
        </Descriptions.Item>
        <Descriptions.Item label="结算账户">
          {{ resolveOptionLabel(accountOptions, header.accountId) }}
        </Descriptions.Item>
        <Descriptions.Item label="到场日 / 车号">
          {{ header.arrivalDate || '-' }} / {{ header.truckNo || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="备注" :span="2">
          {{ header.remark || '-' }}
        </Descriptions.Item>
        <Descriptions.Item v-if="header.fileUrl" label="附件" :span="3">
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
            {{ erpCountInputFormatter(record.count) }}
          </template>
          <template v-else-if="column.key === 'purchasePrice'">
            ¥{{ erpNumberFormatter(record.purchasePrice, 4) }}
          </template>
          <template v-else-if="column.key === 'grossUnitPrice'">
            ¥{{ erpNumberFormatter(record.grossUnitPrice, 4) }}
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

    <!-- 新建/编辑分栏工作台 -->
    <div v-else class="flex h-full min-h-0 flex-col gap-2.5">
      <!-- 顶部紧凑可折叠表头 -->
      <div class="shrink-0 rounded-md border border-border bg-muted/20 p-2.5">
        <div class="grid grid-cols-12 gap-2">
          <div class="col-span-2 flex flex-col gap-1">
            <label class="text-xs font-medium">
              <span class="text-red-500">*</span> 项目
            </label>
            <Select
              :value="header.projectId"
              :options="projectOptions"
              allow-clear
              show-search
              option-filter-prop="label"
              size="small"
              placeholder="请选择项目"
              @change="handleProjectChange"
            />
          </div>

          <div class="col-span-2 flex flex-col gap-1">
            <label class="text-xs font-medium">合同（可选）</label>
            <Select
              v-model:value="header.contractId"
              :options="contractOptions"
              :disabled="!header.projectId"
              allow-clear
              show-search
              option-filter-prop="label"
              size="small"
              :placeholder="header.projectId ? '项目级（可选合同）' : '请先选项目'"
            />
          </div>

          <div class="col-span-2 flex flex-col gap-1">
            <label class="text-xs font-medium">
              <span class="text-red-500">*</span> 现场仓
            </label>
            <Select
              v-model:value="header.warehouseId"
              :options="warehouseOptions"
              allow-clear
              show-search
              option-filter-prop="label"
              size="small"
              placeholder="请选择现场仓"
            />
          </div>

          <div class="col-span-2 flex flex-col gap-1">
            <label class="text-xs font-medium">
              <span class="text-red-500">*</span> 供应商
            </label>
            <SupplierSelect
              v-model="header.supplierId"
              supplier-type="MATERIAL"
              placeholder="请选择供应商"
              @change="handleSupplierChange"
            />
          </div>

          <div class="col-span-2 flex flex-col gap-1">
            <label class="text-xs font-medium">
              <span class="text-red-500">*</span> 采购时间
            </label>
            <DatePicker
              v-model:value="header.orderTime"
              show-time
              format="YYYY-MM-DD HH:mm:ss"
              size="small"
              class="w-full"
              placeholder="采购时间"
            />
          </div>

          <div class="col-span-1 flex flex-col gap-1">
            <label class="text-xs font-medium">发票 / 税率%</label>
            <div class="flex items-center gap-1">
              <Select
                :value="header.invoiceType"
                :options="invoiceTypeOptions"
                size="small"
                class="min-w-0 flex-1"
                @change="handleInvoiceTypeChange"
              />
            </div>
          </div>

          <div class="col-span-1 flex flex-col gap-1">
            <div class="flex items-center justify-between">
              <label class="text-xs font-medium">默认税率%</label>
              <button
                v-if="items.length > 0"
                type="button"
                class="cursor-pointer text-[11px] text-primary hover:underline"
                title="将默认税率同步到右侧所有明细行"
                @click="applyDefaultTaxToAllRows"
              >
                应用
              </button>
            </div>
            <div class="flex items-center gap-1">
              <InputNumber
                v-model:value="header.defaultTaxPercent"
                :min="0"
                :max="100"
                :precision="2"
                size="small"
                class="min-w-0 flex-1"
              />
              <Button
                size="small"
                class="shrink-0 !px-1.5"
                @click="extraExpanded = !extraExpanded"
              >
                <span class="inline-flex items-center gap-1">
                  <span>{{ extraExpanded ? '收起' : '更多' }}</span>
                  <span
                    v-if="hasExtraFilled"
                    class="inline-block size-1.5 rounded-full bg-primary"
                  ></span>
                </span>
              </Button>
            </div>
          </div>
        </div>

        <!-- 折叠扩展区：结算账户 / 优惠率 / 定金 / 到场日 / 车号 / 备注 / 附件 -->
        <div
          v-show="extraExpanded"
          class="mt-2 grid grid-cols-12 gap-2 border-t border-border/60 pt-2"
        >
          <div class="col-span-2 flex flex-col gap-1">
            <label class="text-xs font-medium">结算账户</label>
            <Select
              v-model:value="header.accountId"
              :options="accountOptions"
              allow-clear
              show-search
              option-filter-prop="label"
              size="small"
              placeholder="请选择结算账户"
            />
          </div>

          <div class="col-span-1 flex flex-col gap-1">
            <label class="text-xs font-medium">优惠率(%)</label>
            <InputNumber
              v-model:value="header.discountPercent"
              :min="0"
              :max="100"
              :precision="2"
              size="small"
              class="w-full"
            />
          </div>

          <div class="col-span-1 flex flex-col gap-1">
            <label class="text-xs font-medium">定金金额</label>
            <InputNumber
              v-model:value="header.depositPrice"
              :min="0"
              :precision="2"
              size="small"
              class="w-full"
            />
          </div>

          <div class="col-span-2 flex flex-col gap-1">
            <label class="text-xs font-medium">到场日</label>
            <DatePicker
              v-model:value="header.arrivalDate"
              format="YYYY-MM-DD"
              value-format="YYYY-MM-DD"
              size="small"
              class="w-full"
              placeholder="到场日"
            />
          </div>

          <div class="col-span-1 flex flex-col gap-1">
            <label class="text-xs font-medium">车号</label>
            <Input
              v-model:value="header.truckNo"
              size="small"
              allow-clear
              placeholder="车号"
            />
          </div>

          <div class="col-span-2 flex flex-col gap-1">
            <label class="text-xs font-medium">备注</label>
            <Input
              v-model:value="header.remark"
              size="small"
              allow-clear
              placeholder="单据备注"
            />
          </div>

          <div class="col-span-3 flex flex-col gap-1">
            <label class="text-xs font-medium">附件</label>
            <FileUpload
              v-model:value="header.fileUrl"
              :max-number="1"
              :max-size="10"
              :accept="OWNER_FILE_ACCEPT"
              :show-description="false"
            />
          </div>
        </div>
      </div>

      <!-- 主体分栏：左 52% 物料清单选材 / 右 48% 订单明细 -->
      <div class="flex min-h-0 flex-1 gap-3">
        <div
          class="flex w-[52%] min-w-0 flex-col rounded-md border border-border bg-background p-2.5"
        >
          <CatalogPicker
            :supplier-id="header.supplierId"
            :selected-catalog-ids="selectedCatalogIds"
            @add="handlePickerAdd"
          />
        </div>

        <div
          class="flex w-[48%] min-w-0 flex-col rounded-md border border-border bg-background p-2.5"
        >
          <div
            class="mb-2 flex shrink-0 flex-wrap items-center justify-between gap-2 border-b border-border pb-2"
          >
            <div class="flex flex-wrap items-center gap-x-3 gap-y-0.5 text-xs">
              <span class="text-sm font-medium">
                订单明细（{{ items.length }} 项）
              </span>
              <span class="text-muted-foreground">
                未税
                <strong class="text-foreground">
                  ¥{{ erpNumberFormatter(orderTotals.totalNet, 2) }}
                </strong>
              </span>
              <span class="text-muted-foreground">
                税额
                <strong class="text-foreground">
                  ¥{{ erpNumberFormatter(orderTotals.totalTax, 2) }}
                </strong>
              </span>
              <span class="text-muted-foreground">
                含税总额
                <strong class="text-foreground">
                  ¥{{ erpNumberFormatter(orderTotals.totalGross, 2) }}
                </strong>
              </span>
              <span class="text-muted-foreground">
                折后应付
                <strong class="text-primary">
                  ¥{{ erpNumberFormatter(orderTotals.payable, 2) }}
                </strong>
              </span>
            </div>
            <div class="flex items-center gap-1.5">
              <Button size="small" type="dashed" @click="openAddManualModal">
                + 手填新辅材
              </Button>
              <Popconfirm
                title="确认清空右侧全部采购明细吗？"
                :disabled="items.length === 0"
                @confirm="items = []"
              >
                <Button size="small" danger :disabled="items.length === 0">
                  清空
                </Button>
              </Popconfirm>
            </div>
          </div>

          <div class="min-h-0 flex-1 space-y-1.5 overflow-y-auto pr-1">
            <Empty
              v-if="items.length === 0"
              class="mt-12"
              description="从左侧物料清单选择加入，或点击右上角“+ 手填新辅材”"
            />
            <div
              v-for="(item, index) in items"
              :key="item._rowKey"
              class="rounded border border-border px-2.5 py-2 transition-colors hover:border-primary/50"
            >
              <!-- 标题行：序号 + 名称 + 标签 + 小计 + 删除 -->
              <div class="flex items-center justify-between gap-2">
                <div class="flex min-w-0 flex-1 items-center gap-1.5">
                  <span
                    class="inline-flex h-5 min-w-5 shrink-0 items-center justify-center rounded bg-muted px-1 text-[11px] font-medium text-muted-foreground"
                  >
                    {{ index + 1 }}
                  </span>
                  <span
                    class="truncate text-sm font-medium"
                    :title="item.itemName"
                  >
                    {{ item.itemName || '-' }}
                  </span>
                  <Tag
                    v-if="!item.catalogId || item.entryMode === 'manual'"
                    color="orange"
                    class="!mr-0 shrink-0 cursor-pointer !px-1 !text-[11px] leading-4"
                    title="点击修改手填辅材信息"
                    @click="openEditManualModal(item)"
                  >
                    手填辅材 · 编辑
                  </Tag>
                  <Tag
                    v-else
                    color="blue"
                    class="!mr-0 shrink-0 !px-1 !text-[11px] leading-4"
                  >
                    清单
                  </Tag>
                </div>

                <div class="flex shrink-0 items-center gap-2">
                  <span class="text-xs font-medium text-primary">
                    小计 ¥{{
                      erpNumberFormatter(calcItemAmounts(item).gross, 2)
                    }}
                  </span>
                  <Button
                    type="text"
                    danger
                    size="small"
                    class="!px-1.5"
                    @click="handleRemoveItem(item._rowKey)"
                  >
                    删除
                  </Button>
                </div>
              </div>

              <!-- 副信息：编码 · 规格 · 分类 · 单位 -->
              <div
                class="mt-0.5 truncate text-xs text-muted-foreground"
                :title="buildItemMeta(item)"
              >
                {{ buildItemMeta(item) }}
              </div>

              <!-- 高密度行内编辑：数量 / 未税单价 / 含税单价 / 税率% / 备注 -->
              <div class="mt-1.5 grid grid-cols-12 items-center gap-1.5">
                <div class="col-span-2 flex flex-col gap-0.5">
                  <span class="text-[11px] text-muted-foreground">数量</span>
                  <InputNumber
                    v-model:value="item.count"
                    :min="0.001"
                    :precision="3"
                    size="small"
                    class="w-full"
                  />
                </div>
                <div class="col-span-3 flex flex-col gap-0.5">
                  <span class="text-[11px] text-muted-foreground">
                    未税单价
                  </span>
                  <InputNumber
                    v-model:value="item.purchasePrice"
                    :min="0"
                    :precision="6"
                    size="small"
                    class="w-full"
                    @change="syncItemGrossFromNet(item)"
                  />
                </div>
                <div class="col-span-3 flex flex-col gap-0.5">
                  <span class="text-[11px] text-muted-foreground">
                    含税单价
                  </span>
                  <InputNumber
                    v-model:value="item.grossUnitPrice"
                    :min="0"
                    :precision="6"
                    size="small"
                    class="w-full"
                    @change="syncItemNetFromGross(item)"
                  />
                </div>
                <div class="col-span-2 flex flex-col gap-0.5">
                  <span class="text-[11px] text-muted-foreground">税率%</span>
                  <InputNumber
                    v-model:value="item.taxPercent"
                    :min="0"
                    :max="100"
                    :precision="2"
                    size="small"
                    class="w-full"
                    @change="syncItemGrossFromNet(item)"
                  />
                </div>
                <div class="col-span-2 flex flex-col gap-0.5">
                  <span class="text-[11px] text-muted-foreground">备注</span>
                  <Input
                    v-model:value="item.remark"
                    size="small"
                    allow-clear
                    placeholder="备注"
                  />
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- 手填新辅材弹窗 -->
    <Modal
      v-model:open="manualModalOpen"
      :title="editingManualRowKey ? '编辑手填辅材' : '手填新辅材'"
      ok-text="确认加入"
      cancel-text="取消"
      @ok="handleConfirmManualModal"
    >
      <div class="space-y-3 pt-2">
        <div>
          <label class="mb-1 block text-xs font-medium">
            <span class="text-red-500">*</span> 材料名称
          </label>
          <Input
            v-model:value="manualForm.itemName"
            placeholder="例如：焊条 J422"
            :maxlength="255"
          />
        </div>
        <div class="grid grid-cols-2 gap-3">
          <div>
            <label class="mb-1 block text-xs font-medium">规格型号</label>
            <Input
              v-model:value="manualForm.spec"
              placeholder="例如：φ3.2"
              :maxlength="128"
            />
          </div>
          <div>
            <label class="mb-1 block text-xs font-medium">
              <span class="text-red-500">*</span> 单位
            </label>
            <Input
              v-model:value="manualForm.unit"
              placeholder="例如：kg、个、m"
              :maxlength="32"
            />
          </div>
        </div>
        <div class="grid grid-cols-2 gap-3">
          <div>
            <label class="mb-1 block text-xs font-medium">材料分类</label>
            <Select
              v-model:value="manualForm.category"
              :options="categoryOptions"
              class="w-full"
            />
          </div>
          <div>
            <label class="mb-1 block text-xs font-medium">
              <span class="text-red-500">*</span> 采购数量
            </label>
            <InputNumber
              v-model:value="manualForm.count"
              :min="0.001"
              :precision="3"
              class="w-full"
            />
          </div>
        </div>
        <div class="grid grid-cols-3 gap-3">
          <div>
            <label class="mb-1 block text-xs font-medium">未税单价</label>
            <InputNumber
              v-model:value="manualForm.purchasePrice"
              :min="0"
              :precision="6"
              class="w-full"
              @change="syncManualGrossFromNet"
            />
          </div>
          <div>
            <label class="mb-1 block text-xs font-medium">含税单价</label>
            <InputNumber
              v-model:value="manualForm.grossUnitPrice"
              :min="0"
              :precision="6"
              class="w-full"
              @change="syncManualNetFromGross"
            />
          </div>
          <div>
            <label class="mb-1 block text-xs font-medium">税率(%)</label>
            <InputNumber
              v-model:value="manualForm.taxPercent"
              :min="0"
              :max="100"
              :precision="2"
              class="w-full"
              @change="syncManualGrossFromNet"
            />
          </div>
        </div>
        <div>
          <label class="mb-1 block text-xs font-medium">备注</label>
          <Input
            v-model:value="manualForm.remark"
            placeholder="备注（可选）"
            :maxlength="500"
          />
        </div>
      </div>
    </Modal>

    <template #footer>
      <div v-if="formType === 'detail'" class="flex justify-end">
        <Button @click="drawerApi.close()">关闭</Button>
      </div>
      <div v-else class="flex items-center justify-end gap-2">
        <Button :disabled="submitting" @click="drawerApi.close()">取消</Button>
        <Button
          :loading="submittingAction === 'draft'"
          :disabled="submitting && submittingAction !== 'draft'"
          @click="handleSubmit(false)"
        >
          保存草稿
        </Button>
        <Button
          v-if="canAudit"
          type="primary"
          :loading="submittingAction === 'audit'"
          :disabled="submitting && submittingAction !== 'audit'"
          @click="handleSubmit(true)"
        >
          保存并审批
        </Button>
      </div>
    </template>
  </Drawer>
</template>
