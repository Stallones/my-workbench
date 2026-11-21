package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * erp BOQ 清单项 DO
 *
 * parent_id=0 表示根；仅叶子（无启用子项）可计量；
 * amount = quantity × unit_price；measured_* 由计量审定/作废累计。
 */
@TableName("erp_boq_item")
@KeySequence("erp_boq_item_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpBoqItemDO extends BaseDO {

    /**
     * 清单项编号
     */
    @TableId
    private Long id;
    /**
     * 内部单号，格式 QD + yyyyMMdd + 6 位自增
     */
    private String no;
    /**
     * 项目编号
     */
    private Long projectId;
    /**
     * 合同编号
     *
     * 关联 {@link cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO#getId()}
     * MATERIAL 项目级材料项允许为 0。
     */
    private Long contractId;
    /**
     * 清单项类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.BoqItemTypeEnum}
     */
    private String itemType;
    /**
     * 材料项库存单位
     *
     * P1 必须等于 unit；WORK 为空。
     */
    private String stockUnit;
    /**
     * 物料来源
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.BoqMaterialSourceEnum}
     */
    private String materialSource;
    /**
     * 可选：来源采购清单编号
     */
    private Long catalogId;
    /**
     * 合同清单分类
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.BoqCategoryEnum}
     * 默认 OTHER。
     */
    private String category;
    /**
     * 表内分组，如「一、中压碳钢电弧焊」
     */
    private String groupName;
    /**
     * 配件规格
     */
    private String spec;
    /**
     * 材质
     */
    private String material;
    /**
     * 备用字段 1（设备类为单重(t)）
     */
    private String ext1;
    /**
     * 备用字段 2（设备类为楼层）
     */
    private String ext2;
    /**
     * 备用字段 3
     */
    private String ext3;
    /**
     * 备用字段 4
     */
    private String ext4;
    /**
     * 备用字段 5
     */
    private String ext5;
    /**
     * 父清单项编号，0 表示根
     */
    private Long parentId;
    /**
     * 清单编码，同一合同下唯一
     */
    private String itemCode;
    /**
     * 清单名称
     */
    private String itemName;
    /**
     * WBS 编码
     */
    private String wbsCode;
    /**
     * 单位
     */
    private String unit;
    /**
     * 清单数量
     */
    private BigDecimal quantity;
    /**
     * 清单单价
     */
    private BigDecimal unitPrice;
    /**
     * 清单金额
     *
     * amount = quantity × unit_price
     */
    private BigDecimal amount;
    /**
     * 累计计量数量（审定时增加，作废时反向扣减）
     */
    private BigDecimal measuredQuantity;
    /**
     * 累计计量金额
     */
    private BigDecimal measuredAmount;
    /**
     * 状态
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.BoqItemStatusEnum}
     */
    private Integer status;
    /**
     * 排序
     */
    private Integer sort;
    /**
     * 备注
     */
    private String remark;

}
