<script lang="ts" setup>
import type { ErpConstructionEngineeringApi } from '#/api/erp/construction/engineering';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { computed, ref } from 'vue';

import { useVbenDrawer } from '@vben/common-ui';

import {
  Alert,
  Button,
  Collapse,
  CollapsePanel,
  DatePicker,
  Descriptions,
  Image,
  Input,
  InputNumber,
  message,
  Select,
  Table,
  Tag,
} from 'ant-design-vue';
import dayjs from 'dayjs';

import {
  confirmEngChangeOrder,
  createAndConfirmEngChangeOrder,
  createEngChangeOrder,
  getEngChangeOrder,
  updateEngChangeOrder,
} from '#/api/erp/construction/engineering';
import { getWorkerSimpleList } from '#/api/erp/construction/labor';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { ImageUpload } from '#/components/upload';
import { resolveDefaultProjectId } from '#/views/erp/construction/shared/use-default-project';
import { loadProjectContractOptions } from '#/views/erp/stock/shared/owner-workbench';

import { formatMoney, toDateString } from '../../../finance/owner-constants';
import {
  formatSignedMoney,
  getAmountClass,
  getChangeStatusTag,
  getErrorMessage,
} from '../data';

interface SelectOption {
  label: string;
  value: number;
}

interface WorkerDraftRow {
  _rowKey: number;
  hourlyRate?: number;
  remark?: string;
  workHours?: number;
  workTypeId?: number;
  workTypeName?: string;
  workerId?: number;
  workerName: string;
}

const emit = defineEmits<{ success: [] }>();

const mode = ref<'create' | 'detail' | 'edit'>('create');
const readonly = computed(() => mode.value === 'detail');
const detailDoc = ref<ErpConstructionEngineeringApi.ChangeOrder>();

const projectId = ref<number>();
const contractId = ref<number>();
const occurDate = ref<string>(dayjs().format('YYYY-MM-DD'));
const periodYm = ref<string>(dayjs().format('YYYY-MM'));
const title = ref<string>('');
const workContent = ref<string>('');
const workerCount = ref<number>();
const workHours = ref<number>();
const hourlyRate = ref<number>();
const totalAmount = ref<number>();
const imageUrls = ref<string[]>([]);
const reason = ref<string>('');
const remark = ref<string>('');

const projectOptions = ref<SelectOption[]>([]);
const contractOptions = ref<SelectOption[]>([]);
const workerArchive = ref<ErpConstructionLaborApi.Worker[]>([]);
const activeWorkerCollapse = ref<string[]>([]);

let workerKeySeed = 0;
const workerRows = ref<WorkerDraftRow[]>([]);
const submitting = ref(false);

const hasLegacyItems = computed(
  () => (detailDoc.value?.items?.length ?? 0) > 0 && !workContent.value.trim(),
);

const workerSubTableHours = computed(() =>
  workerRows.value.reduce((sum, row) => sum + Number(row.workHours ?? 0), 0),
);

const workerSubTableAmount = computed(() =>
  workerRows.value.reduce(
    (sum, row) =>
      sum + Number(row.workHours ?? 0) * Number(row.hourlyRate ?? 0),
    0,
  ),
);

const drawerTitle = computed(() => {
  if (mode.value === 'detail') {
    return detailDoc.value?.no
      ? `每日签证详情 - ${detailDoc.value.no}`
      : '每日签证详情';
  }
  if (mode.value === 'edit') {
    return detailDoc.value?.no
      ? `编辑每日签证草稿 - ${detailDoc.value.no}`
      : '编辑每日签证草稿';
  }
  return '新增每日签证';
});

const [Drawer, drawerApi] = useVbenDrawer({
  appendToMain: false,
  onOpenChange: async (isOpen) => {
    if (!isOpen) {
      resetState();
      return;
    }
    await initDrawer();
  },
  async onConfirm() {
    await handleSubmit(false);
  },
});

function resetState() {
  mode.value = 'create';
  detailDoc.value = undefined;
  projectId.value = undefined;
  contractId.value = undefined;
  occurDate.value = dayjs().format('YYYY-MM-DD');
  periodYm.value = dayjs().format('YYYY-MM');
  title.value = '';
  workContent.value = '';
  workerCount.value = undefined;
  workHours.value = undefined;
  hourlyRate.value = undefined;
  totalAmount.value = undefined;
  imageUrls.value = [];
  reason.value = '';
  remark.value = '';
  contractOptions.value = [];
  workerRows.value = [];
  activeWorkerCollapse.value = [];
}

