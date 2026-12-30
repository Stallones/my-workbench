<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';

import type { ErpConstructionLogApi } from '#/api/erp/construction/construction-log';

import { computed, ref, watch } from 'vue';

import {
  Button,
  Checkbox,
  Input,
  message,
  Modal,
  Radio,
  Spin,
  Table,
  Tag,
} from 'ant-design-vue';

import { getConstructionLogInboundCandidates } from '#/api/erp/construction/construction-log';

import {
  formatQuantityDisplay,
  getErrorMessage,
  getMaterialSourceTag,
} from '../data';

defineOptions({ name: 'ConstructionLogInboundMaterialPicker' });

const props = defineProps<{
  existingKeys: Set<string>;
  logDate?: string;
  open: boolean;
  projectId?: number;
}>();

const emit = defineEmits<{
  confirm: [items: ErpConstructionLogApi.ConstructionLogInboundCandidate[]];
  'update:open': [open: boolean];
}>();

type Candidate = ErpConstructionLogApi.ConstructionLogInboundCandidate;

const loading = ref(false);
const candidates = ref<Candidate[]>([]);
const sourceFilter = ref<'ALL' | 'OWNER_SUPPLIED_IN' | 'PURCHASE_IN'>('ALL');
const dailyOnly = ref(false);
const keyword = ref('');
const selectedKeys = ref<string[]>([]);

let requestSeq = 0;

function rowKeyOf(record: Partial<Candidate>): string {
  return `${record.sourceBillType ?? ''}:${record.sourceBillItemId ?? ''}`;
}

const selectedCandidates = computed(() => {
  const keySet = new Set(selectedKeys.value);
  return candidates.value.filter((item) => keySet.has(rowKeyOf(item)));
});

const columns: TableColumnsType<Candidate> = [
  { title: '来源', key: 'sourceBillType', width: 76, align: 'center' },
  { title: '入库单号', dataIndex: 'billNo', width: 155 },
  { title: '进场日期', key: 'arrivalDateText', width: 135 },
  { title: '物料名称 / 规格', key: 'materialName', minWidth: 210 },
  { title: '位号', dataIndex: 'positionNo', width: 105 },
  { title: '单位', dataIndex: 'unit', width: 68, align: 'center' },
  { title: '数量', key: 'quantity', width: 88, align: 'right' },
  { title: '质保文件', dataIndex: 'qualityCertStatus', width: 86, align: 'center' },
  { title: '状态', key: 'imported', width: 82, align: 'center' },
];

async function fetchCandidates() {
  if (!props.open || !props.projectId) {
    candidates.value = [];
    return;
  }
  const seq = ++requestSeq;
  loading.value = true;
  try {
    const res = await getConstructionLogInboundCandidates({
      projectId: props.projectId,
      logDate: props.logDate,
      sourceBillType:
        sourceFilter.value === 'ALL' ? undefined : sourceFilter.value,
      dailyOnly: dailyOnly.value,
      keyword: keyword.value.trim() || undefined,
    });
    if (seq !== requestSeq) {
      return;
    }
    candidates.value = res || [];
    const availableKeys = new Set(
      candidates.value
        .filter((item) => !props.existingKeys.has(rowKeyOf(item)))
        .map((item) => rowKeyOf(item)),
    );
    selectedKeys.value = selectedKeys.value.filter((k) =>
      availableKeys.has(k),
    );
  } catch (error: unknown) {
    if (seq === requestSeq) {
      message.error(getErrorMessage(error, '加载入库材料候选项失败'));
    }
  } finally {
    if (seq === requestSeq) {
      loading.value = false;
    }
  }
}

watch(
  () => props.open,
  (isOpen) => {
    if (isOpen) {
      selectedKeys.value = [];
      sourceFilter.value = 'ALL';
      dailyOnly.value = false;
      keyword.value = '';
      void fetchCandidates();
    } else {
      requestSeq += 1;
      candidates.value = [];
      selectedKeys.value = [];
    }
  },
);

function handleSourceFilterChange() {
  void fetchCandidates();
}

function handleConfirm() {
  if (selectedCandidates.value.length === 0) {
    message.warning('请至少勾选一条入库材料明细');
    return;
  }
  emit('confirm', selectedCandidates.value);
  emit('update:open', false);
}

function handleCancel() {
  emit('update:open', false);
}
</script>

