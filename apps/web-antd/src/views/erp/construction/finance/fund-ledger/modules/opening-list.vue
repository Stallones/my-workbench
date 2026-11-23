<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { ref } from 'vue';

import { useVbenModal } from '@vben/common-ui';

import { Button, message, Popconfirm, Table } from 'ant-design-vue';

import {
  deleteAccountOpening,
  getAccountOpeningList,
} from '#/api/erp/construction/finance';

import { formatMoney } from '../../constants';
import { toDateString } from '../../owner-constants';
import OpeningForm from './opening-form.vue';

const emit = defineEmits(['success']);

const loading = ref(false);
const openings = ref<ErpConstructionFinanceApi.FundAccountOpening[]>([]);

const columns: TableColumnsType<ErpConstructionFinanceApi.FundAccountOpening> =
  [
    { title: '付款账户', dataIndex: 'accountName', key: 'accountName' },
    {
      title: '期初日期',
      dataIndex: 'openingDate',
      key: 'openingDate',
      width: 120,
      customRender: ({ text }) => toDateString(text) ?? '-',
    },
    {
      title: '期初余额',
      dataIndex: 'openingBalance',
      key: 'openingBalance',
      width: 140,
    },
    { title: '备注', dataIndex: 'remark', key: 'remark' },
    { title: '操作', key: 'actions', width: 140 },
  ];

/** 加载期初列表 */
async function loadOpenings() {
  loading.value = true;
  try {
    openings.value = await getAccountOpeningList();
  } finally {
    loading.value = false;
  }
}

/** 新增期初 */
function handleCreate() {
  formModalApi.setData({}).open();
}

/** 编辑期初 */
function handleEdit(record: Record<string, any>) {
  formModalApi
    .setData(record as ErpConstructionFinanceApi.FundAccountOpening)
    .open();
}

/** 删除期初 */
async function handleDelete(record: Record<string, any>) {
  const row = record as ErpConstructionFinanceApi.FundAccountOpening;
  if (!row.id) {
    return;
  }
  await deleteAccountOpening(row.id);
  message.success('账户期初删除成功');
  await loadOpenings();
  emit('success');
}

/** 期初保存成功后刷新 */
async function handleSaved() {
  await loadOpenings();
  emit('success');
}

const [Modal, modalApi] = useVbenModal({
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      openings.value = [];
      return;
    }
    modalApi.lock();
    try {
      await loadOpenings();
    } finally {
      modalApi.unlock();
    }
  },
});

const [FormModal, formModalApi] = useVbenModal({
  connectedComponent: OpeningForm,
  destroyOnClose: true,
});

defineExpose({ loadOpenings });
</script>

<template>
  <Modal title="账户期初维护" class="w-2/3" :show-confirm-button="false">
    <FormModal @success="handleSaved" />
    <div class="mb-3 flex justify-end">
      <Button type="primary" @click="handleCreate">新增期初</Button>
    </div>
    <Table
      :columns="columns"
      :data-source="openings"
      :loading="loading"
      :pagination="false"
      row-key="id"
      size="small"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'openingBalance'">
          {{ formatMoney(record.openingBalance) }}
        </template>
        <template v-else-if="column.key === 'actions'">
          <Button type="link" size="small" @click="handleEdit(record)">
            编辑
          </Button>
          <Popconfirm
            title="确认删除该账户期初吗？"
            @confirm="handleDelete(record)"
          >
            <Button type="link" danger size="small">删除</Button>
          </Popconfirm>
        </template>
      </template>
    </Table>
  </Modal>
</template>
