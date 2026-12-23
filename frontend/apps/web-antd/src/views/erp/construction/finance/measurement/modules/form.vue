<script lang="ts" setup>
import type { ErpConstructionEngineeringApi } from '#/api/erp/construction/engineering';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { computed, ref } from 'vue';

import { useVbenDrawer } from '@vben/common-ui';

import {
  Alert,
  Button,
  Image,
  message,
  Table,
  TabPane,
  Tabs,
  Tag,
} from 'ant-design-vue';
import dayjs from 'dayjs';

import { useVbenForm } from '#/adapter/form';
import {
  getEngChangeOrder,
  getEngChangeOrderUnmeasuredList,
  getEngDailyMeasure,
  getEngDailyMeasureUnmeasuredList,
} from '#/api/erp/construction/engineering';
import {
  createMeasurement,
  getMeasurement,
  updateMeasurement,
} from '#/api/erp/construction/owner-finance';
import { $t } from '#/locales';
import { fetchDefaultProjectId } from '#/views/erp/construction/shared/use-default-project';

import { formatMoney, toDateString } from '../../owner-constants';
import { useMeasurementFormSchema } from '../data';

type SelectableDailyMeasure = ErpConstructionEngineeringApi.DailyMeasure & {
  claimedByCurrentDraft?: boolean;
};

type SelectableChangeOrder = ErpConstructionEngineeringApi.ChangeOrder & {
  claimedByCurrentDraft?: boolean;
};

const emit = defineEmits<{ success: [] }>();

const formData = ref<ErpConstructionOwnerFinanceApi.Measurement>();
const activeTab = ref<'CHANGE_ORDER' | 'DAILY_MEASURE'>('DAILY_MEASURE');

const currentProjectId = ref<number>();
const currentContractId = ref<number>();
const currentPeriodYm = ref<string>(dayjs().format('YYYY-MM'));

const poolLoading = ref(false);
const dailyMeasurePool = ref<SelectableDailyMeasure[]>([]);
const changeOrderPool = ref<SelectableChangeOrder[]>([]);
const selectedDailyMeasureIds = ref<number[]>([]);
const selectedChangeOrderIds = ref<number[]>([]);

/** 仅用于编辑历史旧草稿时无损保留，新增与常规流程均为 [] */
const legacyReworkIds = ref<number[]>([]);
const legacyManualItems = ref<
  ErpConstructionOwnerFinanceApi.MeasurementItemSaveReq[]
>([]);

const claimedDailyMeasures = ref<SelectableDailyMeasure[]>([]);
const claimedChangeOrders = ref<SelectableChangeOrder[]>([]);
let hydratingDraft = false;

const getTitle = computed(() =>
  formData.value?.id
    ? $t('ui.actionTitle.edit', ['月度计量单'])
    : $t('ui.actionTitle.create', ['月度计量单']),
);

const selectedDailyMeasures = computed(() => {
  const idSet = new Set(selectedDailyMeasureIds.value);
  return dailyMeasurePool.value.filter(
    (doc) => doc.id !== undefined && idSet.has(doc.id),
  );
});

const selectedChangeOrders = computed(() => {
  const idSet = new Set(selectedChangeOrderIds.value);
  return changeOrderPool.value.filter(
    (doc) => doc.id !== undefined && idSet.has(doc.id),
  );
});

const dailyNewInstallTotal = computed(() =>
  selectedDailyMeasures.value.reduce(
    (sum, doc) => sum + Number(doc.newInstallAmount ?? 0),
    0,
  ),
);

const dailyDemolitionTotal = computed(() =>
  selectedDailyMeasures.value.reduce(
    (sum, doc) => sum + Number(doc.demolitionAmount ?? 0),
    0,
  ),
);

const dailyMeasureTotal = computed(
  () => dailyNewInstallTotal.value + dailyDemolitionTotal.value,
);

const changeOrderTotal = computed(() =>
  selectedChangeOrders.value.reduce(
    (sum, doc) => sum + Number(doc.totalAmount ?? 0),
    0,
  ),
);

