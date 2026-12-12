<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpConstructionLogApi } from '#/api/erp/construction/construction-log';

import { computed, reactive, ref } from 'vue';

import { useVbenDrawer } from '@vben/common-ui';

import {
  Button,
  Checkbox,
  DatePicker,
  Input,
  InputNumber,
  message,
  Select,
  Spin,
  Table,
  Tag,
} from 'ant-design-vue';
import dayjs from 'dayjs';

import {
  createConstructionLog,
  getConstructionLog,
  getConstructionLogDefaults,
  pullConstructionLogMaterials,
  updateConstructionLog,
} from '#/api/erp/construction/construction-log';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import { resolveDefaultProjectId } from '#/views/erp/construction/shared/use-default-project';

import {
  getErrorMessage,
  QUALITY_CERT_OPTIONS,
  WEATHER_OPTIONS,
} from '../data';

interface EditableMaterialRow extends ErpConstructionLogApi.ConstructionLogMaterial {
  _rowKey: string;
}

interface SelectOption {
  label: string;
  value: number;
}

const emit = defineEmits<{
  preview: [id: number];
  success: [];
}>();

const mode = ref<'create' | 'edit'>('create');
const loading = ref(false);
const pulling = ref(false);
const submitting = ref(false);
const submittingPreview = ref(false);

const projectOptions = ref<SelectOption[]>([]);
const materials = ref<EditableMaterialRow[]>([]);

let rowKeySeed = 0;
function nextRowKey() {
  rowKeySeed += 1;
  return `cl-mat-${rowKeySeed}`;
}

const formState = reactive<{
  constructionUnit: string;
  coordinationIssues: string;
  dailyArrivalText: string;
  engineeringName: string;
  id?: number;
  logDate: string;
  logNo: string;
  machineryDesc: string;
  managerCount?: number;
  overallProgress: string;
  projectId?: number;
  remark: string;
  tempMax: string;
  tempMin: string;
  todayWorkSummary: string;
  tomorrowWorkPlan: string;
  weatherTypes: string[];
  workerCount?: number;
}>({
  id: undefined,
  projectId: undefined,
  logDate: dayjs().format('YYYY-MM-DD'),
  logNo: 'HFL-WX-2026-001',
  engineeringName: '',
  constructionUnit: '湖北万兴建安有限公司',
  workerCount: undefined,
  managerCount: undefined,
  machineryDesc: '',
  weatherTypes: [],
  tempMin: '',
  tempMax: '',
  dailyArrivalText: '/',
  overallProgress: '',
  todayWorkSummary: '',
  tomorrowWorkPlan: '',
  coordinationIssues: '',
  remark: '',
});

const drawerTitle = computed(() =>
  mode.value === 'create' ? '新增施工日志' : `编辑施工日志 · ${formState.logNo || ''}`,
);

const materialColumns: TableColumnsType<EditableMaterialRow> = [
  { title: '序号', key: 'sortOrder', width: 64, align: 'center' },
  { title: '名称', key: 'materialName', width: 170 },
  { title: '位号', key: 'positionNo', width: 110 },
  { title: '单位', key: 'unit', width: 76 },
  { title: '数量', key: 'quantity', width: 95 },
  { title: '质量证明文件', key: 'qualityCertStatus', width: 115 },
  { title: '进场日期', key: 'arrivalDateText', width: 150 },
  { title: '当日到货', key: 'isDailyArrival', width: 80, align: 'center' },
  { title: '删除线', key: 'strikethrough', width: 72, align: 'center' },
  { title: '操作', key: 'action', width: 64, align: 'center', fixed: 'right' },
];

function resetForm() {
  formState.id = undefined;
  formState.projectId = undefined;
  formState.logDate = dayjs().format('YYYY-MM-DD');
  formState.logNo = 'HFL-WX-2026-001';
  formState.engineeringName = '';
  formState.constructionUnit = '湖北万兴建安有限公司';
  formState.workerCount = undefined;
  formState.managerCount = undefined;
  formState.machineryDesc = '';
  formState.weatherTypes = [];
  formState.tempMin = '';
  formState.tempMax = '';
  formState.dailyArrivalText = '/';
  formState.overallProgress = '';
  formState.todayWorkSummary = '';
  formState.tomorrowWorkPlan = '';
  formState.coordinationIssues = '';
  formState.remark = '';
  materials.value = [];
}