async function initDrawer() {
  const data = (drawerApi.getData() || {}) as {
    mode?: 'create' | 'detail' | 'edit';
    record?: ErpConstructionEngineeringApi.ChangeOrder;
  };
  mode.value = data.mode ?? 'create';
  await Promise.all([loadProjects(), loadWorkers()]);

  if (data.record?.id && (mode.value === 'edit' || mode.value === 'detail')) {
    drawerApi.lock();
    try {
      const detail = await getEngChangeOrder(data.record.id);
      detailDoc.value = detail;
      projectId.value = detail.projectId;
      contractOptions.value = await loadProjectContractOptions(
        detail.projectId,
      );
      contractId.value = detail.contractId;
      occurDate.value =
        toDateString(detail.occurDate) || dayjs().format('YYYY-MM-DD');
      periodYm.value = detail.periodYm ?? occurDate.value.slice(0, 7);
      title.value = detail.title ?? '';
      workContent.value = detail.workContent ?? '';
      workerCount.value =
        detail.workerCount === undefined
          ? undefined
          : Number(detail.workerCount);
      workHours.value =
        detail.workHours === undefined ? undefined : Number(detail.workHours);
      hourlyRate.value =
        detail.hourlyRate === undefined ? undefined : Number(detail.hourlyRate);
      totalAmount.value =
        detail.totalAmount === undefined
          ? undefined
          : Number(detail.totalAmount);
      imageUrls.value = [...(detail.imageUrls ?? [])];
      reason.value = detail.reason ?? '';
      remark.value = detail.remark ?? '';
      workerRows.value = (detail.workers ?? []).map((w) => ({
        _rowKey: ++workerKeySeed,
        workerId: w.workerId,
        workerName: w.workerName ?? '',
        workTypeId: w.workTypeId,
        workTypeName: w.workTypeName ?? '',
        workHours: w.workHours === undefined ? undefined : Number(w.workHours),
        hourlyRate:
          w.hourlyRate === undefined ? undefined : Number(w.hourlyRate),
        remark: w.remark ?? '',
      }));
      if (workerRows.value.length > 0) {
        activeWorkerCollapse.value = ['workers'];
      }
    } finally {
      drawerApi.unlock();
    }
    return;
  }

  occurDate.value = dayjs().format('YYYY-MM-DD');
  periodYm.value = occurDate.value.slice(0, 7);
  const autoProjectId =
    defaultProjectId.value ??
    (projectOptions.value.length === 1
      ? projectOptions.value[0]?.value
      : undefined);
  if (autoProjectId) {
    projectId.value = autoProjectId;
    await onProjectChange(projectId.value);
  }
}

const defaultProjectId = ref<number>();

async function loadProjects() {
  try {
    const list = await getProjectSimpleList({ projectType: 'PROJECT' });
    defaultProjectId.value = resolveDefaultProjectId(list);
    projectOptions.value = (list ?? []).flatMap((item) =>
      item.id === undefined
        ? []
        : [{ label: item.name || `项目#${item.id}`, value: item.id }],
    );
  } catch (error: unknown) {
    defaultProjectId.value = undefined;
    projectOptions.value = [];
    message.warning(getErrorMessage(error, '项目列表加载失败'));
  }
}

async function loadWorkers() {
  try {
    workerArchive.value = (await getWorkerSimpleList({ status: 0 })) ?? [];
  } catch {
    workerArchive.value = [];
  }
}

const workerArchiveOptions = computed(() =>
  workerArchive.value.flatMap((w) =>
    w.id === undefined
      ? []
      : [
          {
            label: w.workTypeName ? `${w.name}（${w.workTypeName}）` : w.name,
            value: w.id,
          },
        ],
  ),
);

async function onProjectChange(val: unknown) {
  const pid = typeof val === 'number' ? val : undefined;
  projectId.value = pid;
  contractOptions.value = await loadProjectContractOptions(pid);
  contractId.value =
    contractOptions.value.length === 1
      ? contractOptions.value[0]?.value
      : undefined;
}

function onOccurDateChange(date: unknown) {
  let dateStr = '';
  if (typeof date === 'string') {
    dateStr = date;
  } else if (dayjs.isDayjs(date)) {
    dateStr = date.format('YYYY-MM-DD');
  }
  occurDate.value = dateStr;
  if (dateStr && dateStr.length >= 7) {
    periodYm.value = dateStr.slice(0, 7);
  }
}

