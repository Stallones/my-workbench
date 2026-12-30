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
    path: '/erp/stock/owner-supplied-in',
    label: '甲供入库',
  },
  OWNER_RETURN: {
    path: '/erp/stock/owner-return',
    label: '甲供退回',
  },
  CONSTRUCTION_LOG: {
    path: '/erp/engineering/construction-log',
    label: '施工日志',
  },
  MEAL_RECORD: {
    path: '/erp/labor/meal-record',
    label: '餐费台账',
  },
  MEAL_SETTLEMENT: {
    path: '/erp/labor/meal-record',
    label: '餐费汇总单',
  },
  MEASUREMENT: {
    path: '/erp/engineering/measurement',
    label: '月度计量',
  },
  MACHINE_SHIFT: { path: '/erp/machine/shift', label: '台班记录' },
  WORKER: { path: '/erp/labor/worker', label: '工人档案' },
  TEAM: { path: '/erp/labor/team', label: '班组管理' },
  SUPPLIER: { path: '/erp/supplier', label: '供应商' },
  CATALOG: { path: '/erp/purchase/catalog', label: '采购材料目录' },
  PRICING_ITEM: { path: '/erp/engineering/pricing', label: '计价清单' },
  PROJECT: { path: '/erp/project/list', label: '项目台账' },
  CONTRACT: { path: '/erp/project/contract', label: '项目合同' },
  MEMORY: { path: '/ai/memory', label: '项目记忆' },
};

export function resolveBizRoute(bizType?: string): BizRouteTarget | undefined {
  if (!bizType) {
    return undefined;
  }
  return BIZ_ROUTE_MAP[bizType.trim().toUpperCase()];
}
