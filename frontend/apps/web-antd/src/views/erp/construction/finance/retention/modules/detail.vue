<script lang="ts" setup>
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Descriptions } from 'ant-design-vue';

import { getRetention } from '#/api/erp/construction/owner-finance';
import { DictTag } from '#/components/dict-tag';

import {
  ERP_OWNER_DICT,
  formatMoney,
  formatPercent,
  toDateString,
} from '../../owner-constants';

const retention = ref<ErpConstructionOwnerFinanceApi.Retention>();

const [Modal, modalApi] = useVbenModal({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      retention.value = undefined;
      return;
    }
    const data = modalApi.getData() as ErpConstructionOwnerFinanceApi.Retention;
    if (!data?.id) {
      return;
    }
    modalApi.lock();
    try {
      retention.value = await getRetention({ id: data.id });
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal
    :title="retention ? `质保金台账详情 - ${retention.no}` : '质保金台账详情'"
    class="w-2/3"
    :show-cancel-button="false"
    :show-confirm-button="false"
  >
    <template v-if="retention">
      <Descriptions :column="3" bordered size="small">
        <Descriptions.Item label="台账号">
          {{ retention.no }}
        </Descriptions.Item>
        <Descriptions.Item label="项目">
          {{ retention.projectName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="合同">
          {{ retention.contractName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="类型">
          <DictTag
            :type="ERP_OWNER_DICT.RETENTION_TYPE"
            :value="retention.retentionType"
          />
        </Descriptions.Item>
        <Descriptions.Item label="状态">
          <DictTag
            :type="ERP_OWNER_DICT.RETENTION_STATUS"
            :value="retention.status"
          />
        </Descriptions.Item>
        <Descriptions.Item label="结算日期">
          {{ toDateString(retention.settledDate) || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="最终结算额">
          {{ formatMoney(retention.finalSettlementAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="合同比例">
          {{ formatPercent(retention.contractRetentionRate) }}
        </Descriptions.Item>
        <Descriptions.Item label="目标金额">
          {{ formatMoney(retention.targetAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="累计已扣">
          {{ formatMoney(retention.retainedAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="累计调整">
          {{ formatMoney(retention.adjustedAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="累计已释放">
          {{ formatMoney(retention.releasedAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="余额">
          {{ formatMoney(retention.balanceAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="备注" :span="2">
          {{ retention.remark || '-' }}
        </Descriptions.Item>
      </Descriptions>
    </template>
  </Modal>
</template>
