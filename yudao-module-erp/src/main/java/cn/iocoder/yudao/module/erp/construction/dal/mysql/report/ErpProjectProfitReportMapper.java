package cn.iocoder.yudao.module.erp.construction.dal.mysql.report;

import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

/**
 * 项目毛利报表聚合 Mapper
 *
 * 报表只读，不修改任何现有 Mapper。所有 SQL 均以 PostgreSQL 方言编写，
 * 列名与 V11（项目/合同/成本）、V13（付款）、V18（计量/应收/收款/质保金）、
 * V26（批次库存）、V33（付款项目分摊）迁移保持一致。
 */
@Mapper
public interface ErpProjectProfitReportMapper {

    // ========== 收入侧 ==========

    /**
     * 业主合同额：仅业主合同与补充协议，且合同已生效（status = 10）。
     */
    @Select("<script>"
            + "SELECT project_id AS projectId, COALESCE(SUM(contract_amount), 0) AS amount "
            + "FROM erp_contract "
            + "WHERE deleted = 0 AND status = 10 AND contract_type IN ('OWNER', 'SUPPLEMENT') "
            + "AND project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach> "
            + "GROUP BY project_id"
            + "</script>")
    List<ProjectAmountRow> selectOwnerContractAmounts(@Param("projectIds") Collection<Long> projectIds);

    /**
     * 累计审定产值：已审定（status = 20）的月度计量 approved_amount 合计。
     */
    @Select("<script>"
            + "SELECT project_id AS projectId, COALESCE(SUM(approved_amount), 0) AS amount "
            + "FROM erp_fin_measurement "
            + "WHERE deleted = 0 AND status = 20 "
            + "AND project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach> "
            + "GROUP BY project_id"
            + "</script>")
    List<ProjectAmountRow> selectApprovedOutputAmounts(@Param("projectIds") Collection<Long> projectIds);

    /**
     * 累计计量扣款：deduction_amount 为审定时的五项扣款合计
     * （预付款扣回 + 甲供材料扣款 + 质保金扣留 + 罚款 + 其他），
     * 已核实 ErpMeasurementServiceImpl#approveMeasurement 的写入口径。
     */
    @Select("<script>"
            + "SELECT project_id AS projectId, COALESCE(SUM(deduction_amount), 0) AS amount "
            + "FROM erp_fin_measurement "
            + "WHERE deleted = 0 AND status = 20 "
            + "AND project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach> "
            + "GROUP BY project_id"
            + "</script>")
    List<ProjectAmountRow> selectMeasurementDeductionAmounts(@Param("projectIds") Collection<Long> projectIds);

    /**
     * 质保金账面余额：balance_amount = retained + adjusted - released。
     */
    @Select("<script>"
            + "SELECT project_id AS projectId, COALESCE(SUM(balance_amount), 0) AS amount "
            + "FROM erp_fin_retention "
            + "WHERE deleted = 0 "
            + "AND project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach> "
            + "GROUP BY project_id"
            + "</script>")
    List<ProjectAmountRow> selectRetentionBalanceAmounts(@Param("projectIds") Collection<Long> projectIds);

    /**
     * 返工损失备忘额：非甲方原因（SELF/SUPPLIER）且已确认的返工核算金额合计。
     * 仅作质量损失备忘展示，不写入 erp_project_cost、不进入 6 类总成本。
     */
    @Select("<script>"
            + "SELECT project_id AS projectId, COALESCE(SUM(total_amount), 0) AS amount "
            + "FROM erp_eng_rework "
            + "WHERE deleted = 0 AND status = 10 AND liability_type IN ('SELF', 'SUPPLIER') "
            + "AND project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach> "
            + "GROUP BY project_id"
            + "</script>")
    List<ProjectAmountRow> selectReworkMemoAmounts(@Param("projectIds") Collection<Long> projectIds);

    /**
     * 返工追偿/扣款额：非甲方原因（SELF/SUPPLIER）已确认返工已登记的扣款金额合计。
     * 仅作备忘附列展示，不重复计入项目成本或现金实收。
     */
    @Select("<script>"
            + "SELECT project_id AS projectId, COALESCE(SUM(deduct_amount), 0) AS amount "
            + "FROM erp_eng_rework "
            + "WHERE deleted = 0 AND status = 10 AND liability_type IN ('SELF', 'SUPPLIER') "
            + "AND project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach> "
            + "GROUP BY project_id"
            + "</script>")
    List<ProjectAmountRow> selectReworkClaimAmounts(@Param("projectIds") Collection<Long> projectIds);

