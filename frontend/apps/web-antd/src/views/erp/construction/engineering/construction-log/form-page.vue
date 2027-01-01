<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpConstructionLogApi } from '#/api/erp/construction/construction-log';

import {
  computed,
  onBeforeUnmount,
  reactive,
  ref,
  watch,
} from 'vue';
import { useRoute, useRouter } from 'vue-router';

import { useAccess } from '@vben/access';
import { Page } from '@vben/common-ui';
import { useTabs } from '@vben/hooks';
import { downloadFileFromBlob } from '@vben/utils';

import {
  Alert,
  Button,
  Checkbox,
  DatePicker,
  Input,
  InputNumber,
  message,
  Modal,
  Segmented,
  Select,
  Spin,
  Table,
  Tag,
} from 'ant-design-vue';
import dayjs from 'dayjs';

import {
  createConstructionLog,
  exportConstructionLogPdf,
  getConstructionLog,
  getConstructionLogDefaults,
  previewConstructionLogPdf,
  updateConstructionLog,
} from '#/api/erp/construction/construction-log';
import { getProjectSimpleList } from '#/api/erp/construction/project';
import {
  getCreateFormProjectId,
  resolveDefaultProjectId,
} from '#/views/erp/construction/shared/use-default-project';

import {
  buildDailyArrivalSummary,
  getErrorMessage,
  getMaterialSourceTag,
  getOptionalColumnValue,
  OPTIONAL_MATERIAL_COLUMN_MAP,
  OPTIONAL_MATERIAL_COLUMN_OPTIONS,
  resolveEnabledOptionalColumns,
  setOptionalColumnValue,
  toDateString,
  WEATHER_OPTIONS,
} from './data';
import InboundMaterialPicker from './modules/inbound-material-picker.vue';
import PaperPreview from './modules/paper-preview.vue';

interface EditableMaterialRow
  extends ErpConstructionLogApi.ConstructionLogMaterial {
  _rowKey: string;
}

interface SelectOption {
  label: string;
  value: number;
}

defineOptions({ name: 'ErpConstructionLogForm' });

const SPLIT_STORAGE_KEY = 'erp:construction-log:editor-split';
const MIN_LEFT_PERCENT = 38;
const MAX_LEFT_PERCENT = 70;
const DEFAULT_LEFT_PERCENT = 54;

const route = useRoute();
const router = useRouter();
const tabs = useTabs();
const { hasAccessByCodes } = useAccess();

const canExport = computed(() =>
  hasAccessByCodes([
    'erp:construction-log:export',
    'erp:construction-log:query',
  ]),
);

const mode = ref<'create' | 'edit'>('create');
const recordId = ref<number | undefined>(undefined);
const loadingPage = ref(false);
const loadingDefaults = ref(false);
const submitting = ref(false);
const exportingPdf = ref(false);

const showPreview = ref(true);
const previewMode = ref<'paper' | 'pdf'>('paper');
const pdfLoading = ref(false);
const pdfFailed = ref(false);
const pdfObjectUrl = ref('');
const pdfDirty = ref(false);
const pickerOpen = ref(false);

const projectOptions = ref<SelectOption[]>([]);
const projectNameMap = ref<Record<number, string>>({});
const materials = ref<EditableMaterialRow[]>([]);

const splitContainerRef = ref<HTMLElement>();
const leftWidthPercent = ref<number>(readStoredSplitPercent());
const inheritedFromDate = ref<string | undefined>(undefined);

let rowKeySeed = 0;
let initSeq = 0;
let defaultsSeq = 0;
let pdfRequestSeq = 0;
let suppressPdfDirtyWatch = false;

function nextRowKey() {
  rowKeySeed += 1;
  return `cl-mat-${rowKeySeed}`;
}

function readStoredSplitPercent(): number {
  try {
    const raw = Number(localStorage.getItem(SPLIT_STORAGE_KEY));
    if (
      Number.isFinite(raw) &&
      raw >= MIN_LEFT_PERCENT &&
      raw <= MAX_LEFT_PERCENT
    ) {
      return raw;
    }
  } catch {
    // 忽略本地存储异常
  }
  return DEFAULT_LEFT_PERCENT;
}

function persistSplitPercent(val: number) {
  try {
    localStorage.setItem(SPLIT_STORAGE_KEY, String(Math.round(val)));
  } catch {
    // 忽略本地存储异常
  }
}

const formState = reactive<{
  constructionUnit: string;
  coordinationIssues: string;
  dailyArrivalText: string;
  engineeringName: string;
  logDate: string;
  logNo: string;
  machineryDesc: string;
  managerCount?: number;
  materialOptionalColumns: string[];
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
  materialOptionalColumns: [],
});