const zeroAmountVisaCount = computed(
  () =>
    selectedChangeOrders.value.filter(
      (doc) => Number(doc.totalAmount ?? 0) === 0,
    ).length,
);

const declaredGrandTotal = computed(
  () => dailyMeasureTotal.value + changeOrderTotal.value,
);

const [Drawer, drawerApi] = useVbenDrawer({
  appendToMain: false,
  async onConfirm() {
    const { valid } = await formApi.validate();
    if (!valid) {
      return;
    }
    const values = await formApi.getValues();
    if (
      selectedDailyMeasureIds.value.length === 0 &&
      selectedChangeOrderIds.value.length === 0 &&
      legacyReworkIds.value.length === 0 &&
      legacyManualItems.value.length === 0
    ) {
      message.error('请至少勾选一条「每日计量」或「每日签证」');
      return;
    }

    const payload: ErpConstructionOwnerFinanceApi.MeasurementSaveReq = {
      id: values.id,
      projectId: values.projectId,
      contractId: values.contractId,
      periodYm: values.periodYm,
      measureDate: values.measureDate,
      remark: values.remark,
      dailyMeasureIds: [...selectedDailyMeasureIds.value],
      changeOrderIds: [...selectedChangeOrderIds.value],
      reworkIds: [...legacyReworkIds.value],
      items: [...legacyManualItems.value],
    };

    drawerApi.lock();
    try {
      if (formData.value?.id) {
        await updateMeasurement(payload);
        message.success('月度计量草稿已更新');
      } else {
        await createMeasurement(payload);
        message.success('月度计量草稿已创建');
      }
      await drawerApi.close();
      emit('success');
    } finally {
      drawerApi.unlock();
    }
  },
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      resetPools();
      formData.value = undefined;
      return;
    }
    const data = drawerApi.getData() as
      | ErpConstructionOwnerFinanceApi.Measurement
      | undefined;
    await formApi.resetForm();
    resetPools();
    activeTab.value = 'DAILY_MEASURE';

    if (!data?.id) {
      formData.value = undefined;
      const today = dayjs().format('YYYY-MM-DD');
      const ym = dayjs().format('YYYY-MM');
      const defaultProjectId = await fetchDefaultProjectId();
      currentProjectId.value = defaultProjectId;
      currentContractId.value = undefined;
      currentPeriodYm.value = ym;
      await formApi.setValues({
        projectId: defaultProjectId,
        measureDate: today,
        periodYm: ym,
      });
      return;
    }

    drawerApi.lock();
    hydratingDraft = true;
    try {
      const detail = await getMeasurement(data.id);
      formData.value = detail;
      currentProjectId.value = detail.projectId;
      currentContractId.value = detail.contractId;
      currentPeriodYm.value = detail.periodYm || dayjs().format('YYYY-MM');
      await formApi.setValues({
        id: detail.id,
        projectId: detail.projectId,
        contractId: detail.contractId,
        periodYm: currentPeriodYm.value,
        measureDate:
          toDateString(detail.measureDate) || dayjs().format('YYYY-MM-DD'),
        remark: detail.remark,
      });
      await hydrateClaimedSources(detail);
      if (detail.contractId) {
        await loadPools(detail.projectId, detail.contractId, true);
      }
    } finally {
      hydratingDraft = false;
      drawerApi.unlock();
    }
  },
});

