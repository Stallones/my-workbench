package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingCategoryCountRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingFacetRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingFilterOptionsRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpPricingItemDO;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * erp 统一口径计价清单 Service 接口（PricingCatalog 单源端口）
 */
public interface ErpPricingItemService {

    /**
     * 已计量实时聚合结果
     */
    record PricingMeasuredSummary(BigDecimal measuredQuantity, BigDecimal measuredAmount) {

        public static final PricingMeasuredSummary ZERO =
                new PricingMeasuredSummary(BigDecimal.ZERO, BigDecimal.ZERO);

    }

    /**
     * 下游单据引用计价清单项的统一解析结果
     */
    record ResolvedPricingItem(ErpPricingItemDO item, boolean contractIn,
                               String legacyPricingSource, String snapshotSpec) {
    }

    /**
     * 新增计价项（CONTRACT_IN / CONTRACT_OUT 统一维护，缺省 CONTRACT_OUT）
     */
    Long createPricingItem(PricingItemSaveReqVO createReqVO);

    /**
     * 修改计价项（未引用全字段可改；已引用锁定商业核心字段）
     */
    void updatePricingItem(PricingItemSaveReqVO updateReqVO);

    /**
     * 删除计价项（已被业务引用的禁止删除）
     */
    void deletePricingItem(Long id);

    /**
     * 获得计价项详情
     */
    PricingItemRespVO getPricingItem(Long id);

    /**
     * 获得计价清单分页
     */
    PageResult<PricingItemRespVO> getPricingItemPage(PricingItemPageReqVO pageReqVO);

    /**
     * 获得启用计价清单精简列表（供计量/变更/返工统一选品）
     */
    List<PricingItemSimpleRespVO> getPricingItemSimpleList(Long projectId, Long contractId,
                                                           String scopeType, String category, String keyword);

    /**
     * 获得多维筛选下拉选项（名称/材质/牌号/连接方式/DN）
     */
    PricingFilterOptionsRespVO getFilterOptions(PricingItemPageReqVO reqVO);

    /**
     * 获得项目/合同/分类维度的条目数量统计（供左侧三级树展示）
     */
    List<PricingCategoryCountRespVO> getCategoryCounts();

    /**
     * 获得指定项目/合同下的多维联动轻量聚合元组（供前端内存实时联动）
     */
    List<PricingFacetRespVO> getFacets(Long projectId, Long contractId);

    /**
     * 校验计价项存在、启用且归属指定项目/合同（兼容 contractId = 0 历史公共项）
     */
    ErpPricingItemDO validatePricingItemUsable(Long id, Long projectId, Long contractId);

    /**
     * 统一解析下游单据引用的计价项（校验启用与归属，并返回 API-1 兼容的 legacyPricingSource 与快照规格）
     */
    ResolvedPricingItem resolveForDocument(Long pricingItemId, Long projectId, Long contractId);

    /**
     * 按 ID 集合查询映射
     */
    Map<Long, ErpPricingItemDO> getPricingItemMap(Collection<Long> ids);

    /**
     * 审批锁内按 pricing_item_id 升序加行锁并实时聚合校验 CONTRACT_IN 装新审定量不超合同数量（DB-1）
     *
     * @param projectId                          项目编号
     * @param contractId                         合同编号
     * @param newInstallQuantitiesByPricingItemId 本次装新明细按计价项汇总的审定数量
     * @return 加锁后的计价项映射
     */
    Map<Long, ErpPricingItemDO> lockAndValidateForMeasurementApproval(
            Long projectId, Long contractId, Map<Long, BigDecimal> newInstallQuantitiesByPricingItemId);

    /**
     * 按 ID 升序锁定计价项行（供计量作废/退回草稿与并发审批串行化）
     */
    void lockPricingItemsInOrder(Collection<Long> pricingItemIds);

    /**
     * 批量实时聚合已审定计量数量与金额：CONTRACT_IN 仅累计 NEW_INSTALL；CONTRACT_OUT 累计 NEW_INSTALL + DEMOLITION
     */
    Map<Long, PricingMeasuredSummary> getMeasuredSummaryMap(
            Collection<Long> pricingItemIds, Map<Long, String> scopeTypeMap);

    /**
     * 拼装计价清单用于下游单据（计量/变更/返工）的规格快照
     */
    static String buildSnapshotSpec(ErpPricingItemDO item) {
        if (item == null) {
            return "";
        }
        if ("STANDARD".equals(item.getSpecMode())) {
            java.util.List<String> parts = new java.util.ArrayList<>(3);
            if (item.getMaterialGrade() != null && !item.getMaterialGrade().isBlank()) {
                parts.add(item.getMaterialGrade());
            } else if (item.getMaterial() != null && !item.getMaterial().isBlank()) {
                parts.add(item.getMaterial());
            }
            if (item.getConnMethod() != null && !item.getConnMethod().isBlank()) {
                parts.add(item.getConnMethod());
            }
            if (item.getDn() != null && !item.getDn().isBlank()) {
                parts.add(item.getDn());
            }
            if (!parts.isEmpty()) {
                return String.join(" ", parts);
            }
        }
        return item.getDescription() != null && !item.getDescription().isBlank()
                ? item.getDescription() : "";
    }

}
