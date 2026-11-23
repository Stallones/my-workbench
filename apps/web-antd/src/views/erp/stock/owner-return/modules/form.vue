<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';
import type { Dayjs } from 'dayjs';

import type { FormType } from '../data';

import type { ErpOwnerReturnApi } from '#/api/erp/stock/owner-return';
import type { ErpWarehouseApi } from '#/api/erp/stock/warehouse';
import type { OwnerPickerItem } from '#/views/erp/stock/shared/owner-material-picker.vue';
import type { SelectOptionItem } from '#/views/erp/stock/shared/owner-workbench';

import { computed, reactive, ref } from 'vue';

import { useAccess } from '@vben/access';
import { useVbenDrawer } from '@vben/common-ui';
import { $t } from '@vben/locales';
import { erpCountInputFormatter } from '@vben/utils';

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
import { getCustomerSimpleList } from '#/api/erp/customer';
import {
  createOwnerReturn,
  getOwnerReturn,
  updateOwnerReturn,
  updateOwnerReturnStatus,
} from '#/api/erp/stock/owner-return';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import { FileUpload } from '#/components/upload';
import OwnerMaterialPicker from '#/views/erp/stock/shared/owner-material-picker.vue';
import {
  ensureWarehouseOption,
  formatDateTimeDisplay,
  getBoqCategoryLabel,
  getErrorMessage,
  loadProjectContractOptions,
  loadProjectWarehouseOptions,
  OWNER_FILE_ACCEPT,
  toDayjs,
} from '#/views/erp/stock/shared/owner-workbench';

interface EditableReturnItem extends ErpOwnerReturnApi.OwnerReturnItem {
  _rowKey: string;
}

const emit = defineEmits(['success']);

const { hasAccessByCodes } = useAccess();
const canAudit = computed(() =>
  hasAccessByCodes(['erp:owner-return:update-status']),
);

const formType = ref<FormType>('create');
const recordId = ref<number | undefined>(undefined);
const savedOnce = ref(false);
const emittedSuccess = ref(false);
const submitting = ref(false);
const submittingAction = ref<'audit' | 'draft' | null>(null);
const extraExpanded = ref(false);

const detailRecord = ref<ErpOwnerReturnApi.OwnerReturn | undefined>(undefined);

const header = reactive<{
  contractId?: number;
  customerId?: number;
  fileUrl: string;
  no?: string;
  outTime?: Dayjs;
  projectId?: number;
  remark: string;
  status?: number;
  warehouseId?: number;
}>({
  no: undefined,
  status: undefined,
  projectId: undefined,
  contractId: undefined,
  warehouseId: undefined,
  customerId: undefined,
  outTime: undefined,
  remark: '',
  fileUrl: '',
});

const items = ref<EditableReturnItem[]>([]);
const stockMap = ref<Record<number, OwnerPickerItem>>({});
const stockLoaded = ref(false);

const projectOptions = ref<SelectOptionItem[]>([]);
const contractOptions = ref<SelectOptionItem[]>([]);
const warehouseOptions = ref<SelectOptionItem[]>([]);
const customerOptions = ref<SelectOptionItem[]>([]);
const allWarehouses = ref<ErpWarehouseApi.Warehouse[]>([]);

let rowKeySeed = 0;
let projectDepSeq = 0;

function nextRowKey() {
  rowKeySeed += 1;
  return `owner-return-row-${rowKeySeed}`;
}

const getTitle = computed(() => {
  const noSuffix = header.no ? `（${header.no}）` : '';
  if (formType.value === 'create') {
    return $t('ui.actionTitle.create', ['甲供退回单']);
  }
  if (formType.value === 'edit') {
    return `${$t('ui.actionTitle.edit', ['甲供退回单'])}${noSuffix}`;
  }
  return `甲供退回单详情${noSuffix}`;
});

const hasExtraFilled = computed(() =>
  Boolean(header.customerId || header.remark.trim() || header.fileUrl),
);

const selectedPricingIds = computed(() =>
  items.value
    .map((item) => item.pricingItemId)
    .filter((id): id is number => typeof id === 'number' && id > 0),
);

const totalCount = computed(() =>
  items.value.reduce((sum, item) => sum + Number(item.count || 0), 0),
);

