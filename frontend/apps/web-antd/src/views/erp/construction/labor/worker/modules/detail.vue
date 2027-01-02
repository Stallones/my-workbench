<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { computed, ref } from 'vue';

import { useAccess } from '@vben/access';
import { useVbenDrawer, useVbenModal } from '@vben/common-ui';

import { Descriptions, InputNumber, message } from 'ant-design-vue';

import { TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  getWorker,
  getWorkerWorkLogPage,
  updateWorkLogItem,
} from '#/api/erp/construction/labor';
import { DictTag } from '#/components/dict-tag';
import { formatBankCodeForDisplay } from '#/views/erp/shared/bank-code-format';
import SensitiveText from '#/views/erp/shared/sensitive-text.vue';

import {
  ERP_LABOR_DICT,
  formatHours,
  formatMoney,
  formatMoneyThousand,
  getOptionLabel,
  toDateString,
  WORKER_PAY_MODE_OPTIONS,
} from '../../constants';

const { hasAccessByCodes } = useAccess();
const canRevealSensitive = computed(() =>
  hasAccessByCodes(['erp:worker:sensitive']),
);

/** 工人详情（只读信息 + 记工记录） */
const worker = ref<ErpConstructionLaborApi.Worker>();
const workerId = ref<number>();
const editingRow = ref<ErpConstructionLaborApi.WorkLogItem>();
const editingWage = ref<number>();

const title = computed(() =>
  worker.value ? `工人详情 - ${worker.value.name}` : '工人详情',
);

/** 记工记录表格 */
const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      {
        field: 'workDate',
        title: '日期',
        minWidth: 110,
        formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
      },
      { field: 'projectName', title: '项目', minWidth: 160 },
      {
        field: 'dailyWage',
        title: '工价（元/天）',
        minWidth: 120,
        align: 'right',
        formatter: ({ cellValue }) => formatMoney(cellValue),
      },
      {
        field: 'normalHours',
        title: '工时',
        minWidth: 90,
        align: 'right',
        formatter: ({ cellValue }) => formatHours(cellValue),
      },
      {
        field: 'overtimeHours',
        title: '加班时间',
        minWidth: 100,
        align: 'right',
        formatter: ({ cellValue }) => formatHours(cellValue),
      },
      {
        field: 'overtimePay',
        title: '加班费',
        minWidth: 110,
        align: 'right',
        formatter: ({ cellValue }) => formatMoney(cellValue),
      },
      {
        field: 'amount',
        title: '当日合计',
        minWidth: 110,
        align: 'right',
        formatter: ({ cellValue }) => formatMoney(cellValue),
      },
      {
        field: 'logStatus',
        title: '状态',
        minWidth: 100,
        cellRender: {
          name: 'CellDict',
          props: { type: ERP_LABOR_DICT.WORK_LOG_STATUS },
        },
      },
      {
        title: '操作',
        width: 90,
        fixed: 'right',
        slots: { default: 'actions' },
      },
    ],
    height: 360,
    border: true,
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    proxyConfig: {
      autoLoad: false,
      ajax: {
        query: async ({ page }) => {
          if (!workerId.value) {
            return { list: [], total: 0 };
          }
          return await getWorkerWorkLogPage({
            workerId: workerId.value,
            pageNo: page.currentPage,
            pageSize: page.pageSize,
          });
        },
      },
    },
    toolbarConfig: {
      enabled: false,
    },
  } as VxeTableGridOptions<ErpConstructionLaborApi.WorkLogItem>,
});

/** 改价弹窗：只修改当日记录工价，不回写工人默认工价 */
const [WageModal, wageModalApi] = useVbenModal({
  async onConfirm() {
    if (
      editingWage.value === undefined ||
      editingWage.value === null ||
      Number(editingWage.value) < 0
    ) {
      message.warning('请输入有效的日工价');
      return;
    }
    if (!editingRow.value?.id) {
      return;
    }
    wageModalApi.lock();
    try {
      await updateWorkLogItem({
        id: editingRow.value.id,
        dailyWage: Number(editingWage.value),
        attendanceType: editingRow.value.attendanceType,
        normalHours: editingRow.value.normalHours,
        overtimeHours: editingRow.value.overtimeHours,
        overtimeMultiplier: editingRow.value.overtimeMultiplier,
        remark: editingRow.value.remark,
      });
      await wageModalApi.close();
      message.success('改价成功');
      await gridApi.query();
    } finally {
      wageModalApi.unlock();
    }
  },
  onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      editingRow.value = undefined;
      editingWage.value = undefined;
      return;
    }
    const data = wageModalApi.getData() as ErpConstructionLaborApi.WorkLogItem;
    editingRow.value = data;
    editingWage.value = data?.dailyWage;
  },
});

/** 打开改价弹窗 */
function handleEditWage(row: ErpConstructionLaborApi.WorkLogItem) {
  wageModalApi.setData(row).open();
}