function setMaterialRows(rows?: ErpConstructionLogApi.ConstructionLogMaterial[]) {
  materials.value = (rows || []).map((item, idx) => ({
    ...item,
    sortOrder: item.sortOrder ?? idx + 1,
    strikethrough: Boolean(item.strikethrough),
    isDailyArrival: Boolean(item.isDailyArrival),
    _rowKey: nextRowKey(),
  }));
}

async function applyDefaults(projectId: number, logDate: string) {
  pulling.value = true;
  try {
    const defaults = await getConstructionLogDefaults(projectId, logDate);
    formState.logNo = defaults.logNo || 'HFL-WX-2026-001';
    formState.engineeringName = defaults.engineeringName || '';
    formState.constructionUnit =
      defaults.constructionUnit || '湖北万兴建安有限公司';
    formState.dailyArrivalText = defaults.dailyArrivalText || '/';
    setMaterialRows(defaults.materials);
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '拉取项目默认日志信息失败'));
  } finally {
    pulling.value = false;
  }
}

async function handlePullMaterials(showToast = true) {
  if (!formState.projectId) {
    message.warning('请先选择项目');
    return;
  }
  pulling.value = true;
  try {
    const res = await pullConstructionLogMaterials(
      formState.projectId,
      formState.logDate,
    );
    formState.dailyArrivalText = res.dailyArrivalText || '/';
    setMaterialRows(res.materials);
    if (showToast) {
      message.success(
        `已从甲供入库拉取 ${res.materials?.length || 0} 项汇总材料`,
      );
    }
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '拉取甲供入库材料失败'));
  } finally {
    pulling.value = false;
  }
}

async function handleProjectChange(val: unknown) {
  const nextId = typeof val === 'number' ? val : undefined;
  formState.projectId = nextId;
  if (nextId && mode.value === 'create') {
    await applyDefaults(nextId, formState.logDate);
  }
}

async function handleDateChange(val: string) {
  formState.logDate = val;
  if (formState.projectId && mode.value === 'create') {
    await handlePullMaterials(false);
  }
}

function handleAddMaterialRow() {
  materials.value.push({
    _rowKey: nextRowKey(),
    sortOrder: materials.value.length + 1,
    materialName: '',
    positionNo: '',
    unit: '',
    quantity: undefined,
    qualityCertStatus: '',
    arrivalDateText: formState.logDate
      ? dayjs(formState.logDate).format('YYYY.M.D')
      : '',
    isDailyArrival: true,
    strikethrough: false,
    remark: '',
  });
}

function handleRemoveMaterialRow(rowKey: string) {
  materials.value = materials.value.filter((item) => item._rowKey !== rowKey);
}

const [Drawer, drawerApi] = useVbenDrawer({
  appendToMain: true,
  class: 'w-[840px]! max-w-[92vw]!',
  closeOnClickModal: false,
  contentClass: 'flex flex-col overflow-hidden p-4',
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      resetForm();
      return;
    }
    resetForm();
    const data = drawerApi.getData() as {
      mode?: 'create' | 'edit';
      record?: ErpConstructionLogApi.ConstructionLog;
    };
    mode.value = data?.mode === 'edit' ? 'edit' : 'create';
    loading.value = true;
    try {
      const projects = await getProjectSimpleList().catch(() => []);
      projectOptions.value = projects.flatMap((item) =>
        item.id === undefined ? [] : [{ label: item.name, value: item.id }],
      );

      if (mode.value === 'edit' && data?.record?.id) {
        const detail = await getConstructionLog(data.record.id);
        formState.id = detail.id;
        formState.projectId = detail.projectId;
        formState.logDate = detail.logDate || dayjs().format('YYYY-MM-DD');
        formState.logNo = detail.logNo || 'HFL-WX-2026-001';
        formState.engineeringName = detail.engineeringName || '';
        formState.constructionUnit =
          detail.constructionUnit || '湖北万兴建安有限公司';
        formState.workerCount = detail.workerCount;
        formState.managerCount = detail.managerCount;
        formState.machineryDesc = detail.machineryDesc || '';
        formState.weatherTypes = [...(detail.weatherTypes || [])];
        formState.tempMin = detail.tempMin || '';
        formState.tempMax = detail.tempMax || '';
        formState.dailyArrivalText = detail.dailyArrivalText || '/';
        formState.overallProgress = detail.overallProgress || '';
        formState.todayWorkSummary = detail.todayWorkSummary || '';
        formState.tomorrowWorkPlan = detail.tomorrowWorkPlan || '';
        formState.coordinationIssues = detail.coordinationIssues || '';
        formState.remark = detail.remark || '';
        setMaterialRows(detail.materials);
      } else {
        const defaultProjectId =
          resolveDefaultProjectId(projects) ?? projectOptions.value[0]?.value;
        formState.projectId = defaultProjectId;
        if (defaultProjectId) {
          await applyDefaults(defaultProjectId, formState.logDate);
        }
      }
    } catch (error: unknown) {
      message.error(getErrorMessage(error, '初始化施工日志表单失败'));
    } finally {
      loading.value = false;
    }
  },
});

