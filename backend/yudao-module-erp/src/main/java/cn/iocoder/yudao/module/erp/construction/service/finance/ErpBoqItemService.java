package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.MaterialItemPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.MaterialItemSaveReqVO;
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
     * @deprecated 请按业务场景改用 {@link #validateStockItemForOwnerA} 或
     * {@link #validateStockItemForPurchaseB}
     */
    @Deprecated
    ErpBoqItemDO validateStockItem(Long id, Long projectId, Long contractId);

    /**
     * 校验清单项可用于项目内消耗：存在、启用、MATERIAL、项目一致、单位齐全；不限合同
     *
     * @param id        清单项编号
     * @param projectId 项目编号
     * @return 清单项
     * @deprecated 请改用 {@link #validateStockConsumptionItem}
     */
    @Deprecated
    ErpBoqItemDO validateStockItemForProject(Long id, Long projectId);

    /**
     * 解析清单项的有效库存单位：MATERIAL 取 stockUnit；WORK 取 stockUnit（如空）回退 unit。
     *
     * @param item 清单项
     * @return 有效库存单位
     */
    String resolveEffectiveStockUnit(ErpBoqItemDO item);

    /**
     * 校验清单项可用于甲供 A 料：同项目、启用；WORK 须为叶子且 unit 非空，MATERIAL 须 stockUnit 非空。
     * 合同不强制。
     *
     * @param id        清单项编号
     * @param projectId 项目编号
     * @return 清单项
     */
    ErpBoqItemDO validateStockItemForOwnerA(Long id, Long projectId);

    /**
     * 校验清单项可用于乙供 B 料：同项目、启用；MATERIAL 须 stockUnit 非空，
     * WORK 须为叶子且 unit 非空；合同为 0 表示项目级放宽，否则清单项须为项目级或同合同。
     *
     * @param id         清单项编号
     * @param projectId  项目编号
     * @param contractId 单据合同编号；0 表示不限定合同（项目级放宽）
     * @return 清单项
     */
    ErpBoqItemDO validateStockItemForPurchaseB(Long id, Long projectId, Long contractId);

    /**
     * 校验清单项可用于计量消耗/消耗更正：ownerType=A 走甲供 A 料规则，B 走乙供 B 料规则（项目级放宽）。
     *
     * @param id        清单项编号
     * @param projectId 项目编号
     * @param ownerType 货主类型：A 甲供 / B 乙供
     * @return 清单项
     */
    ErpBoqItemDO validateStockConsumptionItem(Long id, Long projectId, String ownerType);

    /**
     * 获得项目下可用于库存业务的清单项（选品接口）：
     * A 料默认含 WORK 叶子项；B 料默认仅 MATERIAL，includeWork=true 时加入 WORK 叶子项。
     *
     * @param projectId   项目编号
     * @param contractId  合同编号，可为空；传值时 MATERIAL 允许 project 级或同合同，WORK 必须同合同
     * @param ownerType   货主类型：A / B
     * @param includeWork 是否包含 WORK 叶子项，可为空（A 默认 true，B 默认 false）
     * @return 可选清单项列表
     */
    List<BoqItemSimpleRespVO> getStockSelectableList(Long projectId, Long contractId,
                                                     String ownerType, Boolean includeWork);

    /**
     * 获得项目下可用于库存业务的清单项（选品接口）：
     * A 料默认含 WORK 叶子项，并回填已审核甲供入库累计数量与当前可用库存（支持按仓过滤）；
     * B 料默认仅 MATERIAL，includeWork=true 时加入 WORK 叶子项。
     *
     * @param projectId   项目编号
     * @param contractId  合同编号，可为空；传值时 MATERIAL 允许 project 级或同合同，WORK 必须同合同
     * @param ownerType   货主类型：A / B
     * @param includeWork 是否包含 WORK 叶子项，可为空（A 默认 true，B 默认 false）
     * @param warehouseId 现场仓编号，可为空；传入时按仓统计可用库存
     * @return 可选清单项列表
     */
    List<BoqItemSimpleRespVO> getStockSelectableList(Long projectId, Long contractId,
                                                     String ownerType, Boolean includeWork, Long warehouseId);

    /**
     * 获得材料清单分页（仅 MATERIAL）
     *
     * @param pageReqVO 分页查询
     * @return 材料项分页
     */
    PageResult<BoqItemRespVO> getMaterialItemPage(MaterialItemPageReqVO pageReqVO);

    /**
     * 获得材料清单项（含 CONTRACT 工作项与 MATERIAL 材料项，与分页目录一致）
     *
     * @param id 编号
     * @return 物料清单项
     */
    BoqItemRespVO getMaterialItem(Long id);

    /**
     * 创建材料清单项（外部入口仅允许 OWNER_EXTRA）：固定 MATERIAL、parent_id=0、stock_unit=unit、quantity=0、unit_price=0
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createMaterialItem(@Valid MaterialItemSaveReqVO createReqVO);

    /**
     * 创建采购辅材清单项（PURCHASE），仅供采购订单链路内部调用
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createPurchaseMaterialItem(@Valid MaterialItemSaveReqVO createReqVO);

    /**
     * 更新材料清单项（仅 MATERIAL）
     *
     * @param updateReqVO 更新信息
     */
    void updateMaterialItem(@Valid MaterialItemSaveReqVO updateReqVO);

    /**
     * 启用/停用材料清单项（采购辅材仅允许该操作）
     *
     * @param id     编号
     * @param status 状态
     */
    void updateMaterialItemStatus(Long id, Integer status);

    /**
     * 查找或创建合同外甲供材料（OWNER_EXTRA），用于甲供入库手填物料。
     *
     * @param projectId    项目编号
     * @param materialName 材料名称
     * @param spec         规格
     * @param unit         单位
     * @param category     分类，缺省 OTHER
     * @return 清单项
     */
    ErpBoqItemDO findOrCreateOwnerExtraMaterial(Long projectId, String materialName, String spec,
                                                String unit, String category);

    /**
     * 删除材料清单项（仅 MATERIAL）
     *
     * @param id 编号
     */
    void deleteMaterialItem(Long id);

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