const [Form, formApi] = useVbenForm({
  commonConfig: {
    componentProps: {
      class: 'w-full',
    },
    formItemClass: 'col-span-1',
    labelWidth: 96,
  },
  layout: 'horizontal',
  schema: useMeasurementFormSchema(),
  showDefaultActions: false,
  wrapperClass: 'grid-cols-2',
  handleValuesChange: (values, changedFields) => {
    if (hydratingDraft) {
      return;
    }
    if (changedFields.includes('periodYm') && values.periodYm) {
      currentPeriodYm.value = values.periodYm;
    }
    if (changedFields.includes('projectId')) {
      const nextPid = values.projectId as number | undefined;
      if (nextPid !== currentProjectId.value) {
        currentProjectId.value = nextPid;
        currentContractId.value = undefined;
        void formApi.setFieldValue('contractId', undefined);
        resetPools();
      }
      return;
    }
    if (changedFields.includes('contractId')) {
      const nextCid = values.contractId as number | undefined;
      if (nextCid !== currentContractId.value) {
        currentContractId.value = nextCid;
        selectedDailyMeasureIds.value = [];
        selectedChangeOrderIds.value = [];
        if (nextCid) {
          void loadPools(
            values.projectId as number | undefined,
            nextCid,
            false,
          );
        } else {
          dailyMeasurePool.value = [];
          changeOrderPool.value = [];
        }
      }
    }
  },
});

function resetPools() {
  dailyMeasurePool.value = [];
  changeOrderPool.value = [];
  claimedDailyMeasures.value = [];
  claimedChangeOrders.value = [];
  selectedDailyMeasureIds.value = [];
  selectedChangeOrderIds.value = [];
  legacyReworkIds.value = [];
  legacyManualItems.value = [];
}

async function hydrateClaimedSources(
  detail: ErpConstructionOwnerFinanceApi.Measurement,
) {
  const items = detail.items ?? [];
  const dailyIds = [
    ...new Set(
      items
        .filter((it) => it.sourceDocType === 'DAILY_MEASURE' && it.sourceDocId)
        .map((it) => it.sourceDocId as number),
    ),
  ];
  const changeIds = [
    ...new Set(
      items
        .filter((it) => it.sourceDocType === 'CHANGE_ORDER' && it.sourceDocId)
        .map((it) => it.sourceDocId as number),
    ),
  ];
  legacyReworkIds.value = [
    ...new Set(
      items
        .filter((it) => it.sourceDocType === 'REWORK' && it.sourceDocId)
        .map((it) => it.sourceDocId as number),
    ),
  ];
  legacyManualItems.value = items
    .filter((it) => !it.sourceDocType || it.sourceDocType === 'MANUAL')
    .map((it) => ({
      workCategory: it.workCategory,
      pricingSource: it.pricingSource,
      boqItemId: it.boqItemId,
      quotaId: it.quotaId,
      pricingItemId: it.pricingItemId,
      unitPrice: it.unitPrice,
      declaredQuantity: Number(it.declaredQuantity ?? 0),
      remark: it.remark,
    }));

  const [dailyDocs, changeDocs] = await Promise.all([
    Promise.all(
      dailyIds.map(async (id) => {
        try {
          const doc = await getEngDailyMeasure(id);
          return { ...doc, claimedByCurrentDraft: true };
        } catch {
          return buildFallbackDailyMeasure(id, items);
        }
      }),
    ),
    Promise.all(
      changeIds.map(async (id) => {
        try {
          const doc = await getEngChangeOrder(id);
          return { ...doc, claimedByCurrentDraft: true };
        } catch {
          return buildFallbackChangeOrder(id, items);
        }
      }),
    ),
  ]);

  claimedDailyMeasures.value = dailyDocs;
  claimedChangeOrders.value = changeDocs;
  selectedDailyMeasureIds.value = dailyIds;
  selectedChangeOrderIds.value = changeIds;
}

function buildFallbackDailyMeasure(
  id: number,
  items: ErpConstructionOwnerFinanceApi.MeasurementItem[],
): SelectableDailyMeasure {
  const docItems = items.filter(
    (it) => it.sourceDocType === 'DAILY_MEASURE' && it.sourceDocId === id,
  );
  const newInstallAmount = docItems
    .filter((it) => it.workCategory === 'NEW_INSTALL')
    .reduce((s, it) => s + Number(it.declaredAmount ?? 0), 0);
  const demolitionAmount = docItems
    .filter((it) => it.workCategory === 'DEMOLITION')
    .reduce((s, it) => s + Number(it.declaredAmount ?? 0), 0);
  return {
    id,
    no: docItems[0]?.sourceDocNo ?? `DJ#${id}`,
    itemCount: docItems.length,
    newInstallAmount,
    demolitionAmount,
    totalAmount: newInstallAmount + demolitionAmount,
    claimedByCurrentDraft: true,
  };
}