/** 加载基础下拉（项目、甲方、全量仓库） */
async function loadBaseOptions() {
  const [projects, customers, warehouses] = await Promise.all([
    getProjectSimpleList().catch(() => []),
    getCustomerSimpleList().catch(() => []),
    getWarehouseSimpleList().catch(() => []),
  ]);
  projectOptions.value = projects.flatMap((item) =>
    item.id === undefined ? [] : [{ label: item.name, value: item.id }],
  );
  customerOptions.value = customers.flatMap((item) =>
    item.id === undefined ? [] : [{ label: item.name, value: item.id }],
  );
  allWarehouses.value = warehouses;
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
  header.customerId = undefined;
  header.outTime = dayjs();
  header.remark = '';
  header.fileUrl = '';
  items.value = [];
  stockMap.value = {};
  stockLoaded.value = false;
  contractOptions.value = [];
  warehouseOptions.value = [];
}

/** 切换项目前校验是否已有明细 */
function handleProjectChange(val: unknown) {
  const nextId = typeof val === 'number' ? val : undefined;
  if (nextId === header.projectId) {
    return;
  }
  if (items.value.length > 0) {
    Modal.confirm({
      title: '切换项目确认',
      content: '切换项目将清空已选合同、现场仓与当前退回明细，是否继续？',
      okText: '确认切换',
      cancelText: '取消',
      onOk: () => applyProjectChange(nextId),
    });
    return;
  }
  void applyProjectChange(nextId);
}

async function applyProjectChange(nextId?: number) {
  header.projectId = nextId;
  header.contractId = undefined;
  header.warehouseId = undefined;
  items.value = [];
  stockMap.value = {};
  stockLoaded.value = false;
  await loadProjectDependencies(nextId, false);
}

/** 接收左侧选品器加载结果，刷新可用库存映射并补全缺省展示字段 */
function handlePickerLoaded(loadedList: OwnerPickerItem[]) {
  const nextMap: Record<number, OwnerPickerItem> = {};
  for (const row of loadedList) {
    if (row.pricingItemId !== undefined) {
      nextMap[row.pricingItemId] = row;
    }
  }
  stockMap.value = nextMap;
  const hasStockStats = loadedList.some(
    (row) => row.availableStockCount !== undefined,
  );
  stockLoaded.value = Boolean(header.projectId && hasStockStats);
  for (const item of items.value) {
    const matched = item.pricingItemId ? nextMap[item.pricingItemId] : undefined;
    if (!matched) {
      continue;
    }
    if (!item.spec && matched.spec) {
      item.spec = matched.spec;
    }
    if (!item.material && matched.material) {
      item.material = matched.material;
    }
    if (!item.category && matched.category) {
      item.category = matched.category;
    }
    if (!item.scopeType && matched.scopeType) {
      item.scopeType = matched.scopeType;
    }
  }
}

/** 左侧选品器加入退回明细 */
function handlePickerAdd(pickedItems: OwnerPickerItem[]) {
  const existing = new Set(selectedPricingIds.value);
  for (const picked of pickedItems) {
    if (!picked.pricingItemId || existing.has(picked.pricingItemId)) {
      continue;
    }
    existing.add(picked.pricingItemId);
    const available = Number(picked.availableStockCount ?? 0);
    const defaultCount =
      header.warehouseId && available > 0 && available < 1 ? available : 1;
    items.value.push({
      _rowKey: nextRowKey(),
      pricingItemId: picked.pricingItemId,
      boqItemId: picked.boqItemId,
      scopeType: picked.scopeType,
      itemCode: picked.code,
      itemName: picked.name,
      spec: picked.spec || picked.description,
      material: picked.material,
      materialGrade: picked.materialGrade,
      connMethod: picked.connMethod,
      dn: picked.dn,
      description: picked.description,
      category: picked.category,
      unit: picked.unit,
      count: defaultCount,
      remark: undefined,
    });
  }
}

function getAvailableStock(pricingItemId?: number): number | undefined {
  if (!stockLoaded.value || !pricingItemId) {
    return undefined;
  }
  const matched = stockMap.value[pricingItemId];
  return matched ? Number(matched.availableStockCount ?? 0) : 0;
}

