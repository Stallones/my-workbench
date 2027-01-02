package cn.iocoder.yudao.module.erp.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.module.erp.construction.framework.mybatis.ErpEncryptTypeHandler;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

/**
 * ERP 结算账户 DO
 *
 * @author 芋道源码
 */
@TableName(value = "erp_account", autoResultMap = true)
@KeySequence("erp_account_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpAccountDO extends BaseDO {

    /**
     * 结算账户编号
     */
    @TableId
    private Long id;
    /**
     * 账户名称
     */
    private String name;
    /**
     * 账户编码
     */
    private String no;
    /**
     * 备注
     */
    private String remark;
    /**
     * 开启状态
     *
     * 枚举 {@link cn.iocoder.yudao.framework.common.enums.CommonStatusEnum}
     */
    private Integer status;
    /**
     * 排序
     */
    private Integer sort;
    /**
     * 是否默认
     */
    private Boolean defaultStatus;
    /**
     * 账户类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.AccountTypeEnum}
     * PUBLIC 银行公户 / PRIVATE 私户（允许负余额，用于老板个人垫付、备用金借支户）
     */
    private String accountType;
    /**
     * 持有人姓名（私户标注，如「老板微信」「财务备用金」「张三借支户」）
     */
    private String holderName;
    /**
     * 开户户名（公户必填，私户选填）
     */
    private String accountHolderName;
    /**
     * 银行账号/卡号（公户必填，私户选填，加密存储）
     */
    @TableField(typeHandler = ErpEncryptTypeHandler.class)
    private String bankAccountNo;
    /**
     * 开户银行名称（公户必填，私户选填）
     */
    private String bankName;
    /**
     * 开户支行全称
     */
    private String bankBranchName;
    /**
     * 开户省份
     */
    private String bankProvince;
    /**
     * 开户城市/区县
     */
    private String bankCity;
    /**
     * 联行号（CNAPS）
     */
    private String bankUnionNo;

}