<script lang="ts" setup>
import type { ErpConstructionLogApi } from '#/api/erp/construction/construction-log';

import { computed, ref } from 'vue';

import { useAccess } from '@vben/access';
import { useVbenDrawer } from '@vben/common-ui';
import { downloadFileFromBlob } from '@vben/utils';

import { Button, message, Spin, Tag } from 'ant-design-vue';
import dayjs from 'dayjs';

import {
  exportConstructionLogPdf,
  getConstructionLog,
} from '#/api/erp/construction/construction-log';

import {
  formatQuantityDisplay,
  getErrorMessage,
  getSourceTypeTag,
  WEATHER_OPTIONS,
} from '../data';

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

const drawerTitle = computed(() => {
  if (!detail.value) {
    return '施工日志导出预览';
  }
  return `施工日志导出预览 · ${detail.value.logNo || 'HFL-WX-2026-001'}`;
});

const formattedCnDate = computed(() => {
  if (!detail.value?.logDate) {
    return '';
  }
  const d = dayjs(detail.value.logDate);
  return d.isValid() ? d.format('YYYY年MM月DD日') : detail.value.logDate;
});

const weatherSet = computed(
  () => new Set(detail.value?.weatherTypes || []),
);

const materials = computed(() => detail.value?.materials || []);