function isExceedStock(item: EditableReturnItem): boolean {
  const available = getAvailableStock(item.pricingItemId);
  if (available === undefined) {
    return false;
  }
  return Number(item.count || 0) > available;
}

function handleFillAllStock(item: EditableReturnItem) {
  const available = getAvailableStock(item.pricingItemId);
  if (available !== undefined && available > 0) {
    item.count = available;
  }
}

function handleRemoveItem(rowKey: string) {
  items.value = items.value.filter((item) => item._rowKey !== rowKey);
}

function buildItemMeta(item: EditableReturnItem): string {
  const parts = [
    item.itemCode,
    item.spec || item.description,
    item.material,
    item.category ? getBoqCategoryLabel(item.category) : undefined,
  ].filter(Boolean);
  return parts.length > 0 ? parts.join(' · ') : '-';
}

/** 校验并构造提交体（保留原有 batchItemId） */
function buildSavePayload(): ErpOwnerReturnApi.OwnerReturnSaveReq {
  if (!header.projectId) {
    throw new Error('请选择项目');
  }
  if (!header.warehouseId) {
    throw new Error('请选择现场仓');
  }
  if (!header.outTime) {
    throw new Error('请选择退回时间');
  }
  if (items.value.length === 0) {
    throw new Error('请至少添加一条甲供退回明细');
  }
  const seenPricingIds = new Set<number>();
  const reqItems = items.value.map((item, idx) => {
    const prefix = `第 ${idx + 1} 项：`;
    if (!item.pricingItemId) {
      throw new Error(`${prefix}计价清单材料不能为空`);
    }
    if (seenPricingIds.has(item.pricingItemId)) {
      throw new Error(`${prefix}存在重复的退回材料`);
    }
    seenPricingIds.add(item.pricingItemId);
    const count = Number(item.count || 0);
    if (!Number.isFinite(count) || count <= 0) {
      throw new Error(`${prefix}退回数量必须大于 0`);
    }
    return {
      id: formType.value === 'create' ? undefined : item.id,
      pricingItemId: item.pricingItemId,
      batchItemId: item.batchItemId,
      count,
      remark: item.remark?.trim() || undefined,
    };
  });
  return {
    id: formType.value === 'edit' ? recordId.value : undefined,
    projectId: header.projectId,
    contractId: header.contractId || undefined,
    warehouseId: header.warehouseId,
    customerId: header.customerId || undefined,
    outTime: String(header.outTime.valueOf()),
    fileUrl: header.fileUrl || undefined,
    remark: header.remark.trim() || undefined,
    items: reqItems,
  };
}

/** 保存草稿或保存并审核退回（新建后立即转 edit，防止审核失败重试产生重复草稿） */
async function handleSubmit(auditAfterSave: boolean) {
  let payload: ErpOwnerReturnApi.OwnerReturnSaveReq;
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
      const newId = await createOwnerReturn(payload);
      recordId.value = newId;
      formType.value = 'edit';
      savedOnce.value = true;
    } else {
      await updateOwnerReturn({ ...payload, id: recordId.value });
      savedOnce.value = true;
    }
    if (auditAfterSave && recordId.value) {
      await updateOwnerReturnStatus(recordId.value, 20);
    }
    emittedSuccess.value = true;
    await drawerApi.close();
    emit('success');
    message.success(auditAfterSave ? '保存并审核退回成功' : '保存草稿成功');
  } catch (error: unknown) {
    // 若审核失败但草稿已落库，提示用户可在当前界面修改后重试，不会重复新建草稿
    if (auditAfterSave && savedOnce.value) {
      message.error(
        `${getErrorMessage(error, '审核退回失败')}（草稿已保存，修改后可直接重试）`,
      );
    }
  } finally {
    submitting.value = false;
    submittingAction.value = null;
    drawerApi.unlock();
  }
}