const pageTitle = computed(() => {
  if (mode.value === 'create') {
    return '新增施工日志';
  }
  const dateText = formState.logDate || '';
  const projectText =
    formState.projectId && projectNameMap.value[formState.projectId]
      ? ` · ${projectNameMap.value[formState.projectId]}`
      : '';
  return `编辑施工日志${dateText ? ` · ${dateText}` : ''}${projectText}`;
});

const existingInboundKeys = computed(() => {
  const keys = new Set<string>();
  for (const item of materials.value) {
    if (item.sourceStockInItemId !== undefined && item.sourceStockInItemId !== null) {
      const billType = item.sourceBillType || 'OWNER_SUPPLIED_IN';
      keys.add(`${billType}:${item.sourceStockInItemId}`);
    }
  }
  return keys;
});

const livePreviewData = computed<Partial<ErpConstructionLogApi.ConstructionLog>>(
  () => ({
    id: recordId.value,
    projectId: formState.projectId,
    projectName: formState.projectId
      ? projectNameMap.value[formState.projectId]
      : undefined,
    logNo: formState.logNo.trim() || 'HFL-WX-2026-001',
    logDate: formState.logDate,
    engineeringName: formState.engineeringName,
    constructionUnit: formState.constructionUnit,
    workerCount: formState.workerCount,
    managerCount: formState.managerCount,
    machineryDesc: formState.machineryDesc,
    weatherTypes: [...formState.weatherTypes],
    tempMin: formState.tempMin,
    tempMax: formState.tempMax,
    dailyArrivalText: formState.dailyArrivalText.trim() || '/',
    overallProgress: formState.overallProgress,
    todayWorkSummary: formState.todayWorkSummary,
    tomorrowWorkPlan: formState.tomorrowWorkPlan,
    coordinationIssues: formState.coordinationIssues,
    remark: formState.remark,
    materialOptionalColumns: [...formState.materialOptionalColumns],
    materials: materials.value.map((item, idx) => ({
      ...item,
      sortOrder: idx + 1,
    })),
  }),
);

const previewModeOptions = [
  { label: '实时排版预览', value: 'paper' },
  { label: '真实 PDF 渲染', value: 'pdf' },
];

const enabledOptionalCols = computed(() =>
  resolveEnabledOptionalColumns(formState.materialOptionalColumns),
);

const REQUIRED_MATERIAL_COL_KEYS = new Set([
  'arrivalDateText',
  'materialName',
  'quantity',
  'unit',
]);

const materialColumns = computed<TableColumnsType<EditableMaterialRow>>(() => {
  const cols: TableColumnsType<EditableMaterialRow> = [
    { title: '序号', key: 'sortOrder', width: 54, align: 'center' },
    { title: '来源', key: 'sourceBillType', width: 64, align: 'center' },
    { title: '名称', key: 'materialName', width: 170 },
  ];

  for (const opt of enabledOptionalCols.value) {
    if (opt.placement === 'afterName') {
      cols.push({
        title: opt.label,
        key: `opt:${opt.key}`,
        width: opt.editorWidth,
      });
    }
  }

  cols.push(
    { title: '单位', key: 'unit', width: 76 },
    { title: '数量', key: 'quantity', width: 92 },
  );

  for (const opt of enabledOptionalCols.value) {
    if (opt.placement === 'afterQuantity') {
      cols.push({
        title: opt.label,
        key: `opt:${opt.key}`,
        width: opt.editorWidth,
      });
    }
  }

  cols.push({ title: '进场日期', key: 'arrivalDateText', width: 140 });

  for (const opt of enabledOptionalCols.value) {
    if (opt.placement === 'afterDate') {
      cols.push({
        title: opt.label,
        key: `opt:${opt.key}`,
        width: opt.editorWidth,
      });
    }
  }

  cols.push(
    { title: '当日到货', key: 'isDailyArrival', width: 76, align: 'center' },
    { title: '删除线', key: 'strikethrough', width: 70, align: 'center' },
    { title: '操作', key: 'action', width: 58, align: 'center', fixed: 'right' },
  );
  return cols;
});

const materialTableScrollX = computed(() =>
  materialColumns.value.reduce((sum, col) => sum + Number(col.width || 100), 0),
);

function resolveOptionalColumnByKey(columnKey: unknown) {
  const rawKey = String(columnKey || '');
  if (!rawKey.startsWith('opt:')) {
    return undefined;
  }
  return OPTIONAL_MATERIAL_COLUMN_MAP.get(rawKey.slice(4));
}

