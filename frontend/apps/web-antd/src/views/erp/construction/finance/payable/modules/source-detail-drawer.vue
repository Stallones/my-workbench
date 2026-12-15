<script lang="ts" setup>
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';
import type { ErpConstructionLaborApi } from '#/api/erp/construction/labor';
import type { ErpConstructionMealApi } from '#/api/erp/construction/labor/meal-record';
import type { ErpConstructionMachineApi } from '#/api/erp/construction/machine';
import type { ErpPurchaseInApi } from '#/api/erp/purchase/in';
import type { ErpPurchaseReturnApi } from '#/api/erp/purchase/return';

import { computed, nextTick, ref } from 'vue';

import { useVbenDrawer } from '@vben/common-ui';

import { Descriptions, Image, message, Spin, Tag } from 'ant-design-vue';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import {
  getReimburse,
  getReimburseAttachmentList,
} from '#/api/erp/construction/finance';
import { getPayroll } from '#/api/erp/construction/labor';
import { getMealRecord } from '#/api/erp/construction/labor/meal-record';
import {
  getMachine,
  getMachineSettlement,
  getMachineShift,
} from '#/api/erp/construction/machine';
import { getPurchaseIn } from '#/api/erp/purchase/in';
import { getPurchaseReturn } from '#/api/erp/purchase/return';

import { formatMoney } from '../../constants';
import { toDateString } from '../../owner-constants';
import { getPayableSourceTypeLabel } from '../../payment-helpers';
import {
  getReimburseStatusColor,
  getReimburseStatusLabel,
} from '../../reimburse/data';
import DocFlowTimeline from '../../../shared/doc-flow-timeline.vue';

interface PayableRow extends ErpConstructionFinanceApi.Payable {
  _rowKey?: string;
}

interface PurchaseItemRow {
  id?: number;
  itemCode?: string;
  itemName?: string;
  spec?: string;
  unit?: string;
  count?: number;
  purchasePrice?: number;
  taxPercent?: number;
  taxPrice?: number;
  totalPrice?: number;
  remark?: string;
}

interface SettlementDetailRow
  extends ErpConstructionMachineApi.MachineSettlementItem {
  machinePlate?: string;
  overtimeReason?: string;
  workContent?: string;
}

interface LinkFile {
  label: string;
  url: string;
}

const payload = ref<PayableRow>();
const loading = ref(false);
const payroll = ref<ErpConstructionLaborApi.Payroll>();
const purchaseIn = ref<ErpPurchaseInApi.PurchaseIn>();
const purchaseReturn = ref<ErpPurchaseReturnApi.PurchaseReturn>();
const reimburse = ref<ErpConstructionFinanceApi.Reimburse>();
const reimburseAttachments = ref<
  ErpConstructionFinanceApi.ReimburseAttachment[]
>([]);
const machineShift = ref<ErpConstructionMachineApi.MachineShift>();
const machineSettlement = ref<ErpConstructionMachineApi.MachineSettlement>();
const mealRecord = ref<ErpConstructionMealApi.MealRecord>();
const machinePlate = ref<string>();
const machinePlateMap = ref<Record<number, string>>({});
const settlementRows = ref<SettlementDetailRow[]>([]);

const sourceType = computed(() => payload.value?.sourceType ?? '');
const drawerTitle = computed(() => {
  const sourceName = getPayableSourceTypeLabel(sourceType.value) || '来源单据';
  return `${sourceName}详情${payload.value?.sourceNo ? ` - ${payload.value.sourceNo}` : ''}`;
});

const proofImages = computed(() => reimburse.value?.proofImages ?? []);
const reimburseItems = computed(() => reimburse.value?.items ?? []);

const purchaseFiles = computed<LinkFile[]>(() => {
  const source = purchaseIn.value ?? purchaseReturn.value;
  if (!source) {
    return [];
  }
  const files: LinkFile[] = [];
  if ('invoiceFileUrl' in source && source.invoiceFileUrl) {
    files.push({ label: '发票附件', url: source.invoiceFileUrl });
  }
  if (source.fileUrl) {
    files.push({ label: '单据附件', url: source.fileUrl });
  }
  return files;
});

