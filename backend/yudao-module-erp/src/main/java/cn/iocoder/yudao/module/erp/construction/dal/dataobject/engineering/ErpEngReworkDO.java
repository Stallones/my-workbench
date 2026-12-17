package cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * erp 返工单 DO
 *
 * OWNER 甲方原因可导入月度计量；SELF/SUPPLIER 仅做质量台账与追偿/扣款闭环。
 * deduct_amount 为已登记追偿/扣款累计额，不得超过 total_amount。
 */
@TableName("erp_eng_rework")
@KeySequence("erp_eng_rework_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpEngReworkDO extends BaseDO {

    @TableId
    private Long id;
    /**
     * 单号（FG + 日期 + 流水）
     */
    private String no;
    /**
     * 所属项目编号
     */
    private Long projectId;
    /**
     * 业主合同编号（OWNER 必填）
     */
    private Long contractId;
    /**
     * 责任归属
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.EngReworkLiabilityEnum}
     */
    private String liabilityType;
    /**
     * 责任供应商编号（SUPPLIER 必填）
     */
    private Long supplierId;
    /**
     * 责任班组编号（SELF 可选）
     */
    private Long teamId;
    /**
     * 责任工人编号（SELF 可选）
     */
    private Long workerId;
    /**
     * 返工部位/事项标题
     */
    private String title;
    /**
     * 返工发生日期
     */
    private LocalDate occurDate;
    /**
     * 归属月份 YYYY-MM
     */
    private String periodYm;
    /**
     * 返工核算金额（OWNER 为拟请款金额，其余为质量损失备忘额）
     */
    private BigDecimal totalAmount;
    /**
     * 已关联追偿/扣款金额
     */
    private BigDecimal deductAmount;
    /**
     * 关联扣款/赔款单据类型
     */
    private String deductSourceType;
    /**
     * 关联扣款/赔款单据编号
     */
    private Long deductSourceId;
    /**
     * 责任方展示名称/甲方指令人说明
     */
    private String responsiblePartyName;
    /**
     * 返工原因与处理方案
     */
    private String reason;
    /**
     * 追溯备注
     */
    private String linkedDeductNote;
    /**
     * 状态
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.EngReworkStatusEnum}
     */
    private Integer status;
    /**
     * 导入的月度计量单编号（仅 OWNER 可填）
     */
    private Long measurementId;
    /**
     * 确认时间
     */
    private LocalDateTime confirmTime;
    /**
     * 确认人用户编号
     */
    private Long confirmUserId;
    /**
     * 确认人
     */
    private String confirmedBy;
    /**
     * 备注
     */
    private String remark;

}
