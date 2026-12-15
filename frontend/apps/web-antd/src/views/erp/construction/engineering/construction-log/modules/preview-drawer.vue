<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpConstructionLogApi } from '#/api/erp/construction/construction-log';

import { computed, ref } from 'vue';

import { useAccess } from '@vben/access';
import { useVbenDrawer } from '@vben/common-ui';
import { downloadFileFromBlob } from '@vben/utils';

import {
  Button,
  Descriptions,
  message,
  Segmented,
  Spin,
  Table,
  Tag,
} from 'ant-design-vue';
import dayjs from 'dayjs';

import {
  exportConstructionLogPdf,
  getConstructionLog,
} from '#/api/erp/construction/construction-log';

import {
  formatQuantityDisplay,
  formatWeatherSummary,
  getErrorMessage,
  getMaterialSourceTag,
  getOptionalColumnValue,
  getSourceTypeTag,
  OPTIONAL_MATERIAL_COLUMN_MAP,
  resolveEnabledOptionalColumns,
  toDateString,
} from '../data';
import PaperPreview from './paper-preview.vue';

const emit = defineEmits<{
  edit: [record: ErpConstructionLogApi.ConstructionLog];
}>();

const { hasAccessByCodes } = useAccess();
const canEdit = computed(() =>
  hasAccessByCodes(['erp:construction-log:update']),
);
const canExport = computed(() =>
  hasAccessByCodes([
    'erp:construction-log:export',
    'erp:construction-log:query',
  ]),
);

const loading = ref(false);
const exporting = ref(false);
const detail = ref<ErpConstructionLogApi.ConstructionLog>();

const viewMode = ref<'paper' | 'standard'>('standard');

let detailSeq = 0;

const viewModeOptions = [
  { label: '标准展示', value: 'standard' },
  { label: 'PDF 排版预览', value: 'paper' },
];

const drawerTitle = computed(() => {
  if (!detail.value) {
    return '施工日志详情';
  }
  const dateText = toDateString(detail.value.logDate) || '-';
  const projectText = detail.value.projectName
    ? ` · ${detail.value.projectName}`
    : '';
  return `施工日志详情 · ${dateText}${projectText}`;
});

const formattedCreateTime = computed(() => {
  if (!detail.value?.createTime) {
    return '-';
  }
  const d = dayjs(detail.value.createTime);
  return d.isValid()
    ? d.format('YYYY-MM-DD HH:mm:ss')
    : String(detail.value.createTime);
});

const materials = computed(() => detail.value?.materials || []);

const enabledOptionalCols = computed(() =>
  resolveEnabledOptionalColumns(detail.value?.materialOptionalColumns),
);

const materialColumns = computed<
  TableColumnsType<ErpConstructionLogApi.ConstructionLogMaterial>
>(() => {
  const cols: TableColumnsType<ErpConstructionLogApi.ConstructionLogMaterial> = [
    { title: '序号', key: 'sortOrder', width: 56, align: 'center' },
    { title: '来源', key: 'sourceBillType', width: 68, align: 'center' },
    { title: '名称', key: 'materialName', width: 165 },
  ];

  for (const opt of enabledOptionalCols.value) {
    if (opt.placement === 'afterName') {
      cols.push({
        title: opt.label,
        key: `opt:${opt.key}`,
        width: opt.detailWidth,
        align: 'center',
      });
    }
  }

  cols.push(
    { title: '单位', dataIndex: 'unit', width: 68, align: 'center' },
    { title: '数量', key: 'quantity', width: 85, align: 'right' },
  );

  for (const opt of enabledOptionalCols.value) {
    if (opt.placement === 'afterQuantity') {
      cols.push({
        title: opt.label,
        key: `opt:${opt.key}`,
        width: opt.detailWidth,
        align: 'center',
      });
    }
  }

  cols.push({
    title: '进场日期',
    dataIndex: 'arrivalDateText',
    width: 130,
    align: 'center',
  });

  for (const opt of enabledOptionalCols.value) {
    if (opt.placement === 'afterDate') {
      cols.push({
        title: opt.label,
        key: `opt:${opt.key}`,
        width: opt.detailWidth,
        align: 'center',
      });
    }
  }

  cols.push({ title: '当日', key: 'isDailyArrival', width: 68, align: 'center' });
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

function handleViewModeChange(val: string | number) {
  viewMode.value = val === 'paper' ? 'paper' : 'standard';
}

const [Drawer, drawerApi] = useVbenDrawer({
  appendToMain: true,
  class: 'w-[920px]! max-w-[92vw]!',
  closeOnClickModal: true,
  contentClass: 'flex flex-col overflow-hidden p-0',
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      detailSeq += 1;
      detail.value = undefined;
      viewMode.value = 'standard';
      return;
    }
    const seq = ++detailSeq;
    viewMode.value = 'standard';

    const data = drawerApi.getData() as {
      id?: number;
      record?: ErpConstructionLogApi.ConstructionLog;
    };
    const id = data?.id ?? data?.record?.id;
    if (!id) {
      detail.value = data?.record;
      return;
    }
    loading.value = true;
    try {
      const res = await getConstructionLog(id);
      if (seq !== detailSeq) {
        return;
      }
      detail.value = res;
    } catch (error: unknown) {
      if (seq === detailSeq) {
        message.error(getErrorMessage(error, '加载施工日志详情失败'));
      }
    } finally {
      if (seq === detailSeq) {
        loading.value = false;
      }
    }
  },
});

