import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpConstructionOwnerFinanceApi } from '#/api/erp/construction/owner-finance';

import { getDictOptions } from '@vben/hooks';

import { getOwnerContractsByProjectId } from '#/api/erp/construction/owner-finance';
import { getProjectSimpleList } from '#/api/erp/construction/project';

import {
  ERP_OWNER_DICT,
  formatMoney,
  formatPercent,
  toDateString,
} from '../owner-constants';

/** 计量业务分类标签 */
export const MEASUREMENT_WORK_CATEGORY_LABELS: Record<
  ErpConstructionOwnerFinanceApi.MeasurementWorkCategory,
  string
> = {
  NEW_INSTALL: '装新清单工件',
  DEMOLITION: '旧件拆除',
  CHANGE_VISA: '每日签证',
  REWORK: '返工计量',
};

/** 计量业务分类标签颜色（Tag） */
export const MEASUREMENT_WORK_CATEGORY_COLORS: Record<
  ErpConstructionOwnerFinanceApi.MeasurementWorkCategory,
  string
> = {
  NEW_INSTALL: 'blue',
  DEMOLITION: 'orange',
  CHANGE_VISA: 'purple',
  REWORK: 'green',
};

/** 计量业务分类选项 */
export const MEASUREMENT_WORK_CATEGORY_OPTIONS = (
  Object.keys(
    MEASUREMENT_WORK_CATEGORY_LABELS,
  ) as ErpConstructionOwnerFinanceApi.MeasurementWorkCategory[]
).map((value) => ({ label: MEASUREMENT_WORK_CATEGORY_LABELS[value], value }));

/** 计量计价来源标签 */
export const MEASUREMENT_PRICING_SOURCE_LABELS: Record<
  ErpConstructionOwnerFinanceApi.MeasurementPricingSource,
  string
> = {
  BOQ: '合同清单价',
  QUOTA: '定额价',
  NEGOTIATED: '协商定价',
};

/** 计量计价来源选项 */
export const MEASUREMENT_PRICING_SOURCE_OPTIONS = (
  Object.keys(
    MEASUREMENT_PRICING_SOURCE_LABELS,
  ) as ErpConstructionOwnerFinanceApi.MeasurementPricingSource[]
).map((value) => ({
  label: MEASUREMENT_PRICING_SOURCE_LABELS[value],
  value,
}));

/** 计量业务分类展示 */
export function getWorkCategoryLabel(
  value?: ErpConstructionOwnerFinanceApi.MeasurementWorkCategory,
) {
  return value ? (MEASUREMENT_WORK_CATEGORY_LABELS[value] ?? value) : '-';
}

/** 计量计价来源展示 */
export function getPricingSourceLabel(
  value?: ErpConstructionOwnerFinanceApi.MeasurementPricingSource,
) {
  return value ? (MEASUREMENT_PRICING_SOURCE_LABELS[value] ?? value) : '-';
}

/** 列表展开行：本月四类构成 */
export interface MeasurementCategorySubtotal {
  key: ErpConstructionOwnerFinanceApi.MeasurementWorkCategory;
  label: string;
  declaredAmount: number;
  approvedAmount: number;
}

/** 计量材料消耗行（表单编辑态，可暂未选择材料） */
export interface MeasurementConsumptionRow {
  itemSource?: string;
  itemId?: number;
  boqItemId?: number;
  ownerType: string;
  warehouseId?: number;
  quantity: number;
  itemCode?: string;
  itemName?: string;
  unit?: string;
  remark?: string;
}

/** 手动录入的计量明细行（装新/拆除） */
export interface MeasurementManualRow {
  _rowKey: number;
  workCategory: 'DEMOLITION' | 'NEW_INSTALL';
  pricingSource: ErpConstructionOwnerFinanceApi.MeasurementPricingSource;
  pricingItemId?: number;
  boqItemId?: number;
  quotaId?: number;
  itemCode?: string;
  itemName?: string;
  spec?: string;
  material?: string;
  unit?: string;
  unitPrice?: number;
  declaredQuantity: number;
  remainingQuantity?: number;
  consumptions: MeasurementConsumptionRow[];
  remark?: string;
}

/** 定额精简项（选价用） */
export interface EngineeringQuotaSimple {
  id: number;
  code?: string;
  name?: string;
  category?: string;
  spec?: string;
  material?: string;
  unit?: string;
  unitPrice?: number;
}

/** 已导入来源单据明细（变更/返工） */
export interface MeasurementSourceDocItem {
  id?: number;
  direction?: number;
  pricingSource?: ErpConstructionOwnerFinanceApi.MeasurementPricingSource;
  itemCode?: string;
  itemName?: string;
  spec?: string;
  material?: string;
  unit?: string;
  quantity?: number; // 来源单工程量（绝对值）
  unitPrice?: number;
  amount?: number; // 带符号金额
  remark?: string;
}

/** 已导入来源单据（变更/返工，整单导入） */
export interface MeasurementSourceDoc {
  id?: number;
  no?: string;
  title?: string;
  periodYm?: string;
  totalAmount?: number;
  items?: MeasurementSourceDocItem[];
}