function buildFallbackChangeOrder(
  id: number,
  items: ErpConstructionOwnerFinanceApi.MeasurementItem[],
): SelectableChangeOrder {
  const docItems = items.filter(
    (it) => it.sourceDocType === 'CHANGE_ORDER' && it.sourceDocId === id,
  );
  const totalAmount = docItems.reduce(
    (s, it) => s + Number(it.declaredAmount ?? 0),
    0,
  );
  return {
    id,
    no: docItems[0]?.sourceDocNo ?? `BG#${id}`,
    workContent: docItems[0]?.itemName ?? '',
    totalAmount,
    claimedByCurrentDraft: true,
  };
}

function mergeById<T extends { id?: number }>(claimed: T[], unmeasured: T[]) {
  const map = new Map<number, T>();
  for (const item of claimed) {
    if (item.id !== undefined) {
      map.set(item.id, item);
    }
  }
  for (const item of unmeasured) {
    if (item.id !== undefined && !map.has(item.id)) {
      map.set(item.id, item);
    }
  }
  return [...map.values()];
}

async function loadPools(
  projectId: number | undefined,
  contractId: number | undefined,
  keepSelection: boolean,
) {
  if (!contractId) {
    return;
  }
  poolLoading.value = true;
  try {
    const [unmeasuredDaily, unmeasuredChange] = await Promise.all([
      getEngDailyMeasureUnmeasuredList({ contractId, projectId }),
      getEngChangeOrderUnmeasuredList({ contractId, projectId }),
    ]);

    const sameDraftContract =
      Boolean(formData.value?.id) && formData.value?.contractId === contractId;

    dailyMeasurePool.value = sameDraftContract
      ? mergeById(claimedDailyMeasures.value, unmeasuredDaily ?? [])
      : (unmeasuredDaily ?? []);
    changeOrderPool.value = sameDraftContract
      ? mergeById(claimedChangeOrders.value, unmeasuredChange ?? [])
      : (unmeasuredChange ?? []);

    if (!keepSelection) {
      selectedDailyMeasureIds.value = [];
      selectedChangeOrderIds.value = [];
    }
  } catch (error: unknown) {
    message.error(
      error instanceof Error ? error.message : '加载待计量单据失败',
    );
  } finally {
    poolLoading.value = false;
  }
}

function selectDailyByMonth() {
  const ym = currentPeriodYm.value;
  if (!ym) {
    message.info('请先选择期间月份');
    return;
  }
  const monthIds = dailyMeasurePool.value
    .filter((doc) => doc.periodYm === ym && doc.id !== undefined)
    .map((doc) => doc.id as number);
  selectedDailyMeasureIds.value = [
    ...new Set([...selectedDailyMeasureIds.value, ...monthIds]),
  ];
}

function selectAllDaily() {
  selectedDailyMeasureIds.value = dailyMeasurePool.value
    .filter((doc) => doc.id !== undefined)
    .map((doc) => doc.id as number);
}

function selectChangeByMonth() {
  const ym = currentPeriodYm.value;
  if (!ym) {
    message.info('请先选择期间月份');
    return;
  }
  const monthIds = changeOrderPool.value
    .filter((doc) => doc.periodYm === ym && doc.id !== undefined)
    .map((doc) => doc.id as number);
  selectedChangeOrderIds.value = [
    ...new Set([...selectedChangeOrderIds.value, ...monthIds]),
  ];
}

function selectAllChange() {
  selectedChangeOrderIds.value = changeOrderPool.value
    .filter((doc) => doc.id !== undefined)
    .map((doc) => doc.id as number);
}

function onDailyRowSelectionChange(keys: Array<number | string>) {
  selectedDailyMeasureIds.value = keys.map(Number);
}

function onChangeRowSelectionChange(keys: Array<number | string>) {
  selectedChangeOrderIds.value = keys.map(Number);
}

