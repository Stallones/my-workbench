package cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngReworkItemDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * erp 返工明细 Mapper
 */
@Mapper
public interface ErpEngReworkItemMapper extends BaseMapperX<ErpEngReworkItemDO> {

    default List<ErpEngReworkItemDO> selectListByReworkId(Long reworkId) {
        return selectList(new LambdaQueryWrapperX<ErpEngReworkItemDO>()
                .eq(ErpEngReworkItemDO::getReworkId, reworkId)
                .orderByAsc(ErpEngReworkItemDO::getId));
    }

    default List<ErpEngReworkItemDO> selectListByReworkIds(Collection<Long> reworkIds) {
        if (reworkIds == null || reworkIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<ErpEngReworkItemDO>()
                .in(ErpEngReworkItemDO::getReworkId, reworkIds)
                .orderByAsc(ErpEngReworkItemDO::getReworkId)
                .orderByAsc(ErpEngReworkItemDO::getId));
    }

    default void deleteByReworkId(Long reworkId) {
        delete(new LambdaQueryWrapper<ErpEngReworkItemDO>()
                .eq(ErpEngReworkItemDO::getReworkId, reworkId));
    }

    /**
     * 统计定额被返工明细引用次数（用于定额删除保护）
     */
    default Long selectCountByQuotaId(Long quotaId) {
        return selectCount(ErpEngReworkItemDO::getQuotaId, quotaId);
    }

    /**
     * 统计合同清单项被返工明细引用次数（用于清单删除保护）
     */
    default Long selectCountByBoqItemId(Long boqItemId) {
        return selectCount(ErpEngReworkItemDO::getBoqItemId, boqItemId);
    }

}
