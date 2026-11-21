<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { nextTick, ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Descriptions } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { getOwnerReceipt } from '#/api/erp/construction/owner-finance';
import { DictTag } from '#/components/dict-tag';

import {
  ERP_OWNER_DICT,
  formatMoney,
  toDateString,
} from '../../owner-constants';

const receipt = ref<ErpConstructionOwnerFinanceApi.OwnerReceipt>();

const [Grid, gridApi] = useVbenVxeGrid({
  gridOptions: {
    columns: [
      { type: 'seq', title: '序号', width: 60 },
      { field: 'receivableNo', title: '应收号', minWidth: 170 },
      {
        field: 'dueDate',
        title: '到期日',
        minWidth: 110,
        formatter: ({ cellValue }) => toDateString(cellValue) ?? '',
      },
      {
        field: 'amount',
        title: '核销金额',
        minWidth: 120,
        align: 'right',
        formatter: ({ cellValue }) => formatMoney(cellValue),
      },
      {
        field: 'status',
        title: '状态',
        minWidth: 100,
        cellRender: {
          name: 'CellDict',
          props: { type: ERP_OWNER_DICT.RECEIPT_ALLOCATION_STATUS },
        },
      },
      { field: 'remark', title: '备注', minWidth: 160 },
    ] as VxeTableGridOptions<ErpConstructionOwnerFinanceApi.ReceiptAllocation>['columns'],
    data: [],
    minHeight: 200,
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
  } as VxeTableGridOptions<ErpConstructionOwnerFinanceApi.ReceiptAllocation>,
});

const [Modal, modalApi] = useVbenModal({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      receipt.value = undefined;
      return;
    }
    const data =
      modalApi.getData() as ErpConstructionOwnerFinanceApi.OwnerReceipt;
    if (!data?.id) {
      return;
    }
    modalApi.lock();
    try {
      receipt.value = await getOwnerReceipt(data.id);
      await nextTick();
      if (gridApi.grid) {
        await gridApi.grid.reloadData(receipt.value.allocations ?? []);
      }
    } finally {
      modalApi.unlock();
    }
  },
});
</script>

<template>
  <Modal
    :title="receipt ? `甲方收款详情 - ${receipt.no}` : '甲方收款详情'"
    class="w-4/5"
    :show-cancel-button="false"
    :show-confirm-button="false"
  >
    <template v-if="receipt">
      <Descriptions :column="3" bordered size="small" class="mb-4">
        <Descriptions.Item label="收款号">
          {{ receipt.no }}
        </Descriptions.Item>
        <Descriptions.Item label="项目">
          {{ receipt.projectName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="合同">
          {{ receipt.contractName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="客户">
          {{ receipt.customerName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="收款类型">
          <DictTag
            :type="ERP_OWNER_DICT.RECEIPT_TYPE"
            :value="receipt.receiptType"
          />
        </Descriptions.Item>
        <Descriptions.Item label="结算方式">
          <DictTag
            :type="ERP_OWNER_DICT.SETTLEMENT_TYPE"
            :value="receipt.settlementType"
          />
        </Descriptions.Item>
        <Descriptions.Item label="收款账户">
          {{ receipt.accountName || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="收款日期">
          {{ toDateString(receipt.receiptDate) || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="银行流水号">
          {{ receipt.bankTxnNo || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="收款毛额">
          {{ formatMoney(receipt.amount) }}
        </Descriptions.Item>
        <Descriptions.Item label="净现金到账">
          {{ formatMoney(receipt.netCashAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="资质扣税">
          {{ formatMoney(receipt.qualTaxDeductAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="资质管理费">
          {{ formatMoney(receipt.qualMgmtFeeAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="已分配">
          {{ formatMoney(receipt.allocatedAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="未分配">
          {{ formatMoney(receipt.unallocatedAmount) }}
        </Descriptions.Item>
        <Descriptions.Item label="状态">
          <DictTag
            :type="ERP_OWNER_DICT.OWNER_RECEIPT_STATUS"
            :value="receipt.status"
          />
        </Descriptions.Item>
        <Descriptions.Item label="过账时间">
          {{ receipt.postedTime || '-' }}
        </Descriptions.Item>
        <Descriptions.Item label="备注">
          {{ receipt.remark || '-' }}
        </Descriptions.Item>
      </Descriptions>
      <Grid table-title="核销明细" />
    </template>
  </Modal>
</template>
