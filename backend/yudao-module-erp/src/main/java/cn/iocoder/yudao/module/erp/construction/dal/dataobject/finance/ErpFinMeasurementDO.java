package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * erp 月度计量单头 DO
 *
 * status: 0 草稿 / 10 已申报 / 20 已审定 / 40 已作废；
 * net_amount = approved_amount - deduction_amount；
 * monthly_retention_rate 在提交时从当月比率快照（小数）。
 */
@TableName("erp_fin_measurement")
@KeySequence("erp_fin_measurement_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinMeasurementDO extends BaseDO {

    /**
     * 计量单编号
     */
    @TableId
    private Long id;
    /**
     * 计量单号，格式 JL + yyyyMMdd + 6 位自增
     */
    private String no;
    /**
     * 项目编号
     */
    private Long projectId;
    /**
     * 合同编号
     */
    private Long contractId;
    /**
     * 期间，格式 yyyy-MM
     */
    private String periodYm;
    /**
     * 计量日期
     */
    private LocalDate measureDate;
    /**
     * 申报金额
     */
    private BigDecimal declaredAmount;
    /**
     * 审定金额
     */
    private BigDecimal approvedAmount;
    /**
     * 本月装新清单工件申报小计
     */
    private BigDecimal newInstallDeclaredAmount;
    /**
     * 本月装新清单工件审定小计
     */
    private BigDecimal newInstallApprovedAmount;
    /**
     * 本月旧件拆除申报小计
     */
    private BigDecimal demolitionDeclaredAmount;
    /**
     * 本月旧件拆除审定小计
     */
    private BigDecimal demolitionApprovedAmount;
    /**
     * 本月签证变更申报小计（可为负）
     */
    private BigDecimal changeVisaDeclaredAmount;
    /**
     * 本月签证变更审定小计（可为负）
     */
    private BigDecimal changeVisaApprovedAmount;
    /**
     * 本月甲方返工申报小计
     */
    private BigDecimal reworkDeclaredAmount;
    /**
     * 本月甲方返工审定小计
     */
    private BigDecimal reworkApprovedAmount;
    /**
     * 预付款扣回
     */
    private BigDecimal deductAdvanceAmount;
    /**
     * 甲供材扣款
     */
    private BigDecimal deductMaterialAmount;
    /**
     * 质保金扣款
     */
    private BigDecimal deductRetentionAmount;
    /**
     * 罚款扣款
     */
    private BigDecimal deductPenaltyAmount;
    /**
     * 其他扣款
     */
    private BigDecimal deductOtherAmount;
    /**
     * 扣款合计
     */
    private BigDecimal deductionAmount;
    /**
     * 计量净额
     */
    private BigDecimal netAmount;
    /**
     * 当月质保金比率快照（小数）
     */
    private BigDecimal monthlyRetentionRate;
    /**
     * 付款计划编号
     */
    private Long paymentPlanId;
    /**
     * 生成的应收编号
     */
    private Long receivableId;
    /**
     * 状态
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.MeasurementStatusEnum}
     */
    private Integer status;
    /**
     * 提交时间
     */
    private LocalDateTime submitTime;
    /**
     * 审定时间
     */
    private LocalDateTime approveTime;
    /**
     * 审定人
     */
    private Long approvedBy;
    /**
     * 审定意见
     */
    private String approveRemark;
    /**
     * 材料消耗过账版本，每次重新过账 +1
     */
    private Integer consumptionPostingVersion;
    /**
     * 备注
     */
    private String remark;

}