function asWorkerRow(record: Record<string, any>) {
  return record as WorkerDraftRow;
}

function handleCalcHeaderAmount() {
  const hours = Number(workHours.value ?? 0);
  const rate = Number(hourlyRate.value ?? 0);
  if (hours > 0 && rate >= 0) {
    totalAmount.value = Number((hours * rate).toFixed(2));
  }
}

function handleAddWorkerRow() {
  workerRows.value.push({
    _rowKey: ++workerKeySeed,
    workerId: undefined,
    workerName: '',
    workTypeId: undefined,
    workTypeName: '',
    workHours: undefined,
    hourlyRate: undefined,
    remark: '',
  });
  if (!activeWorkerCollapse.value.includes('workers')) {
    activeWorkerCollapse.value = ['workers'];
  }
}

function handleWorkerArchiveSelect(row: WorkerDraftRow, val: unknown) {
  const wid = typeof val === 'number' ? val : undefined;
  row.workerId = wid;
  const found = workerArchive.value.find((w) => w.id === wid);
  if (found) {
    row.workerName = found.name ?? '';
    row.workTypeId = found.workTypeId;
    row.workTypeName = found.workTypeName ?? '';
  }
}

function handleDeleteWorkerRow(row: WorkerDraftRow) {
  workerRows.value = workerRows.value.filter(
    (item) => item._rowKey !== row._rowKey,
  );
}

function handleApplyWorkersToHeader() {
  if (workerRows.value.length === 0) {
    message.info('当前暂无工人明细行');
    return;
  }
  workerCount.value = workerRows.value.length;
  workHours.value = Number(workerSubTableHours.value.toFixed(2));
  if (workerSubTableAmount.value > 0) {
    totalAmount.value = Number(workerSubTableAmount.value.toFixed(2));
  }
  message.success('已将工人子表汇总填入主表计量（仍可在主表直接修改覆盖）');
}

function validateAndBuildPayload(): ErpConstructionEngineeringApi.ChangeOrderSaveReq {
  if (!projectId.value) {
    throw new Error('请选择所属项目');
  }
  if (!contractId.value) {
    throw new Error('请选择业主合同');
  }
  if (!occurDate.value) {
    throw new Error('请选择签证日期');
  }
  if (!workContent.value.trim()) {
    throw new Error('请填写每日签证工作内容');
  }

  const validWorkers: ErpConstructionEngineeringApi.ChangeOrderWorkerSaveReq[] =
    workerRows.value
      .filter((row) => row.workerId || row.workerName.trim())
      .map((row) => ({
        workerId: row.workerId,
        workerName: row.workerName.trim() || undefined,
        workTypeId: row.workTypeId,
        workTypeName: row.workTypeName?.trim() || undefined,
        workHours: row.workHours,
        hourlyRate: row.hourlyRate,
        remark: row.remark?.trim() || undefined,
      }));

  return {
    id: detailDoc.value?.id,
    projectId: projectId.value,
    contractId: contractId.value,
    changeType: detailDoc.value?.changeType || 'SITE_VISA',
    title: title.value.trim() || undefined,
    occurDate: occurDate.value,
    periodYm: periodYm.value || occurDate.value.slice(0, 7),
    workContent: workContent.value.trim(),
    workerCount: workerCount.value,
    workHours: workHours.value,
    hourlyRate: hourlyRate.value,
    totalAmount: totalAmount.value,
    imageUrls: imageUrls.value,
    workers: validWorkers,
    reason: reason.value.trim() || undefined,
    remark: remark.value.trim() || undefined,
  };
}

async function handleSubmit(confirmImmediately: boolean) {
  if (readonly.value) {
    await drawerApi.close();
    return;
  }
  let payload: ErpConstructionEngineeringApi.ChangeOrderSaveReq;
  try {
    payload = validateAndBuildPayload();
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '校验失败'));
    return;
  }

  submitting.value = true;
  drawerApi.lock();
  try {
    if (confirmImmediately) {
      if (mode.value === 'edit' && detailDoc.value?.id) {
        await updateEngChangeOrder(payload);
        await confirmEngChangeOrder(detailDoc.value.id);
      } else {
        await createAndConfirmEngChangeOrder(payload);
      }
      message.success('每日签证已确认，进入待月度计量池');
    } else if (mode.value === 'edit' && detailDoc.value?.id) {
      await updateEngChangeOrder(payload);
      message.success('每日签证草稿已更新');
    } else {
      await createEngChangeOrder(payload);
      message.success('每日签证草稿已保存');
    }
    await drawerApi.close();
    emit('success');
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '保存每日签证失败'));
  } finally {
    submitting.value = false;
    drawerApi.unlock();
  }
}

