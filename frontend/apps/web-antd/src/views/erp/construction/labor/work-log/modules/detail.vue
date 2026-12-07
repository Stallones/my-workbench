<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';

import { nextTick, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Descriptions } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getWorkLog } from '#/api/erp/construction/labor';
import { DictTag } from '#/components/dict-tag';

import {
  ERP_LABOR_DICT,
  formatHours,
  formatMoney,
  formatMultiplier,
  toDateString,
} from '../../constants';

const workLog = ref<ErpConstructionLaborApi.WorkLog>();

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      { type: 'seq', title: '序号', width: 60 },
      { field: 'workerName', title: '工人', minWidth: 120 },
      { field: 'workTypeName', title: '工种', minWidth: 110 },
      {
        field: 'attendanceType',
        title: '出勤类型',
        minWidth: 100,
        cellRender: {
          name: 'CellDict',
          props: { type: ERP_LABOR_DICT.ATTENDANCE_TYPE },
        },
      },
      {
        field: 'dailyWage',
        title: '日工价（元/天）',
        minWidth: 120,
        align: 'right',
        formatter: ({ cellValue }) => formatMoney(cellValue),
      },
      {
        field: 'normalHours',
        title: '正常工时',
        minWidth: 100,
        align: 'right',
        formatter: ({ cellValue }) => formatHours(cellValue),
      },
      {
        field: 'overtimeHours',
        title: '加班工时',
        minWidth: 100,
        align: 'right',
        formatter: ({ cellValue }) => formatHours(cellValue),
      },
      {
        field: 'unitPrice',
        title: '小时单价',
        minWidth: 110,
        align: 'right',
        formatter: ({ cellValue }) => formatMoney(cellValue),
      },
      {
        field: 'overtimeMultiplier',
        title: '加班倍率',
        minWidth: 100,
        align: 'right',
        formatter: ({ cellValue }) => formatMultiplier(cellValue),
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
      { field: 'remark', title: '备注', minWidth: 150 },
    ],
    height: 320,
    border: true,
    rowConfig: {
      keyField: 'id',
      isHover: false,
    },
    pagerConfig: {
      enabled: false,
    },
    toolbarConfig: {
      enabled: false,
    },
  } as VxeTableGridOptions<ErpConstructionLaborApi.WorkLogItem>,
});

const [Modal, modalApi] = useVbenModal({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      workLog.value = undefined;
      return;
    }
    const data = modalApi.getData() as ErpConstructionLaborApi.WorkLog;
    if (!data || !data.id) {
      return;
    }
    modalApi.lock();
    try {
      workLog.value = await getWorkLog(data.id);
      await nextTick();
      await gridApi.grid.reloadData(workLog.value.items ?? []);
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal
    :title="workLog ? `记工单详情 - ${workLog.no ?? ''}` : '记工单详情'"
    class="w-3/4"
    :show-cancel-button="false"
    :show-confirm-button="false"
  >
    <Descriptions v-if="workLog" :column="3" bordered size="small" class="mb-4">
      <Descriptions.Item label="记工单号">
        {{ workLog.no || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="项目">
        {{ workLog.projectName || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="记工日期">
        {{ toDateString(workLog.workDate) || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="天气">
        {{ workLog.weather || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="状态">
        <DictTag
          v-if="workLog.status !== undefined"
          :type="ERP_LABOR_DICT.WORK_LOG_STATUS"
          :value="workLog.status"
        />
      </Descriptions.Item>
      <Descriptions.Item label="记工员">
        {{ workLog.recorderUserName || '-' }}
      </Descriptions.Item>
      <Descriptions.Item label="合计金额">
        {{ formatMoney(workLog.totalAmount) }}
      </Descriptions.Item>
      <Descriptions.Item label="备注">
        {{ workLog.remark || '-' }}
      </Descriptions.Item>
    </Descriptions>

    <Grid table-title="记工明细" />
  </Modal>
</template>
