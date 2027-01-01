<script lang="ts" setup>
import type { Dayjs } from 'dayjs';

import type { ErpOwnerSuppliedInApi } from '#/api/erp/stock/owner-supplied-in';
import type { ErpWarehouseApi } from '#/api/erp/stock/warehouse';
import type { OwnerPickerItem } from '#/views/erp/stock/shared/owner-material-picker.vue';
import type { SelectOptionItem } from '#/views/erp/stock/shared/owner-workbench';

import { computed, reactive, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';

import { useAccess } from '@vben/access';
import { Page } from '@vben/common-ui';
import { useTabs } from '@vben/hooks';
import { $t } from '@vben/locales';
import { erpCountInputFormatter } from '@vben/utils';

import {
  Button,
  Checkbox,
  DatePicker,
  Empty,
  Input,
  InputNumber,
  message,
  Modal,
  Popconfirm,
  Select,
  Spin,
  Tag,
} from 'ant-design-vue';
import dayjs from 'dayjs';

import { getProjectSimpleList } from '#/api/erp/construction/project';
import { getCustomerSimpleList } from '#/api/erp/customer';
import {
  createOwnerSuppliedIn,
  getOwnerSuppliedIn,
  updateOwnerSuppliedIn,
  updateOwnerSuppliedInStatus,
} from '#/api/erp/stock/owner-supplied-in';
import { getWarehouseSimpleList } from '#/api/erp/stock/warehouse';
import { FileUpload } from '#/components/upload';
import { toDateString } from '#/views/erp/construction/shared/date';
import {
  getCreateFormProjectId,
  resolveDefaultProjectId,
} from '#/views/erp/construction/shared/use-default-project';
import OwnerMaterialPicker from '#/views/erp/stock/shared/owner-material-picker.vue';
import {
  ensureWarehouseOption,
  getBoqCategoryLabel,
  getErrorMessage,
  loadProjectContractOptions,
  loadProjectWarehouseOptions,
  OWNER_FILE_ACCEPT,
  toDayjs,
} from '#/views/erp/stock/shared/owner-workbench';

interface EditableInItem extends ErpOwnerSuppliedInApi.OwnerSuppliedInItem {
  _rowKey: string;
}

defineOptions({ name: 'ErpStockOwnerSuppliedInForm' });

const route = useRoute();
const router = useRouter();
const tabs = useTabs();

const { hasAccessByCodes } = useAccess();
const canAudit = computed(() =>
  hasAccessByCodes(['erp:owner-supplied:update-status']),
);

const formType = ref<'create' | 'edit'>('create');
const recordId = ref<number | undefined>(undefined);
const loadingPage = ref(false);
const savedOnce = ref(false);
const submitting = ref(false);
const submittingAction = ref<'audit' | 'draft' | null>(null);
const extraExpanded = ref(false);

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

const items = ref<EditableInItem[]>([]);

const projectOptions = ref<SelectOptionItem[]>([]);
const contractOptions = ref<SelectOptionItem[]>([]);
const warehouseOptions = ref<SelectOptionItem[]>([]);
const customerOptions = ref<SelectOptionItem[]>([]);
const allWarehouses = ref<ErpWarehouseApi.Warehouse[]>([]);

const QUALITY_CERT_OPTIONS = [
  { label: '有', value: '有' },
  { label: '无', value: '无' },
  { label: '未开箱', value: '未开箱' },
  { label: '/', value: '/' },
];

let rowKeySeed = 0;
let projectDepSeq = 0;

function nextRowKey() {
  rowKeySeed += 1;
  return `owner-in-row-${rowKeySeed}`;
}

const pageTitle = computed(() => {
  const noSuffix = header.no ? `（${header.no}）` : '';
  return formType.value === 'create'
    ? $t('ui.actionTitle.create', ['甲供入库单'])
    : `${$t('ui.actionTitle.edit', ['甲供入库单'])}${noSuffix}`;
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
    getProjectSimpleList({ projectType: 'PROJECT' }).catch(() => []),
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
  return resolveDefaultProjectId(projects);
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
  submitting.value = false;
  submittingAction.value = null;
  extraExpanded.value = false;
  header.no = undefined;
  header.status = undefined;
  header.projectId = undefined;
  header.contractId = undefined;
  header.warehouseId = undefined;
  header.customerId = undefined;
  header.arrivalDate = dayjs().format('YYYY-MM-DD');
  header.inTime = dayjs();
  header.truckNo = '';
  header.remark = '';
  header.fileUrl = '';
  items.value = [];
  contractOptions.value = [];
  warehouseOptions.value = [];
}

async function closeToList() {
  await tabs.closeCurrentTab();
  await router.push('/erp/stock/owner-supplied-in');
}

async function initFromRoute() {
  resetState();
  const rawId = Number(route.query.id);
  const editId = Number.isFinite(rawId) && rawId > 0 ? rawId : undefined;
  formType.value = editId ? 'edit' : 'create';
  recordId.value = editId;
  loadingPage.value = true;
  try {
    const defaultProjectId = await loadBaseOptions();
    if (!editId) {
      const initialProjectId =
        (await getCreateFormProjectId()) ?? defaultProjectId;
      if (initialProjectId) {
        header.projectId = initialProjectId;
        await loadProjectDependencies(initialProjectId, false);
      } else {
        await loadProjectDependencies(undefined, false);
      }
      return;
    }
    const detail = await getOwnerSuppliedIn(editId);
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
    extraExpanded.value = Boolean(
      detail.customerId || detail.remark || detail.fileUrl,
    );
    items.value = (detail.items || []).map((item) => ({
      ...item,
      _rowKey: nextRowKey(),
    }));
    await loadProjectDependencies(detail.projectId, true);
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '加载甲供入库单失败'));
    await closeToList();
  } finally {
    loadingPage.value = false;
  }
}

