package cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * erp 机械档案 DO
 *
 * 外租机械（LEASED）必须关联供应商，可录台班与月结；
 * 自有机械（OWNED）不关联供应商，仅用于油料/维修报销归属。
 */
@TableName("erp_machine")
@KeySequence("erp_machine_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpMachineDO extends BaseDO {

    @TableId
    private Long id;
    /**
     * 机械编号
     */
    private String no;
    /**
     * 机械名称
     */
    private String name;
    /**
     * 型号/规格
     */
    private String model;
    /**
     * 车牌号 / 出厂机身号
     */
    private String plateOrSerial;
    /**
     * 权属类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.MachineOwnershipTypeEnum}
     */
    private String ownershipType;
    /**
     * 默认出租供应商编号
     *
     * 关联 erp_supplier.id；OWNED 时必须为空
     */
    private Long supplierId;
    /**
     * 计费方式，当前固定 DAY
     */
    private String billingUnit;
    /**
     * 默认参考日租单价，单位：元/天
     */
    private BigDecimal defaultDailyRate;
    /**
     * 租金是否含油料
     */
    private Boolean fuelIncluded;
    /**
     * 租金是否含维修
     */
    private Boolean repairIncluded;
    /**
     * 状态
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.MachineStatusEnum}
     */
    private Integer status;
    /**
     * 备注
     */
    private String remark;

}
