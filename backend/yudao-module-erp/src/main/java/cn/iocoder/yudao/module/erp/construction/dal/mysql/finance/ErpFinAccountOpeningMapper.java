package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAccountOpeningDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 账户期初 Mapper
 */
@Mapper
public interface ErpFinAccountOpeningMapper extends BaseMapperX<ErpFinAccountOpeningDO> {

    default ErpFinAccountOpeningDO selectByAccountId(Long accountId) {
        return selectOne(ErpFinAccountOpeningDO::getAccountId, accountId);
    }

    default List<ErpFinAccountOpeningDO> selectListAll() {
        return selectList();
    }

}
