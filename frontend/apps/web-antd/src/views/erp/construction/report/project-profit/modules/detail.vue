<script lang="ts" setup>
import type { ErpConstructionReportApi } from '#/api/erp/construction/report';

import { ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Descriptions, Tag } from 'ant-design-vue';

import { getProjectProfit } from '#/api/erp/construction/report';

import { formatMoney } from '../../../finance/constants';
import {
  formatProfitRate,
  getProjectStatusLabel,
  hasResidualStock,
} from '../data';

const record = ref<ErpConstructionReportApi.ProjectProfit>();

/** 金额空值显示 '-' */
function money(value?: null | number | string) {
  if (value === null || value === undefined || value === '') {
    return '-';
  }
  return formatMoney(value);
}

const [Modal, modalApi] = useVbenModal({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      record.value = undefined;
      return;
    }
    const data = modalApi.getData() as
      | ErpConstructionReportApi.ProjectProfit
      | undefined;
    if (!data) {
      return;
    }
    record.value = data;
    if (data.projectId) {
      modalApi.lock();
      try {
        record.value = await getProjectProfit(data.projectId);
      } catch {
        // 下钻接口失败时回退列表行数据
      } finally {
        modalApi.unlock();
      }
    }
  },
});
</script>

<template>
  <Modal
    :title="
      record ? `项目毛利详情 - ${record.projectName ?? ''}` : '项目毛利详情'
    "
    class="w-3/4"
    :show-cancel-button="false"
    :show-confirm-button="false"
  >
    <template v-if="record">
      <div class="mb-3 flex flex-wrap items-center gap-2">
        <Tag color="blue">{{ record.projectNo ?? record.projectId }}</Tag>
        <Tag v-if="record.projectType === 'OVERHEAD'" color="purple">
          公共费用
        </Tag>
        <Tag>{{ getProjectStatusLabel(record.projectStatus) }}</Tag>
        <Tag v-if="record.crossProjectEstimated" color="orange">
          含跨项目按比例估算
        </Tag>
        <Tag v-if="hasResidualStock(record)" color="warning">
          完工项目存在未处置余料
        </Tag>
      </div>
      <Descriptions bordered :column="3" size="small" title="收入侧">
        <Descriptions.Item label="业主合同额">
          {{ money(record.ownerContractAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="累计审定产值">
          {{ money(record.approvedOutputAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="累计扣款与质保金">
          {{ money(record.deductionAndRetentionAmount) }}
        </Descriptions.Item>
      </Descriptions>
      <Descriptions
        class="mt-3"
        bordered
        :column="3"
        size="small"
        title="成本侧（6 类有效成本）"
      >
        <Descriptions.Item label="人工成本">
          {{ money(record.laborCost) }}
        </Descriptions.Item>
        <Descriptions.Item label="材料成本">
          {{ money(record.materialCost) }}
        </Descriptions.Item>
        <Descriptions.Item label="机械成本">
          {{ money(record.machineCost) }}
        </Descriptions.Item>
        <Descriptions.Item label="费用成本">
          {{ money(record.expenseCost) }}
        </Descriptions.Item>
        <Descriptions.Item label="税金">
          {{ money(record.taxCost) }}
        </Descriptions.Item>
        <Descriptions.Item label="其他成本">
          {{ money(record.otherCost) }}
        </Descriptions.Item>
        <Descriptions.Item label="项目总成本">
          <span class="font-semibold">{{ money(record.totalCost) }}</span>
        </Descriptions.Item>
        <Descriptions.Item label="返工损失备忘（非成本）">
          {{ money(record.reworkMemoAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="返工追偿/扣款（附列）">
          {{ money(record.reworkClaimAmount) }}
        </Descriptions.Item>
      </Descriptions>
      <Descriptions
        class="mt-3"
        bordered
        :column="3"
        size="small"
        title="毛利侧"
      >
        <Descriptions.Item label="投入口径毛利">
          {{ money(record.investedGrossProfit) }}
        </Descriptions.Item>
        <Descriptions.Item label="投入口径毛利率">
          {{ formatProfitRate(record.investedGrossProfitRate) }}
        </Descriptions.Item>
        <Descriptions.Item label="期末在库 B 料估值">
          {{ money(record.endingStockValuation) }}
        </Descriptions.Item>
        <Descriptions.Item label="含期末库存参考毛利">
          {{ money(record.referenceGrossProfitWithStock) }}
        </Descriptions.Item>
      </Descriptions>
      <Descriptions
        class="mt-3"
        bordered
        :column="3"
        size="small"
        title="往来与资金"
      >
        <Descriptions.Item label="甲方应收余额">
          {{ money(record.receivableBalance) }}
        </Descriptions.Item>
        <Descriptions.Item label="乙方应付余额">
          {{ money(record.payableBalance) }}
          <Tag v-if="record.payableAllocationEstimated" color="orange">
            含跨项目估算
          </Tag>
        </Descriptions.Item>
        <Descriptions.Item label="净现金流">
          {{ money(record.netCashFlow) }}
        </Descriptions.Item>
        <Descriptions.Item label="项目实收">
          {{ money(record.receivedAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="项目实付">
          {{ money(record.paidAmount) }}
        </Descriptions.Item>
      </Descriptions>
    </template>
  </Modal>
</template>