const detailColumns: TableColumnsType<ErpOwnerReturnApi.OwnerReturnItem> = [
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
    dataIndex: 'itemName',
    key: 'itemName',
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
    title: '退回数量',
    key: 'count',
    width: 110,
    align: 'right',
  },
  {
    title: '备注',
    dataIndex: 'remark',
    key: 'remark',
    width: 160,
  },
];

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
      await loadBaseOptions();
      if (!data.id) {
        await loadProjectDependencies(undefined, false);
        return;
      }
      const detail = await getOwnerReturn(data.id);
      detailRecord.value = detail;
      header.no = detail.no;
      header.status = detail.status;
      header.projectId = detail.projectId;
      header.contractId = detail.contractId;
      header.warehouseId = detail.warehouseId;
      header.customerId = detail.customerId;
      header.outTime = toDayjs(detail.outTime);
      header.remark = detail.remark || '';
      header.fileUrl = detail.fileUrl || '';
      extraExpanded.value = Boolean(
        detail.customerId || detail.remark || detail.fileUrl,
      );
      items.value = (detail.items || []).map((item) => ({
        ...item,
        _rowKey: nextRowKey(),
      }));
      await loadProjectDependencies(detail.projectId, true);
    } finally {
      drawerApi.unlock();
    }
  },
});
</script>

