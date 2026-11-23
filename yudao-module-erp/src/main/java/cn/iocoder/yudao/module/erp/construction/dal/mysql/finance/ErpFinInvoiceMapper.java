package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoicePageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinInvoiceDO;
import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

/**
 * erp 发票与税费台账 Mapper
 *
 * 汇总 SQL 仅做只读聚合，按项目与可选归属月份过滤。
 */
@Mapper
public interface ErpFinInvoiceMapper extends BaseMapperX<ErpFinInvoiceDO> {

    default ErpFinInvoiceDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpFinInvoiceDO::getId, id);
    }

    default PageResult<ErpFinInvoiceDO> selectPage(FinInvoicePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpFinInvoiceDO>()
                .likeIfPresent(ErpFinInvoiceDO::getNo, reqVO.getNo())
                .eqIfPresent(ErpFinInvoiceDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpFinInvoiceDO::getContractId, reqVO.getContractId())
                .eqIfPresent(ErpFinInvoiceDO::getDirection, reqVO.getDirection())
                .eqIfPresent(ErpFinInvoiceDO::getReceiverType, reqVO.getReceiverType())
                .eqIfPresent(ErpFinInvoiceDO::getInvoiceType, reqVO.getInvoiceType())
                .likeIfPresent(ErpFinInvoiceDO::getInvoiceNo, reqVO.getInvoiceNo())
                .eqIfPresent(ErpFinInvoiceDO::getStatus, reqVO.getStatus())
                .eqIfPresent(ErpFinInvoiceDO::getPeriodYm, reqVO.getPeriodYm())
                .betweenIfPresent(ErpFinInvoiceDO::getInvoiceDate, reqVO.getInvoiceDate())
                .orderByDesc(ErpFinInvoiceDO::getInvoiceDate)
                .orderByDesc(ErpFinInvoiceDO::getId));
    }

    /**
     * 按来源查询发票（含已作废，用于采购入库重复同步时复用同一行）
     */
    default ErpFinInvoiceDO selectBySource(String sourceBizType, Long sourceBizId) {
        List<ErpFinInvoiceDO> list = selectList(new LambdaQueryWrapperX<ErpFinInvoiceDO>()
                .eq(ErpFinInvoiceDO::getSourceBizType, sourceBizType)
                .eq(ErpFinInvoiceDO::getSourceBizId, sourceBizId)
                .orderByDesc(ErpFinInvoiceDO::getId));
        return list.isEmpty() ? null : list.get(0);
    }

    // ==================== 项目开票与税费汇总 ====================

    /**
     * 发票维度聚合：按方向/受票方/票种分组。
     */
    @Select("<script>"
            + "SELECT project_id AS projectId, direction, receiver_type AS receiverType, "
            + "invoice_type AS invoiceType, "
            + "COALESCE(SUM(amount_tax_incl), 0) AS amount, "
            + "COALESCE(SUM(tax_amount), 0) AS taxAmount, "
            + "COALESCE(SUM(CASE WHEN include_in_cost THEN self_tax_paid ELSE 0 END), 0) AS selfTaxPaidInCost "
            + "FROM erp_fin_invoice "
            + "WHERE deleted = 0 AND status = 20 "
            + "<if test='projectIds != null and projectIds.size() > 0'>"
            + "AND project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach> "
            + "</if>"
            + "<if test='periodYm != null and periodYm != \"\"'>AND period_ym = #{periodYm} </if>"
            + "GROUP BY project_id, direction, receiver_type, invoice_type"
            + "</script>")
    List<InvoiceSumRow> selectProjectInvoiceSums(@Param("projectIds") Collection<Long> projectIds,
                                                 @Param("periodYm") String periodYm);

    /**
     * 项目累计审定产值：已审定（status = 20）的月度计量 approved_amount 合计。
     */
    @Select("<script>"
            + "SELECT project_id AS projectId, COALESCE(SUM(approved_amount), 0) AS amount "
            + "FROM erp_fin_measurement "
            + "WHERE deleted = 0 AND status = 20 "
            + "<if test='projectIds != null and projectIds.size() > 0'>"
            + "AND project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach> "
            + "</if>"
            + "<if test='periodYm != null and periodYm != \"\"'>AND period_ym = #{periodYm} </if>"
            + "GROUP BY project_id"
            + "</script>")
    List<ProjectAmountRow> selectApprovedOutputAmounts(@Param("projectIds") Collection<Long> projectIds,
                                                       @Param("periodYm") String periodYm);

    /**
     * 已过账收款单的资质扣税 / 管理费合计。
     */
    @Select("<script>"
            + "SELECT project_id AS projectId, "
            + "COALESCE(SUM(qual_tax_deduct_amount), 0) AS qualTaxDeductAmount, "
            + "COALESCE(SUM(qual_mgmt_fee_amount), 0) AS qualMgmtFeeAmount "
            + "FROM erp_fin_owner_receipt "
            + "WHERE deleted = 0 AND status = 10 "
            + "<if test='projectIds != null and projectIds.size() > 0'>"
            + "AND project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach> "
            + "</if>"
            + "<if test='periodYm != null and periodYm != \"\"'>"
            + "AND to_char(receipt_date, 'YYYY-MM') = #{periodYm} "
            + "</if>"
            + "GROUP BY project_id"
            + "</script>")
    List<ReceiptQualSumRow> selectReceiptQualSums(@Param("projectIds") Collection<Long> projectIds,
                                                  @Param("periodYm") String periodYm);

    /**
     * 项目税金成本合计（erp_project_cost TAX，含反冲分录）。
     */
    @Select("<script>"
            + "SELECT project_id AS projectId, COALESCE(SUM(amount), 0) AS amount "
            + "FROM erp_project_cost "
            + "WHERE deleted = 0 AND cost_type = 'TAX' "
            + "<if test='projectIds != null and projectIds.size() > 0'>"
            + "AND project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach> "
            + "</if>"
            + "<if test='periodYm != null and periodYm != \"\"'>"
            + "AND business_date &gt;= to_date(#{periodYm} || '-01', 'YYYY-MM-DD') "
            + "AND business_date &lt; (to_date(#{periodYm} || '-01', 'YYYY-MM-DD') + interval '1 month') "
            + "</if>"
            + "GROUP BY project_id "
            + "HAVING COALESCE(SUM(amount), 0) &lt;&gt; 0"
            + "</script>")
    List<ProjectAmountRow> selectTaxCostAmounts(@Param("projectIds") Collection<Long> projectIds,
                                                @Param("periodYm") String periodYm);

    /**
     * 其他税金成本合计（erp_project_cost TAX，排除 OWNER_RECEIPT / FIN_INVOICE 来源，含反冲分录）。
     */
    @Select("<script>"
            + "SELECT project_id AS projectId, COALESCE(SUM(amount), 0) AS amount "
            + "FROM erp_project_cost "
            + "WHERE deleted = 0 AND cost_type = 'TAX' "
            + "AND (source_type IS NULL OR source_type NOT IN ('OWNER_RECEIPT', 'FIN_INVOICE')) "
            + "<if test='projectIds != null and projectIds.size() > 0'>"
            + "AND project_id IN "
            + "<foreach collection='projectIds' item='projectId' open='(' separator=',' close=')'>#{projectId}</foreach> "
            + "</if>"
            + "<if test='periodYm != null and periodYm != \"\"'>"
            + "AND business_date &gt;= to_date(#{periodYm} || '-01', 'YYYY-MM-DD') "
            + "AND business_date &lt; (to_date(#{periodYm} || '-01', 'YYYY-MM-DD') + interval '1 month') "
            + "</if>"
            + "GROUP BY project_id "
            + "HAVING COALESCE(SUM(amount), 0) &lt;&gt; 0"
            + "</script>")
    List<ProjectAmountRow> selectOtherTaxCostAmounts(@Param("projectIds") Collection<Long> projectIds,
                                                     @Param("periodYm") String periodYm);

    // ==================== 行结构 ====================

    @Data
    class InvoiceSumRow {

        private Long projectId;
        private String direction;
        private String receiverType;
        private String invoiceType;
        private BigDecimal amount;
        private BigDecimal taxAmount;
        private BigDecimal selfTaxPaidInCost;

    }

    @Data
    class ProjectAmountRow {

        private Long projectId;
        private BigDecimal amount;

    }

    @Data
    class ReceiptQualSumRow {

        private Long projectId;
        private BigDecimal qualTaxDeductAmount;
        private BigDecimal qualMgmtFeeAmount;

    }

}
