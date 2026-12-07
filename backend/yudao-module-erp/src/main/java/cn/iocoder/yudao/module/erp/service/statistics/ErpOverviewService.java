package cn.iocoder.yudao.module.erp.service.statistics;

import cn.iocoder.yudao.module.erp.controller.admin.statistics.vo.overview.ErpOverviewRespVO;

/**
 * ERP 概览统计 Service 接口
 */
public interface ErpOverviewService {

    /**
     * 获得 ERP 非财务经营概览
     *
     * @param projectId 项目编号（可选）
     * @return 概览数据
     */
    ErpOverviewRespVO getOverview(Long projectId);

}
