package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpEngineeringConsumptionDO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpConsumptionPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpProjectStockPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockBatchPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpProjectStockMetricsRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockLedgerRecordPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockSummaryRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockBatchDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockBatchItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockRecordDO;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockConsumptionCorrectCmd;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockPostCmd;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockReverseCmd;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

/**
 * 库存总账写入口
 *
 * 所有采购入/退、甲供入/退、工程量消耗、反冲都必须经此服务；
 * 禁止各单据直接更新 erp_stock / erp_stock_batch / erp_stock_record。
 */
public interface ErpStockLedgerService {

    /**
     * 库存过账（创建批次或按批次 FIFO 扣减），同一事务内完成批次、流水、聚合投影。
     */
    void post(ErpStockPostCmd cmd);

    /**
     * 按原来源单据 + 原过账版本反冲，逐条原批次精确回补。
     */
    void reverse(ErpStockReverseCmd cmd);

    /**
     * 更正已过账消耗行数量：按差额补扣（FIFO/指定批次）或退回该行原消耗批次，
     * 只写 104 更正流水，不重建原 100 流水。
     */
    void correctConsumption(ErpStockConsumptionCorrectCmd cmd);

    /**
     * 查询项目现场仓某材料/货主的可用数量。
     */
    BigDecimal getAvailable(Long projectId, Long warehouseId, String ownerType,
                            String itemSource, Long itemId);

    default BigDecimal getAvailable(Long projectId, Long warehouseId, String ownerType, Long boqItemId) {
        return getAvailable(projectId, warehouseId, ownerType,
                cn.iocoder.yudao.module.erp.enums.stock.ErpStockItemSourceEnum.resolveByOwnerType(ownerType),
                boqItemId);
    }

    // ==================== 查询 ====================

    PageResult<ErpStockDO> getProjectStockPage(ErpProjectStockPageReqVO reqVO);

    /**
     * 项目库存顶部汇总：A/B 在库品种数与 B 料结存估值。
     */
    ErpStockSummaryRespVO getStockSummary(ErpProjectStockPageReqVO reqVO);

    /**
     * 单行物料对账指标：累计入库/退库/消耗与结存估值。
     */
    ErpProjectStockMetricsRespVO getProjectStockMetrics(Long projectId, Long warehouseId,
                                                        String ownerType, String itemSource, Long itemId);

    default ErpProjectStockMetricsRespVO getProjectStockMetrics(Long projectId, Long warehouseId,
                                                                String ownerType, Long boqItemId) {
        return getProjectStockMetrics(projectId, warehouseId, ownerType,
                cn.iocoder.yudao.module.erp.enums.stock.ErpStockItemSourceEnum.resolveByOwnerType(ownerType),
                boqItemId);
    }

    PageResult<ErpStockBatchDO> getBatchPage(ErpStockBatchPageReqVO reqVO);

    ErpStockBatchDO getBatch(Long id);

    List<ErpStockBatchDO> getBatchList(Collection<Long> ids);

    List<ErpStockBatchItemDO> getBatchItemList(Long batchId);

    List<ErpStockBatchItemDO> getBatchItemList(Collection<Long> batchIds);

    PageResult<ErpEngineeringConsumptionDO> getConsumptionPage(ErpConsumptionPageReqVO reqVO);

    PageResult<ErpStockRecordDO> getRecordPage(ErpStockLedgerRecordPageReqVO reqVO);

}
