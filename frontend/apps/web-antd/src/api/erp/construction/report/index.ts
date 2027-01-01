import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ErpConstructionReportApi {
  /** 项目毛利报表行 */
  export interface ProjectProfit {
    id?: number; // 项目编号（下钻时使用）
    projectId: number; // 项目编号
    projectNo?: string; // 项目编号（业务编号）
    projectName?: string; // 项目名称
    projectType?: 'OVERHEAD' | 'PROJECT'; // 项目类型
    projectStatus?: number; // 项目状态
    ownerContractAmount?: number; // 业主合同额
    approvedOutputAmount?: number; // 累计审定产值
    deductionAndRetentionAmount?: number; // 累计扣款与质保金余额
    laborCost?: number; // 人工成本
    materialCost?: number; // 材料成本
    machineCost?: number; // 机械成本
    expenseCost?: number; // 费用成本
    taxCost?: number; // 税金
    otherCost?: number; // 其他成本
    totalCost?: number; // 项目总成本（6 类有效成本合计）
    investedGrossProfit?: number; // 投入口径毛利
    investedGrossProfitRate?: number; // 投入口径毛利率（小数比率）
    endingStockValuation?: number; // 期末在库 B 料估值
    referenceGrossProfitWithStock?: number; // 含期末库存参考毛利
    leftoverStockWarning?: boolean; // 完工项目仍有期末余料预警
    reworkMemoAmount?: number; // 返工损失备忘额（非成本）
    reworkClaimAmount?: number; // 返工追偿/扣款额（附列）
    receivableBalance?: number; // 甲方应收余额
    payableBalance?: number; // 乙方应付余额
    receivedAmount?: number; // 项目实收
    paidAmount?: number; // 项目实付
    netCashFlow?: number; // 净现金流
    crossProjectEstimated?: boolean; // 含跨项目按比例估算归属
    payableAllocationEstimated?: boolean; // 应付余额含跨项目比例估算
  }

  /** 项目毛利报表分页查询参数 */
  export interface ProjectProfitPageParam extends PageParam {
    projectId?: number;
    projectStatus?: number;
  }

  /** 项目毛利报表汇总（页底兜底栏） */
  export interface ProjectProfitSummary {
    projectCount?: number; // 真实工程项目数（不含 OVERHEAD）
    projectInvestedGrossProfitSubtotal?: number; // 工程项目投入口径毛利小计
    projectReferenceGrossProfitSubtotal?: number; // 工程项目含库存参考毛利小计
    overheadCostTotal?: number; // 公司公共费用合计（OVERHEAD）
    unattributedHistoricalPaymentAmount?: number; // 未归属项目历史采购付款
    totalEndingStockValuation?: number; // 期末在库 B 料估值合计
    totalOwnerContractAmount?: number; // 业主合同额合计
    totalApprovedOutputAmount?: number; // 累计审定产值合计
    totalDeductionAndRetentionAmount?: number; // 累计扣款与质保金余额合计
    totalCost?: number; // 项目总成本合计
    totalReworkMemoAmount?: number; // 返工损失备忘额合计
    totalReworkClaimAmount?: number; // 返工追偿/扣款额合计
    totalInvestedGrossProfit?: number; // 投入口径毛利合计
    totalReferenceGrossProfitWithStock?: number; // 含期末库存参考毛利合计
    totalReceivableBalance?: number; // 甲方应收余额合计
    totalPayableBalance?: number; // 乙方应付余额合计
    totalReceivedAmount?: number; // 项目实收合计
    totalPaidAmount?: number; // 项目实付合计
    totalNetCashFlow?: number; // 净现金流合计
    referenceGrossProfitNote?: string; // 含期末库存参考毛利口径说明
  }

  /** 项目毛利报表分页结果（含未归属历史付款兜底汇总） */
  export interface ProjectProfitPage extends PageResult<ProjectProfit> {
    unattributedHistoricalPaymentAmount?: number; // 未归属项目历史采购付款（平铺字段）
    summary?: ProjectProfitSummary; // 未归属历史付款等汇总
  }
}

/** 查询项目毛利报表分页 */
export function getProjectProfitPage(
  params: ErpConstructionReportApi.ProjectProfitPageParam,
) {
  return requestClient.get<ErpConstructionReportApi.ProjectProfitPage>(
    '/erp/report/project-profit/page',
    { params },
  );
}

/** 查询项目毛利报表汇总栏（未归属历史付款等） */
export function getProjectProfitSummary(
  params: ErpConstructionReportApi.ProjectProfitPageParam,
) {
  return requestClient.get<ErpConstructionReportApi.ProjectProfitSummary>(
    '/erp/report/project-profit/summary',
    { params },
  );
}

/** 查询项目毛利报表行详情（下钻） */
export function getProjectProfit(id: number) {
  return requestClient.get<ErpConstructionReportApi.ProjectProfit>(
    `/erp/report/project-profit/get?id=${id}`,
  );
}

/** 导出项目毛利报表 Excel */
export function exportProjectProfit(
  params: ErpConstructionReportApi.ProjectProfitPageParam,
) {
  return requestClient.download('/erp/report/project-profit/export-excel', {
    params,
  });
}