<template>
  <Modal
    :open="open"
    title="从已审批入库单勾选导入材料（甲供入库 + 采购入库）"
    width="1020px"
    :mask-closable="false"
    @cancel="handleCancel"
  >
    <div class="flex flex-col gap-3">
      <!-- 筛选栏 -->
      <div class="flex flex-wrap items-center justify-between gap-2">
        <div class="flex flex-wrap items-center gap-3">
          <Radio.Group
            v-model:value="sourceFilter"
            button-style="solid"
            size="small"
            @change="handleSourceFilterChange"
          >
            <Radio.Button value="ALL">全部来源</Radio.Button>
            <Radio.Button value="OWNER_SUPPLIED_IN">甲供入库</Radio.Button>
            <Radio.Button value="PURCHASE_IN">采购入库</Radio.Button>
          </Radio.Group>

          <Checkbox v-model:checked="dailyOnly" @change="fetchCandidates">
            仅看当日到货（{{ logDate || '-' }}）
          </Checkbox>
        </div>

        <div class="flex items-center gap-2">
          <Input.Search
            v-model:value="keyword"
            placeholder="搜索单号 / 名称 / 甲方编码 / 规格 / 位号"
            allow-clear
            size="small"
            class="w-72"
            @search="fetchCandidates"
          />
          <Button size="small" :loading="loading" @click="fetchCandidates">
            刷新
          </Button>
        </div>
      </div>

      <!-- 合并列表 -->
      <Spin :spinning="loading">
        <Table
          size="small"
          bordered
          :columns="columns"
          :data-source="candidates"
          :row-key="rowKeyOf"
          :pagination="{ pageSize: 10, showSizeChanger: true, size: 'small' }"
          :scroll="{ x: 920, y: 400 }"
          :row-selection="{
            selectedRowKeys: selectedKeys,
            onChange: (keys) => {
              selectedKeys = keys.map(String);
            },
            getCheckboxProps: (record: Candidate) => ({
              disabled: existingKeys.has(rowKeyOf(record)),
            }),
          }"
        >
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'sourceBillType'">
              <Tag
                :color="getMaterialSourceTag(record.sourceBillType).color"
                class="mr-0!"
              >
                {{ getMaterialSourceTag(record.sourceBillType).label }}
              </Tag>
            </template>

            <template v-else-if="column.key === 'arrivalDateText'">
              <div class="flex items-center gap-1.5">
                <span :class="record.strikethrough ? 'text-red-600 line-through' : ''">
                  {{ record.arrivalDateText || '-' }}
                </span>
                <Tag
                  v-if="record.isDailyArrival"
                  color="success"
                  class="mr-0! text-[11px]!"
                >
                  当日
                </Tag>
              </div>
            </template>

            <template v-else-if="column.key === 'materialName'">
              <div class="flex flex-col">
                <span
                  class="font-medium"
                  :class="record.strikethrough ? 'text-red-600 line-through' : ''"
                >
                  {{ record.materialName || '-' }}
                </span>
                <span
                  v-if="record.ownerCode || record.spec"
                  class="text-xs text-muted-foreground"
                >
                  <template v-if="record.ownerCode">
                    编码：{{ record.ownerCode }}
                  </template>
                  <template v-if="record.ownerCode && record.spec">
                    ·
                  </template>
                  <template v-if="record.spec">
                    规格：{{ record.spec }}
                  </template>
                </span>
              </div>
            </template>

            <template v-else-if="column.key === 'quantity'">
              <span>{{ formatQuantityDisplay(record.quantity) || '-' }}</span>
            </template>

            <template v-else-if="column.key === 'imported'">
              <Tag
                v-if="existingKeys.has(rowKeyOf(record))"
                color="default"
                class="mr-0!"
              >
                已引入
              </Tag>
              <span v-else class="text-xs text-muted-foreground">可选</span>
            </template>
          </template>
        </Table>
      </Spin>
    </div>

    <template #footer>
      <div class="flex items-center justify-between">
        <span class="text-xs text-muted-foreground">
          已勾选 {{ selectedCandidates.length }} 项（确认后追加到汇总表末尾，不覆盖已有行）
        </span>
        <div class="flex items-center gap-2">
          <Button @click="handleCancel">取消</Button>
          <Button
            type="primary"
            :disabled="selectedCandidates.length === 0"
            @click="handleConfirm"
          >
            确认追加（{{ selectedCandidates.length }}）
          </Button>
        </div>
      </div>
    </template>
  </Modal>
</template>