<template>
  <Drawer :title="getTitle">
    <!-- 详情只读视图 -->
    <div
      v-if="formType === 'detail'"
      class="flex min-h-0 flex-1 flex-col gap-3 overflow-y-auto pr-1"
    >
      <Descriptions size="small" bordered :column="3">
        <Descriptions.Item label="退回单号">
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
        <Descriptions.Item label="退回时间">
          {{ formatDateTimeDisplay(detailRecord?.outTime ?? header.outTime) }}
        </Descriptions.Item>
        <Descriptions.Item label="甲方">
          {{
            detailRecord?.customerName ||
            resolveOptionLabel(customerOptions, header.customerId)
          }}
        </Descriptions.Item>
        <Descriptions.Item label="备注">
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
          <template v-else-if="column.key === 'itemName'">
            {{ record.itemName || '-' }}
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
            {{ erpCountInputFormatter(record.count) }}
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
          <div class="col-span-3 flex flex-col gap-1">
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

          <div class="col-span-3 flex flex-col gap-1">
            <label class="text-xs font-medium">合同（可选）</label>
            <Select
              v-model:value="header.contractId"
              :options="contractOptions"
              :disabled="!header.projectId"
              allow-clear
              show-search
              option-filter-prop="label"
              size="small"
              :placeholder="header.projectId ? '全部合同' : '请先选项目'"
            />
          </div>

          <div class="col-span-3 flex flex-col gap-1">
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
              <span class="text-red-500">*</span> 退回时间
            </label>
            <DatePicker
              v-model:value="header.outTime"
              show-time
              format="YYYY-MM-DD HH:mm:ss"
              size="small"
              class="w-full"
              placeholder="退回时间"
            />
          </div>

          <div class="col-span-1 flex items-end">
            <Button
              size="small"
              class="w-full"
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

        <!-- 折叠扩展区：甲方 / 备注 / 附件 -->
        <div
          v-show="extraExpanded"
          class="mt-2 grid grid-cols-12 gap-2 border-t border-border/60 pt-2"
        >
          <div class="col-span-3 flex flex-col gap-1">
            <label class="text-xs font-medium">甲方（可选）</label>
            <Select
              v-model:value="header.customerId"
              :options="customerOptions"
              allow-clear
              show-search
              option-filter-prop="label"
              size="small"
              placeholder="请选择甲方（兼容历史数据）"
            />
          </div>

          <div class="col-span-5 flex flex-col gap-1">
            <label class="text-xs font-medium">单据备注</label>
            <Input
              v-model:value="header.remark"
              size="small"
              allow-clear
              placeholder="请输入单据备注"
            />
          </div>

          <div class="col-span-4 flex flex-col gap-1">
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

      <!-- 主体分栏：左 58% 选品 / 右 42% 本次退回明细 -->
      <div class="flex min-h-0 flex-1 gap-3">
        <div
          class="flex min-w-0 w-[58%] flex-col rounded-md border border-border bg-background p-2.5"
        >
          <OwnerMaterialPicker
            mode="return"
            :project-id="header.projectId"
            :contract-id="header.contractId"
            :warehouse-id="header.warehouseId"
            :selected-ids="selectedPricingIds"
            @add="handlePickerAdd"
            @loaded="handlePickerLoaded"
          />
        </div>

        <div
          class="flex min-w-0 w-[42%] flex-col rounded-md border border-border bg-background p-2.5"
        >
          <div
            class="mb-2 flex shrink-0 items-center justify-between gap-2 border-b border-border pb-2"
          >
            <div class="text-sm font-medium">
              本次退回明细（{{ items.length }} 项 ｜ 合计数量
              <span class="text-primary">{{
                erpCountInputFormatter(totalCount)
              }}</span>
              ）
            </div>
            <Popconfirm
              title="确认清空右侧全部退回明细吗？"
              :disabled="items.length === 0"
              @confirm="items = []"
            >
              <Button size="small" danger :disabled="items.length === 0">
                清空
              </Button>
            </Popconfirm>
          </div>

          <div class="min-h-0 flex-1 space-y-1.5 overflow-y-auto pr-1">
            <Empty
              v-if="items.length === 0"
              class="mt-12"
              description="请先选择项目与现场仓，从左侧勾选甲供材料加入退回明细"
            />
            <div
              v-for="(item, index) in items"
              :key="item._rowKey"
              class="rounded border px-2.5 py-2 transition-colors"
              :class="
                isExceedStock(item)
                  ? 'border-red-400 bg-red-50/40'
                  : 'border-border hover:border-primary/50'
              "
            >
              <div class="flex items-center gap-2">
                <span
                  class="inline-flex h-5 min-w-5 shrink-0 items-center justify-center rounded bg-muted px-1 text-[11px] font-medium text-muted-foreground"
                >
                  {{ index + 1 }}
                </span>
                <div class="flex min-w-0 flex-1 items-center gap-1">
                  <span
                    class="truncate text-sm font-medium"
                    :title="item.itemName"
                  >
                    {{ item.itemName || '-' }}
                  </span>
                  <Tag
                    v-if="item.scopeType === 'CONTRACT_OUT'"
                    color="orange"
                    class="mr-0! shrink-0 px-1! text-[11px]! leading-4"
                  >
                    合同外
                  </Tag>
                  <Tag
                    v-else-if="item.scopeType === 'CONTRACT_IN'"
                    color="blue"
                    class="mr-0! shrink-0 px-1! text-[11px]! leading-4"
                  >
                    合同内
                  </Tag>
                </div>

                <div class="flex shrink-0 items-center gap-1.5">
                  <span class="text-xs text-muted-foreground">
                    {{ header.warehouseId ? '可用' : '项目可用' }}:
                    <strong
                      :class="
                        (getAvailableStock(item.pricingItemId) ?? 0) > 0
                          ? 'text-emerald-600'
                          : 'text-muted-foreground'
                      "
                    >
                      {{
                        getAvailableStock(item.pricingItemId) !== undefined
                          ? erpCountInputFormatter(
                              getAvailableStock(item.pricingItemId),
                            )
                          : '-'
                      }}
                    </strong>
                  </span>
                  <Button
                    size="small"
                    type="link"
                    class="px-1! text-xs!"
                    :disabled="!(Number(getAvailableStock(item.pricingItemId) ?? 0) > 0)"
                    @click="handleFillAllStock(item)"
                  >
                    全退
                  </Button>
                  <InputNumber
                    v-model:value="item.count"
                    :min="0.001"
                    :precision="3"
                    size="small"
                    class="w-[105px]"
                  />
                  <span class="w-9 truncate text-xs text-muted-foreground">
                    {{ item.unit || '-' }}
                  </span>
                  <Button
                    type="text"
                    danger
                    size="small"
                    class="px-1.5!"
                    @click="handleRemoveItem(item._rowKey)"
                  >
                    删除
                  </Button>
                </div>
              </div>

              <div class="mt-1.5 flex items-center gap-2">
                <span
                  class="min-w-0 flex-1 truncate text-xs text-muted-foreground"
                  :title="buildItemMeta(item)"
                >
                  {{ buildItemMeta(item) }}
                </span>
                <span
                  v-if="isExceedStock(item)"
                  class="shrink-0 text-xs font-medium text-red-500"
                >
                  超出可用库存 ({{
                    erpCountInputFormatter(getAvailableStock(item.pricingItemId) ?? 0)
                  }})
                </span>
                <Input
                  v-model:value="item.remark"
                  size="small"
                  allow-clear
                  placeholder="行备注"
                  class="w-40 shrink-0"
                />
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>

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
          保存并审核退回
        </Button>
      </div>
    </template>
  </Drawer>
</template>
