package cn.iocoder.yudao.module.erp.construction.service.report;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.report.vo.ProjectProfitPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.report.vo.ProjectProfitRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.report.vo.ProjectProfitSummaryRespVO;

/**
 * erp 项目毛利报表 Service 接口
 *
 * 口径：6 类有效成本（LABOR/MATERIAL/MACHINE/EXPENSE/TAX/OTHER）+ 期末在库 B 料估值；
 * 投入口径毛利 = 累计审定产值 - 项目总成本；含期末库存参考毛利 = 投入口径毛利 + 期末在库 B 料估值。
 */
public interface ErpProjectProfitReportService {

    /**
     * 获得项目毛利报表分页
     *
     * @param pageReqVO 分页与筛选条件
     * @return 项目毛利分页
     */
    PageResult<ProjectProfitRespVO> getProjectProfitPage(ProjectProfitPageReqVO pageReqVO);

    /**
     * 获得单个项目毛利明细
     *
     * @param projectId 项目编号
     * @return 项目毛利
     */
    ProjectProfitRespVO getProjectProfit(Long projectId);

    /**
     * 获得项目毛利报表汇总栏
     *
     * @param reqVO 筛选条件（分页参数忽略）
     * @return 汇总
     */
    ProjectProfitSummaryRespVO getProjectProfitSummary(ProjectProfitPageReqVO reqVO);

}