    // ========== 成本侧（6 类有效成本） ==========

    /**
     * 6 类有效成本：amount 本身带符号（反向分录已写负数），因此直接 SUM(amount)，不再乘 direction。
     * SUBCONTRACT / REWORK 为历史保留类型，不进入 6 类有效成本。
     */
    @Select("<script>"
            + "SELECT project_id AS projectId, cost_type AS costType, COALESCE(SUM(amount), 0) AS amount "
            + "FROM erp_project_cost "
            + "WHERE deleted = 0 "
            + "AND cost_type IN ('LABOR', 'MATERIAL', 'MACHINE', 'EXPENSE', 'TAX', 'OTHER') "
            + "AND project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach> "
            + "GROUP BY project_id, cost_type"
            + "</script>")
    List<ProjectCostRow> selectCostAmounts(@Param("projectIds") Collection<Long> projectIds);

    // ========== 期末在库 B 料估值 ==========

    /**
     * 期末在库 B 料估值：有效批次（status = 20）、未删除明细的 remain_count × unit_cost_tax_incl。
     * A 料（甲供）不估值。
     */
    @Select("<script>"
            + "SELECT b.project_id AS projectId, "
            + "COALESCE(SUM(bi.remain_count * bi.unit_cost_tax_incl), 0) AS amount "
            + "FROM erp_stock_batch b "
            + "JOIN erp_stock_batch_item bi ON bi.batch_id = b.id "
            + "WHERE b.deleted = 0 AND bi.deleted = 0 "
            + "AND b.owner_type = 'B' AND b.status = 20 "
            + "AND b.project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach> "
            + "GROUP BY b.project_id"
            + "</script>")
    List<ProjectAmountRow> selectEndingStockValuations(@Param("projectIds") Collection<Long> projectIds);

    // ========== 往来与现金流 ==========

    /**
     * 甲方应收余额：待收款 / 部分收款状态的未收金额。
     */
    @Select("<script>"
            + "SELECT project_id AS projectId, COALESCE(SUM(unreceived_amount), 0) AS amount "
            + "FROM erp_fin_receivable "
            + "WHERE deleted = 0 AND status IN (0, 10) "
            + "AND project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach> "
            + "GROUP BY project_id"
            + "</script>")
    List<ProjectAmountRow> selectReceivableBalances(@Param("projectIds") Collection<Long> projectIds);

    /**
     * 项目实收（已核销口径）：已过账且结算方式为 CASH 的收款，其有效核销分配金额按应收所属项目归集。
     * 草稿收款也可能存在 status = 0 的分配行，故必须 JOIN 收款头过滤 status = 10；
     * 非现金结算（甲方直付/承兑汇票/材料抵扣等）不形成资金流入，不进入实收。
     */
    @Select("<script>"
            + "SELECT r.project_id AS projectId, COALESCE(SUM(a.amount), 0) AS amount "
            + "FROM erp_fin_receipt_allocation a "
            + "JOIN erp_fin_receivable r ON r.id = a.receivable_id AND r.deleted = 0 AND r.status &lt;&gt; 40 "
            + "JOIN erp_fin_owner_receipt rc ON rc.id = a.receipt_id AND rc.deleted = 0 AND rc.status = 10 "
            + "AND rc.settlement_type = 'CASH' "
            + "WHERE a.deleted = 0 AND a.status = 0 "
            + "AND r.project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach> "
            + "GROUP BY r.project_id"
            + "</script>")
    List<ProjectAmountRow> selectAllocatedReceivedAmounts(@Param("projectIds") Collection<Long> projectIds);

    /**
     * 项目实收（未核销口径）：已过账 CASH 收款头按项目归集未核销余额。
     * 这部分现金同样已实际到账，只是尚未核销到应收，不能因存在部分核销分配而被丢弃。
     */
    @Select("<script>"
            + "SELECT project_id AS projectId, "
            + "COALESCE(SUM(GREATEST(COALESCE(unallocated_amount, 0), 0)), 0) AS amount "
            + "FROM erp_fin_owner_receipt "
            + "WHERE deleted = 0 AND status = 10 AND settlement_type = 'CASH' AND project_id IS NOT NULL "
            + "AND project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach> "
            + "GROUP BY project_id"
            + "</script>")
    List<ProjectAmountRow> selectUnallocatedReceivedAmounts(@Param("projectIds") Collection<Long> projectIds);