async function handleExportPdf() {
  if (!detail.value?.id) {
    return;
  }
  exporting.value = true;
  try {
    const blob = await exportConstructionLogPdf(detail.value.id);
    const safeNo = (detail.value.logNo || 'HFL-WX-2026-001').replaceAll(
      /[\\/:*?"<>|]/g,
      '_',
    );
    const dateStr = toDateString(detail.value.logDate) || 'unknown';
    downloadFileFromBlob({
      source: blob,
      fileName: `施工日志_${safeNo}_${dateStr}.pdf`,
    });
    message.success('PDF 导出成功');
  } catch (error: unknown) {
    message.error(getErrorMessage(error, '导出施工日志 PDF 失败'));
  } finally {
    exporting.value = false;
  }
}

function handleOpenEdit() {
  if (!detail.value) {
    return;
  }
  const current = detail.value;
  drawerApi.close();
  emit('edit', current);
}
</script>

<template>
  <Drawer :title="drawerTitle">
    <div class="flex h-full min-h-0 flex-col bg-muted/40">
      <!-- 顶部工具条 -->
      <div
        class="flex shrink-0 flex-wrap items-center justify-between gap-3 border-b border-border bg-card px-4 py-2.5"
      >
        <div class="flex flex-wrap items-center gap-2.5">
          <Segmented
            :value="viewMode"
            :options="viewModeOptions"
            size="small"
            @change="handleViewModeChange"
          />
          <Tag
            v-if="detail"
            :color="getSourceTypeTag(detail.sourceType).color"
            class="mr-0!"
          >
            {{ getSourceTypeTag(detail.sourceType).label }}
          </Tag>
          <span class="text-xs text-muted-foreground">
            汇总材料：{{ materials.length }} 项
          </span>
        </div>

        <div class="flex shrink-0 items-center gap-2">
          <Button
            v-if="canEdit && detail?.id"
            size="small"
            @click="handleOpenEdit"
          >
            编辑日志
          </Button>
          <Button
            v-if="canExport && detail?.id"
            size="small"
            type="primary"
            :loading="exporting"
            @click="handleExportPdf"
          >
            导出 PDF
          </Button>
        </div>
      </div>

      <!-- 主内容区 -->
      <div class="min-h-0 flex-1 overflow-y-auto p-4">
        <Spin :spinning="loading" wrapper-class-name="h-full">
          <template v-if="detail">
            <!-- 视图 1：标准菜单展示 -->
            <div v-if="viewMode === 'standard'" class="flex flex-col gap-3">
              <div class="rounded-md border border-border bg-card p-3">
                <Descriptions
                  bordered
                  size="small"
                  :column="2"
                  :label-style="{ width: '130px' }"
                >
                  <Descriptions.Item label="日志日期">
                    {{ toDateString(detail.logDate) || '-' }}
                  </Descriptions.Item>
                  <Descriptions.Item label="所属项目">
                    {{ detail.projectName || '-' }}
                  </Descriptions.Item>
                  <Descriptions.Item label="工程名称" :span="2">
                    {{ detail.engineeringName || '-' }}
                  </Descriptions.Item>
                  <Descriptions.Item label="施工单位" :span="2">
                    {{ detail.constructionUnit || '-' }}
                  </Descriptions.Item>
                  <Descriptions.Item label="施工 / 管理人员">
                    {{ detail.workerCount ?? '-' }} 人 /
                    {{ detail.managerCount ?? '-' }} 人
                  </Descriptions.Item>
                  <Descriptions.Item label="天气与气温">
                    {{ formatWeatherSummary(detail) }}
                  </Descriptions.Item>
                  <Descriptions.Item label="施工机械" :span="2">
                    <span class="whitespace-pre-wrap">{{
                      detail.machineryDesc || '-'
                    }}</span>
                  </Descriptions.Item>
                  <Descriptions.Item label="填报来源">
                    <Tag
                      :color="getSourceTypeTag(detail.sourceType).color"
                      class="mr-0!"
                    >
                      {{ getSourceTypeTag(detail.sourceType).label }}
                    </Tag>
                  </Descriptions.Item>
                  <Descriptions.Item label="版号">
                    {{ detail.logNo || 'HFL-WX-2026-001' }}
                  </Descriptions.Item>
                  <Descriptions.Item label="创建时间" :span="2">
                    {{ formattedCreateTime }}
                  </Descriptions.Item>
                </Descriptions>
              </div>

              <!-- 施工内容与协调事项 -->
              <div
                class="flex flex-col gap-2.5 rounded-md border border-border bg-card p-3"
              >
                <div class="flex flex-col gap-1">
                  <span class="text-xs font-semibold text-muted-foreground">
                    当日到货材料设备（第 1 页摘要）
                  </span>
                  <div
                    class="rounded border border-border/70 bg-muted/20 px-3 py-2 text-sm whitespace-pre-wrap"
                  >
                    {{ detail.dailyArrivalText?.trim() || '/' }}
                  </div>
                </div>

                <div class="flex flex-col gap-1">
                  <span class="text-xs font-semibold text-muted-foreground">
                    总体进度
                  </span>
                  <div
                    class="rounded border border-border/70 bg-muted/20 px-3 py-2 text-sm whitespace-pre-wrap"
                  >
                    {{ detail.overallProgress?.trim() || '-' }}
                  </div>
                </div>

                <div class="flex flex-col gap-1">
                  <span class="text-xs font-semibold text-muted-foreground">
                    今日工作完成情况
                  </span>
                  <div
                    class="rounded border border-border/70 bg-muted/20 px-3 py-2 text-sm whitespace-pre-wrap"
                  >
                    {{ detail.todayWorkSummary?.trim() || '-' }}
                  </div>
                </div>

                <div class="flex flex-col gap-1">
                  <span class="text-xs font-semibold text-muted-foreground">
                    明日工作计划
                  </span>
                  <div
                    class="rounded border border-border/70 bg-muted/20 px-3 py-2 text-sm whitespace-pre-wrap"
                  >
                    {{ detail.tomorrowWorkPlan?.trim() || '-' }}
                  </div>
                </div>

                <div class="flex flex-col gap-1">
                  <span class="text-xs font-semibold text-red-600">
                    现场需协调解决事项及紧前工作
                  </span>
                  <div
                    class="rounded border border-border/70 bg-muted/20 px-3 py-2 text-sm whitespace-pre-wrap"
                  >
                    {{ detail.coordinationIssues?.trim() || '-' }}
                  </div>
                </div>
              </div>

              <!-- 第 2 页材料汇总快照 -->
              <div
                class="flex flex-col gap-2 rounded-md border border-border bg-card p-3"
              >
                <div class="text-xs font-semibold">
                  材料构配件设备到货情况汇总快照（{{ materials.length }} 项）
                </div>
                <Table
                  size="small"
                  bordered
                  :columns="materialColumns"
                  :data-source="materials"
                  :row-key="(_r, idx) => idx ?? 0"
                  :pagination="false"
                  :scroll="{ x: materialTableScrollX }"
                >
                  <template #bodyCell="{ column, record, index }">
                    <template v-if="column.key === 'sortOrder'">
                      <span>{{ index + 1 }}</span>
                    </template>
                    <template v-else-if="column.key === 'sourceBillType'">
                      <Tag
                        :color="
                          getMaterialSourceTag(record.sourceBillType).color
                        "
                        class="mr-0!"
                      >
                        {{ getMaterialSourceTag(record.sourceBillType).label }}
                      </Tag>
                    </template>
                    <template v-else-if="column.key === 'materialName'">
                      <span
                        :class="
                          record.strikethrough
                            ? 'text-red-600 line-through'
                            : ''
                        "
                      >
                        {{ record.materialName || '-' }}
                      </span>
                    </template>
                    <template v-else-if="column.key === 'quantity'">
                      <span>{{
                        formatQuantityDisplay(record.quantity) || '-'
                      }}</span>
                    </template>
                    <template v-else-if="resolveOptionalColumnByKey(column.key)">
                      <span
                        :class="
                          !record.strikethrough &&
                          resolveOptionalColumnByKey(column.key)
                            ?.redWhenValue &&
                          getOptionalColumnValue(
                            record,
                            resolveOptionalColumnByKey(column.key)!,
                          ) ===
                            resolveOptionalColumnByKey(column.key)?.redWhenValue
                            ? 'font-medium text-red-600'
                            : record.strikethrough
                              ? 'text-red-600 line-through'
                              : ''
                        "
                      >
                        {{
                          getOptionalColumnValue(
                            record,
                            resolveOptionalColumnByKey(column.key)!,
                          ) || '-'
                        }}
                      </span>
                    </template>
                    <template v-else-if="column.key === 'isDailyArrival'">
                      <Tag
                        v-if="record.isDailyArrival"
                        color="success"
                        class="mr-0!"
                      >
                        当日
                      </Tag>
                      <span v-else class="text-xs text-muted-foreground">
                        累计
                      </span>
                    </template>
                  </template>
                </Table>
              </div>
            </div>

            <!-- 视图 2：动态双页纸张排版（与编辑页右侧一致） -->
            <div v-else class="py-1">
              <PaperPreview :log="detail" />
            </div>
          </template>
        </Spin>
      </div>
    </div>

    <template #footer>
      <div class="flex justify-end gap-2">
        <Button @click="drawerApi.close()">关闭</Button>
      </div>
    </template>
  </Drawer>
</template>

<style scoped>
:deep(.ant-spin-nested-loading),
:deep(.ant-spin-container) {
  height: 100%;
  min-height: 0;
}
</style>
