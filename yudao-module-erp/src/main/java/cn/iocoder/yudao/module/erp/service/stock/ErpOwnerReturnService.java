package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerReturnPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerReturnSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockOutDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockOutItemDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * 甲供退回 Service 接口
 *
 * 复用 erp_stock_out，scene=OWNER_RETURN；只退 A 货主，成本恒 0，审核写 110 流水。
 */
public interface ErpOwnerReturnService {

    Long createOwnerReturn(@Valid ErpOwnerReturnSaveReqVO createReqVO);

    void updateOwnerReturn(@Valid ErpOwnerReturnSaveReqVO updateReqVO);

    void updateOwnerReturnStatus(Long id, Integer status);

    void deleteOwnerReturn(List<Long> ids);

    ErpStockOutDO getOwnerReturn(Long id);

    PageResult<ErpStockOutDO> getOwnerReturnPage(ErpOwnerReturnPageReqVO pageReqVO);

    List<ErpStockOutItemDO> getOwnerReturnItemListByOutId(Long outId);

}
