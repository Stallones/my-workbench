package cn.iocoder.yudao.module.erp.dal.redis.no;

import cn.hutool.core.date.DatePattern;
import cn.hutool.core.date.DateUtil;
import cn.iocoder.yudao.module.erp.dal.redis.RedisKeyConstants;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.LocalDateTime;


/**
 * Erp 订单序号的 Redis DAO
 *
 * @author HUIHUI
 */
@Repository
public class ErpNoRedisDAO {

    /**
     * 其它入库 {@link cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockInDO}
     */
    public static final String STOCK_IN_NO_PREFIX = "QTRK";
    public static final String OWNER_SUPPLIED_NO_PREFIX = "JG";

    /**
     * 乙供辅材核销单号前缀
     */
    public static final String STOCK_AUX_CONSUME_NO_PREFIX = "FLHX";
    public static final String OWNER_RETURN_NO_PREFIX = "JT";
    /**
     * 其它出库 {@link cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockOutDO}
     */
    public static final String STOCK_OUT_NO_PREFIX = "QCKD";

    /**
     * 库存调拨 {@link cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockMoveDO}
     */
    public static final String STOCK_MOVE_NO_PREFIX = "QCDB";

    /**
     * 库存盘点 {@link cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockCheckDO}
     */
    public static final String STOCK_CHECK_NO_PREFIX = "QCPD";

    /**
     * 销售订单 {@link cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOrderDO}
     */
    public static final String SALE_ORDER_NO_PREFIX = "XSDD";
    /**
     * 销售出库 {@link cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOutDO}
     */
    public static final String SALE_OUT_NO_PREFIX = "XSCK";
    /**
     * 销售退货 {@link cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleReturnDO}
     */
    public static final String SALE_RETURN_NO_PREFIX = "XSTH";

    /**
     * 采购订单 {@link cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO}
     */
    public static final String PURCHASE_ORDER_NO_PREFIX = "CGDD";
    /**
     * 采购清单 {@link cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO}
     */
    public static final String PURCHASE_CATALOG_NO_PREFIX = "CGQD";
    /**
     * 采购入库 {@link cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO}
     */
    public static final String PURCHASE_IN_NO_PREFIX = "CGRK";
    /**
     * 采购退货 {@link cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO}
     */
    public static final String PURCHASE_RETURN_NO_PREFIX = "CGTH";

    /**
     * 付款单 {@link cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinancePaymentDO}
     */
    public static final String FINANCE_PAYMENT_NO_PREFIX = "FKD";
    /**
     * 收款单 {@link cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinanceReceiptDO}
     */
    public static final String FINANCE_RECEIPT_NO_PREFIX = "SKD";

    // ========== 施工业务 ==========

    /** 记工单 */
    public static final String WORK_LOG_NO_PREFIX = "WG";
    /** 工资单 */
    public static final String PAYROLL_NO_PREFIX = "GZ";
    /** 借支单 */
    public static final String LOAN_NO_PREFIX = "JZ";
    /** 报销单 */
    public static final String REIMBURSE_NO_PREFIX = "BX";
    /** 付款单 */
    public static final String PAYMENT_NO_PREFIX = "FK";
    /** 项目 */
    public static final String PROJECT_NO_PREFIX = "XM";
    /** 合同 */
    public static final String CONTRACT_NO_PREFIX = "HT";
    /** 班组 */
    public static final String TEAM_NO_PREFIX = "BZ";
    /** 工人 */
    public static final String WORKER_NO_PREFIX = "GR";
    /** 工种 */
    public static final String WORK_TYPE_NO_PREFIX = "GZL";
    /** 成本科目 */
    public static final String COST_CODE_NO_PREFIX = "CB";
    /** BOQ 清单项 */
    public static final String BOQ_ITEM_NO_PREFIX = "QD";
    /** 月度计量 */
    public static final String MEASUREMENT_NO_PREFIX = "JL";
    /** 应收 */
    public static final String RECEIVABLE_NO_PREFIX = "YS";
    /** 甲方收款 */
    public static final String OWNER_RECEIPT_NO_PREFIX = "SK";
    /** 质保金台账 */
    public static final String RETENTION_NO_PREFIX = "ZBJ";
    /** 质保金释放 */
    public static final String RETENTION_RELEASE_NO_PREFIX = "ZBS";
    /** 质保金调整 */
    public static final String RETENTION_ADJUSTMENT_NO_PREFIX = "ZBTZ";
    /** 对账 */
    public static final String RECONCILIATION_NO_PREFIX = "DZ";
    /** 付款计划 */
    public static final String PAYMENT_PLAN_NO_PREFIX = "FKJH";
    /** 账户转账 */
    public static final String ACCOUNT_TRANSFER_NO_PREFIX = "ZZ";
    /** 其他收入/支出 */
    public static final String OTHER_ENTRY_NO_PREFIX = "QT";

    /**
     * 机械档案编号前缀
     */
    public static final String MACHINE_NO_PREFIX = "JX";
    /**
     * 机械台班编号前缀
     */
    public static final String MACHINE_SHIFT_NO_PREFIX = "TB";
    /**
     * 机械月结编号前缀
     */
    public static final String MACHINE_SETTLEMENT_NO_PREFIX = "JXJS";
    /**
     * 变更签证单编号前缀
     */
    public static final String CHANGE_ORDER_NO_PREFIX = "BG";
    /**
     * 返工单编号前缀
     */
    public static final String REWORK_NO_PREFIX = "FG";
    /**
     * 定额库编号前缀
     */
    public static final String QUOTA_NO_PREFIX = "DE";
    /**
     * 发票台账编号前缀
     */
    public static final String FIN_INVOICE_NO_PREFIX = "FP";
    /**
     * 统一口径计价清单编号前缀
     */
    public static final String PRICING_ITEM_NO_PREFIX = "JJ";
    /**
     * 每日计量单编号前缀
     */
    public static final String DAILY_MEASURE_NO_PREFIX = "DJ";
    /**
     * 餐费统计单编号前缀
     */
    public static final String MEAL_RECORD_NO_PREFIX = "CF";

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 生成序号，使用当前日期，格式为 {PREFIX} + yyyyMMdd + 6 位自增
     * 例如说：QTRK 202109 000001 （没有中间空格）
     *
     * @param prefix 前缀
     * @return 序号
     */
    public String generate(String prefix) {
        // 递增序号
        String noPrefix = prefix + DateUtil.format(LocalDateTime.now(), DatePattern.PURE_DATE_PATTERN);
        String key = RedisKeyConstants.NO + noPrefix;
        Long no = stringRedisTemplate.opsForValue().increment(key);
        // 设置过期时间
        stringRedisTemplate.expire(key, Duration.ofDays(1L));
        return noPrefix + String.format("%06d", no);
    }

    /**
     * 生成库存批次号：yyyyMMdd-A01 / yyyyMMdd-B01。
     * A 甲供、B 乙自购分别按日递增。
     *
     * @param ownerType A/B
     * @return 批次号
     */
    public String generateBatchNo(String ownerType) {
        String date = DateUtil.format(LocalDateTime.now(), DatePattern.PURE_DATE_PATTERN);
        String key = RedisKeyConstants.NO + "STOCK_BATCH:" + ownerType + ":" + date;
        Long no = stringRedisTemplate.opsForValue().increment(key);
        stringRedisTemplate.expire(key, Duration.ofDays(2L));
        return date + "-" + ownerType + String.format("%02d", no);
    }

}