const dailyColumns = [
  { key: 'no', title: '单号', width: 165 },
  { key: 'measureDate', title: '计量日期', width: 110 },
  { dataIndex: 'periodYm', key: 'periodYm', title: '月份', width: 85 },
  {
    dataIndex: 'warehouseName',
    key: 'warehouseName',
    title: '现场仓',
    width: 130,
  },
  {
    dataIndex: 'itemCount',
    key: 'itemCount',
    title: '条目数',
    width: 75,
    align: 'right' as const,
  },
  {
    key: 'newInstallAmount',
    title: '装新小计',
    width: 110,
    align: 'right' as const,
  },
  {
    key: 'demolitionAmount',
    title: '旧件拆除小计',
    width: 120,
    align: 'right' as const,
  },
  {
    key: 'totalAmount',
    title: '当日合计',
    width: 115,
    align: 'right' as const,
  },
  { dataIndex: 'remark', key: 'remark', title: '备注' },
];

const dailyExpandColumns = [
  { key: 'workCategory', title: '分类', width: 95 },
  { dataIndex: 'itemCode', key: 'itemCode', title: '编码', width: 125 },
  { dataIndex: 'itemName', key: 'itemName', title: '名称', width: 160 },
  { dataIndex: 'spec', key: 'spec', title: '规格口径', width: 180 },
  { dataIndex: 'unit', key: 'unit', title: '单位', width: 65 },
  {
    dataIndex: 'quantity',
    key: 'quantity',
    title: '数量',
    width: 90,
    align: 'right' as const,
  },
  {
    key: 'unitPrice',
    title: '折算单价',
    width: 100,
    align: 'right' as const,
  },
  { key: 'amount', title: '金额', width: 105, align: 'right' as const },
];

const changeColumns = [
  { key: 'no', title: '单号', width: 165 },
  { key: 'occurDate', title: '签证日期', width: 110 },
  { dataIndex: 'periodYm', key: 'periodYm', title: '月份', width: 85 },
  { key: 'workContent', title: '工作内容', minWidth: 220 },
  {
    dataIndex: 'workerCount',
    key: 'workerCount',
    title: '工人数',
    width: 80,
    align: 'right' as const,
  },
  {
    dataIndex: 'workHours',
    key: 'workHours',
    title: '总工时',
    width: 85,
    align: 'right' as const,
  },
  { key: 'images', title: '现场照片', width: 130 },
  {
    key: 'totalAmount',
    title: '金额',
    width: 130,
    align: 'right' as const,
  },
  { dataIndex: 'remark', key: 'remark', title: '备注', width: 140 },
];
</script>

