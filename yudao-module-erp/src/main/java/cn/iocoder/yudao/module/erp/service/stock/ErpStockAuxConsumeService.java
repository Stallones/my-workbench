package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume.ErpStockAuxConsumePageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume.ErpStockAuxConsumeSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockAuxConsumeDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockAuxConsumeItemDO;

import java.util.Collection;
import java.util.List;

/**
 * 乙供辅材核销 Service
 *
 * 只扣 B 料数量账与批次，不写项目成本；A 料一律拒绝。
 */
public interface ErpStockAuxConsumeService {

    Long createAuxConsume(ErpStockAuxConsumeSaveReqVO createReqVO);

    void voidAuxConsume(Long id);

    PageResult<ErpStockAuxConsumeDO> getAuxConsumePage(ErpStockAuxConsumePageReqVO pageReqVO);

    ErpStockAuxConsumeDO getAuxConsume(Long id);

    List<ErpStockAuxConsumeItemDO> getAuxConsumeItemList(Long consumeId);

    List<ErpStockAuxConsumeItemDO> getAuxConsumeItemList(Collection<Long> consumeIds);

}
