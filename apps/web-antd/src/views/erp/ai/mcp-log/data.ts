import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpAiApi } from '#/api/erp/ai';

import { formatDateTime } from '@vben/utils';

import { getProjectSimpleList } from '#/api/erp/construction/project';

export const MCP_MODULE_OPTIONS: Array<{
  color: string;
  label: string;
  value: string;
}> = [
  { label: '劳务打卡', value: 'LABOR', color: 'blue' },
  { label: '报销登记', value: 'REIMBURSE', color: 'orange' },
  { label: '采购管理', value: 'PURCHASE', color: 'cyan' },
  { label: '库存管理', value: 'STOCK', color: 'geekblue' },
  { label: '机械租赁', value: 'MACHINE', color: 'purple' },
  { label: '工程管理', value: 'ENG', color: 'lime' },
  { label: '财务只读', value: 'FINANCE_QUERY', color: 'gold' },
  { label: '项目记忆', value: 'MEMORY', color: 'magenta' },
  { label: '主数据', value: 'MASTER', color: 'default' },
  { label: '通用', value: 'GENERAL', color: 'default' },
];

export const MCP_STATUS_OPTIONS: Array<{
  color: string;
  label: string;
  value: string;
}> = [
  { label: '成功', value: 'SUCCESS', color: 'success' },
  { label: '待确认', value: 'NEED_CONFIRM', color: 'processing' },
  { label: '存在歧义', value: 'AMBIGUOUS', color: 'warning' },
  { label: '校验失败', value: 'VALIDATION_ERROR', color: 'orange' },
  { label: '越权拦截', value: 'FORBIDDEN', color: 'error' },
  { label: '执行失败', value: 'FAILED', color: 'error' },
  { label: '命中幂等', value: 'IDEMPOTENT_HIT', color: 'cyan' },
];

export interface BizRouteTarget {
  label: string;
  path: string;
}

/** 业务单据类型 -> 前端 ERP 页面路由映射 */
export const BIZ_ROUTE_MAP: Record<string, BizRouteTarget> = {
  WORK_LOG: { path: '/erp/labor/work-log-detail', label: '工单详情' },
  REIMBURSE: { path: '/erp/reimburse', label: '报销单' },
  PURCHASE_IN: { path: '/erp/purchase/in', label: '采购入库' },
  PURCHASE_ORDER: { path: '/erp/purchase/order', label: '采购订单' },
  DAILY_MEASURE: {
    path: '/erp/engineering/daily-measure',
    label: '每日计量',
  },
  CHANGE_ORDER: { path: '/erp/engineering/change-order', label: '签证变更' },
  OWNER_SUPPLIED_IN: {
    path: '/erp/engineering/owner-supplied-in',
    label: '甲供入库',
  },
  OWNER_RETURN: {
    path: '/erp/engineering/owner-return',
    label: '甲供退回',
  },
  MACHINE_SHIFT: { path: '/erp/machine/shift', label: '台班记录' },
  WORKER: { path: '/erp/labor/worker', label: '工人档案' },
  TEAM: { path: '/erp/labor/team', label: '班组管理' },
  SUPPLIER: { path: '/erp/supplier', label: '供应商' },
  CATALOG: { path: '/erp/purchase/catalog', label: '采购材料目录' },
  PRICING_ITEM: { path: '/erp/engineering/pricing', label: '计价清单' },
  PROJECT: { path: '/erp/project/list', label: '项目台账' },
  MEMORY: { path: '/ai/memory', label: '项目记忆' },
};

export function getModuleMeta(module?: string) {
  return (
    MCP_MODULE_OPTIONS.find((item) => item.value === module) ?? {
      label: module || '-',
      value: module || '',
      color: 'default',
    }
  );
}

export function getMcpStatusMeta(status?: string) {
  return (
    MCP_STATUS_OPTIONS.find((item) => item.value === status) ?? {
      label: status || '-',
      value: status || '',
      color: 'default',
    }
  );
}

export function resolveBizRoute(bizType?: string): BizRouteTarget | undefined {
  if (!bizType) {
    return undefined;
  }
  return BIZ_ROUTE_MAP[bizType.trim().toUpperCase()];
}

export function isImageUrl(url?: string): boolean {
  if (!url) {
    return false;
  }
  return /\.(png|jpe?g|gif|webp|bmp|svg)(\?.*)?$/i.test(url);
}

/** 列表筛选表单 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'createTime',
      label: '调用时间',
      component: 'RangePicker',
      componentProps: {
        showTime: true,
        format: 'YYYY-MM-DD HH:mm:ss',
        valueFormat: 'YYYY-MM-DD HH:mm:ss',
        allowClear: true,
        placeholder: ['开始时间', '结束时间'],
      },
    },
    {
      fieldName: 'projectId',
      label: '归属项目',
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
      fieldName: 'module',
      label: '所属模块',
      component: 'Select',
      componentProps: {
        options: MCP_MODULE_OPTIONS.map(({ label, value }) => ({
          label,
          value,
        })),
        allowClear: true,
        placeholder: '请选择模块',
      },
    },
    {
      fieldName: 'toolName',
      label: '工具名',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '如 erp_schema / erp_query / erp_write',
      },
    },
    {
      fieldName: 'status',
      label: '执行状态',
      component: 'Select',
      componentProps: {
        options: MCP_STATUS_OPTIONS.map(({ label, value }) => ({
          label,
          value,
        })),
        allowClear: true,
        placeholder: '请选择状态',
      },
    },
    {
      fieldName: 'keyword',
      label: '关键字',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '单据号 / 追踪号 / 工具名 / 摘要',
      },
    },
    {
      fieldName: 'onlyNonSuccess',
      label: '仅看异常/拦截',
      component: 'Switch',
      defaultValue: false,
    },
  ];
}

/** 列表表格列 */
export function useGridColumns(): VxeTableGridOptions<ErpAiApi.McpLog>['columns'] {
  return [
    {
      field: 'createTime',
      title: '调用时间',
      width: 170,
      fixed: 'left',
      formatter: ({ cellValue }) => formatDateTime(cellValue) || '-',
    },
    {
      field: 'toolName',
      title: '工具与模块',
      minWidth: 240,
      slots: { default: 'toolAndModule' },
    },
    {
      field: 'projectId',
      title: '归属项目',
      minWidth: 150,
      slots: { default: 'project' },
    },
    {
      field: 'status',
      title: '状态',
      width: 110,
      align: 'center',
      slots: { default: 'status' },
    },
    {
      field: 'responseSummary',
      title: '摘要与告警',
      minWidth: 260,
      slots: { default: 'summary' },
    },
    {
      field: 'bizNo',
      title: '关联单据',
      width: 185,
      slots: { default: 'bizNo' },
    },
    {
      field: 'mediaUrls',
      title: '原图',
      width: 85,
      align: 'center',
      slots: { default: 'mediaCount' },
    },
    {
      field: 'durationMs',
      title: '耗时',
      width: 90,
      align: 'right',
      formatter: ({ cellValue }) =>
        cellValue !== undefined && cellValue !== null ? `${cellValue} ms` : '-',
    },
    {
      title: '操作',
      width: 90,
      fixed: 'right',
      slots: { default: 'actions' },
    },
  ];
}