<template>
  <Drawer :title="getTitle" class="w-[960px] max-w-[94vw]">
    <Form class="mx-3">
      <template #items>
        <div class="flex flex-col gap-3">
          <Alert
            v-if="!currentContractId"
            message="请先选择「项目」与「合同」，系统将自动列出该合同下已确认、未月度计量的「每日计量单」与「每日签证单」供直接勾选。"
            show-icon
            type="info"
          />

          <Alert
            v-if="legacyReworkIds.length > 0 || legacyManualItems.length > 0"
            :message="`当前历史草稿包含 ${legacyReworkIds.length} 份旧返工单与 ${legacyManualItems.length} 条旧手工行，本次编辑将原样保留。`"
            show-icon
            type="warning"
          />

          <div
            class="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-border bg-muted/40 p-3 text-sm"
          >
            <div class="flex flex-wrap items-center gap-4">
              <span>
                已选每日计量：<strong>{{
                  selectedDailyMeasureIds.length
                }}</strong>
                份（装新 {{ formatMoney(dailyNewInstallTotal) }} / 拆旧
                {{ formatMoney(dailyDemolitionTotal) }}）
              </span>
              <span>
                已选每日签证：<strong>{{
                  selectedChangeOrderIds.length
                }}</strong>
                份（{{ formatMoney(changeOrderTotal) }}
                <span
                  v-if="zeroAmountVisaCount > 0"
                  class="text-xs text-muted-foreground"
                >
                  ，含 {{ zeroAmountVisaCount }} 份 0 元待审定定价
                </span>
                ）
              </span>
            </div>
            <div>
              本月申报合计：<strong class="text-base text-primary">{{
                formatMoney(declaredGrandTotal)
              }}</strong>
            </div>
          </div>

          <Tabs v-model:active-key="activeTab">
            <TabPane
              key="DAILY_MEASURE"
              :tab="`每日计量勾选池（已选 ${selectedDailyMeasureIds.length}/${dailyMeasurePool.length}）`"
            >
              <div
                class="mb-2 flex flex-wrap items-center justify-between gap-2"
              >
                <div class="flex flex-wrap items-center gap-2">
                  <Button
                    :disabled="
                      !currentContractId || dailyMeasurePool.length === 0
                    "
                    size="small"
                    type="primary"
                    @click="selectDailyByMonth"
                  >
                    全选本月 ({{ currentPeriodYm || '-' }})
                  </Button>
                  <Button
                    :disabled="
                      !currentContractId || dailyMeasurePool.length === 0
                    "
                    size="small"
                    @click="selectAllDaily"
                  >
                    全选全部
                  </Button>
                  <Button
                    :disabled="selectedDailyMeasureIds.length === 0"
                    size="small"
                    @click="selectedDailyMeasureIds = []"
                  >
                    清空已选
                  </Button>
                  <Button
                    :disabled="!currentContractId"
                    :loading="poolLoading"
                    size="small"
                    @click="
                      loadPools(currentProjectId, currentContractId, true)
                    "
                  >
                    刷新待计量列表
                  </Button>
                </div>
                <span class="text-xs text-muted-foreground">
                  仅列示「已确认且未计量」的每日计量单；点击行首 +
                  号可展开查看当日装新/拆旧明细
                </span>
              </div>

              <Table
                :columns="dailyColumns"
                :data-source="dailyMeasurePool"
                :loading="poolLoading"
                :pagination="false"
                :row-selection="{
                  selectedRowKeys: selectedDailyMeasureIds,
                  onChange: onDailyRowSelectionChange,
                }"
                :scroll="{ x: 960, y: 340 }"
                bordered
                row-key="id"
                size="small"
              >
                <template #bodyCell="{ column, record }">
                  <template v-if="column.key === 'no'">
                    <span>{{ record.no }}</span>
                    <Tag
                      v-if="record.claimedByCurrentDraft"
                      class="ml-1"
                      color="processing"
                    >
                      本草稿已选
                    </Tag>
                  </template>
                  <template v-else-if="column.key === 'measureDate'">
                    {{ toDateString(record.measureDate) || '-' }}
                  </template>
                  <template v-else-if="column.key === 'newInstallAmount'">
                    {{ formatMoney(record.newInstallAmount) }}
                  </template>
                  <template v-else-if="column.key === 'demolitionAmount'">
                    {{ formatMoney(record.demolitionAmount) }}
                  </template>
                  <template v-else-if="column.key === 'totalAmount'">
                    <strong>{{ formatMoney(record.totalAmount) }}</strong>
                  </template>
                </template>
                <template #expandedRowRender="{ record }">
                  <Table
                    v-if="record.items && record.items.length > 0"
                    :columns="dailyExpandColumns"
                    :data-source="record.items"
                    :pagination="false"
                    bordered
                    row-key="id"
                    size="small"
                  >
                    <template #bodyCell="{ column, record: item }">
                      <template v-if="column.key === 'workCategory'">
                        <Tag
                          :color="
                            item.workCategory === 'NEW_INSTALL'
                              ? 'blue'
                              : 'orange'
                          "
                        >
                          {{
                            item.workCategory === 'NEW_INSTALL'
                              ? '装新'
                              : '旧件拆除'
                          }}
                        </Tag>
                      </template>
                      <template v-else-if="column.key === 'unitPrice'">
                        {{ formatMoney(item.unitPrice) }}
                      </template>
                      <template v-else-if="column.key === 'amount'">
                        {{ formatMoney(item.amount) }}
                      </template>
                    </template>
                  </Table>
                  <span v-else class="text-xs text-muted-foreground">
                    暂无明细
                  </span>
                </template>
              </Table>
            </TabPane>

            <TabPane
              key="CHANGE_ORDER"
              :tab="`每日签证勾选池（已选 ${selectedChangeOrderIds.length}/${changeOrderPool.length}）`"
            >
              <div
                class="mb-2 flex flex-wrap items-center justify-between gap-2"
              >
                <div class="flex flex-wrap items-center gap-2">
                  <Button
                    :disabled="
                      !currentContractId || changeOrderPool.length === 0
                    "
                    size="small"
                    type="primary"
                    @click="selectChangeByMonth"
                  >
                    全选本月 ({{ currentPeriodYm || '-' }})
                  </Button>
                  <Button
                    :disabled="
                      !currentContractId || changeOrderPool.length === 0
                    "
                    size="small"
                    @click="selectAllChange"
                  >
                    全选全部
                  </Button>
                  <Button
                    :disabled="selectedChangeOrderIds.length === 0"
                    size="small"
                    @click="selectedChangeOrderIds = []"
                  >
                    清空已选
                  </Button>
                  <Button
                    :disabled="!currentContractId"
                    :loading="poolLoading"
                    size="small"
                    @click="
                      loadPools(currentProjectId, currentContractId, true)
                    "
                  >
                    刷新待计量列表
                  </Button>
                </div>
                <span class="text-xs text-muted-foreground">
                  仅记录工期与照片的 0
                  元每日签证同样支持导入，可在月底「审定计量单」时统一核定单价
                </span>
              </div>

              <Table
                :columns="changeColumns"
                :data-source="changeOrderPool"
                :loading="poolLoading"
                :pagination="false"
                :row-selection="{
                  selectedRowKeys: selectedChangeOrderIds,
                  onChange: onChangeRowSelectionChange,
                }"
                :scroll="{ x: 960, y: 340 }"
                bordered
                row-key="id"
                size="small"
              >
                <template #bodyCell="{ column, record }">
                  <template v-if="column.key === 'no'">
                    <span>{{ record.no }}</span>
                    <Tag
                      v-if="record.claimedByCurrentDraft"
                      class="ml-1"
                      color="processing"
                    >
                      本草稿已选
                    </Tag>
                  </template>
                  <template v-else-if="column.key === 'occurDate'">
                    {{ toDateString(record.occurDate) || '-' }}
                  </template>
                  <template v-else-if="column.key === 'workContent'">
                    <span class="line-clamp-2">
                      {{ record.workContent || record.title || '-' }}
                    </span>
                  </template>
                  <template v-else-if="column.key === 'images'">
                    <div
                      v-if="record.imageUrls && record.imageUrls.length > 0"
                      class="flex items-center gap-1"
                    >
                      <Image.PreviewGroup>
                        <Image
                          v-for="(url, idx) in record.imageUrls.slice(0, 2)"
                          :key="idx"
                          :height="24"
                          :src="url"
                          :width="24"
                          class="rounded object-cover"
                        />
                      </Image.PreviewGroup>
                      <span
                        v-if="record.imageUrls.length > 2"
                        class="text-xs text-muted-foreground"
                      >
                        +{{ record.imageUrls.length - 2 }}
                      </span>
                    </div>
                    <span v-else class="text-xs text-muted-foreground">-</span>
                  </template>
                  <template v-else-if="column.key === 'totalAmount'">
                    <span
                      v-if="Number(record.totalAmount ?? 0) === 0"
                      class="text-xs text-muted-foreground"
                    >
                      0.00（待审定）
                    </span>
                    <span v-else>{{ formatMoney(record.totalAmount) }}</span>
                  </template>
                </template>
              </Table>
            </TabPane>
          </Tabs>
        </div>
      </template>
    </Form>
  </Drawer>
</template>
