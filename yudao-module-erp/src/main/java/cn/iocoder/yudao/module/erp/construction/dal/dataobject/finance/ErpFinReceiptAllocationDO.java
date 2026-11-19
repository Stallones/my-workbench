package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * erp 收款核销明细 DO
 *
 * 同一收款+应收只有一条正常分配（status=0）；作废行保留审计。
 */
@TableName("erp_fin_receipt_allocation")
@KeySequence("erp_fin_receipt_allocation_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinReceiptAllocationDO extends BaseDO {

    /**
     * 分配编号
     */
    @TableId
    private Long id;
    /**
     * 收款编号
     *
     * 关联 {@link ErpFinOwnerReceiptDO#getId()}
     */
    private Long receiptId;
    /**
     * 应收编号
     *
     * 关联 {@link ErpFinReceivableDO#getId()}
     */
    private Long receivableId;
    /**
     * 项目编号
     */
    private Long projectId;
    /**
     * 分配金额
     */
    private BigDecimal amount;
    /**
     * 状态：0 正常 / 40 已作废
     */
    private Integer status;
    /**
     * 备注
     */
    private String remark;

}