    /**
     * 项目其他收入（现金流入）：已生效、方向 IN 的其他收支按项目归集。
     * 包括采购退货现金退款、供应商返工赔款等，需与资金总账的“其他收入”保持一致。
     */
    @Select("<script>"
            + "SELECT project_id AS projectId, COALESCE(SUM(amount), 0) AS amount "
            + "FROM erp_fin_other_entry "
            + "WHERE deleted = 0 AND status = 10 AND direction = 'IN' AND project_id IS NOT NULL "
            + "AND project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach> "
            + "GROUP BY project_id"
            + "</script>")
    List<ProjectAmountRow> selectOtherEntryReceivedAmounts(@Param("projectIds") Collection<Long> projectIds);

    /**
     * 项目其他支出（现金流出）：已生效、方向 OUT 的其他收支按项目归集。
     */
    @Select("<script>"
            + "SELECT project_id AS projectId, COALESCE(SUM(amount), 0) AS amount "
            + "FROM erp_fin_other_entry "
            + "WHERE deleted = 0 AND status = 10 AND direction = 'OUT' AND project_id IS NOT NULL "
            + "AND project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach> "
            + "GROUP BY project_id"
            + "</script>")
    List<ProjectAmountRow> selectOtherEntryPaidAmounts(@Param("projectIds") Collection<Long> projectIds);

    /**
     * 项目实付（优先口径）：付款明细项目分摊表按项目汇总。
     * 仅统计成功明细（status = 10）与已过账/部分失败的付款单（status = 20/30）。
     */
    @Select("<script>"
            + "SELECT a.project_id AS projectId, COALESCE(SUM(a.amount), 0) AS amount "
            + "FROM erp_fin_payment_item_project a "
            + "JOIN erp_fin_payment_item i ON i.id = a.payment_item_id AND i.deleted = 0 AND i.status = 10 "
            + "JOIN erp_fin_payment p ON p.id = a.payment_id AND p.deleted = 0 AND p.status IN (20, 30) "
            + "WHERE a.deleted = 0 "
            + "AND a.project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach> "
            + "GROUP BY a.project_id"
            + "</script>")
    List<ProjectAmountRow> selectAllocatedPaidAmounts(@Param("projectIds") Collection<Long> projectIds);

    /**
     * 项目实付（兜底口径）：V33 之前的历史付款明细只有在不存在有效分摊行时才使用 item.project_id，
     * 避免同一明细被分摊表与 item.project_id 重复计数。
     */
    @Select("<script>"
            + "SELECT i.project_id AS projectId, COALESCE(SUM(i.amount), 0) AS amount "
            + "FROM erp_fin_payment_item i "
            + "JOIN erp_fin_payment p ON p.id = i.payment_id AND p.deleted = 0 AND p.status IN (20, 30) "
            + "WHERE i.deleted = 0 AND i.status = 10 AND i.project_id IS NOT NULL "
            + "AND NOT EXISTS (SELECT 1 FROM erp_fin_payment_item_project a "
            + "WHERE a.payment_item_id = i.id AND a.deleted = 0) "
            + "AND i.project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach> "
            + "GROUP BY i.project_id"
            + "</script>")
    List<ProjectAmountRow> selectFallbackItemPaidAmounts(@Param("projectIds") Collection<Long> projectIds);

    /**
     * 项目实付（单头兜底口径）：V33 之前的付款明细既无项目分摊行、也无 item.project_id，
     * 但付款单头可能已归属项目（如 P1b 单项目工资/报销付款）。将这部分明细金额按单头项目归集，
     * 避免旧统一付款在毛利报表的实付列静默漏计。
     */
    @Select("<script>"
            + "SELECT p.project_id AS projectId, COALESCE(SUM(i.amount), 0) AS amount "
            + "FROM erp_fin_payment_item i "
            + "JOIN erp_fin_payment p ON p.id = i.payment_id AND p.deleted = 0 AND p.status IN (20, 30) "
            + "WHERE i.deleted = 0 AND i.status = 10 "
            + "AND i.project_id IS NULL AND p.project_id IS NOT NULL "
            + "AND NOT EXISTS (SELECT 1 FROM erp_fin_payment_item_project a "
            + "WHERE a.payment_item_id = i.id AND a.deleted = 0) "
            + "AND p.project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach> "
            + "GROUP BY p.project_id"
            + "</script>")
    List<ProjectAmountRow> selectHeaderProjectPaidAmounts(@Param("projectIds") Collection<Long> projectIds);

