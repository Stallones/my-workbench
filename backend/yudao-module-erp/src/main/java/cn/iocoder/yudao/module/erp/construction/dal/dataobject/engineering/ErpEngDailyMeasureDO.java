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
 * erp 每日计量单头 DO
 */
@TableName("erp_eng_daily_measure")
@KeySequence("erp_eng_daily_measure_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpEngDailyMeasureDO extends BaseDO {

    @TableId
    private Long id;
    /**
     * 单号（DJ + 日期 + 流水）
     */
    private String no;
    /**
     * 所属项目编号
     */
    private Long projectId;
    /**
     * 业主合同/补充协议编号
     */
    private Long contractId;
    /**
     * 现场仓编号
     */
    private Long warehouseId;
    /**
     * 计量日期
     */
    private LocalDate measureDate;
    /**
     * 归属月份 YYYY-MM
     */
    private String periodYm;
    /**
     * 装新小计
     */
    private BigDecimal newInstallAmount;
    /**
     * 旧件拆除小计
     */
    private BigDecimal demolitionAmount;
    /**
     * 当日合计 = newInstallAmount + demolitionAmount
     */
    private BigDecimal totalAmount;
    /**
     * 状态：0 草稿 / 10 已确认 / 40 已作废
     */
    private Integer status;
    /**
     * 已导入的月度计量单编号
     */
    private Long measurementId;
    /**
     * 确认扣减甲供库存过账版本号
     */
    private Integer stockPostingVersion;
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
