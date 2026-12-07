package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinLoanOffsetDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 借支冲销 Mapper
 */
@Mapper
public interface ErpFinLoanOffsetMapper extends BaseMapperX<ErpFinLoanOffsetDO> {

    default List<ErpFinLoanOffsetDO> selectListByBiz(String bizType, Long bizId) {
        return selectList(new LambdaQueryWrapperX<ErpFinLoanOffsetDO>()
                .eq(ErpFinLoanOffsetDO::getBizType, bizType)
                .eq(ErpFinLoanOffsetDO::getBizId, bizId)
                .orderByAsc(ErpFinLoanOffsetDO::getId));
    }

    /**
     * 逻辑删除指定业务单据产生的全部冲销明细
     *
     * @param bizType 业务类型
     * @param bizId   业务单据编号
     */
    default void deleteByBiz(String bizType, Long bizId) {
        delete(new LambdaQueryWrapper<ErpFinLoanOffsetDO>()
                .eq(ErpFinLoanOffsetDO::getBizType, bizType)
                .eq(ErpFinLoanOffsetDO::getBizId, bizId));
    }

}
