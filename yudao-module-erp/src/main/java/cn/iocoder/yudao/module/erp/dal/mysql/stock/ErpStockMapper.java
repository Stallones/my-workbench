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
        LambdaQueryWrapperX<ErpStockDO> query = new LambdaQueryWrapperX<ErpStockDO>()
                .eqIfPresent(ErpStockDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpStockDO::getWarehouseId, reqVO.getWarehouseId())
                .eqIfPresent(ErpStockDO::getBoqItemId, reqVO.getBoqItemId())
                .eqIfPresent(ErpStockDO::getOwnerType, reqVO.getOwnerType());
        query.in(reqVO.getBoqItemIds() != null && !reqVO.getBoqItemIds().isEmpty(),
                ErpStockDO::getBoqItemId, reqVO.getBoqItemIds());
        query.isNotNull(ErpStockDO::getBoqItemId);
        if (onlyPositive) {
            query.gt(ErpStockDO::getCount, BigDecimal.ZERO);
        }
        query.orderByDesc(ErpStockDO::getId);
        return query;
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