watch(
  () => route.query.id,
  () => {
    void initFromRoute();
  },
  { immediate: true },
);

/** 切换项目前校验是否已有明细 */
function handleProjectChange(val: unknown) {
  const nextId = typeof val === 'number' ? val : undefined;
  if (nextId === header.projectId) {
    return;
  }
  if (items.value.length > 0) {
    Modal.confirm({
      title: '切换项目确认',
      content: '切换项目将清空已选合同、现场仓与当前入库明细，是否继续？',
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
  await loadProjectDependencies(nextId, false);
}

/** 左侧选品器加入明细（去重，默认数量 1） */
function handlePickerAdd(pickedItems: OwnerPickerItem[]) {
  const existing = new Set(selectedPricingIds.value);
  for (const picked of pickedItems) {
    if (!picked.pricingItemId || existing.has(picked.pricingItemId)) {
      continue;
    }
    existing.add(picked.pricingItemId);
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
      count: 1,
      positionNo: '',
      qualityCertStatus: '',
      strikethrough: false,
      changeNote: '',
      remark: undefined,
    });
  }
}

function handleRemoveItem(rowKey: string) {
  items.value = items.value.filter((item) => item._rowKey !== rowKey);
}

function goPricingList() {
  void router.push('/erp/engineering/pricing');
}

function buildItemMeta(item: EditableInItem): string {
  const parts = [
    item.itemCode,
    item.material,
    item.materialGrade,
    item.connMethod,
    item.dn,
    item.spec,
    item.category ? getBoqCategoryLabel(item.category) : undefined,
  ].filter(Boolean);
  return parts.length > 0 ? parts.join(' · ') : '-';
}

/** 校验并构造提交体 */
function buildSavePayload(): ErpOwnerSuppliedInApi.OwnerSuppliedInSaveReq {
  if (!header.projectId) {
    throw new Error('请选择项目');
  }
  if (!header.warehouseId) {
    throw new Error('请选择现场仓');
  }
  if (!header.inTime) {
    throw new Error('请选择入库时间');
  }
  if (items.value.length === 0) {
    throw new Error('请至少添加一条甲供入库明细');
  }
  const seenPricingIds = new Set<number>();
  const reqItems = items.value.map((item, idx) => {
    const prefix = `第 ${idx + 1} 项：`;
    if (!item.pricingItemId) {
      throw new Error(`${prefix}请选择计价清单项`);
    }
    if (seenPricingIds.has(item.pricingItemId)) {
      throw new Error(`${prefix}存在重复的计价清单项`);
    }
    seenPricingIds.add(item.pricingItemId);
    const count = Number(item.count || 0);
    if (!Number.isFinite(count) || count <= 0) {
      throw new Error(`${prefix}入库数量必须大于 0`);
    }
    return {
      id: formType.value === 'create' ? undefined : item.id,
      pricingItemId: item.pricingItemId,
      count,
      positionNo: item.positionNo?.trim() || undefined,
      qualityCertStatus: item.qualityCertStatus?.trim() || undefined,
      strikethrough: Boolean(item.strikethrough),
      changeNote: item.changeNote?.trim() || undefined,
      remark: item.remark?.trim() || undefined,
    };
  });
  return {
    id: formType.value === 'edit' ? recordId.value : undefined,
    projectId: header.projectId,
    contractId: header.contractId || undefined,
    warehouseId: header.warehouseId,
    customerId: header.customerId || undefined,
    inTime: String(header.inTime.valueOf()),
    arrivalDate: header.arrivalDate || undefined,
    truckNo: header.truckNo.trim() || undefined,
    fileUrl: header.fileUrl || undefined,
    remark: header.remark.trim() || undefined,
    items: reqItems,
  };
}

/** 保存草稿或保存并审核入库（新建后立即转 edit，防止审核失败重试产生重复草稿） */
async function handleSubmit(auditAfterSave: boolean) {
  let payload: ErpOwnerSuppliedInApi.OwnerSuppliedInSaveReq;
  try {
    payload = buildSavePayload();
  } catch (error: unknown) {
    message.warning(getErrorMessage(error, '表单校验失败'));
    return;
  }
  submitting.value = true;
  submittingAction.value = auditAfterSave ? 'audit' : 'draft';
  try {
    if (formType.value === 'create' || !recordId.value) {
      const newId = await createOwnerSuppliedIn(payload);
      recordId.value = newId;
      formType.value = 'edit';
      savedOnce.value = true;
    } else {
      await updateOwnerSuppliedIn({ ...payload, id: recordId.value });
      savedOnce.value = true;
    }
    if (auditAfterSave && recordId.value) {
      await updateOwnerSuppliedInStatus(recordId.value, 20);
    }
    message.success(auditAfterSave ? '保存并审核入库成功' : '保存草稿成功');
    await closeToList();
  } catch (error: unknown) {
    // 若审核失败但草稿已落库，提示用户可在当前界面修改后重试，不会重复新建草稿
    if (auditAfterSave && savedOnce.value) {
      message.error(
        `${getErrorMessage(error, '审核入库失败')}（草稿已保存，修改后可直接重试）`,
      );
    }
  } finally {
    submitting.value = false;
    submittingAction.value = null;
  }
}
</script>

<template>
  <Page auto-content-height>
    <Spin :spinning="loadingPage" wrapper-class-name="h-full">
      <div class="flex h-full min-h-0 flex-col gap-2.5 rounded-md bg-card p-3">
        <!-- 页面标题栏 -->
        <div
          class="flex shrink-0 items-center justify-between border-b border-border pb-2"
        >
          <span class="text-base font-semibold text-foreground">
            {{ pageTitle }}
          </span>
          <Button :disabled="submitting" @click="closeToList">返回列表</Button>
        </div>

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
                :placeholder="header.projectId ? '全部合同' : '请先选项目'"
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

            <div class="col-span-1 flex flex-col gap-1">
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

            <div class="col-span-2 flex flex-col gap-1">
              <label class="text-xs font-medium">
                <span class="text-red-500">*</span> 入库时间
              </label>
              <DatePicker
                v-model:value="header.inTime"
                show-time
                format="YYYY-MM-DD HH:mm:ss"
                size="small"
                class="w-full"
                placeholder="入库时间"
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

        <!-- 主体分栏：左 58% 选品 / 右 42% 本次入库明细 -->
        <div class="flex min-h-0 flex-1 gap-3">
          <div
            class="flex w-[58%] min-w-0 flex-col rounded-md border border-border bg-background p-2.5"
          >
            <OwnerMaterialPicker
              mode="in"
              :project-id="header.projectId"
              :contract-id="header.contractId"
              :selected-ids="selectedPricingIds"
              @add="handlePickerAdd"
            />
          </div>

          <div
            class="flex w-[42%] min-w-0 flex-col rounded-md border border-border bg-background p-2.5"
          >
            <div
              class="mb-2 flex shrink-0 items-center justify-between gap-2 border-b border-border pb-2"
            >
              <div class="text-sm font-medium">
                本次入库明细（{{ items.length }} 项 ｜ 合计数量
                <span class="text-primary">{{
                  erpCountInputFormatter(totalCount)
                }}</span>
                ）
              </div>
              <div class="flex items-center gap-1.5">
                <Button size="small" type="dashed" @click="goPricingList">
                  去计价清单新增合同外件
                </Button>
                <Popconfirm
                  title="确认清空右侧全部入库明细吗？"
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
                description="从左侧计价清单勾选材料加入（若缺合同外甲供件请前往计价清单新增）"
              />
              <div
                v-for="(item, index) in items"
                :key="item._rowKey"
                class="rounded border border-border px-2.5 py-2 transition-colors hover:border-primary/50"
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
                    <InputNumber
                      v-model:value="item.count"
                      :min="0.1"
                      :precision="1"
                      size="small"
                      class="w-[110px]"
                    />
                    <span class="w-10 truncate text-xs text-muted-foreground">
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
                  <Input
                    v-model:value="item.remark"
                    size="small"
                    allow-clear
                    placeholder="行备注"
                    class="!w-44 shrink-0"
                  />
                </div>

                <div class="mt-1.5 flex flex-wrap items-center gap-2 border-t border-dashed border-border/70 pt-1.5">
                  <Input
                    v-model:value="item.positionNo"
                    size="small"
                    allow-clear
                    placeholder="位号（如 T1001）"
                    class="!w-28"
                  />
                  <Select
                    v-model:value="item.qualityCertStatus"
                    :options="QUALITY_CERT_OPTIONS"
                    size="small"
                    allow-clear
                    placeholder="质量证明文件"
                    class="w-28"
                  />
                  <Checkbox v-model:checked="item.strikethrough" class="text-xs">
                    型号变更删除线
                  </Checkbox>
                  <Input
                    v-model:value="item.changeNote"
                    size="small"
                    allow-clear
                    placeholder="变更说明（如 型号已变更）"
                    class="min-w-[140px] flex-1"
                  />
                </div>
              </div>
            </div>
          </div>
        </div>

        <!-- 底部固定操作栏 -->
        <div
          class="flex shrink-0 items-center justify-end gap-2 border-t border-border pt-2"
        >
          <Button :disabled="submitting" @click="closeToList">取消</Button>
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
            保存并审核入库
          </Button>
        </div>
      </div>
    </Spin>
  </Page>
</template>

<style scoped>
:deep(.ant-spin-nested-loading),
:deep(.ant-spin-container) {
  height: 100%;
  min-height: 0;
}
</style>
