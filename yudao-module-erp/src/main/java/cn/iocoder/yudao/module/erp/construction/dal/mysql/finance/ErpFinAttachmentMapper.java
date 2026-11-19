package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAttachmentDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 单据附件 Mapper
 */
@Mapper
public interface ErpFinAttachmentMapper extends BaseMapperX<ErpFinAttachmentDO> {

    default List<ErpFinAttachmentDO> selectListByBiz(String bizType, Long bizId) {
        return selectList(new LambdaQueryWrapperX<ErpFinAttachmentDO>()
                .eq(ErpFinAttachmentDO::getBizType, bizType)
                .eq(ErpFinAttachmentDO::getBizId, bizId)
                .orderByAsc(ErpFinAttachmentDO::getId));
    }

    /**
     * 逻辑删除指定单据的全部附件
     *
     * @param bizType 业务类型
     * @param bizId   业务编号
     */
    default void deleteByBiz(String bizType, Long bizId) {
        delete(new LambdaQueryWrapper<ErpFinAttachmentDO>()
                .eq(ErpFinAttachmentDO::getBizType, bizType)
                .eq(ErpFinAttachmentDO::getBizId, bizId));
    }

}
