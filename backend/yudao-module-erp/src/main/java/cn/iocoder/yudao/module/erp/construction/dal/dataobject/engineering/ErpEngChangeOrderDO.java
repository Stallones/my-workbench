package cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * erp 变更签证单 DO
 *
 * 主表 total_amount 为带符号净额（SUM(明细 amount)），允许为负或 0；
 * 确认后进入待计量池，被月度计量单原子抢占后 measurement_id 非空。
 */
@TableName("erp_eng_change_order")
@KeySequence("erp_eng_change_order_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpEngChangeOrderDO extends BaseDO {

    @TableId
    private Long id;
    /**
     * 单号（BG + 日期 + 流水）
     */
    private String no;
    /**
     * 所属项目编号
     */
    private Long projectId;
    /**
     * 所属业主合同（或补充协议）编号
     */
    private Long contractId;
    /**
     * 变更类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.EngChangeTypeEnum}
     */
    private String changeType;
    /**
     * 变更签证主题
     */
    private String title;
    /**
     * 发生/签证日期
     */
    private LocalDate occurDate;
    /**
     * 归属月份 YYYY-MM
     */
    private String periodYm;
    /**
     * 带符号估算净额 = SUM(明细金额)
     */
    private BigDecimal totalAmount;
    /**
     * 变更/签证原因及依据
     */
    private String reason;
    /**
     * 状态
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.EngChangeStatusEnum}
     */
    private Integer status;
    /**
     * 已导入的月度计量单编号
     */
    private Long measurementId;
    /**
     * 确认时间
     */
    private LocalDateTime confirmTime;
    /**
     * 确认人
     */
    private String confirmedBy;
    /**
     * 确认人用户编号
     */
    private Long confirmUserId;
    /**
     * 备注
     */
    private String remark;
    /**
     * 每日签证工作内容
     */
    private String workContent;
    /**
     * 工人数（主表计量优先）
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal workerCount;
    /**
     * 总工时（小时，主表计量优先）
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal workHours;
    /**
     * 工时单价（选填）
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal hourlyRate;
    /**
     * 现场签证图片 URL 列表（JSON 数组）
     */
    @TableField("image_urls")
    private String imageUrlsJson;

}
