package cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * erp 餐费汇总应付单 DO
 *
 * 按 (projectId, payeeName) 批次汇总入应付；退回时解绑子记录并软删除汇总单。
 */
@TableName("erp_meal_settlement")
@KeySequence("erp_meal_settlement_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpMealSettlementDO extends BaseDO {

    /**
     * 餐费汇总单编号
     */
    @TableId
    private Long id;
    /**
     * 餐费汇总单号（CFHZ 前缀）
     */
    private String no;
    /**
     * 项目编号
     */
    private Long projectId;
    /**
     * 收款方名称（空串在财务侧兜底展示为"餐费"）
     */
    private String payeeName;
    /**
     * 用餐开始日期
     */
    private LocalDate startDate;
    /**
     * 用餐结束日期
     */
    private LocalDate endDate;
    /**
     * 包含的餐次记录条数
     */
    private Integer recordCount;
    /**
     * 总餐次/份数
     */
    private Integer mealCount;
    /**
     * 中餐份数
     */
    private Integer lunchCount;
    /**
     * 晚餐份数
     */
    private Integer dinnerCount;
    /**
     * 应付总额（元）
     */
    private BigDecimal totalAmount;
    /**
     * 已付金额（元）
     */
    private BigDecimal paidAmount;
    /**
     * 状态：10 已入应付
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.MealRecordStatusEnum#CONFIRMED}
     */
    private Integer status;
    /**
     * 确认人用户编号
     */
    private Long confirmUserId;
    /**
     * 确认时间
     */
    private LocalDateTime confirmTime;
    /**
     * 备注
     */
    private String remark;

}
