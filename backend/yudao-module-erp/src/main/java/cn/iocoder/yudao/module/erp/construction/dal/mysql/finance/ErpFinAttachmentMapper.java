package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAttachmentDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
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

    default List<ErpFinAttachmentDO> selectListByBizIds(String bizType, Collection<Long> bizIds) {
        if (bizIds == null || bizIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ErpFinAttachmentDO>()
                .eq(ErpFinAttachmentDO::getBizType, bizType)
                .in(ErpFinAttachmentDO::getBizId, bizIds)
                .orderByAsc(ErpFinAttachmentDO::getBizId)
                .orderByAsc(ErpFinAttachmentDO::getId));
    }

    default ErpFinAttachmentDO selectByBizAndUrl(String bizType, Long bizId, String fileUrl) {
        return selectOne(new LambdaQueryWrapperX<ErpFinAttachmentDO>()
                .eq(ErpFinAttachmentDO::getBizType, bizType)
                .eq(ErpFinAttachmentDO::getBizId, bizId)
                .eq(ErpFinAttachmentDO::getFileUrl, fileUrl)
                .orderByAsc(ErpFinAttachmentDO::getId)
                .last("LIMIT 1"));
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
