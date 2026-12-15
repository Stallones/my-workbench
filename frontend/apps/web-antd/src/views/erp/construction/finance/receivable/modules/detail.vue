<script lang="ts" setup>
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Descriptions } from 'ant-design-vue';

import { getReceivable } from '#/api/erp/construction/owner-finance';
import { DictTag } from '#/components/dict-tag';

import {
  ERP_OWNER_DICT,
  formatMoney,
  toDateString,
} from '../../owner-constants';
import DocFlowTimeline from '../../../shared/doc-flow-timeline.vue';

const receivable = ref<ErpConstructionOwnerFinanceApi.Receivable>();

const [Modal, modalApi] = useVbenModal({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      receivable.value = undefined;
      return;
    }
    const data =
      modalApi.getData() as ErpConstructionOwnerFinanceApi.Receivable;
    if (!data?.id) {
      return;
    }
    modalApi.lock();
    try {
      receivable.value = await getReceivable(data.id);
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal
    :title="receivable ? `应收详情 - ${receivable.no}` : '应收详情'"
    class="w-2/3"
    :show-cancel-button="false"
    :show-confirm-button="false"
  >
    <template v-if="receivable">
      <DocFlowTimeline
        :doc-id="receivable.id"
        doc-type="RECEIVABLE"
        @navigate="modalApi.close()"
      />
      <Descriptions :column="3" bordered size="small">
        <Descriptions.Item label="应收号">
          {{ receivable.no }}
        </Descriptions.Item>
        <Descriptions.Item label="项目">
          {{ receivable.projectName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="合同">
          {{ receivable.contractName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="客户">
          {{ receivable.customerName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="来源">
          <DictTag
            :type="ERP_OWNER_DICT.RECEIVABLE_SOURCE_TYPE"
            :value="receivable.sourceType"
          />
        </Descriptions.Item>
        <Descriptions.Item label="来源单号">
          {{ receivable.sourceNo || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="应收日期">
          {{ toDateString(receivable.receivableDate) || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="到期日">
          {{ toDateString(receivable.dueDate) || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="到期日来源">
          <DictTag
            :type="ERP_OWNER_DICT.DUE_DATE_SOURCE"
            :value="receivable.dueDateSource"
          />
        </Descriptions.Item>
        <Descriptions.Item label="应收金额">
          {{ formatMoney(receivable.amount) }}
        </Descriptions.Item>
        <Descriptions.Item label="已收金额">
          {{ formatMoney(receivable.receivedAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="未收金额">
          {{ formatMoney(receivable.unreceivedAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="状态">
          <DictTag
            :type="ERP_OWNER_DICT.RECEIVABLE_STATUS"
            :value="receivable.status"
          />
        </Descriptions.Item>
        <Descriptions.Item label="备注" :span="2">
          {{ receivable.remark || '-' }}
        </Descriptions.Item>
      </Descriptions>
    </template>
  </Modal>
</template>