/** 已导入来源单据的只读行 */
export interface MeasurementImportedRow {
  _rowKey: string;
  orderKey: string;
  orderId?: number;
  sourceDocType: ErpConstructionOwnerFinanceApi.MeasurementSourceDocType;
  sourceDocNo?: string;
  sourceDocTitle?: string;
  pricingSource?: ErpConstructionOwnerFinanceApi.MeasurementPricingSource;
  itemCode?: string;
  itemName?: string;
  spec?: string;
  material?: string;
  unit?: string;
  quantity: number; // 带符号数量（核减为负）
  unitPrice: number;
  amount: number; // 带符号金额
  remark?: string;
}

/** 来源单据行的带符号数量（direction=-1 时取负） */
export function getSignedSourceDocQuantity(
  item: MeasurementSourceDocItem,
): number {
  const quantity = Math.abs(item.quantity ?? 0);
  return item.direction === -1 ? -quantity : quantity;
}

/** 将来源单据展开为只读明细行（表单 Tab3/Tab4 展示用） */
export function flattenSourceDocRows(
  docs: MeasurementSourceDoc[],
  sourceDocType: ErpConstructionOwnerFinanceApi.MeasurementSourceDocType,
): MeasurementImportedRow[] {
  const rows: MeasurementImportedRow[] = [];
  docs.forEach((doc) => {
    const orderKey = `${sourceDocType}-${doc.id ?? doc.no ?? ''}`;
    (doc.items ?? []).forEach((item, index) => {
      const quantity = getSignedSourceDocQuantity(item);
      const unitPrice = item.unitPrice ?? 0;
      rows.push({
        _rowKey: `${orderKey}-${item.id ?? index}`,
        orderKey,
        orderId: doc.id,
        sourceDocType,
        sourceDocNo: doc.no,
        sourceDocTitle: doc.title,
        pricingSource: item.pricingSource,
        itemCode: item.itemCode,
        itemName: item.itemName,
        spec: item.spec,
        material: item.material,
        unit: item.unit,
        quantity,
        unitPrice,
        amount:
          item.amount === undefined || item.amount === null
            ? quantity * unitPrice
            : item.amount,
        remark: item.remark,
      });
    });
  });
  return rows;
}

/** 将计量明细中的来源单据行按来源主单回填为只读单据（草稿编辑用） */
export function groupMeasurementItemsAsSourceDocs(
  items: ErpConstructionOwnerFinanceApi.MeasurementItem[],
  sourceDocType: ErpConstructionOwnerFinanceApi.MeasurementSourceDocType,
): MeasurementSourceDoc[] {
  const docMap = new Map<string, MeasurementSourceDoc>();
  items.forEach((item) => {
    const key = `${sourceDocType}-${item.sourceDocId ?? item.sourceDocNo ?? ''}`;
    let doc = docMap.get(key);
    if (!doc) {
      doc = {
        id: item.sourceDocId,
        no: item.sourceDocNo,
        totalAmount: 0,
        items: [],
      };
      docMap.set(key, doc);
    }
    const declaredQuantity = item.declaredQuantity ?? 0;
    const amount = item.declaredAmount ?? 0;
    doc.items?.push({
      id: item.sourceDocItemId,
      direction: declaredQuantity < 0 ? -1 : 1,
      pricingSource: item.pricingSource,
      itemCode: item.itemCode,
      itemName: item.itemName,
      spec: item.spec,
      material: item.material,
      unit: item.unit,
      quantity: Math.abs(declaredQuantity),
      unitPrice: item.unitPrice ?? 0,
      amount,
      remark: item.remark,
    });
    doc.totalAmount = (doc.totalAmount ?? 0) + amount;
  });
  return [...docMap.values()];
}

let manualRowKeySeed = 0;

/** 生成手动计量行唯一键（表单与子表格共用，避免编辑回填与新增冲突） */
export function nextManualRowKey() {
  manualRowKeySeed += 1;
  return manualRowKeySeed;
}

/** 读取本月分类申报/审定小计（缺省按 0 兜底；无返工金额时隐藏返工列） */
export function getMeasurementCategorySubtotals(
  measurement: ErpConstructionOwnerFinanceApi.Measurement,
): MeasurementCategorySubtotal[] {
  const result: MeasurementCategorySubtotal[] = [
    {
      key: 'NEW_INSTALL',
      label: MEASUREMENT_WORK_CATEGORY_LABELS.NEW_INSTALL,
      declaredAmount: measurement.newInstallDeclaredAmount ?? 0,
      approvedAmount: measurement.newInstallApprovedAmount ?? 0,
    },
    {
      key: 'DEMOLITION',
      label: MEASUREMENT_WORK_CATEGORY_LABELS.DEMOLITION,
      declaredAmount: measurement.demolitionDeclaredAmount ?? 0,
      approvedAmount: measurement.demolitionApprovedAmount ?? 0,
    },
    {
      key: 'CHANGE_VISA',
      label: MEASUREMENT_WORK_CATEGORY_LABELS.CHANGE_VISA,
      declaredAmount: measurement.changeVisaDeclaredAmount ?? 0,
      approvedAmount: measurement.changeVisaApprovedAmount ?? 0,
    },
  ];
  const reworkDeclared = measurement.reworkDeclaredAmount ?? 0;
  const reworkApproved = measurement.reworkApprovedAmount ?? 0;
  if (Math.abs(reworkDeclared) > 1e-6 || Math.abs(reworkApproved) > 1e-6) {
    result.push({
      key: 'REWORK',
      label: MEASUREMENT_WORK_CATEGORY_LABELS.REWORK,
      declaredAmount: measurement.reworkDeclaredAmount ?? 0,
      approvedAmount: measurement.reworkApprovedAmount ?? 0,
    });
  }
  return result;
}