function revokePdfUrl() {
  if (pdfObjectUrl.value) {
    URL.revokeObjectURL(pdfObjectUrl.value);
    pdfObjectUrl.value = '';
  }
}

function resetState() {
  mode.value = 'create';
  recordId.value = undefined;
  inheritedFromDate.value = undefined;
  submitting.value = false;
  exportingPdf.value = false;
  pdfFailed.value = false;
  pdfDirty.value = false;
  revokePdfUrl();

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
  formState.materialOptionalColumns = [];
  materials.value = [];
}

function setMaterialRows(
  rows?: ErpConstructionLogApi.ConstructionLogMaterial[],
) {
  materials.value = (rows || []).map((item, idx) => ({
    ...item,
    sortOrder: idx + 1,
    sourceBillType:
      item.sourceBillType ||
      (item.sourceStockInId || item.sourceStockInItemId
        ? 'OWNER_SUPPLIED_IN'
        : 'MANUAL'),
    strikethrough: Boolean(item.strikethrough),
    isDailyArrival: Boolean(item.isDailyArrival),
    extraFields: item.extraFields ? { ...item.extraFields } : {},
    _rowKey: nextRowKey(),
  }));
}

async function applyDefaults(projectId: number, logDate: string) {
  const seq = ++defaultsSeq;
  loadingDefaults.value = true;
  try {
    const defaults = await getConstructionLogDefaults(projectId, logDate);
    if (seq !== defaultsSeq) {
      return;
    }
    inheritedFromDate.value = toDateString(defaults.latestLogDate);
    formState.logNo = defaults.logNo || 'HFL-WX-2026-001';
    formState.engineeringName = defaults.engineeringName || '';
    formState.constructionUnit =
      defaults.constructionUnit || '湖北万兴建安有限公司';
    formState.workerCount = defaults.workerCount ?? undefined;
    formState.managerCount = defaults.managerCount ?? undefined;
    formState.machineryDesc = defaults.machineryDesc || '';
    formState.weatherTypes = Array.isArray(defaults.weatherTypes)
      ? [...defaults.weatherTypes]
      : [];
    formState.tempMin = defaults.tempMin || '';
    formState.tempMax = defaults.tempMax || '';
    formState.dailyArrivalText = defaults.dailyArrivalText || '/';
    formState.overallProgress = defaults.overallProgress || '';
    formState.todayWorkSummary = defaults.todayWorkSummary || '';
    formState.tomorrowWorkPlan = defaults.tomorrowWorkPlan || '';
    formState.coordinationIssues = defaults.coordinationIssues || '';
    formState.remark = defaults.remark || '';
    formState.materialOptionalColumns = Array.isArray(
      defaults.materialOptionalColumns,
    )
      ? [...defaults.materialOptionalColumns]
      : [];
    setMaterialRows(defaults.materials);
  } catch (error: unknown) {
    if (seq === defaultsSeq) {
      message.error(getErrorMessage(error, '拉取项目默认日志信息失败'));
    }
  } finally {
    if (seq === defaultsSeq) {
      loadingDefaults.value = false;
    }
  }
}

async function closeToList() {
  await tabs.closeCurrentTab();
  await router.push('/erp/engineering/construction-log');
}