const [Drawer, drawerApi] = useVbenDrawer({
  appendToMain: true,
  class: 'w-[900px]! max-w-[92vw]!',
  closeOnClickModal: true,
  contentClass: 'flex flex-col overflow-hidden p-0',
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      detail.value = undefined;
      return;
    }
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
      detail.value = await getConstructionLog(id);
    } catch (error: unknown) {
      message.error(getErrorMessage(error, '加载施工日志详情失败'));
    } finally {
      loading.value = false;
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
    const dateStr = detail.value.logDate || 'unknown';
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
        class="flex shrink-0 items-center justify-between gap-3 border-b border-border bg-card px-4 py-2.5"
      >
        <div class="flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
          <Tag
            v-if="detail"
            :color="getSourceTypeTag(detail.sourceType).color"
            class="mr-0!"
          >
            {{ getSourceTypeTag(detail.sourceType).label }}
          </Tag>
          <span>项目：{{ detail?.projectName || '-' }}</span>
          <span>｜</span>
          <span>汇总材料：{{ materials.length }} 项</span>
          <span class="text-green-600">｜ 无水印甲方标准双页模版</span>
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

      <!-- 纸张预览滚动区 -->
      <div class="min-h-0 flex-1 overflow-y-auto p-5">
        <Spin :spinning="loading">
          <div v-if="detail" class="mx-auto flex max-w-[740px] flex-col gap-6">
            <!-- 第 1 页：施工日志主表 -->
            <div class="paper-sheet">
              <div class="mb-3 text-center text-[22px] font-bold tracking-widest">
                施工日志
              </div>

              <div class="mb-1.5 flex items-center justify-between text-[12.5px]">
                <span>编号：{{ detail.logNo || 'HFL-WX-2026-001' }}</span>
                <span>日期：{{ formattedCnDate }}</span>
              </div>

              <table class="log-table w-full border-collapse text-[12.5px]">
                <colgroup>
                  <col style="width: 18%" />
                  <col style="width: 34%" />
                  <col style="width: 16%" />
                  <col style="width: 32%" />
                </colgroup>
                <tbody>
                  <tr>
                    <td class="label-cell">工程名称</td>
                    <td colspan="3" class="value-cell text-center">
                      {{ detail.engineeringName || '' }}
                    </td>
                  </tr>
                  <tr>
                    <td class="label-cell">施工单位</td>
                    <td colspan="3" class="value-cell text-center">
                      {{ detail.constructionUnit || '' }}
                    </td>
                  </tr>
                  <tr>
                    <td class="label-cell">施工人员</td>
                    <td class="value-cell text-center">
                      {{
                        detail.workerCount !== undefined &&
                        detail.workerCount !== null
                          ? `${detail.workerCount}人`
                          : ''
                      }}
                    </td>
                    <td class="label-cell">管理人员</td>
                    <td class="value-cell text-center">
                      {{
                        detail.managerCount !== undefined &&
                        detail.managerCount !== null
                          ? `${detail.managerCount}人`
                          : ''
                      }}
                    </td>
                  </tr>
                  <tr>
                    <td class="label-cell">施工机械</td>
                    <td
                      colspan="3"
                      class="value-cell whitespace-pre-wrap"
                      :class="
                        (detail.machineryDesc || '').includes('\n')
                          ? 'text-left'
                          : 'text-center'
                      "
                    >
                      {{ detail.machineryDesc || '' }}
                    </td>
                  </tr>
                  <tr>
                    <td class="label-cell">天气</td>
                    <td colspan="3" class="value-cell">
                      <div class="flex flex-wrap items-center gap-x-3 gap-y-1">
                        <span
                          v-for="w in WEATHER_OPTIONS"
                          :key="w.value"
                          class="inline-flex items-center gap-1"
                        >
                          <span
                            class="inline-flex size-3.5 items-center justify-center border border-black text-[10px] leading-none"
                          >
                            {{ weatherSet.has(w.value) ? '✓' : '' }}
                          </span>
                          <span>{{ w.label }}</span>
                        </span>
                        <span class="ml-2">
                          气温：
                          <span class="temp-blank">{{
                            detail.tempMin?.trim() || ''
                          }}</span>
                          ℃至
                          <span class="temp-blank">{{
                            detail.tempMax?.trim() || ''
                          }}</span>
                          ℃
                        </span>
                      </div>
                    </td>
                  </tr>
                  <tr>
                    <td class="label-cell h-[78px]">
                      当日到货
                      <br />
                      材料设备
                    </td>
                    <td
                      colspan="3"
                      class="value-cell h-[78px] whitespace-pre-wrap"
                      :class="
                        (detail.dailyArrivalText || '/').trim() === '/'
                          ? 'text-center align-middle'
                          : 'text-left align-top'
                      "
                    >
                      {{ detail.dailyArrivalText?.trim() || '/' }}
                    </td>
                  </tr>
                  <tr>
                    <td class="label-cell h-[78px]">总体进度</td>
                    <td
                      colspan="3"
                      class="value-cell h-[78px] whitespace-pre-wrap align-top"
                    >
                      {{ detail.overallProgress || '' }}
                    </td>
                  </tr>
                  <tr>
                    <td class="label-cell h-[132px]">
                      今日工作
                      <br />
                      完成情况
                    </td>
                    <td
                      colspan="3"
                      class="value-cell h-[132px] whitespace-pre-wrap align-top"
                    >
                      {{ detail.todayWorkSummary || '' }}
                    </td>
                  </tr>
                  <tr>
                    <td class="label-cell h-[112px]">
                      明日
                      <br />
                      工作计划
                    </td>
                    <td
                      colspan="3"
                      class="value-cell h-[112px] whitespace-pre-wrap align-top"
                    >
                      {{ detail.tomorrowWorkPlan || '' }}
                    </td>
                  </tr>
                  <tr>
                    <td class="label-cell h-[100px] text-[#d93025]">
                      现场需协调
                      <br />
                      解决事项及
                      <br />
                      紧前工作
                    </td>
                    <td
                      colspan="3"
                      class="value-cell h-[100px] whitespace-pre-wrap align-top"
                    >
                      {{ detail.coordinationIssues || '' }}
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>

            <!-- 第 2 页：材料构配件设备到货情况汇总表 -->
            <div class="paper-sheet">
              <div class="mb-2.5 text-center text-[15px] font-bold">
                材料构配件设备到货情况汇总表
              </div>

              <table class="log-table w-full border-collapse text-[12px]">
                <colgroup>
                  <col style="width: 7%" />
                  <col style="width: 25%" />
                  <col style="width: 15%" />
                  <col style="width: 8%" />
                  <col style="width: 9%" />
                  <col style="width: 13%" />
                  <col style="width: 23%" />
                </colgroup>
                <thead>
                  <tr>
                    <th class="mat-th">序号</th>
                    <th class="mat-th">名称</th>
                    <th class="mat-th">位号</th>
                    <th class="mat-th">单位</th>
                    <th class="mat-th">数量</th>
                    <th class="mat-th">质量证明文件</th>
                    <th class="mat-th">进场日期</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-if="materials.length === 0">
                    <td colspan="7" class="mat-td py-5 text-center text-gray-500">
                      暂无甲供材料到货记录
                    </td>
                  </tr>
                  <tr
                    v-for="(item, idx) in materials"
                    :key="item.id ?? idx"
                    :class="
                      item.strikethrough ? 'text-[#d93025] line-through' : ''
                    "
                  >
                    <td class="mat-td text-center">
                      {{ item.sortOrder ?? idx + 1 }}
                    </td>
                    <td class="mat-td text-center">
                      {{ item.materialName || '' }}
                    </td>
                    <td class="mat-td text-center">
                      {{ item.positionNo || '' }}
                    </td>
                    <td class="mat-td text-center">
                      {{ item.unit || '' }}
                    </td>
                    <td class="mat-td text-center">
                      {{ formatQuantityDisplay(item.quantity) }}
                    </td>
                    <td
                      class="mat-td text-center"
                      :class="
                        !item.strikethrough && item.qualityCertStatus === '有'
                          ? 'text-[#d93025]'
                          : ''
                      "
                    >
                      {{ item.qualityCertStatus || '' }}
                    </td>
                    <td class="mat-td text-center">
                      {{ item.arrivalDateText || '' }}
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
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
.paper-sheet {
  padding: 36px 40px;
  font-family: SimSun, 'Songti SC', 'Noto Serif CJK SC', serif;
  color: #111;
  background: #fff;
  border: 1px solid #d9d9d9;
  box-shadow: 0 2px 10px rgb(0 0 0 / 8%);
}

.log-table td,
.log-table th {
  border: 1px solid #3c3c3c;
}

.label-cell {
  padding: 6px 8px;
  line-height: 1.45;
  text-align: center;
  vertical-align: middle;
}

.value-cell {
  padding: 7px 10px;
  line-height: 1.5;
}

.temp-blank {
  display: inline-block;
  min-width: 34px;
  padding: 0 4px;
  text-align: center;
  border-bottom: 1px solid #111;
}

.mat-th {
  padding: 5px 4px;
  font-weight: 700;
  text-align: center;
  vertical-align: middle;
}

.mat-td {
  padding: 4px 5px;
  line-height: 1.35;
  vertical-align: middle;
}
</style>
