package cn.iocoder.yudao.module.erp.dal.mysql.finance;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.SystemBankBranchDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 银行支行/CNAPS 联行号参考字典 Mapper
 */
@Mapper
public interface SystemBankBranchMapper extends BaseMapperX<SystemBankBranchDO> {

    @Select("""
            SELECT DISTINCT bank_name
            FROM system_bank_branch
            WHERE active = true
            ORDER BY bank_name ASC
            """)
    List<String> selectDistinctBankNames();

    @Select("""
            <script>
            SELECT DISTINCT province, city
            FROM system_bank_branch
            WHERE active = true
            <if test="bankName != null and bankName != ''">
              AND bank_name = #{bankName}
            </if>
            ORDER BY province ASC, city ASC
            </script>
            """)
    List<SystemBankBranchDO> selectDistinctRegions(@Param("bankName") String bankName);

    default List<SystemBankBranchDO> selectBranchList(String bankName, String province, String city,
                                                      String keyword, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 50));
        LambdaQueryWrapperX<SystemBankBranchDO> wrapper = new LambdaQueryWrapperX<SystemBankBranchDO>()
                .eq(SystemBankBranchDO::getActive, true)
                .eqIfPresent(SystemBankBranchDO::getBankName, bankName)
                .eqIfPresent(SystemBankBranchDO::getProvince, province)
                .eqIfPresent(SystemBankBranchDO::getCity, city);
        if (StrUtil.isNotBlank(keyword)) {
            wrapper.and(w -> w.like(SystemBankBranchDO::getBranchName, keyword)
                    .or()
                    .likeRight(SystemBankBranchDO::getCnapsCode, keyword));
        }
        wrapper.orderByAsc(SystemBankBranchDO::getBranchName)
                .last("LIMIT " + safeLimit);
        return selectList(wrapper);
    }

}