async function initFromRoute() {
  const seq = ++initSeq;
  suppressPdfDirtyWatch = true;
  resetState();
  const rawId = Number(route.query.id);
  const editId = Number.isFinite(rawId) && rawId > 0 ? rawId : undefined;
  mode.value = editId ? 'edit' : 'create';
  recordId.value = editId;
  loadingPage.value = true;
  try {
    const projects = await getProjectSimpleList({ projectType: 'PROJECT' }).catch(
      () => [],
    );
    if (seq !== initSeq) {
      return;
    }
    projectOptions.value = projects.flatMap((item) =>
      item.id === undefined ? [] : [{ label: item.name, value: item.id }],
    );
    projectNameMap.value = Object.fromEntries(
      projects
        .filter((item) => item.id !== undefined)
        .map((item) => [item.id!, item.name]),
    );

    if (editId) {
      const detail = await getConstructionLog(editId);
      if (seq !== initSeq) {
        return;
      }
      formState.projectId = detail.projectId;
      formState.logDate =
        toDateString(detail.logDate) || dayjs().format('YYYY-MM-DD');
      formState.logNo = detail.logNo || 'HFL-WX-2026-001';
      formState.engineeringName = detail.engineeringName || '';
      formState.constructionUnit =
        detail.constructionUnit || '湖北万兴建安有限公司';
      formState.workerCount = detail.workerCount ?? undefined;
      formState.managerCount = detail.managerCount ?? undefined;
      formState.machineryDesc = detail.machineryDesc || '';
      formState.weatherTypes = Array.isArray(detail.weatherTypes)
        ? [...detail.weatherTypes]
        : [];
      formState.tempMin = detail.tempMin || '';
      formState.tempMax = detail.tempMax || '';
      formState.dailyArrivalText = detail.dailyArrivalText || '/';
      formState.overallProgress = detail.overallProgress || '';
      formState.todayWorkSummary = detail.todayWorkSummary || '';
      formState.tomorrowWorkPlan = detail.tomorrowWorkPlan || '';
      formState.coordinationIssues = detail.coordinationIssues || '';
      formState.remark = detail.remark || '';
      formState.materialOptionalColumns = Array.isArray(
        detail.materialOptionalColumns,
      )
        ? [...detail.materialOptionalColumns]
        : [];
      setMaterialRows(detail.materials);
    } else {
      const workspaceDefaultProjectId = await getCreateFormProjectId();
      if (seq !== initSeq) {
        return;
      }
      const defaultProjectId =
        workspaceDefaultProjectId ??
        resolveDefaultProjectId(projects) ??
        projectOptions.value[0]?.value;
      formState.projectId = defaultProjectId;
      if (defaultProjectId) {
        await applyDefaults(defaultProjectId, formState.logDate);
      }
    }
  } catch (error: unknown) {
    if (seq === initSeq) {
      message.error(getErrorMessage(error, '初始化施工日志编辑页失败'));
      await closeToList();
    }
  } finally {
    if (seq === initSeq) {
      loadingPage.value = false;
      suppressPdfDirtyWatch = false;
      if (previewMode.value === 'pdf') {
        void renderRealPdfPreview();
      }
    }
  }
}

watch(
  () => [route.path, route.query.id] as const,
  ([path]) => {
    if (path !== '/erp/engineering/construction-log-form') {
      return;
    }
    void initFromRoute();
  },
  { immediate: true },
);

watch(
  livePreviewData,
  () => {
    if (suppressPdfDirtyWatch) {
      return;
    }
    if (previewMode.value === 'pdf' && pdfObjectUrl.value) {
      pdfDirty.value = true;
    }
  },
  { deep: true },
);

function handleProjectChange(val: unknown) {
  const nextId = typeof val === 'number' ? val : undefined;
  if (nextId === formState.projectId) {
    return;
  }
  const hasDraftContent =
    materials.value.length > 0 ||
    Boolean(
      formState.todayWorkSummary.trim() ||
        formState.overallProgress.trim() ||
        formState.tomorrowWorkPlan.trim() ||
        formState.coordinationIssues.trim(),
    );
  if (mode.value === 'create' && nextId && hasDraftContent) {
    Modal.confirm({
      title: '切换项目确认',
      content:
        '切换项目将加载新项目最近一篇日志的默认内容与材料汇总表，当前未保存的编辑将被替换，是否继续？',
      okText: '确认切换',
      cancelText: '取消',
      onOk: async () => {
        formState.projectId = nextId;
        await applyDefaults(nextId, formState.logDate);
      },
    });
    return;
  }
  formState.projectId = nextId;
  if (nextId && mode.value === 'create') {
    void applyDefaults(nextId, formState.logDate);
  }
}

function handleDateChange(val: string) {
  formState.logDate = val;
}

function handleGenerateDailyArrivalSummary() {
  formState.dailyArrivalText = buildDailyArrivalSummary(
    materials.value,
    formState.materialOptionalColumns,
  );
  message.success('已按第 2 页勾选的「当日到货」材料生成摘要');
}

function handleAddMaterialRow() {
  materials.value.push({
    _rowKey: nextRowKey(),
    sortOrder: materials.value.length + 1,
    sourceBillType: 'MANUAL',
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
    extraFields: {},
  });
}

function handleOpenInboundPicker() {
  if (!formState.projectId) {
    message.warning('请先选择所属项目');
    return;
  }
  pickerOpen.value = true;
}

