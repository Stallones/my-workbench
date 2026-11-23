package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingCategoryCountRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingFacetRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingFilterOptionsRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingSyncRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpPricingItemDO;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * erp 统一口径计价清单 Service 接口
 */
public interface ErpPricingItemService {

    /**
     * 新增合同外计价项
     */
    Long createPricingItem(PricingItemSaveReqVO createReqVO);

    /**
     * 修改计价项（合同内锁定编码/单位/数量/单价/合价，合同外全字段可改）
     */
    void updatePricingItem(PricingItemSaveReqVO updateReqVO);

    /**
     * 删除合同外计价项（合同内或已被引用的禁止删除）
     */
    void deletePricingItem(Long id);

    /**
     * 从指定合同清单同步未入库的 WORK + CONTRACT 项（幂等，只读合同清单）
     */
    PricingSyncRespVO syncFromContractBoq(Long contractId);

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
     * 按 ID 集合查询映射
     */
    Map<Long, ErpPricingItemDO> getPricingItemMap(Collection<Long> ids);

    /**
     * 累加或反冲累计已审定计量数量与金额（下限为 0）
     */
    void accumulateMeasured(Long id, BigDecimal quantityDelta, BigDecimal amountDelta);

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
