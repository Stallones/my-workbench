package cn.iocoder.yudao.module.erp.dal.redis.no;

import cn.hutool.core.date.DatePattern;
import cn.hutool.core.date.DateUtil;
import cn.iocoder.yudao.module.erp.dal.redis.RedisKeyConstants;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;


/**
 * Erp 订单序号的 Redis DAO
 *
 * @author HUIHUI
 */
@Slf4j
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
     * 旧付款单编号前缀（已退役）
     */
    public static final String FINANCE_PAYMENT_NO_PREFIX = "FKD";
    /**
     * 旧收款单编号前缀（已退役）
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
    /**
     * 餐费汇总应付单编号前缀
     */
    public static final String MEAL_SETTLEMENT_NO_PREFIX = "CFHZ";

    private static final Map<String, String[]> PREFIX_TABLE_COLUMN_MAP = Map.ofEntries(
            Map.entry(PAYMENT_NO_PREFIX, new String[]{"erp_fin_payment", "no"}),
            Map.entry(OWNER_RECEIPT_NO_PREFIX, new String[]{"erp_fin_owner_receipt", "no"}),
            Map.entry(REIMBURSE_NO_PREFIX, new String[]{"erp_fin_reimburse", "no"}),
            Map.entry(PURCHASE_IN_NO_PREFIX, new String[]{"erp_purchase_in", "no"}),
            Map.entry(PURCHASE_RETURN_NO_PREFIX, new String[]{"erp_purchase_return", "no"}),
            Map.entry(PURCHASE_ORDER_NO_PREFIX, new String[]{"erp_purchase_order", "no"}),
            Map.entry(PAYROLL_NO_PREFIX, new String[]{"erp_payroll", "no"}),
            Map.entry(WORK_LOG_NO_PREFIX, new String[]{"erp_work_log", "no"}),
            Map.entry(MEASUREMENT_NO_PREFIX, new String[]{"erp_fin_measurement", "no"}),
            Map.entry(RECEIVABLE_NO_PREFIX, new String[]{"erp_fin_receivable", "no"}),
            Map.entry(MACHINE_SHIFT_NO_PREFIX, new String[]{"erp_machine_shift", "no"}),
            Map.entry(MACHINE_SETTLEMENT_NO_PREFIX, new String[]{"erp_machine_settlement", "no"}),
            Map.entry(LOAN_NO_PREFIX, new String[]{"erp_fin_loan", "no"}),
            Map.entry(RETENTION_NO_PREFIX, new String[]{"erp_fin_retention", "no"}),
            Map.entry(RETENTION_RELEASE_NO_PREFIX, new String[]{"erp_fin_retention_release", "no"}),
            Map.entry(RETENTION_ADJUSTMENT_NO_PREFIX, new String[]{"erp_fin_retention_adjustment", "no"}),
            Map.entry(RECONCILIATION_NO_PREFIX, new String[]{"erp_fin_reconciliation", "no"}),
            Map.entry(PAYMENT_PLAN_NO_PREFIX, new String[]{"erp_fin_payment_plan", "no"}),
            Map.entry(ACCOUNT_TRANSFER_NO_PREFIX, new String[]{"erp_fin_account_transfer", "no"}),
            Map.entry(OTHER_ENTRY_NO_PREFIX, new String[]{"erp_fin_other_entry", "no"}),
            Map.entry(FIN_INVOICE_NO_PREFIX, new String[]{"erp_fin_invoice", "no"}),
            Map.entry(DAILY_MEASURE_NO_PREFIX, new String[]{"erp_eng_daily_measure", "no"}),
            Map.entry(CHANGE_ORDER_NO_PREFIX, new String[]{"erp_eng_change_order", "no"}),
            Map.entry(REWORK_NO_PREFIX, new String[]{"erp_eng_rework", "no"}),
            Map.entry(MEAL_RECORD_NO_PREFIX, new String[]{"erp_meal_record", "no"}),
            Map.entry(MEAL_SETTLEMENT_NO_PREFIX, new String[]{"erp_meal_settlement", "no"}),
            Map.entry(CONTRACT_NO_PREFIX, new String[]{"erp_contract", "no"})
    );

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Autowired(required = false)
    private JdbcTemplate jdbcTemplate;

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
        seedFromDatabaseIfMissing(prefix, noPrefix, key);
        Long no = stringRedisTemplate.opsForValue().increment(key);
        // 设置过期时间
        stringRedisTemplate.expire(key, Duration.ofDays(1L));
        return noPrefix + String.format("%06d", no);
    }

    /**
     * Redis key 缺失（如缓存重建或重启丢失）时，从对应业务表恢复当日最大序号，防止唯一索引冲突。
     * 不过滤 deleted 行，因为唯一索引（如 uk_erp_fin_payment_no）包含逻辑删除记录。
     */
    private void seedFromDatabaseIfMissing(String prefix, String noPrefix, String key) {
        if (jdbcTemplate == null || Boolean.TRUE.equals(stringRedisTemplate.hasKey(key))) {
            return;
        }
        String[] tableCol = PREFIX_TABLE_COLUMN_MAP.get(prefix);
        if (tableCol == null) {
            return;
        }
        try {
            String sql = "SELECT MAX(" + tableCol[1] + ") FROM " + tableCol[0] + " WHERE " + tableCol[1] + " LIKE ?";
            String maxNo = jdbcTemplate.queryForObject(sql, String.class, noPrefix + "%");
            if (maxNo != null && maxNo.startsWith(noPrefix) && maxNo.length() > noPrefix.length()) {
                long maxSeq = Long.parseLong(maxNo.substring(noPrefix.length()));
                if (maxSeq > 0) {
                    stringRedisTemplate.opsForValue().setIfAbsent(key, String.valueOf(maxSeq), Duration.ofDays(1L));
                }
            }
        } catch (Exception ex) {
            log.warn("[seedFromDatabaseIfMissing][恢复序号({})失败]", noPrefix, ex);
        }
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