/** 项目合同联动下拉（仅业主/补充且生效） */
function getContractSelectProps(projectId?: number) {
  return {
    api: async () => await getOwnerContractsByProjectId(projectId),
    immediate: false,
    alwaysLoad: true,
    labelField: 'no',
    valueField: 'id',
    allowClear: true,
    showSearch: true,
    placeholder: '请选择甲方合同',
  };
}

/** 列表的搜索表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'projectId',
      label: '项目',
      component: 'ApiSelect',
      componentProps: {
        api: getProjectSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择项目',
      },
    },
    {
      fieldName: 'contractId',
      label: '合同',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['projectId'],
        componentProps: (values) => getContractSelectProps(values.projectId),
      },
      componentProps: getContractSelectProps(),
    },
    {
      fieldName: 'periodYm',
      label: '期间',
      component: 'DatePicker',
      componentProps: {
        picker: 'month',
        format: 'YYYY-MM',
        valueFormat: 'YYYY-MM',
        allowClear: true,
        placeholder: '请选择期间',
      },
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_OWNER_DICT.MEASUREMENT_STATUS, 'number'),
        allowClear: true,
        placeholder: '请选择状态',
      },
    },
    {
      fieldName: 'measureDate',
      label: '计量日期',
      component: 'RangePicker',
      componentProps: {
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        allowClear: true,
        placeholder: ['开始日期', '结束日期'],
      },
    },
  ];
}

/** 列表的字段 */
export function useGridColumns(): VxeTableGridOptions<ErpConstructionOwnerFinanceApi.Measurement>['columns'] {
  return [
    { type: 'expand', width: 50, slots: { content: 'expand_content' } },
    { field: 'no', title: '单号', minWidth: 160, slots: { default: 'no' } },
    { field: 'projectName', title: '项目', minWidth: 170 },
    { field: 'contractName', title: '合同', minWidth: 170 },
    { field: 'periodYm', title: '期间', minWidth: 90 },
    {
      field: 'measureDate',
      title: '计量日期',
      minWidth: 110,
      formatter: ({ cellValue }) => toDateString(cellValue) ?? '',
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
    {
      field: 'deductionAmount',
      title: '扣款合计',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'netAmount',
      title: '净额',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'monthlyRetentionRate',
      title: '当月质保金率',
      minWidth: 120,
      align: 'right',
      formatter: ({ cellValue }) => formatPercent(cellValue),
    },
    {
      field: 'status',
      title: '状态',
      minWidth: 100,
      cellRender: {
        name: 'CellDict',
        props: { type: ERP_OWNER_DICT.MEASUREMENT_STATUS },
      },
    },
    {
      title: '操作',
      width: 320,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}

/** 新增/修改计量的表单 */
export function useMeasurementFormSchema(): VbenFormSchema[] {
  return [
    {
      component: 'Input',
      fieldName: 'id',
      dependencies: {
        triggerFields: [''],
        show: () => false,
      },
    },
    {
      fieldName: 'projectId',
      label: '项目',
      component: 'ApiSelect',
      componentProps: {
        api: getProjectSimpleList,
        labelField: 'name',
        valueField: 'id',
        allowClear: true,
        showSearch: true,
        placeholder: '请选择项目',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'contractId',
      label: '合同',
      component: 'ApiSelect',
      dependencies: {
        triggerFields: ['projectId'],
        componentProps: (values) => getContractSelectProps(values.projectId),
      },
      componentProps: {
        ...getContractSelectProps(),
        placeholder: '请先选择项目',
      },
      rules: 'selectRequired',
    },
    {
      fieldName: 'periodYm',
      label: '期间',
      component: 'DatePicker',
      componentProps: {
        picker: 'month',
        format: 'YYYY-MM',
        valueFormat: 'YYYY-MM',
        placeholder: '请选择期间',
      },
      rules: 'required',
    },
    {
      fieldName: 'measureDate',
      label: '计量日期',
      component: 'DatePicker',
      componentProps: {
        format: 'YYYY-MM-DD',
        valueFormat: 'YYYY-MM-DD',
        placeholder: '请选择计量日期',
      },
      rules: 'required',
    },
    {
      fieldName: 'remark',
      label: '备注',
      component: 'Textarea',
      componentProps: {
        rows: 2,
        placeholder: '请输入备注',
      },
      formItemClass: 'col-span-2',
    },
    {
      fieldName: 'items',
      label: '计量明细',
      component: 'Input',
      formItemClass: 'col-span-2',
    },
  ];
}