const workerColumns = [
  { key: 'worker', title: '关联工人档案（可选）', width: 210 },
  { key: 'workerName', title: '姓名', width: 130 },
  { key: 'workTypeName', title: '工种', width: 120 },
  { key: 'workHours', title: '工时(h)', width: 110 },
  { key: 'hourlyRate', title: '工时单价(元/h)', width: 130 },
  { key: 'amount', title: '小计', width: 100, align: 'right' as const },
  { key: 'remark', title: '备注', width: 160 },
  { key: 'actions', title: '操作', width: 70 },
];

const legacyItemColumns = [
  { dataIndex: 'itemCode', key: 'itemCode', title: '编码', width: 120 },
  { dataIndex: 'itemName', key: 'itemName', title: '名称', width: 180 },
  { dataIndex: 'spec', key: 'spec', title: '规格', width: 150 },
  { dataIndex: 'unit', key: 'unit', title: '单位', width: 70 },
  { dataIndex: 'quantity', key: 'quantity', title: '数量', width: 90 },
  { dataIndex: 'unitPrice', key: 'unitPrice', title: '单价', width: 100 },
  { dataIndex: 'amount', key: 'amount', title: '金额', width: 110 },
];
</script>

<template>
  <Drawer
    :footer="!readonly"
    :show-cancel-button="false"
    :show-confirm-button="false"
    :title="drawerTitle"
    class="w-[820px] max-w-[92vw]"
  >
    <div class="flex flex-col gap-3">
      <Descriptions
        v-if="readonly && detailDoc"
        :column="3"
        bordered
        size="small"
      >
        <Descriptions.Item label="单号">
          {{ detailDoc.no || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="状态">
          <Tag :color="getChangeStatusTag(detailDoc.status).color">
            {{ getChangeStatusTag(detailDoc.status).label }}
          </Tag>
        </Descriptions.Item>
        <Descriptions.Item label="月度计量">
          {{ detailDoc.measurementNo || '未导入' }}
        </Descriptions.Item>
        <Descriptions.Item label="所属项目">
          {{ detailDoc.projectName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="业主合同">
          {{ detailDoc.contractName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="签证日期">
          {{ toDateString(detailDoc.occurDate) || '-' }}（{{
            detailDoc.periodYm || '-'
          }}）
        </Descriptions.Item>
        <Descriptions.Item label="工人数">
          {{ detailDoc.workerCount ?? '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="总工时">
          {{ detailDoc.workHours ?? '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="签证金额">
          <span
            v-if="Number(detailDoc.totalAmount ?? 0) === 0"
            class="text-muted-foreground"
          >
            0.00（待月度审定定价）
          </span>
          <span v-else :class="getAmountClass(detailDoc.totalAmount)">
            {{ formatSignedMoney(detailDoc.totalAmount) }}
          </span>
        </Descriptions.Item>
        <Descriptions.Item :span="3" label="工作内容">
          <div class="whitespace-pre-wrap">
            {{ detailDoc.workContent || detailDoc.title || '-' }}
          </div>
        </Descriptions.Item>
        <Descriptions.Item :span="3" label="现场照片">
          <Image.PreviewGroup
            v-if="detailDoc.imageUrls && detailDoc.imageUrls.length > 0"
          >
            <div class="flex flex-wrap gap-2">
              <Image
                v-for="(url, idx) in detailDoc.imageUrls"
                :key="idx"
                :height="80"
                :src="url"
                :width="80"
                class="rounded object-cover"
              />
            </div>
          </Image.PreviewGroup>
          <span v-else class="text-muted-foreground">无</span>
        </Descriptions.Item>
        <Descriptions.Item v-if="detailDoc.reason" :span="3" label="依据/原因">
          {{ detailDoc.reason }}
        </Descriptions.Item>
        <Descriptions.Item v-if="detailDoc.remark" :span="3" label="备注">
          {{ detailDoc.remark }}
        </Descriptions.Item>
      </Descriptions>

      <template v-else>
        <div
          class="grid grid-cols-1 gap-3 rounded-lg border border-border bg-card p-3 md:grid-cols-4"
        >
          <div>
            <div class="mb-1 text-xs text-muted-foreground">
              <span class="text-red-500">*</span> 所属项目
            </div>
            <Select
              v-model:value="projectId"
              :disabled="mode === 'edit'"
              :options="projectOptions"
              class="w-full"
              option-filter-prop="label"
              placeholder="选择项目"
              show-search
              @change="onProjectChange"
            />
          </div>
          <div>
            <div class="mb-1 text-xs text-muted-foreground">
              <span class="text-red-500">*</span> 业主合同
            </div>
            <Select
              v-model:value="contractId"
              :options="contractOptions"
              class="w-full"
              option-filter-prop="label"
              placeholder="选择合同"
              show-search
            />
          </div>
          <div>
            <div class="mb-1 text-xs text-muted-foreground">
              <span class="text-red-500">*</span> 签证日期
            </div>
            <DatePicker
              :value="occurDate"
              class="w-full"
              placeholder="选择签证日期"
              value-format="YYYY-MM-DD"
              @update:value="onOccurDateChange"
            />
          </div>
          <div>
            <div class="mb-1 text-xs text-muted-foreground">
              签证摘要标题（选填）
            </div>
            <Input v-model:value="title" placeholder="留空自动截取工作内容" />
          </div>
        </div>

        <div class="rounded-lg border border-border bg-card p-3">
          <div class="mb-1 text-xs font-medium text-foreground">
            <span class="text-red-500">*</span> 每日工作内容记录
          </div>
          <Input.TextArea
            v-model:value="workContent"
            :rows="3"
            placeholder="填写当日现场签证施工内容、部位、甲方指令情况等..."
          />
          <div class="mt-3 mb-1 text-xs font-medium text-foreground">
            现场签证照片（支持多图上传，最多 9 张）
          </div>
          <ImageUpload
            v-model:value="imageUrls"
            :max-number="9"
            :multiple="true"
            list-type="picture-card"
          />
        </div>

        <div class="rounded-lg border border-border bg-card p-3">
          <div class="mb-2 flex items-center justify-between">
            <div class="text-sm font-semibold text-foreground">
              主表人工与计价（主表优先；均选填，留空或 0 元可于月度审定定价）
            </div>
            <Button
              v-if="workHours && hourlyRate !== undefined"
              size="small"
              type="link"
              @click="handleCalcHeaderAmount"
            >
              按工时×单价试算金额
            </Button>
          </div>
          <div class="grid grid-cols-2 gap-3 md:grid-cols-4">
            <div>
              <div class="mb-1 text-xs text-muted-foreground">工人数（人）</div>
              <InputNumber
                v-model:value="workerCount"
                :min="0"
                :precision="0"
                class="w-full"
                placeholder="选填"
              />
            </div>
            <div>
              <div class="mb-1 text-xs text-muted-foreground">
                总工时（小时）
              </div>
              <InputNumber
                v-model:value="workHours"
                :min="0"
                :precision="2"
                class="w-full"
                placeholder="选填"
              />
            </div>
            <div>
              <div class="mb-1 text-xs text-muted-foreground">
                工时单价（元/h）
              </div>
              <InputNumber
                v-model:value="hourlyRate"
                :min="0"
                :precision="2"
                class="w-full"
                placeholder="选填"
              />
            </div>
            <div>
              <div class="mb-1 text-xs text-muted-foreground">
                主表签证金额（元）
              </div>
              <InputNumber
                v-model:value="totalAmount"
                :precision="2"
                class="w-full"
                placeholder="留空=0（待月度审定）"
              />
            </div>
          </div>
          <div class="mt-3 grid grid-cols-1 gap-3 md:grid-cols-2">
            <div>
              <div class="mb-1 text-xs text-muted-foreground">
                签证依据 / 原因
              </div>
              <Input
                v-model:value="reason"
                placeholder="例如：甲方现场口头/书面指令"
              />
            </div>
            <div>
              <div class="mb-1 text-xs text-muted-foreground">备注</div>
              <Input v-model:value="remark" placeholder="选填备注" />
            </div>
          </div>
        </div>
      </template>

      <Collapse
        v-if="!readonly || workerRows.length > 0"
        v-model:active-key="activeWorkerCollapse"
      >
        <CollapsePanel
          key="workers"
          :header="`可选工人档案明细（仅辅助记录，主表计量优先 · 当前 ${workerRows.length} 人）`"
        >
          <div
            v-if="!readonly"
            class="mb-2 flex flex-wrap items-center justify-between gap-2"
          >
            <div class="text-xs text-muted-foreground">
              可关联工人档案记录出勤明细；主表金额/人数/工时优先作为月度计量依据。
            </div>
            <div class="flex items-center gap-2">
              <Button size="small" @click="handleApplyWorkersToHeader">
                将工人汇总填入主表
              </Button>
              <Button size="small" type="primary" @click="handleAddWorkerRow">
                + 添加工人
              </Button>
            </div>
          </div>
          <Table
            :columns="workerColumns"
            :data-source="workerRows"
            :pagination="false"
            bordered
            row-key="_rowKey"
            size="small"
          >
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'worker'">
                <span v-if="readonly">
                  {{ record.workerId ? `#${record.workerId}` : '手动填写' }}
                </span>
                <Select
                  v-else
                  :options="workerArchiveOptions"
                  :value="record.workerId"
                  allow-clear
                  class="w-full"
                  option-filter-prop="label"
                  placeholder="可选工人档案"
                  show-search
                  size="small"
                  @change="
                    handleWorkerArchiveSelect(asWorkerRow(record), $event)
                  "
                />
              </template>
              <template v-else-if="column.key === 'workerName'">
                <span v-if="readonly">{{ record.workerName || '-' }}</span>
                <Input
                  v-else
                  v-model:value="record.workerName"
                  placeholder="工人姓名"
                  size="small"
                />
              </template>
              <template v-else-if="column.key === 'workTypeName'">
                <span v-if="readonly">{{ record.workTypeName || '-' }}</span>
                <Input
                  v-else
                  v-model:value="record.workTypeName"
                  placeholder="工种"
                  size="small"
                />
              </template>
              <template v-else-if="column.key === 'workHours'">
                <span v-if="readonly">{{ record.workHours ?? '-' }}</span>
                <InputNumber
                  v-else
                  v-model:value="record.workHours"
                  :min="0"
                  :precision="2"
                  class="w-full"
                  placeholder="工时"
                  size="small"
                />
              </template>
              <template v-else-if="column.key === 'hourlyRate'">
                <span v-if="readonly">{{ record.hourlyRate ?? '-' }}</span>
                <InputNumber
                  v-else
                  v-model:value="record.hourlyRate"
                  :min="0"
                  :precision="2"
                  class="w-full"
                  placeholder="单价"
                  size="small"
                />
              </template>
              <template v-else-if="column.key === 'amount'">
                {{
                  formatMoney(
                    Number(record.workHours ?? 0) *
                      Number(record.hourlyRate ?? 0),
                  )
                }}
              </template>
              <template v-else-if="column.key === 'remark'">
                <span v-if="readonly">{{ record.remark || '-' }}</span>
                <Input
                  v-else
                  v-model:value="record.remark"
                  placeholder="备注"
                  size="small"
                />
              </template>
              <template v-else-if="column.key === 'actions'">
                <span v-if="readonly">-</span>
                <Button
                  v-else
                  danger
                  size="small"
                  type="link"
                  @click="handleDeleteWorkerRow(asWorkerRow(record))"
                >
                  删除
                </Button>
              </template>
            </template>
          </Table>
        </CollapsePanel>
      </Collapse>

      <div
        v-if="hasLegacyItems && detailDoc?.items"
        class="rounded-lg border border-border bg-card p-3"
      >
        <Alert
          class="mb-2"
          message="历史多明细签证单兼容展示（只读）"
          show-icon
          type="info"
        />
        <Table
          :columns="legacyItemColumns"
          :data-source="detailDoc.items"
          :pagination="false"
          bordered
          row-key="id"
          size="small"
        />
      </div>
    </div>

    <template v-if="!readonly" #footer>
      <div class="flex items-center justify-end gap-2">
        <Button @click="drawerApi.close()">取消</Button>
        <Button :loading="submitting" @click="handleSubmit(false)">
          保存草稿
        </Button>
        <Button
          :loading="submitting"
          type="primary"
          @click="handleSubmit(true)"
        >
          保存并确认
        </Button>
      </div>
    </template>
  </Drawer>
</template>
