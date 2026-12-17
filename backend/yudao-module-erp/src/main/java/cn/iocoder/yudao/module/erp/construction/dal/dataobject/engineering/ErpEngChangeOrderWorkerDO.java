package cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * erp 每日签证可选工人明细 DO（仅辅助记录，主表计量优先）
 */
@TableName("erp_eng_change_order_worker")
@KeySequence("erp_eng_change_order_worker_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpEngChangeOrderWorkerDO extends BaseDO {

    @TableId
    private Long id;
    /**
     * 签证单编号
     */
    private Long changeOrderId;
    /**
     * 项目编号
     */
    private Long projectId;
    /**
     * 工人档案编号（可为空，支持临时口头用工）
     */
    private Long workerId;
    /**
     * 工人姓名快照
     */
    private String workerName;
    /**
     * 工种名称快照
     */
    private String workTypeName;
    /**
     * 工种档案编号
     */
    private Long workTypeId;
    /**
     * 工时（小时）
     */
    private BigDecimal workHours;
    /**
     * 工时单价（选填）
     */
    private BigDecimal hourlyRate;
    /**
     * 金额 = workHours × hourlyRate
     */
    private BigDecimal amount;
    /**
     * 备注
     */
    private String remark;

}
