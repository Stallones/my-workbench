package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * erp 发票与税费台账 DO
 *
 * direction: QUAL_TO_OWNER 资质→甲方 / SELF_TO_QUAL 个体→资质 / SUPPLIER_IN 供应商进项；
 * receiver_type: OWNER / QUAL_COMPANY / SELF；
 * status: 20 已生效 / 40 已作废；
 * amount_tax_incl = amount_tax_excl + tax_amount。
 */
@TableName("erp_fin_invoice")
@KeySequence("erp_fin_invoice_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinInvoiceDO extends BaseDO {

    /**
     * 发票台账编号
     */
    @TableId
    private Long id;
    /**
     * 内部编号，格式 FP + yyyyMMdd + 6 位自增
     */
    private String no;
    /**
     * 项目编号
     */
    private Long projectId;
    /**
     * 合同编号（可选）
     */
    private Long contractId;
    /**
     * 发票方向
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.FinInvoiceDirectionEnum}
     */
    private String direction;
    /**
     * 受票方类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.FinInvoiceReceiverTypeEnum}
     */
    private String receiverType;
    /**
     * 开票方名称
     */
    private String issuerName;
    /**
     * 受票方抬头名称
     */
    private String receiverName;
    /**
     * 发票类型：NORMAL 普票 / SPECIAL 专票
     */
    private String invoiceType;
    /**
     * 发票号码
     */
    private String invoiceNo;
    /**
     * 开票日期
     */
    private LocalDate invoiceDate;
    /**
     * 归属月份 YYYY-MM
     */
    private String periodYm;
    /**
     * 含税金额
     */
    private BigDecimal amountTaxIncl;
    /**
     * 税率（百分比 0~100）
     */
    private BigDecimal taxPercent;
    /**
     * 不含税金额
     */
    private BigDecimal amountTaxExcl;
    /**
     * 票面税额
     */
    private BigDecimal taxAmount;
    /**
     * 个体实缴税额（仅 SELF_TO_QUAL 可填，免税额内默认 0）
     */
    private BigDecimal selfTaxPaid;
    /**
     * true 且 selfTaxPaid > 0 时写入项目成本 TAX
     */
    private Boolean includeInCost;
    /**
     * 来源业务类型：PURCHASE_IN 等
     */
    private String sourceBizType;
    /**
     * 来源业务编号
     */
    private Long sourceBizId;
    /**
     * 发票扫描件/PDF URL
     */
    private String fileUrl;
    /**
     * 状态
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.FinInvoiceStatusEnum}
     */
    private Integer status;
    /**
     * 备注
     */
    private String remark;

}
