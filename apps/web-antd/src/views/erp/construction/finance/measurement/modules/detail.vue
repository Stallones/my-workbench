<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { nextTick, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Descriptions } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getMeasurement } from '#/api/erp/construction/owner-finance';
import { DictTag } from '#/components/dict-tag';

import {
  ERP_OWNER_DICT,
  formatMoney,
  formatPercent,
  toDateString,
} from '../../owner-constants';

const measurement = ref<ErpConstructionOwnerFinanceApi.Measurement>();

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      { type: 'seq', title: '序号', width: 60 },
      { field: 'itemCode', title: '清单编码', minWidth: 120 },
      { field: 'itemName', title: '清单名称', minWidth: 180 },
      { field: 'unit', title: '单位', minWidth: 70 },
      {
        field: 'declaredQuantity',
        title: '申报数量',
        minWidth: 110,
        align: 'right',
      },
      {
        field: 'approvedQuantity',
        title: '审定数量',
        minWidth: 110,
        align: 'right',
      },
      {
        field: 'unitPrice',
        title: '单价',
        minWidth: 110,
        align: 'right',
        formatter: ({ cellValue }) => formatMoney(cellValue),
      },
      {
        field: 'declaredAmount',
        title: '申报金额',
        minWidth: 120,
        align: 'right',
        formatter: ({ cellValue }) => formatMoney(cellValue),
      },
      {
        field: 'approvedAmount',
        title: '审定金额',
        minWidth: 120,
        align: 'right',
        formatter: ({ cellValue }) => formatMoney(cellValue),
      },
      { field: 'remark', title: '备注', minWidth: 150 },
    ] as VxeTableGridOptions<ErpConstructionOwnerFinanceApi.MeasurementItem>['columns'],
    data: [],
    minHeight: 220,
    border: true,
    rowConfig: {
      keyField: 'id',
      isHover: true,
    },
    pagerConfig: {
      enabled: false,
    },
    toolbarConfig: {
      enabled: false,
    },
  } as VxeTableGridOptions<ErpConstructionOwnerFinanceApi.MeasurementItem>,
});

const [Modal, modalApi] = useVbenModal({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      measurement.value = undefined;
      return;
    }
    const data =
      modalApi.getData() as ErpConstructionOwnerFinanceApi.Measurement;
    if (!data?.id) {
      return;
    }
    modalApi.lock();
    try {
      measurement.value = await getMeasurement(data.id);
      await nextTick();
      if (gridApi.grid) {
        await gridApi.grid.reloadData(measurement.value.items ?? []);
      }
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal
    :title="measurement ? `计量单详情 - ${measurement.no}` : '计量单详情'"
    class="w-4/5"
    :show-cancel-button="false"
    :show-confirm-button="false"
  >
    <template v-if="measurement">
      <Descriptions :column="3" bordered size="small" class="mb-4">
        <Descriptions.Item label="计量单号">
          {{ measurement.no }}
        </Descriptions.Item>
        <Descriptions.Item label="项目">
          {{ measurement.projectName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="合同">
          {{ measurement.contractName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="期间">
          {{ measurement.periodYm }}
        </Descriptions.Item>
        <Descriptions.Item label="计量日期">
          {{ toDateString(measurement.measureDate) || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="状态">
          <DictTag
            :type="ERP_OWNER_DICT.MEASUREMENT_STATUS"
            :value="measurement.status"
          />
        </Descriptions.Item>
        <Descriptions.Item label="申报金额">
          {{ formatMoney(measurement.declaredAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="审定金额">
          {{ formatMoney(measurement.approvedAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="当月质保金率">
          {{ formatPercent(measurement.monthlyRetentionRate) }}
        </Descriptions.Item>
        <Descriptions.Item label="扣预付款">
          {{ formatMoney(measurement.deductAdvanceAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="扣甲供材">
          {{ formatMoney(measurement.deductMaterialAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="扣质保金">
          {{ formatMoney(measurement.deductRetentionAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="扣罚款">
          {{ formatMoney(measurement.deductPenaltyAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="其他扣款">
          {{ formatMoney(measurement.deductOtherAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="扣款合计">
          {{ formatMoney(measurement.deductionAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="净额">
          {{ formatMoney(measurement.netAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="应收编号">
          {{ measurement.receivableId || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="审定意见" :span="2">
          {{ measurement.approveRemark || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="备注" :span="3">
          {{ measurement.remark || '-' }}
        </Descriptions.Item>
      </Descriptions>

      <Grid table-title="计量明细" />
    </template>
  </Modal>
</template>