    /**
     * 存在按比例分摊（PROPORTIONAL）的项目，用于毛利表 crossProjectEstimated 标识。
     */
    @Select("<script>"
            + "SELECT DISTINCT a.project_id "
            + "FROM erp_fin_payment_item_project a "
            + "JOIN erp_fin_payment_item i ON i.id = a.payment_item_id AND i.deleted = 0 AND i.status = 10 "
            + "JOIN erp_fin_payment p ON p.id = a.payment_id AND p.deleted = 0 AND p.status IN (20, 30) "
            + "WHERE a.deleted = 0 AND a.allocation_basis = 'PROPORTIONAL' "
            + "AND a.project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach>"
            + "</script>")
    List<Long> selectProportionalPaidProjectIds(@Param("projectIds") Collection<Long> projectIds);

    // ========== 历史 erp_finance_payment 项目归属回填 ==========

    /**
     * 历史已审核采购付款单头（status = 20 已审核）；仅只读归档表。
     */
    @Select("SELECT id, COALESCE(payment_price, 0) AS paymentPrice "
            + "FROM erp_finance_payment WHERE deleted = 0 AND status = 20")
    List<HistoricalPaymentHeaderRow> selectApprovedHistoricalPaymentHeaders();

    /**
     * 历史采购付款明细的项目归属：通过 PURCHASE_IN(11) / PURCHASE_RETURN(12) 反查原单 project_id。
     * projectId 为空表示原单缺失/已删除/无项目，由服务层进入未归属兜底。
     */
    @Select("SELECT i.payment_id AS paymentId, "
            + "COALESCE(pi.project_id, pr.project_id) AS projectId, "
            + "COALESCE(i.payment_price, 0) AS paymentPrice "
            + "FROM erp_finance_payment_item i "
            + "JOIN erp_finance_payment p ON p.id = i.payment_id AND p.deleted = 0 AND p.status = 20 "
            + "LEFT JOIN erp_purchase_in pi ON i.biz_type = 11 AND pi.id = i.biz_id AND pi.deleted = 0 "
            + "LEFT JOIN erp_purchase_return pr ON i.biz_type = 12 AND pr.id = i.biz_id AND pr.deleted = 0 "
            + "WHERE i.deleted = 0")
    List<HistoricalPaymentItemRow> selectApprovedHistoricalPaymentItems();

    /**
     * 历史付款的手工项目归属（erp_project_doc），仅在明细无法解析项目时兜底。
     */
    @Select("<script>"
            + "SELECT biz_id AS bizId, project_id AS projectId "
            + "FROM erp_project_doc "
            + "WHERE deleted = 0 "
            + "AND biz_type IN ('PAYMENT', 'FINANCE_PAYMENT', 'ERP_FINANCE_PAYMENT') "
            + "AND biz_id IN "
            + "<foreach collection='paymentIds' item='paymentId' open='(' separator=',' close=')'>#{paymentId}</foreach>"
            + "</script>")
    List<ProjectDocRow> selectHistoricalPaymentDocProjects(@Param("paymentIds") Collection<Long> paymentIds);

    // ========== 行结构 ==========

    @Data
    class ProjectAmountRow {

        private Long projectId;
        private BigDecimal amount;

    }

    @Data
    class ProjectCostRow {

        private Long projectId;
        private String costType;
        private BigDecimal amount;

    }

    @Data
    class HistoricalPaymentHeaderRow {

        private Long id;
        private BigDecimal paymentPrice;

    }

    @Data
    class HistoricalPaymentItemRow {

        private Long paymentId;
        private Long projectId;
        private BigDecimal paymentPrice;

    }

    @Data
    class ProjectDocRow {

        private Long bizId;
        private Long projectId;

    }

}