const [Drawer, drawerApi] = useVbenDrawer({
  appendToMain: true,
  class: 'w-[min(1120px,94vw)]!',
  closeOnClickModal: true,
  showConfirmButton: false,
  contentClass: 'overflow-y-auto p-4',
  async onOpenChange(isOpen: boolean) {
    if (!isOpen) {
      resetState();
      return;
    }
    const data = drawerApi.getData() as PayableRow | undefined;
    if (!data?.sourceId || !data.sourceType) {
      return;
    }
    payload.value = data;
    loading.value = true;
    drawerApi.lock();
    try {
      await loadSourceDetail(data.sourceType, data.sourceId);
    } catch (error) {
      message.error(getErrorMessage(error, '加载来源单据失败'));
    } finally {
      loading.value = false;
      drawerApi.unlock();
    }
  },
});

const payrollGridColumns: VxeTableGridOptions<ErpConstructionLaborApi.PayrollItem>['columns'] =
  [
    { type: 'seq', title: '序号', width: 60 },
    { field: 'workerName', title: '工人', minWidth: 110 },
    { field: 'teamName', title: '班组', minWidth: 110 },
    { field: 'bankName', title: '开户行', minWidth: 130 },
    { field: 'bankAccount', title: '银行卡快照', minWidth: 150 },
    { field: 'projectName', title: '项目', minWidth: 150 },
    { field: 'workTypeName', title: '工种', minWidth: 100 },
    {
      field: 'normalHours',
      title: '正常工时',
      minWidth: 100,
      align: 'right',
    },
    {
      field: 'overtimeHours',
      title: '加班工时',
      minWidth: 100,
      align: 'right',
    },
    {
      field: 'grossAmount',
      title: '应发',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'loanOffsetAmount',
      title: '借支冲销',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'deductionAmount',
      title: '扣款',
      minWidth: 100,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'taxAmount',
      title: '税额',
      minWidth: 100,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'netAmount',
      title: '实发',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    { field: 'remark', title: '备注', minWidth: 140 },
  ];

const purchaseGridColumns: VxeTableGridOptions<PurchaseItemRow>['columns'] = [
  { type: 'seq', title: '序号', width: 60 },
  { field: 'itemCode', title: '材料编码', minWidth: 120 },
  { field: 'itemName', title: '材料名称', minWidth: 150 },
  { field: 'spec', title: '规格型号', minWidth: 120 },
  { field: 'unit', title: '单位', width: 80 },
  {
    field: 'count',
    title: '数量',
    minWidth: 100,
    align: 'right',
  },
  {
    field: 'purchasePrice',
    title: '单价',
    minWidth: 100,
    align: 'right',
    formatter: ({ cellValue }) => formatMoney(cellValue),
  },
  {
    field: 'taxPercent',
    title: '税率',
    minWidth: 90,
    align: 'right',
    formatter: ({ cellValue }) =>
      cellValue === null || cellValue === undefined ? '-' : `${cellValue}%`,
  },
  {
    field: 'taxPrice',
    title: '税额',
    minWidth: 100,
    align: 'right',
    formatter: ({ cellValue }) => formatMoney(cellValue),
  },
  {
    field: 'totalPrice',
    title: '含税金额',
    minWidth: 110,
    align: 'right',
    formatter: ({ cellValue }) => formatMoney(cellValue),
  },
  { field: 'remark', title: '备注', minWidth: 140 },
];

const reimburseItemColumns: VxeTableGridOptions<ErpConstructionFinanceApi.ReimburseItem>['columns'] =
  [
    { type: 'seq', title: '序号', width: 60 },
    { field: 'expenseCategory', title: '费用类型', minWidth: 130 },
    { field: 'projectName', title: '项目', minWidth: 150 },
    { field: 'costCodeName', title: '成本科目', minWidth: 120 },
    {
      field: 'amount',
      title: '金额',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    { field: 'description', title: '说明', minWidth: 180 },
    { field: 'remark', title: '备注', minWidth: 140 },
  ];

const mealItemColumns: VxeTableGridOptions<ErpConstructionMealApi.MealRecordItem>['columns'] =
  [
    { type: 'seq', title: '序号', width: 60 },
    { field: 'workerNo', title: '工号', width: 110 },
    { field: 'workerName', title: '工人姓名', minWidth: 120 },
    { field: 'workTypeName', title: '工种', minWidth: 120 },
    { field: 'mealPortions', title: '份数', width: 90, align: 'right' },
    {
      field: 'unitPrice',
      title: '餐标（元）',
      width: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'amount',
      title: '小计（元）',
      width: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    { field: 'remark', title: '备注', minWidth: 140 },
  ];

const settlementColumns: VxeTableGridOptions<SettlementDetailRow>['columns'] = [
  { field: 'itemTypeName', title: '类型', minWidth: 100 },
  { field: 'projectName', title: '项目', minWidth: 140 },
  { field: 'shiftNo', title: '台班单号', minWidth: 160 },
  {
    title: '机械/车牌',
    minWidth: 180,
    slots: { default: 'machine' },
  },
  {
    field: 'workDate',
    title: '作业日期',
    minWidth: 110,
    formatter: ({ cellValue }) => toDateString(cellValue) ?? '-',
  },
  {
    field: 'shiftDays',
    title: '天数',
    minWidth: 90,
    align: 'right',
  },
  {
    field: 'dailyRate',
    title: '日租',
    minWidth: 110,
    align: 'right',
    formatter: ({ cellValue }) => formatMoney(cellValue),
  },
  {
    field: 'amount',
    title: '金额',
    minWidth: 110,
    align: 'right',
    formatter: ({ cellValue }) => formatMoney(cellValue),
  },
  { field: 'overtimeReason', title: '加班原因', minWidth: 140 },
  { field: 'workContent', title: '作业内容', minWidth: 170 },
  { field: 'description', title: '费用/调整说明', minWidth: 150 },
  { field: 'remark', title: '备注', minWidth: 130 },
];

const [PayrollItemGrid, payrollItemGridApi] = useVbenVxeGrid({
  gridOptions: buildStaticGridOptions(payrollGridColumns),
});
const [PurchaseItemGrid, purchaseItemGridApi] = useVbenVxeGrid({
  gridOptions: buildStaticGridOptions(purchaseGridColumns),
});
const [ReimburseItemGrid, reimburseItemGridApi] = useVbenVxeGrid({
  gridOptions: buildStaticGridOptions(reimburseItemColumns),
});
const [SettlementGrid, settlementGridApi] = useVbenVxeGrid({
  gridOptions: buildStaticGridOptions(settlementColumns),
});
const [MealItemGrid, mealItemGridApi] = useVbenVxeGrid({
  gridOptions: buildStaticGridOptions(mealItemColumns),
});

function buildStaticGridOptions<T extends Record<string, any>>(
  columns: VxeTableGridOptions<T>['columns'],
) {
  return {
    columns,
    data: [],
    minHeight: 180,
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
  } as VxeTableGridOptions<T>;
}

async function loadSourceDetail(type: string, id: number) {
  switch (type) {
    case 'PAYROLL': {
      payroll.value = await getPayroll(id);
      await reloadGrid(payrollItemGridApi, payroll.value.items ?? []);
      break;
    }
    case 'PURCHASE_IN': {
      purchaseIn.value = await getPurchaseIn(id);
      await reloadGrid(purchaseItemGridApi, purchaseIn.value.items ?? []);
      break;
    }
    case 'PURCHASE_RETURN': {
      purchaseReturn.value = await getPurchaseReturn(id);
      await reloadGrid(purchaseItemGridApi, purchaseReturn.value.items ?? []);
      break;
    }
    case 'REIMBURSE': {
      const [detail, attachments] = await Promise.all([
        getReimburse(id),
        getReimburseAttachmentList(id).catch(() => []),
      ]);
      reimburse.value = detail;
      reimburseAttachments.value = attachments ?? [];
      await reloadGrid(reimburseItemGridApi, detail.items ?? []);
      break;
    }
    case 'MACHINE_SHIFT': {
      machineShift.value = await getMachineShift(id);
      if (machineShift.value.machineId) {
        const machine = await getMachine(machineShift.value.machineId).catch(
          () => undefined,
        );
        machinePlate.value = machine?.plateOrSerial;
      }
      break;
    }
    case 'MACHINE_SETTLEMENT': {
      machineSettlement.value = await getMachineSettlement(id);
      await loadSettlementDetails(machineSettlement.value);
      break;
    }
    case 'MEAL_RECORD': {
      mealRecord.value = await getMealRecord(id);
      await reloadGrid(mealItemGridApi, mealRecord.value.items ?? []);
      break;
    }
    default: {
      break;
    }
  }
}

/** 月结明细补齐台班加班/作业内容及机械车牌 */
async function loadSettlementDetails(
  settlement: ErpConstructionMachineApi.MachineSettlement,
) {
  const items = settlement.items ?? [];
  const shiftIds = [
    ...new Set(
      items
        .map((item) => item.shiftId)
        .filter((shiftId): shiftId is number => !!shiftId),
    ),
  ];
  const shifts = await Promise.all(
    shiftIds.map((shiftId) => getMachineShift(shiftId).catch(() => undefined)),
  );
  const shiftMap = new Map(
    shifts
      .filter(
        (shift): shift is ErpConstructionMachineApi.MachineShift => !!shift,
      )
      .map((shift) => [shift.id as number, shift]),
  );
  const machineIds = [
    ...new Set(
      items
        .map((item) => item.machineId)
        .filter((machineId): machineId is number => !!machineId),
    ),
  ];
  const machines = await Promise.all(
    machineIds.map((machineId) => getMachine(machineId).catch(() => undefined)),
  );
  machinePlateMap.value = Object.fromEntries(
    machines
      .filter(
        (machine): machine is ErpConstructionMachineApi.Machine => !!machine,
      )
      .map((machine) => [machine.id as number, machine.plateOrSerial ?? '']),
  );
  settlementRows.value = items.map((item) => {
    const shift = item.shiftId ? shiftMap.get(item.shiftId) : undefined;
    return {
      ...item,
      machineName: item.machineName ?? shift?.machineName,
      machinePlate: item.machineId
        ? machinePlateMap.value[item.machineId]
        : undefined,
      overtimeReason: shift?.overtimeReason,
      workContent: shift?.workContent,
    };
  });
  await reloadGrid(settlementGridApi, settlementRows.value);
}

async function reloadGrid<T extends Record<string, any>>(
  gridApi: { grid?: { reloadData?: (rows: T[]) => Promise<unknown> } },
  rows: T[],
) {
  await nextTick();
  await gridApi.grid?.reloadData?.(rows);
}

function resetState() {
  payload.value = undefined;
  loading.value = false;
  payroll.value = undefined;
  purchaseIn.value = undefined;
  purchaseReturn.value = undefined;
  reimburse.value = undefined;
  reimburseAttachments.value = [];
  machineShift.value = undefined;
  machineSettlement.value = undefined;
  mealRecord.value = undefined;
  machinePlate.value = undefined;
  machinePlateMap.value = {};
  settlementRows.value = [];
}

function getErrorMessage(error: unknown, fallback: string) {
  if (
    error &&
    typeof error === 'object' &&
    'message' in error &&
    typeof error.message === 'string'
  ) {
    return error.message;
  }
  return fallback;
}

function getSettlementMachine(row: SettlementDetailRow) {
  const machineName = row.machineName || row.machineNo || '-';
  return `${machineName}${row.machinePlate ? ` / ${row.machinePlate}` : ''}`;
}
</script>

<template>
  <Drawer :title="drawerTitle">
    <Spin :spinning="loading">
      <DocFlowTimeline
        v-if="payload?.sourceId && payload?.sourceType"
        :doc-id="payload?.sourceId"
        :doc-type="payload?.sourceType"
        @navigate="drawerApi.close()"
      />
      <div v-if="payroll" class="flex flex-col gap-3">
        <Descriptions bordered :column="3" size="small">
          <Descriptions.Item label="工资单号">
            {{ payroll.no }}
          </Descriptions.Item>
          <Descriptions.Item label="工资月份">
            {{ payroll.periodYm }}
          </Descriptions.Item>
          <Descriptions.Item label="状态">
            {{ payroll.status }}
          </Descriptions.Item>
          <Descriptions.Item label="范围">
            {{ payroll.scopeName || payroll.scopeType }}
          </Descriptions.Item>
          <Descriptions.Item label="应发合计">
            {{ formatMoney(payroll.totalGrossAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="实发合计">
            {{ formatMoney(payroll.totalNetAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="已付金额">
            {{ formatMoney(payroll.paidAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="确认时间">
            {{ payroll.confirmTime || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="备注">
            {{ payroll.remark || '-' }}
          </Descriptions.Item>
        </Descriptions>
        <PayrollItemGrid table-title="工人工资明细" />
      </div>

      <div v-else-if="purchaseIn" class="flex flex-col gap-3">
        <Descriptions bordered :column="3" size="small">
          <Descriptions.Item label="采购入库单号">
            {{ purchaseIn.no }}
          </Descriptions.Item>
          <Descriptions.Item label="供应商">
            {{ purchaseIn.supplierName || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="入库日期">
            {{ toDateString(purchaseIn.inTime) || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="项目">
            {{ payload?.projectName || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="采购订单">
            {{ purchaseIn.orderNo || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="含税金额">
            {{ formatMoney(purchaseIn.totalPrice) }}
          </Descriptions.Item>
          <Descriptions.Item label="已付金额">
            {{ formatMoney(purchaseIn.paymentPrice) }}
          </Descriptions.Item>
          <Descriptions.Item label="待付余额">
            {{ formatMoney(purchaseIn.remainingPayableAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="发票类型">
            {{ purchaseIn.invoiceType || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="收票状态">
            {{ purchaseIn.invoiceStatus || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="发票号码">
            {{ purchaseIn.invoiceNo || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="开票日期">
            {{ toDateString(purchaseIn.invoiceDate) || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="车号" :span="2">
            {{ purchaseIn.truckNo || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="备注" :span="3">
            {{ purchaseIn.remark || '-' }}
          </Descriptions.Item>
          <Descriptions.Item
            v-if="purchaseFiles.length"
            label="发票/附件"
            :span="3"
          >
            <div class="flex flex-wrap gap-3">
              <a
                v-for="file in purchaseFiles"
                :key="file.url"
                :href="file.url"
                target="_blank"
                rel="noopener noreferrer"
                class="text-primary hover:underline"
              >
                {{ file.label }}
              </a>
            </div>
          </Descriptions.Item>
        </Descriptions>
        <PurchaseItemGrid table-title="采购入库物料明细" />
      </div>

      <div v-else-if="purchaseReturn" class="flex flex-col gap-3">
        <Descriptions bordered :column="3" size="small">
          <Descriptions.Item label="采购退货单号">
            {{ purchaseReturn.no }}
          </Descriptions.Item>
          <Descriptions.Item label="供应商">
            {{ purchaseReturn.supplierName || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="退货日期">
            {{ toDateString(purchaseReturn.returnTime) || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="项目">
            {{ payload?.projectName || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="采购订单">
            {{ purchaseReturn.orderNo || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="车号">
            {{ purchaseReturn.truckNo || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="含税金额">
            {{ formatMoney(purchaseReturn.totalPrice) }}
          </Descriptions.Item>
          <Descriptions.Item label="已退款">
            {{ formatMoney(purchaseReturn.refundPrice) }}
          </Descriptions.Item>
          <Descriptions.Item label="备注">
            {{ purchaseReturn.remark || '-' }}
          </Descriptions.Item>
          <Descriptions.Item v-if="purchaseFiles.length" label="附件" :span="3">
            <div class="flex flex-wrap gap-3">
              <a
                v-for="file in purchaseFiles"
                :key="file.url"
                :href="file.url"
                target="_blank"
                rel="noopener noreferrer"
                class="text-primary hover:underline"
              >
                {{ file.label }}
              </a>
            </div>
          </Descriptions.Item>
        </Descriptions>
        <PurchaseItemGrid table-title="采购退货物料明细" />
      </div>

      <div v-else-if="reimburse" class="flex flex-col gap-3">
        <Descriptions bordered :column="3" size="small">
          <Descriptions.Item label="报销单号">
            {{ reimburse.no }}
          </Descriptions.Item>
          <Descriptions.Item label="状态">
            <Tag :color="getReimburseStatusColor(reimburse.status)">
              {{ getReimburseStatusLabel(reimburse.status) }}
            </Tag>
          </Descriptions.Item>
          <Descriptions.Item label="消费日期">
            {{
              toDateString(reimburse.expenseDate) ||
              toDateString(reimburse.reimburseDate) ||
              '-'
            }}
          </Descriptions.Item>
          <Descriptions.Item label="报销人">
            {{ reimburse.claimantName || reimburse.applicantName || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="项目">
            {{ reimburse.projectName || '公司公共费用' }}
          </Descriptions.Item>
          <Descriptions.Item label="金额">
            {{ formatMoney(reimburse.amount ?? reimburse.totalAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="审批金额">
            {{ formatMoney(reimburse.approvedAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="已付金额">
            {{ formatMoney(reimburse.paidAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="摘要/事由" :span="3">
            {{ reimburse.summary || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="备注" :span="3">
            {{ reimburse.remark || '-' }}
          </Descriptions.Item>
        </Descriptions>

        <div v-if="proofImages.length">
          <div class="mb-2 text-sm font-medium">支付截图/票据</div>
          <Image.PreviewGroup>
            <div class="flex flex-wrap gap-3">
              <Image
                v-for="url in proofImages"
                :key="url"
                :src="url"
                :width="168"
                :height="168"
                class="rounded-md border border-border object-cover"
              />
            </div>
          </Image.PreviewGroup>
        </div>

        <div
          v-if="reimburseAttachments.length"
          class="rounded-md border border-border bg-muted/40 p-3"
        >
          <div class="mb-2 text-sm font-medium">其他附件</div>
          <div class="flex flex-wrap gap-3">
            <a
              v-for="attachment in reimburseAttachments"
              :key="attachment.id ?? attachment.fileUrl"
              :href="attachment.fileUrl"
              target="_blank"
              rel="noopener noreferrer"
              class="text-primary hover:underline"
            >
              {{ attachment.fileName || '查看附件' }}
            </a>
          </div>
        </div>

        <ReimburseItemGrid
          v-if="reimburseItems.length"
          table-title="报销明细"
        />
      </div>

      <div v-else-if="machineShift" class="flex flex-col gap-3">
        <Descriptions bordered :column="3" size="small">
          <Descriptions.Item label="台班单号">
            {{ machineShift.no }}
          </Descriptions.Item>
          <Descriptions.Item label="项目">
            {{ machineShift.projectName || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="供应商">
            {{ machineShift.supplierName || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="机械">
            {{ machineShift.machineName || machineShift.machineNo || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="车牌/机身号">
            {{ machinePlate || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="合同">
            {{ machineShift.contractNo || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="作业日期">
            {{ toDateString(machineShift.workDate) || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="账期">
            {{ machineShift.periodYm || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="状态">
            {{ machineShift.statusName || machineShift.status }}
          </Descriptions.Item>
          <Descriptions.Item label="台班天数">
            {{ machineShift.shiftDays ?? '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="日租">
            {{ formatMoney(machineShift.dailyRate) }}
          </Descriptions.Item>
          <Descriptions.Item label="台班金额">
            {{ formatMoney(machineShift.amount) }}
          </Descriptions.Item>
          <Descriptions.Item label="机手">
            {{ machineShift.operatorName || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="加班原因">
            {{ machineShift.overtimeReason || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="作业内容">
            {{ machineShift.workContent || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="月结单">
            {{ machineShift.settlementNo || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="备注" :span="2">
            {{ machineShift.remark || '-' }}
          </Descriptions.Item>
        </Descriptions>
      </div>

      <div v-else-if="machineSettlement" class="flex flex-col gap-3">
        <Descriptions bordered :column="3" size="small">
          <Descriptions.Item label="月结单号">
            {{ machineSettlement.no }}
          </Descriptions.Item>
          <Descriptions.Item label="供应商">
            {{ machineSettlement.supplierName || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="账期">
            {{ machineSettlement.periodYm || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="结算日期">
            {{ toDateString(machineSettlement.settleDate) || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="项目">
            {{ machineSettlement.projectName || '跨项目' }}
          </Descriptions.Item>
          <Descriptions.Item label="合同">
            {{ machineSettlement.contractNo || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="台班金额">
            {{ formatMoney(machineSettlement.shiftAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="调整金额">
            {{ formatMoney(machineSettlement.adjustAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="应付金额">
            {{ formatMoney(machineSettlement.payableAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="已付金额">
            {{ formatMoney(machineSettlement.paidAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="未付金额">
            {{ formatMoney(machineSettlement.unpaidAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="状态">
            {{ machineSettlement.statusName || machineSettlement.status }}
          </Descriptions.Item>
          <Descriptions.Item label="备注" :span="3">
            {{ machineSettlement.remark || '-' }}
          </Descriptions.Item>
        </Descriptions>
        <SettlementGrid table-title="机械月结明细">
          <template #machine="{ row }">
            {{ getSettlementMachine(row) }}
          </template>
        </SettlementGrid>
      </div>

      <div v-else-if="mealRecord" class="flex flex-col gap-3">
        <Descriptions bordered :column="3" size="small">
          <Descriptions.Item label="餐费单号">
            {{ mealRecord.no }}
          </Descriptions.Item>
          <Descriptions.Item label="项目">
            {{ mealRecord.projectName || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="用餐日期">
            {{ toDateString(mealRecord.mealDate) || '-' }}
          </Descriptions.Item>
          <Descriptions.Item label="餐次">
            {{ mealRecord.mealTypeName || mealRecord.mealType }}
          </Descriptions.Item>
          <Descriptions.Item label="餐次数">
            {{ mealRecord.mealCount ?? 0 }} 餐
          </Descriptions.Item>
          <Descriptions.Item label="餐标（元）">
            {{ formatMoney(mealRecord.unitPrice) }}
          </Descriptions.Item>
          <Descriptions.Item label="餐费总额">
            {{ formatMoney(mealRecord.totalAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="已付金额">
            {{ formatMoney(mealRecord.paidAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="未付金额">
            {{ formatMoney(mealRecord.unpaidAmount) }}
          </Descriptions.Item>
          <Descriptions.Item label="收款方">
            {{ mealRecord.payeeName || '餐费' }}
          </Descriptions.Item>
          <Descriptions.Item label="备注" :span="2">
            {{ mealRecord.remark || '-' }}
          </Descriptions.Item>
        </Descriptions>
        <MealItemGrid table-title="用餐工人明细" />
      </div>

      <div
        v-else-if="!loading"
        class="rounded-md border border-border bg-muted/40 p-6 text-center text-muted-foreground"
      >
        暂无可展示的来源单据详情
      </div>
    </Spin>
  </Drawer>
</template>
