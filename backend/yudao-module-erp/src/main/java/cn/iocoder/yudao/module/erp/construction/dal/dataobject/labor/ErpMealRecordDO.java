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
 * erp 餐费统计主表 DO
 *
 * 同一项目 × 日期 × 餐次（LUNCH/DINNER）唯一（deleted = 0）。
 */
@TableName("erp_meal_record")
@KeySequence("erp_meal_record_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpMealRecordDO extends BaseDO {

    /**
     * 餐费记录编号
     */
    @TableId
    private Long id;
    /**
     * 单号（CF 前缀）
     */
    private String no;
    /**
     * 项目编号
     */
    private Long projectId;
    /**
     * 用餐日期
     */
    private LocalDate mealDate;
    /**
     * 餐次：LUNCH 中餐 / DINNER 晚餐
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.MealTypeEnum}
     */
    private String mealType;
    /**
     * 餐次数/总份数
     */
    private Integer mealCount;
    /**
     * 餐标单价（元/餐）
     */
    private BigDecimal unitPrice;
    /**
     * 餐费总额（元）
     */
    private BigDecimal totalAmount;
    /**
     * 收款方名称（选填；未填时财务侧兜底展示为"餐费"）
     */
    private String payeeName;
    /**
     * 状态：0 草稿 / 10 已确认（已入应付）
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.MealRecordStatusEnum}
     */
    private Integer status;
    /**
     * 所属餐费汇总应付单编号（历史直进应付记录为空）
     */
    private Long settlementId;
    /**
     * 已付金额（元）
     */
    private BigDecimal paidAmount;
    /**
     * 登记人用户编号
     */
    private Long recorderUserId;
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