function handleInboundPickerConfirm(
  pickedItems: ErpConstructionLogApi.ConstructionLogInboundCandidate[],
) {
  const existing = new Set(existingInboundKeys.value);
  let addedCount = 0;

  for (const picked of pickedItems) {
    const key = `${picked.sourceBillType}:${picked.sourceBillItemId}`;
    if (existing.has(key)) {
      continue;
    }
    existing.add(key);
    addedCount += 1;
    materials.value.push({
      _rowKey: nextRowKey(),
      sortOrder: materials.value.length + 1,
      sourceBillType: picked.sourceBillType,
      sourceStockInId: picked.sourceBillId,
      sourceStockInItemId: picked.sourceBillItemId,
      materialName: picked.materialName || '',
      positionNo: picked.positionNo || '',
      unit: picked.unit || '',
      quantity: picked.quantity,
      qualityCertStatus: picked.qualityCertStatus || '',
      arrivalDateText:
        picked.arrivalDateText ||
        (formState.logDate ? dayjs(formState.logDate).format('YYYY.M.D') : ''),
      isDailyArrival: Boolean(picked.isDailyArrival),
      strikethrough: Boolean(picked.strikethrough),
      remark: picked.remark || '',
      extraFields: {
        ownerCode: picked.ownerCode || '',
        spec: picked.spec || '',
      },
    });
  }

  if (addedCount > 0) {
    message.success(`已追加 ${addedCount} 项入库材料到第 2 页汇总表`);
  }
}

function handleRemoveMaterialRow(rowKey: string) {
  materials.value = materials.value.filter((item) => item._rowKey !== rowKey);
}

function validateMaterials(): string | null {
  for (let i = 0; i < materials.value.length; i++) {
    const row = materials.value[i]!;
    const missing: string[] = [];
    if (!row.materialName?.trim()) {
      missing.push('名称');
    }
    if (!row.unit?.trim()) {
      missing.push('单位');
    }
    if (
      row.quantity === undefined ||
      row.quantity === null ||
      !Number.isFinite(Number(row.quantity)) ||
      Number(row.quantity) < 0
    ) {
      missing.push('数量');
    }
    if (!row.arrivalDateText?.trim()) {
      missing.push('进场日期');
    }
    if (missing.length > 0) {
      return `第 ${i + 1} 行材料明细缺少必填项：${missing.join('、')}`;
    }
  }
  return null;
}

function buildPayload(): ErpConstructionLogApi.ConstructionLogSaveReq {
  return {
    id: mode.value === 'edit' ? recordId.value : undefined,
    projectId: formState.projectId || 0,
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
    materialOptionalColumns: [...formState.materialOptionalColumns],
    materials: materials.value.map((item, idx) => ({
      sortOrder: idx + 1,
      sourceBillType: item.sourceBillType || 'MANUAL',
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
      extraFields: item.extraFields ? { ...item.extraFields } : {},
    })),
  };
}

async function renderRealPdfPreview() {
  const seq = ++pdfRequestSeq;
  pdfLoading.value = true;
  pdfFailed.value = false;
  try {
    const blob = await previewConstructionLogPdf(buildPayload());
    if (seq !== pdfRequestSeq) {
      return;
    }
    const nextUrl = URL.createObjectURL(blob);
    revokePdfUrl();
    pdfObjectUrl.value = nextUrl;
    pdfDirty.value = false;
  } catch (error: unknown) {
    if (seq === pdfRequestSeq) {
      pdfFailed.value = true;
      message.error(getErrorMessage(error, '生成实时 PDF 预览失败'));
    }
  } finally {
    if (seq === pdfRequestSeq) {
      pdfLoading.value = false;
    }
  }
}

function handlePreviewModeChange(val: string | number) {
  const next = val === 'pdf' ? 'pdf' : 'paper';
  previewMode.value = next;
  if (next === 'pdf' && (!pdfObjectUrl.value || pdfDirty.value)) {
    void renderRealPdfPreview();
  }
}

function handleOpenPdfNewTab() {
  if (pdfObjectUrl.value) {
    window.open(pdfObjectUrl.value, '_blank', 'noopener,noreferrer');
  }
}

