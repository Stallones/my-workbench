package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerSuppliedInPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerSuppliedInSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockInItemDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * 甲供入库 Service 接口
 *
 * 复用 erp_stock_in，scene=OWNER_SUPPLIED；只记数量、成本恒 0，审核写 90 流水。
 */
public interface ErpOwnerSuppliedInService {

    Long createOwnerSuppliedIn(@Valid ErpOwnerSuppliedInSaveReqVO createReqVO);

    void updateOwnerSuppliedIn(@Valid ErpOwnerSuppliedInSaveReqVO updateReqVO);

    void updateOwnerSuppliedInStatus(Long id, Integer status);

    void deleteOwnerSuppliedIn(List<Long> ids);

    ErpStockInDO getOwnerSuppliedIn(Long id);

    PageResult<ErpStockInDO> getOwnerSuppliedInPage(ErpOwnerSuppliedInPageReqVO pageReqVO);

    List<ErpStockInItemDO> getOwnerSuppliedInItemListByInId(Long inId);

}
