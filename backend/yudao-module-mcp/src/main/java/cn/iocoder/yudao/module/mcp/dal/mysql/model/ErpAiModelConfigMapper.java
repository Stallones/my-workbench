package cn.iocoder.yudao.module.mcp.dal.mysql.model;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelConfigPageReqVO;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * ERP AI 模型配置 Mapper
 */
@Mapper
public interface ErpAiModelConfigMapper extends BaseMapperX<ErpAiModelConfigDO> {

    default PageResult<ErpAiModelConfigDO> selectPage(AiModelConfigPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpAiModelConfigDO>()
                .likeIfPresent(ErpAiModelConfigDO::getName, reqVO.getName())
                .eqIfPresent(ErpAiModelConfigDO::getProvider, reqVO.getProvider())
                .eqIfPresent(ErpAiModelConfigDO::getPurpose, reqVO.getPurpose())
                .eqIfPresent(ErpAiModelConfigDO::getStatus, reqVO.getStatus())
                .orderByDesc(ErpAiModelConfigDO::getIsDefault)
                .orderByDesc(ErpAiModelConfigDO::getId));
    }

    default ErpAiModelConfigDO selectByName(String name) {
        return selectOne(ErpAiModelConfigDO::getName, name);
    }

    default ErpAiModelConfigDO selectDefaultByPurpose(String purpose) {
        return selectOne(new LambdaQueryWrapperX<ErpAiModelConfigDO>()
                .eq(ErpAiModelConfigDO::getPurpose, purpose)
                .eq(ErpAiModelConfigDO::getIsDefault, true));
    }

    default void clearDefaultByPurpose(String purpose) {
        update(null, new LambdaUpdateWrapper<ErpAiModelConfigDO>()
                .eq(ErpAiModelConfigDO::getPurpose, purpose)
                .eq(ErpAiModelConfigDO::getIsDefault, true)
                .set(ErpAiModelConfigDO::getIsDefault, false));
    }

    default ErpAiModelConfigDO selectActiveByPurpose(String purpose, Boolean isDefault) {
        return selectOne(new LambdaQueryWrapperX<ErpAiModelConfigDO>()
                .eq(ErpAiModelConfigDO::getStatus, CommonStatusEnum.ENABLE.getStatus())
                .eq(ErpAiModelConfigDO::getPurpose, purpose)
                .eqIfPresent(ErpAiModelConfigDO::getIsDefault, isDefault)
                .orderByDesc(ErpAiModelConfigDO::getId)
                .last("LIMIT 1"));
    }

    default void clearAllDefaults() {
        update(null, new LambdaUpdateWrapper<ErpAiModelConfigDO>()
                .eq(ErpAiModelConfigDO::getIsDefault, true)
                .set(ErpAiModelConfigDO::getIsDefault, false));
    }

    default ErpAiModelConfigDO selectActiveDefault() {
        return selectOne(new LambdaQueryWrapperX<ErpAiModelConfigDO>()
                .eq(ErpAiModelConfigDO::getStatus, CommonStatusEnum.ENABLE.getStatus())
                .eq(ErpAiModelConfigDO::getIsDefault, true)
                .orderByDesc(ErpAiModelConfigDO::getId)
                .last("LIMIT 1"));
    }

    default ErpAiModelConfigDO selectLatestActive() {
        return selectOne(new LambdaQueryWrapperX<ErpAiModelConfigDO>()
                .eq(ErpAiModelConfigDO::getStatus, CommonStatusEnum.ENABLE.getStatus())
                .orderByDesc(ErpAiModelConfigDO::getId)
                .last("LIMIT 1"));
    }

}