async function handleSubmit(exportAfterSave: boolean) {
  if (!formState.projectId) {
    message.warning('请选择所属项目');
    return;
  }
  if (!formState.logDate) {
    message.warning('请选择施工日志日期');
    return;
  }
  const materialError = validateMaterials();
  if (materialError) {
    message.warning(materialError);
    return;
  }

  const payload = buildPayload();
  if (exportAfterSave) {
    exportingPdf.value = true;
  } else {
    submitting.value = true;
  }

  try {
    let targetId = recordId.value;
    if (mode.value === 'edit' && targetId) {
      await updateConstructionLog(payload);
      message.success('施工日志更新成功');
    } else {
      targetId = await createConstructionLog(payload);
      recordId.value = targetId;
      mode.value = 'edit';
      message.success('施工日志保存成功');
    }

    if (exportAfterSave && targetId) {
      const blob = await exportConstructionLogPdf(targetId);
      const safeNo = (formState.logNo || 'HFL-WX-2026-001').replaceAll(
        /[\\/:*?"<>|]/g,
        '_',
      );
      downloadFileFromBlob({
        source: blob,
        fileName: `施工日志_${safeNo}_${formState.logDate}.pdf`,
      });
      message.success('PDF 导出成功');
      if (previewMode.value === 'pdf') {
        void renderRealPdfPreview();
      }
      return;
    }
    await closeToList();
  } catch (error: unknown) {
    message.error(
      getErrorMessage(
        error,
        exportAfterSave ? '保存或导出施工日志 PDF 失败' : '保存施工日志失败',
      ),
    );
  } finally {
    submitting.value = false;
    exportingPdf.value = false;
  }
}

function handleDividerPointerDown(event: PointerEvent) {
  if (!splitContainerRef.value) {
    return;
  }
  event.preventDefault();
  const containerRect = splitContainerRef.value.getBoundingClientRect();
  if (containerRect.width <= 0) {
    return;
  }
  const onPointerMove = (moveEvent: PointerEvent) => {
    const rawPercent =
      ((moveEvent.clientX - containerRect.left) / containerRect.width) * 100;
    const clamped = Math.min(
      MAX_LEFT_PERCENT,
      Math.max(MIN_LEFT_PERCENT, rawPercent),
    );
    leftWidthPercent.value = clamped;
  };
  const onPointerUp = () => {
    persistSplitPercent(leftWidthPercent.value);
    window.removeEventListener('pointermove', onPointerMove);
    window.removeEventListener('pointerup', onPointerUp);
  };
  window.addEventListener('pointermove', onPointerMove);
  window.addEventListener('pointerup', onPointerUp);
}

onBeforeUnmount(() => {
  initSeq += 1;
  defaultsSeq += 1;
  pdfRequestSeq += 1;
  revokePdfUrl();
});
</script>

<template>
  <Page auto-content-height>
    <InboundMaterialPicker
      v-model:open="pickerOpen"
      :project-id="formState.projectId"
      :log-date="formState.logDate"
      :existing-keys="existingInboundKeys"
      @confirm="handleInboundPickerConfirm"
    />

    <Spin :spinning="loadingPage" wrapper-class-name="h-full">
      <div class="flex h-full min-h-0 flex-col gap-2.5 rounded-md bg-card p-3">
        <!-- 顶部固定工具栏 -->
        <div
          class="flex shrink-0 flex-wrap items-center justify-between gap-2 border-b border-border pb-2"
        >
          <div class="flex items-center gap-2.5">
            <span class="text-base font-semibold text-foreground">
              {{ pageTitle }}
            </span>
            <Tag v-if="mode === 'create'" color="processing" class="mr-0!">
              新建
            </Tag>
            <Tag
              v-if="mode === 'create' && inheritedFromDate"
              color="blue"
              class="mr-0!"
            >
              已带出最近日志（{{ inheritedFromDate }}）内容
            </Tag>
            <Tag v-else-if="mode === 'edit'" color="success" class="mr-0!">
              已保存 #{{ recordId }}
            </Tag>
          </div>

          <div class="flex flex-wrap items-center gap-2">
            <Button
              size="small"
              @click="showPreview = !showPreview"
            >
              {{ showPreview ? '隐藏右侧预览' : '显示右侧预览' }}
            </Button>
            <Button
              :disabled="submitting || exportingPdf"
              @click="closeToList"
            >
              返回列表
            </Button>
            <Button
              :loading="submitting"
              :disabled="exportingPdf || loadingDefaults"
              @click="handleSubmit(false)"
            >
              保存并返回
            </Button>
            <Button
              v-if="canExport"
              type="primary"
              :loading="exportingPdf"
              :disabled="submitting || loadingDefaults"
              @click="handleSubmit(true)"
            >
              保存并导出 PDF
            </Button>
          </div>
        </div>

        <!-- 主内容区：左编右览可拖拽分栏 -->
        <div
          ref="splitContainerRef"
          class="flex min-h-0 flex-1 overflow-hidden"
        >
          <!-- 左侧编辑表单 -->
          <div
            class="flex h-full min-h-0 flex-col gap-3 overflow-y-auto pr-2"
            :style="
              showPreview
                ? { width: `${leftWidthPercent}%`, flexShrink: 0 }
                : { flex: '1 1 0%' }
            "
          >
            <Spin :spinning="loadingDefaults">
              <div class="flex flex-col gap-3">
                <!-- 基础信息 -->
                <div
                  class="grid grid-cols-12 gap-2.5 rounded-md border border-border bg-background/60 p-3"
                >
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
                    <label class="text-xs font-medium">版号</label>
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
                        class="w-20 text-center"
                      />
                      <span class="text-xs text-muted-foreground">℃ 至</span>
                      <Input
                        v-model:value="formState.tempMax"
                        placeholder="最高"
                        class="w-20 text-center"
                      />
                      <span class="text-xs text-muted-foreground">℃</span>
                    </div>
                  </div>
                </div>

                <!-- 施工内容与协调事项 -->
                <div
                  class="grid grid-cols-12 gap-2.5 rounded-md border border-border bg-background/60 p-3"
                >
                  <div class="col-span-12 flex flex-col gap-1">
                    <div class="flex items-center justify-between gap-2">
                      <label class="text-xs font-medium">
                        当日到货材料设备（第 1 页摘要快照）
                      </label>
                      <Button
                        size="small"
                        type="link"
                        class="px-0!"
                        @click="handleGenerateDailyArrivalSummary"
                      >
                        按当日材料生成摘要
                      </Button>
                    </div>
                    <Input.TextArea
                      v-model:value="formState.dailyArrivalText"
                      :rows="2"
                      placeholder="无当日到货时填 /"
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
                <div
                  class="flex flex-col gap-2 rounded-md border border-border bg-background/60 p-3"
                >
                  <div class="flex flex-wrap items-center justify-between gap-2">
                    <div class="flex flex-wrap items-center gap-2">
                      <span class="text-xs font-medium">
                        材料构配件设备到货情况汇总表（第 2 页快照，共
                        {{ materials.length }} 项）
                      </span>
                      <Tag color="blue" class="mr-0! text-[11px]!">
                        新建默认沿用上篇汇总，支持手填或从入库单勾选追加
                      </Tag>
                    </div>
                    <div class="flex items-center gap-2">
                      <Button size="small" @click="handleOpenInboundPicker">
                        从入库单勾选导入
                      </Button>
                      <Button
                        size="small"
                        type="primary"
                        ghost
                        @click="handleAddMaterialRow"
                      >
                        + 手动新增一行
                      </Button>
                    </div>
                  </div>

                  <div
                    class="flex flex-wrap items-center gap-2 rounded border border-border/70 bg-muted/20 px-2.5 py-1.5"
                  >
                    <span class="text-xs font-medium text-muted-foreground">
                      可选列：
                    </span>
                    <Checkbox.Group
                      v-model:value="formState.materialOptionalColumns"
                      :options="OPTIONAL_MATERIAL_COLUMN_OPTIONS"
                    />
                    <span class="text-[11px] text-muted-foreground">
                      （勾选即填写并渲染到预览与 PDF）
                    </span>
                  </div>

                  <Table
                    size="small"
                    bordered
                    :columns="materialColumns"
                    :data-source="materials"
                    row-key="_rowKey"
                    :pagination="false"
                    :scroll="{ x: materialTableScrollX }"
                  >
                    <template #headerCell="{ column }">
                      <span
                        v-if="
                          column.key &&
                          REQUIRED_MATERIAL_COL_KEYS.has(String(column.key))
                        "
                      >
                        <span class="mr-0.5 text-red-500">*</span>
                        {{ column.title }}
                      </span>
                      <span v-else>{{ column.title }}</span>
                    </template>
                    <template #bodyCell="{ column, record, index }">
                      <template v-if="column.key === 'sortOrder'">
                        <span class="text-xs text-muted-foreground">
                          {{ index + 1 }}
                        </span>
                      </template>
                      <template v-else-if="column.key === 'sourceBillType'">
                        <Tag
                          :color="getMaterialSourceTag(record.sourceBillType).color"
                          class="mr-0!"
                        >
                          {{ getMaterialSourceTag(record.sourceBillType).label }}
                        </Tag>
                      </template>
                      <template v-else-if="column.key === 'materialName'">
                        <Input
                          v-model:value="record.materialName"
                          size="small"
                          placeholder="必填"
                          :class="
                            record.strikethrough
                              ? 'text-red-600 line-through'
                              : ''
                          "
                        />
                      </template>
                      <template v-else-if="column.key === 'unit'">
                        <Input
                          v-model:value="record.unit"
                          size="small"
                          placeholder="必填"
                        />
                      </template>
                      <template v-else-if="column.key === 'quantity'">
                        <InputNumber
                          v-model:value="record.quantity"
                          :min="0"
                          size="small"
                          placeholder="必填"
                          class="w-full"
                        />
                      </template>
                      <template v-else-if="column.key === 'arrivalDateText'">
                        <Input
                          v-model:value="record.arrivalDateText"
                          size="small"
                          placeholder="必填，如 2026.12.9"
                        />
                      </template>
                      <template v-else-if="resolveOptionalColumnByKey(column.key)">
                        <Select
                          v-if="
                            resolveOptionalColumnByKey(column.key)?.inputType ===
                            'select'
                          "
                          :value="
                            getOptionalColumnValue(
                              record,
                              resolveOptionalColumnByKey(column.key)!,
                            ) || undefined
                          "
                          :options="
                            resolveOptionalColumnByKey(column.key)?.options || []
                          "
                          size="small"
                          allow-clear
                          placeholder="请选择"
                          class="w-full"
                          @update:value="
                            (val) =>
                              setOptionalColumnValue(
                                record,
                                resolveOptionalColumnByKey(column.key)!,
                                val ? String(val) : '',
                              )
                          "
                        />
                        <Input
                          v-else
                          :value="
                            getOptionalColumnValue(
                              record,
                              resolveOptionalColumnByKey(column.key)!,
                            )
                          "
                          size="small"
                          :placeholder="
                            resolveOptionalColumnByKey(column.key)?.placeholder ||
                            ''
                          "
                          @update:value="
                            (val) =>
                              setOptionalColumnValue(
                                record,
                                resolveOptionalColumnByKey(column.key)!,
                                val,
                              )
                          "
                        />
                      </template>
                      <template v-else-if="column.key === 'isDailyArrival'">
                        <Checkbox v-model:checked="record.isDailyArrival" />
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
          </div>

          <!-- 竖向拖拽分隔条 -->
          <div
            v-if="showPreview"
            class="group flex w-3 shrink-0 cursor-col-resize items-center justify-center"
            role="separator"
            aria-orientation="vertical"
            title="拖动调整左右分栏比例"
            @pointerdown="handleDividerPointerDown"
          >
            <span
              class="h-16 w-1 rounded-full bg-border transition-colors group-hover:bg-primary"
            ></span>
          </div>

          <!-- 右侧实时预览区 -->
          <div
            v-if="showPreview"
            class="flex min-h-0 min-w-0 flex-1 flex-col overflow-hidden rounded-md border border-border bg-muted/40"
          >
            <div
              class="flex shrink-0 flex-wrap items-center justify-between gap-2 border-b border-border bg-card px-3 py-2"
            >
              <Segmented
                :value="previewMode"
                :options="previewModeOptions"
                size="small"
                @change="handlePreviewModeChange"
              />

              <div class="flex items-center gap-2">
                <Tag
                  v-if="previewMode === 'pdf' && pdfDirty"
                  color="warning"
                  class="mr-0!"
                >
                  内容已修改
                </Tag>
                <Button
                  v-if="previewMode === 'pdf'"
                  size="small"
                  :type="pdfDirty ? 'primary' : 'default'"
                  :loading="pdfLoading"
                  @click="renderRealPdfPreview"
                >
                  刷新 PDF
                </Button>
                <Button
                  v-if="previewMode === 'pdf' && pdfObjectUrl"
                  size="small"
                  @click="handleOpenPdfNewTab"
                >
                  新窗口打开
                </Button>
                <span
                  v-if="previewMode === 'paper'"
                  class="text-xs text-muted-foreground"
                >
                  实时同步（无水印双页模版）
                </span>
              </div>
            </div>

            <!-- 实时拟真双页排版 -->
            <div
              v-if="previewMode === 'paper'"
              class="min-h-0 flex-1 overflow-y-auto p-4"
            >
              <PaperPreview :log="livePreviewData" />
            </div>

            <!-- 真实 OpenPDF 渲染 -->
            <div v-else class="flex min-h-0 flex-1 flex-col p-3">
              <Spin :spinning="pdfLoading" wrapper-class-name="h-full">
                <Alert
                  v-if="pdfFailed"
                  type="error"
                  show-icon
                  :closable="false"
                  message="真实 PDF 渲染失败"
                >
                  <template #description>
                    <div class="flex items-center gap-3">
                      <a @click="renderRealPdfPreview">重新渲染</a>
                      <a @click="previewMode = 'paper'">切回实时排版预览</a>
                    </div>
                  </template>
                </Alert>
                <iframe
                  v-else-if="pdfObjectUrl"
                  :src="pdfObjectUrl"
                  class="h-full min-h-[600px] w-full rounded border border-border bg-white"
                  title="施工日志真实 PDF 预览"
                ></iframe>
                <div
                  v-else
                  class="flex h-full min-h-[320px] items-center justify-center text-sm text-muted-foreground"
                >
                  正在准备 PDF 预览...
                </div>
              </Spin>
            </div>
          </div>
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
