package cn.iocoder.yudao.module.erp.construction.dal.dataobject.project;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * erp 合同 DO
 *
 * 业主/补充/采购/分包合同统一使用本表，通过 contractType 区分；
 * 分包合同通过 parentContractId 形成「业主 → 我们 → 分包」两层链。
 */
@TableName("erp_contract")
@KeySequence("erp_contract_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpContractDO extends BaseDO {

    /**
     * 合同编号
     */
    @TableId
    private Long id;
    /**
     * 合同编码
     */
    private String no;
    /**
     * 项目编号
     *
     * 关联 {@link ErpProjectDO#getId()}
     */
    private Long projectId;
    /**
     * 父合同编号
     *
     * 关联 {@link #getId()}，必须属于同一项目
     */
    private Long parentContractId;
    /**
     * 合同类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum}
     */
    private String contractType;
    /**
     * 相对方类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.ContractPartyTypeEnum}
     */
    private String partyType;
    /**
     * 相对方编号
     *
     * 业主时关联 {@link cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO#getId()}
     * 供应商时关联 {@link cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO#getId()}
     */
    private Long partyId;
    /**
     * 合同名称
     */
    private String name;
    /**
     * 合同金额，单位：元
     */
    private BigDecimal contractAmount;
    /**
     * 计价方式
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.ContractPricingMethodEnum}
     */
    private String pricingMethod;
    /**
     * 质保金比例，例如 0.05 表示 5%
     */
    private BigDecimal retentionRate;
    /**
     * 预付款比例，例如 0.10 表示 10%
     */
    private BigDecimal advanceRate;
    /**
     * 是否需要发票
     */
    private Boolean invoiceRequired;
    /**
     * 开始日期
     */
    private LocalDate startDate;
    /**
     * 结束日期
     */
    private LocalDate endDate;
    /**
     * 签订日期
     */
    private LocalDate signDate;
    /**
     * 合同状态
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum}
     */
    private Integer status;
    /**
     * 付款条款
     */
    private String paymentTerms;
    /**
     * 付款账期天数（应收到期日兜底 = 计量日 + paymentDays）
     */
    private Integer paymentDays;
    /**
     * 合同文件地址
     */
    private String fileUrl;
    /**
     * 备注
     */
    private String remark;

}