async function handleSubmit(openPreviewAfterSave: boolean) {
  if (!formState.projectId) {
    message.warning('请选择所属项目');
    return;
  }
  if (!formState.logDate) {
    message.warning('请选择施工日志日期');
    return;
  }
  const payload: ErpConstructionLogApi.ConstructionLogSaveReq = {
    id: mode.value === 'edit' ? formState.id : undefined,
    projectId: formState.projectId,
    logNo: formState.logNo.trim() || undefined,
    logDate: formState.logDate,
    engineeringName: formState.engineeringName.trim(),
    constructionUnit: formState.constructionUnit.trim(),
    workerCount: formState.workerCount,
    managerCount: formState.managerCount,
    machineryDesc: formState.machineryDesc,
    weatherTypes: [...formState.weatherTypes],
    tempMin: formState.tempMin.trim(),
    tempMax: formState.tempMax.trim(),
    dailyArrivalText: formState.dailyArrivalText.trim() || '/',
    overallProgress: formState.overallProgress,
    todayWorkSummary: formState.todayWorkSummary,
    tomorrowWorkPlan: formState.tomorrowWorkPlan,
    coordinationIssues: formState.coordinationIssues,
    remark: formState.remark.trim(),
    materials: materials.value.map((item, idx) => ({
      sortOrder: item.sortOrder ?? idx + 1,
      sourceStockInId: item.sourceStockInId,
      sourceStockInItemId: item.sourceStockInItemId,
      materialName: item.materialName?.trim() || '',
      positionNo: item.positionNo?.trim() || '',
      unit: item.unit?.trim() || '',
      quantity: item.quantity,
      qualityCertStatus: item.qualityCertStatus?.trim() || '',
      arrivalDateText: item.arrivalDateText?.trim() || '',
      isDailyArrival: Boolean(item.isDailyArrival),
      strikethrough: Boolean(item.strikethrough),
      remark: item.remark?.trim() || '',
    })),
  };

  if (openPreviewAfterSave) {
    submittingPreview.value = true;
  } else {
    submitting.value = true;
  }
  try {
    let targetId = formState.id;
    if (mode.value === 'edit' && targetId) {
      await updateConstructionLog(payload);
      message.success('施工日志更新成功');
    } else {
      targetId = await createConstructionLog(payload);
      message.success('施工日志保存成功');
    }
    drawerApi.close();
    emit('success');
    if (openPreviewAfterSave && targetId) {
      emit('preview', targetId);
    }
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '保存施工日志失败'));
  } finally {
    submitting.value = false;
    submittingPreview.value = false;
  }
}
</script>

