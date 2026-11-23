package cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * erp 每日计量明细 DO
 */
@TableName("erp_eng_daily_measure_item")
@KeySequence("erp_eng_daily_measure_item_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpEngDailyMeasureItemDO extends BaseDO {

    @TableId
    private Long id;
    /**
     * 每日计量单编号
     */
    private Long dailyMeasureId;
    /**
     * 所属项目编号
     */
    private Long projectId;
    /**
     * 作业分类：NEW_INSTALL 装新 / DEMOLITION 旧件拆除
     */
    private String workCategory;
    /**
     * 来源模式：PRICING 计价清单 / CUSTOM 非标手填
     */
    private String sourceMode;
    /**
     * 计价清单项编号（CUSTOM 拆除为空）
     */
    private Long pricingItemId;
    /**
     * 来源 BOQ 清单项编号（仅合同内快照，非空时供月度计量回写已计量参考）
     */
    private Long boqItemId;
    /**
     * 计价精细分类
     */
    private String category;
    /**
     * 编码快照
     */
    private String itemCode;
    /**
     * 名称快照
     */
    private String itemName;
    /**
     * 材质
     */
    private String material;
    /**
     * 牌号
     */
    private String materialGrade;
    /**
     * 连接方式
     */
    private String connMethod;
    /**
     * 公称直径 DN
     */
    private String dn;
    /**
     * 规格/描述快照
     */
    private String spec;
    /**
     * 单位快照
     */
    private String unit;
    /**
     * 当时可用甲供库存快照（仅装新参考）
     */
    private BigDecimal availableStock;
    /**
     * 当日计量数量
     */
    private BigDecimal quantity;
    /**
     * 原计价单价（拆除自定义填同单价）
     */
    private BigDecimal baseUnitPrice;
    /**
     * 计价系数（装新固定 1；清单拆除默认 0.5）
     */
    private BigDecimal priceFactor;
    /**
     * 实际折算单价 = baseUnitPrice × priceFactor
     */
    private BigDecimal unitPrice;
    /**
     * 行金额 = quantity × unitPrice
     */
    private BigDecimal amount;
    /**
     * 备注
     */
    private String remark;

}
