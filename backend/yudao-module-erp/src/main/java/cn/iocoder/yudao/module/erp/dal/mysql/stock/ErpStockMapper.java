package cn.iocoder.yudao.module.erp.dal.mysql.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpProjectStockPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;

/**
 * ERP 产品库存 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ErpStockMapper extends BaseMapperX<ErpStockDO> {

    default PageResult<ErpStockDO> selectProjectPage(ErpProjectStockPageReqVO reqVO) {
        return selectPage(reqVO, buildProjectQuery(reqVO));
    }

    default java.util.List<ErpStockDO> selectProjectList(ErpProjectStockPageReqVO reqVO) {
        return selectList(buildProjectQuery(reqVO));
    }

    private static LambdaQueryWrapperX<ErpStockDO> buildProjectQuery(ErpProjectStockPageReqVO reqVO) {
        boolean onlyPositive = reqVO.getOnlyPositive() == null || reqVO.getOnlyPositive();
        Long effectiveItemId = reqVO.getItemId() != null ? reqVO.getItemId() : reqVO.getBoqItemId();
        LambdaQueryWrapperX<ErpStockDO> query = new LambdaQueryWrapperX<ErpStockDO>()
                .eqIfPresent(ErpStockDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpStockDO::getWarehouseId, reqVO.getWarehouseId())
                .eqIfPresent(ErpStockDO::getItemSource, reqVO.getItemSource())
                .eqIfPresent(ErpStockDO::getItemId, effectiveItemId)
                .eqIfPresent(ErpStockDO::getOwnerType, reqVO.getOwnerType());
        if (reqVO.getPricingItemIds() != null || reqVO.getCatalogIds() != null) {
            boolean hasPricingIds = reqVO.getPricingItemIds() != null && !reqVO.getPricingItemIds().isEmpty();
            boolean hasCatalogIds = reqVO.getCatalogIds() != null && !reqVO.getCatalogIds().isEmpty();
            if (!hasPricingIds && !hasCatalogIds) {
                query.eq(ErpStockDO::getId, -1L);
            } else {
                query.and(w -> {
                    if (hasPricingIds) {
                        w.or(w1 -> w1.eq(ErpStockDO::getItemSource, "PRICING")
                                .in(ErpStockDO::getItemId, reqVO.getPricingItemIds()));
                    }
                    if (hasCatalogIds) {
                        w.or(w2 -> w2.eq(ErpStockDO::getItemSource, "CATALOG")
                                .in(ErpStockDO::getItemId, reqVO.getCatalogIds()));
                    }
                });
            }
        }
        query.isNotNull(ErpStockDO::getItemId);
        if (onlyPositive) {
            query.gt(ErpStockDO::getCount, BigDecimal.ZERO);
        }
        query.orderByDesc(ErpStockDO::getId);
        return query;
    }

    default ErpStockDO selectByItemKeyAndWarehouseIdAndOwnerType(String itemSource, Long itemId,
                                                                 Long warehouseId, String ownerType) {
        return selectOne(new LambdaQueryWrapperX<ErpStockDO>()
                .eq(ErpStockDO::getItemSource, itemSource)
                .eq(ErpStockDO::getItemId, itemId)
                .eq(ErpStockDO::getWarehouseId, warehouseId)
                .eq(ErpStockDO::getOwnerType, ownerType));
    }

    default ErpStockDO selectByItemKeyAndWarehouseIdAndOwnerTypeForUpdate(String itemSource, Long itemId,
                                                                          Long warehouseId, String ownerType) {
        return selectOneForUpdate(new LambdaQueryWrapperX<ErpStockDO>()
                .eq(ErpStockDO::getItemSource, itemSource)
                .eq(ErpStockDO::getItemId, itemId)
                .eq(ErpStockDO::getWarehouseId, warehouseId)
                .eq(ErpStockDO::getOwnerType, ownerType));
    }

    default long selectCountByItemKey(String itemSource, Long itemId) {
        return selectCount(new LambdaQueryWrapperX<ErpStockDO>()
                .eq(ErpStockDO::getItemSource, itemSource)
                .eq(ErpStockDO::getItemId, itemId));
    }

    default long selectCountPositiveByItemKey(String itemSource, Long itemId) {
        return selectCount(new LambdaQueryWrapperX<ErpStockDO>()
                .eq(ErpStockDO::getItemSource, itemSource)
                .eq(ErpStockDO::getItemId, itemId)
                .gt(ErpStockDO::getCount, BigDecimal.ZERO));
    }

    default java.util.List<ErpStockDO> selectListByProjectAndItemSource(Long projectId, Long warehouseId,
                                                                        String ownerType, String itemSource) {
        return selectList(new LambdaQueryWrapperX<ErpStockDO>()
                .eq(ErpStockDO::getProjectId, projectId)
                .eqIfPresent(ErpStockDO::getWarehouseId, warehouseId)
                .eq(ErpStockDO::getOwnerType, ownerType)
                .eq(ErpStockDO::getItemSource, itemSource)
                .gt(ErpStockDO::getCount, BigDecimal.ZERO));
    }

    default ErpStockDO selectByBoqItemIdAndWarehouseIdAndOwnerType(Long boqItemId, Long warehouseId,
                                                                   String ownerType) {
        return selectOne(ErpStockDO::getBoqItemId, boqItemId,
                ErpStockDO::getWarehouseId, warehouseId,
                ErpStockDO::getOwnerType, ownerType);
    }

    default long selectCountByBoqItemId(Long boqItemId) {
        return selectCount(ErpStockDO::getBoqItemId, boqItemId);
    }

    default ErpStockDO selectByBoqItemIdAndWarehouseIdAndOwnerTypeForUpdate(Long boqItemId, Long warehouseId,
                                                                            String ownerType) {
        return selectOneForUpdate(ErpStockDO::getBoqItemId, boqItemId,
                ErpStockDO::getWarehouseId, warehouseId,
                ErpStockDO::getOwnerType, ownerType);
    }

    /**
     * 首次并发建聚合行：INSERT ... ON CONFLICT DO NOTHING，随后再 SELECT ... FOR UPDATE。
     */
    @Insert("INSERT INTO erp_stock (id, product_id, boq_item_id, item_source, item_id, project_id, owner_type, warehouse_id, count, "
            + "creator, create_time, updater, update_time, deleted) "
            + "VALUES (nextval('erp_stock_seq'), NULL, #{boqItemId}, #{itemSource}, #{itemId}, #{projectId}, #{ownerType}, #{warehouseId}, 0, "
            + "'', CURRENT_TIMESTAMP, '', CURRENT_TIMESTAMP, 0) ON CONFLICT DO NOTHING")
    int insertStockIfAbsent(@Param("itemSource") String itemSource,
                            @Param("itemId") Long itemId,
                            @Param("boqItemId") Long boqItemId,
                            @Param("projectId") Long projectId,
                            @Param("ownerType") String ownerType,
                            @Param("warehouseId") Long warehouseId);

    @Insert("INSERT INTO erp_stock (id, product_id, boq_item_id, project_id, owner_type, warehouse_id, count, "
            + "creator, create_time, updater, update_time, deleted) "
            + "VALUES (nextval('erp_stock_seq'), NULL, #{boqItemId}, #{projectId}, #{ownerType}, #{warehouseId}, 0, "
            + "'', CURRENT_TIMESTAMP, '', CURRENT_TIMESTAMP, 0) ON CONFLICT DO NOTHING")
    int insertBoqStockIfAbsent(@Param("boqItemId") Long boqItemId,
                               @Param("projectId") Long projectId,
                               @Param("ownerType") String ownerType,
                               @Param("warehouseId") Long warehouseId);

    default int updateCountIncrement(Long id, BigDecimal count, boolean negativeEnable) {
        LambdaUpdateWrapper<ErpStockDO> updateWrapper = new LambdaUpdateWrapper<ErpStockDO>()
                .eq(ErpStockDO::getId, id);
        if (count.compareTo(BigDecimal.ZERO) > 0) {
            updateWrapper.setSql("count = count + " + count);
        } else if (count.compareTo(BigDecimal.ZERO) < 0) {
            if (!negativeEnable) {
                updateWrapper.ge(ErpStockDO::getCount, count.abs());
            }
            updateWrapper.setSql("count = count - " + count.abs());
        }
        return update(null, updateWrapper);
    }

}