const [Drawer, drawerApi] = useVbenDrawer({
  class: 'w-[1100px]',
  footer: false,
  showCancelButton: false,
  showConfirmButton: false,
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      worker.value = undefined;
      workerId.value = undefined;
      return;
    }
    const data = drawerApi.getData() as ErpConstructionLaborApi.Worker;
    if (!data?.id) {
      return;
    }
    drawerApi.lock();
    try {
      worker.value = await getWorker(data.id);
      workerId.value = data.id;
      await gridApi.query();
    } finally {
      drawerApi.unlock();
    }
  },
});
</script>

<template>
  <Drawer :title="title">
    <div class="flex flex-col gap-4">
      <Descriptions v-if="worker" :column="3" bordered size="small">
        <Descriptions.Item label="工号">
          {{ worker.no || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="姓名">
          {{ worker.name || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="工种">
          {{ worker.workTypeName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="手机号">
          <SensitiveText
            biz-type="WORKER"
            :biz-id="worker.id"
            field="mobile"
            kind="mobile"
            :value="worker.mobile"
            :can-reveal="canRevealSensitive"
            copy-label="手机号"
          />
        </Descriptions.Item>
        <Descriptions.Item label="身份证号">
          <SensitiveText
            biz-type="WORKER"
            :biz-id="worker.id"
            field="idCard"
            kind="idCard"
            :value="worker.idCard"
            :can-reveal="canRevealSensitive"
            copy-label="身份证号"
          />
        </Descriptions.Item>
        <Descriptions.Item label="计薪方式">
          {{ getOptionLabel(WORKER_PAY_MODE_OPTIONS, worker.payMode ?? 'DAILY') }}
        </Descriptions.Item>
        <Descriptions.Item
          v-if="worker.payMode === 'MONTHLY'"
          label="默认月薪（元/月）"
        >
          <span class="tabular-nums">
            {{
              Number(worker.defaultMonthlySalary) > 0
                ? formatMoneyThousand(worker.defaultMonthlySalary)
                : '-'
            }}
          </span>
        </Descriptions.Item>
        <Descriptions.Item v-else label="默认日工价（元/天）">
          <span class="tabular-nums">
            {{
              !(Number(worker.defaultDailyWage) > 0)
                ? '未设置（取工种默认）'
                : formatMoneyThousand(worker.defaultDailyWage)
            }}
          </span>
        </Descriptions.Item>
        <Descriptions.Item
          v-if="worker.payMode !== 'MONTHLY'"
          label="有效日工价（元/天）"
        >
          <span class="tabular-nums">
            {{
              Number(worker.effectiveDailyWage) > 0
                ? formatMoneyThousand(worker.effectiveDailyWage)
                : '未设置'
            }}
          </span>
        </Descriptions.Item>
        <Descriptions.Item label="进场日期">
          {{ toDateString(worker.entryDate) || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="退场日期">
          {{ toDateString(worker.leaveDate) || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="状态">
          <DictTag
            v-if="worker.status !== undefined"
            :type="ERP_LABOR_DICT.WORKER_STATUS"
            :value="worker.status"
          />
        </Descriptions.Item>
        <Descriptions.Item label="开户银行">
          {{ worker.bankName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="开户户名">
          {{ worker.bankAccountName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="银行卡号">
          <SensitiveText
            biz-type="WORKER"
            :biz-id="worker.id"
            field="bankAccount"
            kind="bankAccount"
            :value="worker.bankAccount"
            :can-reveal="canRevealSensitive"
            copy-label="银行卡号"
          />
        </Descriptions.Item>
        <Descriptions.Item label="开户省市">
          {{
            [worker.bankProvince, worker.bankCity].filter(Boolean).join(' / ') ||
            '-'
          }}
        </Descriptions.Item>
        <Descriptions.Item label="开户支行">
          {{ worker.bankBranchName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="联行号">
          <span class="tabular-nums">{{
            formatBankCodeForDisplay(worker.bankUnionNo) || '-'
          }}</span>
        </Descriptions.Item>
        <Descriptions.Item label="备注" :span="3">
          {{ worker.remark || '-' }}
        </Descriptions.Item>
      </Descriptions>

      <Grid table-title="记工记录">
        <template #actions="{ row }">
          <TableAction
            :actions="[
              {
                label: '改价',
                type: 'link',
                auth: ['erp:work-log:update'],
                ifShow: () => row.logStatus === 0 && !row.payrollId,
                onClick: handleEditWage.bind(null, row),
              },
            ]"
          />
        </template>
      </Grid>
    </div>

    <WageModal
      :title="`改价 - ${toDateString(editingRow?.workDate) ?? ''}`"
      class="w-[420px]"
    >
      <div class="mx-4 flex items-center gap-3">
        <span class="shrink-0">日工价（元/天）</span>
        <InputNumber
          v-model:value="editingWage"
          :min="0"
          :precision="2"
          :step="10"
          class="w-40"
          placeholder="请输入日工价"
        />
      </div>
    </WageModal>
  </Drawer>
</template>
