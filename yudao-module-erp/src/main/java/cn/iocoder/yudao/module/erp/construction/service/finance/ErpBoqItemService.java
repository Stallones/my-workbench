package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;

/**
 * erp BOQ 清单项 Service 接口
 */
public interface ErpBoqItemService {

    /**
     * 创建 BOQ 清单项
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createBoqItem(@Valid BoqItemSaveReqVO createReqVO);

    /**
     * 更新 BOQ 清单项
     *
     * @param updateReqVO 更新信息
     */
    void updateBoqItem(@Valid BoqItemSaveReqVO updateReqVO);

    /**
     * 删除 BOQ 清单项
     *
     * @param id 编号
     */
    void deleteBoqItem(Long id);

    /**
     * 获得 BOQ 清单项
     *
     * @param id 编号
     * @return 清单项
     */
    BoqItemRespVO getBoqItem(Long id);

    /**
     * 获得 BOQ 清单项分页
     *
     * @param pageReqVO 分页查询
     * @return 清单项分页
     */
    PageResult<BoqItemRespVO> getBoqItemPage(BoqItemPageReqVO pageReqVO);

    /**
     * 获得合同下的清单项列表
     *
     * @param contractId 合同编号
     * @param onlyLeaf   是否只返回叶子项（无启用子项）
     * @param status     状态过滤，可为空
     * @return 清单项列表
     */
    List<BoqItemSimpleRespVO> getBoqItemListByContract(Long contractId, Boolean onlyLeaf, Integer status);

    /**
     * 校验清单项存在
     *
     * @param id 编号
     * @return 清单项
     */
    ErpBoqItemDO validateBoqItemExists(Long id);

    /**
     * 校验清单项可用于计量：存在、启用、属于指定合同/项目且为叶子项
     *
     * @param id         清单项编号
     * @param contractId 合同编号
     * @param projectId  项目编号
     * @return 清单项
     */
    ErpBoqItemDO validateBoqItemMeasurable(Long id, Long contractId, Long projectId);

    /**
     * 校验清单项可用于采购/库存/消耗：存在、启用、MATERIAL、项目一致、合同匹配
     *
     * @param id         清单项编号
     * @param projectId  项目编号
     * @param contractId 合同编号，0 表示项目级材料项
     * @return 清单项
     */
    ErpBoqItemDO validateStockItem(Long id, Long projectId, Long contractId);

    /**
     * 校验清单项可用于项目内消耗：存在、启用、MATERIAL、项目一致、单位齐全；不限合同
     *
     * @param id        清单项编号
     * @param projectId 项目编号
     * @return 清单项
     */
    ErpBoqItemDO validateStockItemForProject(Long id, Long projectId);

    /**
     * 获得项目下可用的 MATERIAL 清单项，供采购/甲供/消耗选择器
     *
     * @param projectId  项目编号
     * @param contractId 合同编号，可为空
     * @param status     状态，可为空
     * @return 材料项列表
     */
    List<BoqItemSimpleRespVO> getMaterialList(Long projectId, Long contractId, Integer status);

    /**
     * 按 id 升序锁定 BOQ 行，供计量审定/作废累计数量使用
     *
     * @param ids 清单项编号集合
     * @return 清单项列表
     */
    List<ErpBoqItemDO> getBoqItemListForUpdate(Collection<Long> ids);

    /**
     * 批量获得 BOQ 清单项
     *
     * @param ids 清单项编号集合
     * @return 清单项列表
     */
    List<ErpBoqItemDO> getBoqItemList(Collection<Long> ids);

}