<template>
  <Drawer :title="drawerTitle">
    <Spin :spinning="loading" wrapper-class-name="h-full">
      <div class="flex h-full min-h-0 flex-col gap-3 overflow-y-auto pr-1">
        <!-- 基础信息 -->
        <div class="grid grid-cols-12 gap-3 rounded-md border border-border bg-card p-3">
          <div class="col-span-4 flex flex-col gap-1">
            <label class="text-xs font-medium">
              所属项目 <span class="text-red-500">*</span>
            </label>
            <Select
              :value="formState.projectId"
              :options="projectOptions"
              show-search
              option-filter-prop="label"
              placeholder="请选择项目"
              @change="handleProjectChange"
            />
          </div>

          <div class="col-span-4 flex flex-col gap-1">
            <label class="text-xs font-medium">
              日期 <span class="text-red-500">*</span>
            </label>
            <DatePicker
              :value="formState.logDate"
              value-format="YYYY-MM-DD"
              class="w-full"
              :allow-clear="false"
              @update:value="(v) => v && handleDateChange(String(v))"
            />
          </div>

          <div class="col-span-4 flex flex-col gap-1">
            <label class="text-xs font-medium">编号 / 版号</label>
            <Input
              v-model:value="formState.logNo"
              placeholder="默认 HFL-WX-2026-001"
            />
          </div>

          <div class="col-span-6 flex flex-col gap-1">
            <label class="text-xs font-medium">工程名称</label>
            <Input
              v-model:value="formState.engineeringName"
              placeholder="请输入工程名称"
            />
          </div>

          <div class="col-span-6 flex flex-col gap-1">
            <label class="text-xs font-medium">施工单位</label>
            <Input
              v-model:value="formState.constructionUnit"
              placeholder="请输入施工单位"
            />
          </div>

          <div class="col-span-3 flex flex-col gap-1">
            <label class="text-xs font-medium">施工人员（人）</label>
            <InputNumber
              v-model:value="formState.workerCount"
              :min="0"
              :precision="0"
              class="w-full"
              placeholder="人数"
            />
          </div>

          <div class="col-span-3 flex flex-col gap-1">
            <label class="text-xs font-medium">管理人员（人）</label>
            <InputNumber
              v-model:value="formState.managerCount"
              :min="0"
              :precision="0"
              class="w-full"
              placeholder="人数"
            />
          </div>

          <div class="col-span-6 flex flex-col gap-1">
            <label class="text-xs font-medium">施工机械</label>
            <Input
              v-model:value="formState.machineryDesc"
              placeholder="如：电焊机 2 台、角磨机 3 台"
            />
          </div>

          <div class="col-span-7 flex flex-col gap-1">
            <label class="text-xs font-medium">天气（支持多选）</label>
            <Checkbox.Group
              v-model:value="formState.weatherTypes"
              :options="[...WEATHER_OPTIONS]"
              class="pt-1"
            />
          </div>

          <div class="col-span-5 flex flex-col gap-1">
            <label class="text-xs font-medium">气温区间（℃）</label>
            <div class="flex items-center gap-1.5">
              <Input
                v-model:value="formState.tempMin"
                placeholder="最低"
                class="w-24 text-center"
              />
              <span class="text-xs text-muted-foreground">℃ 至</span>
              <Input
                v-model:value="formState.tempMax"
                placeholder="最高"
                class="w-24 text-center"
              />
              <span class="text-xs text-muted-foreground">℃</span>
            </div>
          </div>
        </div>

        <!-- 施工内容与协调事项 -->
        <div class="grid grid-cols-12 gap-3 rounded-md border border-border bg-card p-3">
          <div class="col-span-12 flex flex-col gap-1">
            <div class="flex items-center justify-between">
              <label class="text-xs font-medium">当日到货材料设备（第 1 页摘要快照）</label>
              <Button
                size="small"
                type="link"
                :loading="pulling"
                class="px-0!"
                @click="handlePullMaterials(true)"
              >
                重新拉取甲供入库
              </Button>
            </div>
            <Input.TextArea
              v-model:value="formState.dailyArrivalText"
              :rows="2"
              placeholder="无当日到货时显示 /"
            />
          </div>

          <div class="col-span-12 flex flex-col gap-1">
            <label class="text-xs font-medium">总体进度</label>
            <Input.TextArea
              v-model:value="formState.overallProgress"
              :rows="2"
              placeholder="请输入项目总体进度说明"
            />
          </div>

          <div class="col-span-12 flex flex-col gap-1">
            <label class="text-xs font-medium">今日工作完成情况</label>
            <Input.TextArea
              v-model:value="formState.todayWorkSummary"
              :rows="4"
              placeholder="请输入今日工作完成情况"
            />
          </div>

          <div class="col-span-12 flex flex-col gap-1">
            <label class="text-xs font-medium">明日工作计划</label>
            <Input.TextArea
              v-model:value="formState.tomorrowWorkPlan"
              :rows="3"
              placeholder="请输入明日工作计划"
            />
          </div>

          <div class="col-span-12 flex flex-col gap-1">
            <label class="text-xs font-medium text-red-600">
              现场需协调解决事项及紧前工作
            </label>
            <Input.TextArea
              v-model:value="formState.coordinationIssues"
              :rows="3"
              placeholder="请输入需甲方或现场协调解决的事项"
            />
          </div>
        </div>

        <!-- 第 2 页：材料构配件设备到货情况汇总表快照 -->
        <div class="flex flex-col gap-2 rounded-md border border-border bg-card p-3">
          <div class="flex items-center justify-between">
            <div class="flex items-center gap-2">
              <span class="text-xs font-medium">
                材料构配件设备到货情况汇总表（第 2 页快照，共
                {{ materials.length }} 项）
              </span>
              <Tag color="blue" class="mr-0! text-[11px]!">
                保存后固化快照，不随后续入库变化
              </Tag>
            </div>
            <div class="flex items-center gap-2">
              <Button size="small" :loading="pulling" @click="handlePullMaterials(true)">
                同步甲供入库
              </Button>
              <Button size="small" type="dashed" @click="handleAddMaterialRow">
                手动加一行
              </Button>
            </div>
          </div>

          <Table
            size="small"
            bordered
            :columns="materialColumns"
            :data-source="materials"
            row-key="_rowKey"
            :pagination="false"
            :scroll="{ x: 960 }"
          >
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'sortOrder'">
                <InputNumber
                  v-model:value="record.sortOrder"
                  :min="1"
                  :precision="0"
                  size="small"
                  class="w-12"
                />
              </template>
              <template v-else-if="column.key === 'materialName'">
                <Input
                  v-model:value="record.materialName"
                  size="small"
                  :class="record.strikethrough ? 'text-red-600 line-through' : ''"
                />
              </template>
              <template v-else-if="column.key === 'positionNo'">
                <Input v-model:value="record.positionNo" size="small" />
              </template>
              <template v-else-if="column.key === 'unit'">
                <Input v-model:value="record.unit" size="small" />
              </template>
              <template v-else-if="column.key === 'quantity'">
                <InputNumber
                  v-model:value="record.quantity"
                  :min="0"
                  size="small"
                  class="w-full"
                />
              </template>
              <template v-else-if="column.key === 'qualityCertStatus'">
                <Select
                  v-model:value="record.qualityCertStatus"
                  :options="QUALITY_CERT_OPTIONS"
                  size="small"
                  allow-clear
                  class="w-full"
                />
              </template>
              <template v-else-if="column.key === 'arrivalDateText'">
                <Input v-model:value="record.arrivalDateText" size="small" />
              </template>
              <template v-else-if="column.key === 'isDailyArrival'">
                <Tag
                  v-if="record.isDailyArrival"
                  color="success"
                  class="mr-0!"
                >
                  当日
                </Tag>
                <span v-else class="text-xs text-muted-foreground">累计</span>
              </template>
              <template v-else-if="column.key === 'strikethrough'">
                <Checkbox v-model:checked="record.strikethrough" />
              </template>
              <template v-else-if="column.key === 'action'">
                <Button
                  size="small"
                  type="link"
                  danger
                  @click="handleRemoveMaterialRow(record._rowKey)"
                >
                  删
                </Button>
              </template>
            </template>
          </Table>
        </div>
      </div>
    </Spin>

    <template #footer>
      <div class="flex justify-end gap-2">
        <Button :disabled="submitting || submittingPreview" @click="drawerApi.close()">
          取消
        </Button>
        <Button
          :loading="submitting"
          :disabled="submittingPreview"
          @click="handleSubmit(false)"
        >
          保存
        </Button>
        <Button
          type="primary"
          :loading="submittingPreview"
          :disabled="submitting"
          @click="handleSubmit(true)"
        >
          保存并导出预览
        </Button>
      </div>
    </template>
  </Drawer>
</template>
