package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockReconciliationRespVO;

/**
 * 库存对账 Service 接口
 *
 * P1 每次过账后可由定时任务/管理员调用；差异必须告警，禁止静默。
 */
public interface ErpStockReconciliationService {

    ErpStockReconciliationRespVO getReport();

    /**
     * 按有效批次余量重建 erp_stock 聚合投影
     *
     * @return 更新行数
     */
    int rebuildProjection();

}
