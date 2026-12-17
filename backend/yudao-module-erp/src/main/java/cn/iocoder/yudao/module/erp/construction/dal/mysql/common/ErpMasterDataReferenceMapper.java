package cn.iocoder.yudao.module.erp.construction.dal.mysql.common;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * ERP 核心主数据有效业务引用计数。
 *
 * 所有查询只统计 deleted = 0 的业务行，作为主数据删除前的友好提示依据。
 */
@Mapper
public interface ErpMasterDataReferenceMapper {

    @Select({
            "SELECT",
            "  (SELECT COUNT(*) FROM erp_team_member",
            "   WHERE deleted = 0 AND worker_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_team",
            "     WHERE deleted = 0 AND leader_worker_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_work_log_item",
            "     WHERE deleted = 0 AND worker_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_meal_record_item",
            "     WHERE deleted = 0 AND worker_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_payroll_item",
            "     WHERE deleted = 0 AND worker_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_eng_change_order_worker",
            "     WHERE deleted = 0 AND worker_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_eng_rework",
            "     WHERE deleted = 0 AND worker_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_fin_reimburse_item",
            "     WHERE deleted = 0 AND worker_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_fin_reimburse",
            "     WHERE deleted = 0 AND claimant_type = 'WORKER' AND claimant_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_fin_loan",
            "     WHERE deleted = 0 AND borrower_type = 'WORKER' AND borrower_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_fin_payment",
            "     WHERE deleted = 0 AND payee_type = 'WORKER' AND payee_id = #{id})"
    })
    long countWorkerReferences(@Param("id") Long id);

    @Select({
            "SELECT",
            "  (SELECT COUNT(*) FROM erp_worker",
            "   WHERE deleted = 0 AND default_team_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_team_member",
            "     WHERE deleted = 0 AND team_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_work_log",
            "     WHERE deleted = 0 AND team_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_work_log_item",
            "     WHERE deleted = 0 AND team_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_payroll_item",
            "     WHERE deleted = 0 AND team_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_eng_rework",
            "     WHERE deleted = 0 AND team_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_fin_reimburse_item",
            "     WHERE deleted = 0 AND team_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_fin_reimburse",
            "     WHERE deleted = 0 AND claimant_type = 'TEAM' AND claimant_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_fin_loan",
            "     WHERE deleted = 0 AND borrower_type = 'TEAM' AND borrower_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_fin_payment",
            "     WHERE deleted = 0 AND payee_type = 'TEAM' AND payee_id = #{id})"
    })
    long countTeamReferences(@Param("id") Long id);

    @Select({
            "SELECT",
            "  (SELECT COUNT(*) FROM erp_worker",
            "   WHERE deleted = 0 AND work_type_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_team",
            "     WHERE deleted = 0 AND work_type_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_work_rate",
            "     WHERE deleted = 0 AND work_type_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_work_log_item",
            "     WHERE deleted = 0 AND work_type_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_meal_record_item",
            "     WHERE deleted = 0 AND work_type_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_payroll_item",
            "     WHERE deleted = 0 AND work_type_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_eng_change_order_worker",
            "     WHERE deleted = 0 AND work_type_id = #{id})"
    })
    long countWorkTypeReferences(@Param("id") Long id);

    @Select({
            "SELECT",
            "  (SELECT COUNT(*) FROM erp_purchase_catalog",
            "   WHERE deleted = 0 AND supplier_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_purchase_order",
            "     WHERE deleted = 0 AND supplier_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_purchase_in",
            "     WHERE deleted = 0 AND supplier_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_purchase_return",
            "     WHERE deleted = 0 AND supplier_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_stock_in",
            "     WHERE deleted = 0 AND supplier_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_machine",
            "     WHERE deleted = 0 AND supplier_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_machine_shift",
            "     WHERE deleted = 0 AND supplier_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_machine_settlement",
            "     WHERE deleted = 0 AND supplier_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_eng_rework",
            "     WHERE deleted = 0 AND supplier_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_finance_payment",
            "     WHERE deleted = 0 AND supplier_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_contract",
            "     WHERE deleted = 0 AND party_type IN ('SUPPLIER', 'SUBCONTRACTOR')",
            "       AND party_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_fin_payment",
            "     WHERE deleted = 0 AND payee_type IN ('SUPPLIER', 'SUBCONTRACTOR')",
            "       AND payee_id = #{id})"
    })
    long countSupplierReferences(@Param("id") Long id);

    @Select({
            "SELECT",
            "  (SELECT COUNT(*) FROM erp_project",
            "   WHERE deleted = 0 AND customer_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_contract",
            "     WHERE deleted = 0 AND party_type = 'CUSTOMER' AND party_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_fin_owner_receipt",
            "     WHERE deleted = 0 AND customer_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_fin_receivable",
            "     WHERE deleted = 0 AND customer_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_fin_reconciliation",
            "     WHERE deleted = 0 AND customer_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_finance_receipt",
            "     WHERE deleted = 0 AND customer_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_stock_in",
            "     WHERE deleted = 0 AND customer_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_stock_out",
            "     WHERE deleted = 0 AND customer_id = #{id})"
    })
    long countCustomerReferences(@Param("id") Long id);

    @Select({
            "SELECT",
            "  (SELECT COUNT(*) FROM erp_fin_account_opening",
            "   WHERE deleted = 0 AND account_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_fin_account_transfer",
            "     WHERE deleted = 0 AND (from_account_id = #{id} OR to_account_id = #{id}))",
            "  + (SELECT COUNT(*) FROM erp_fin_other_entry",
            "     WHERE deleted = 0 AND account_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_fin_owner_receipt",
            "     WHERE deleted = 0 AND account_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_fin_payment",
            "     WHERE deleted = 0 AND account_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_finance_payment",
            "     WHERE deleted = 0 AND account_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_finance_receipt",
            "     WHERE deleted = 0 AND account_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_purchase_order",
            "     WHERE deleted = 0 AND account_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_purchase_in",
            "     WHERE deleted = 0 AND account_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_purchase_return",
            "     WHERE deleted = 0 AND account_id = #{id})"
    })
    long countAccountReferences(@Param("id") Long id);

    @Select({
            "SELECT",
            "  (SELECT COUNT(*) FROM erp_project_warehouse",
            "   WHERE deleted = 0 AND warehouse_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_stock",
            "     WHERE deleted = 0 AND warehouse_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_stock_batch",
            "     WHERE deleted = 0 AND warehouse_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_stock_in",
            "     WHERE deleted = 0 AND warehouse_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_stock_out",
            "     WHERE deleted = 0 AND warehouse_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_stock_aux_consume",
            "     WHERE deleted = 0 AND warehouse_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_stock_record",
            "     WHERE deleted = 0 AND warehouse_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_purchase_order",
            "     WHERE deleted = 0 AND warehouse_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_purchase_in",
            "     WHERE deleted = 0 AND warehouse_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_purchase_return",
            "     WHERE deleted = 0 AND warehouse_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_eng_daily_measure",
            "     WHERE deleted = 0 AND warehouse_id = #{id})",
            "  + (SELECT COUNT(*) FROM erp_engineering_consumption",
            "     WHERE deleted = 0 AND warehouse_id = #{id})"
    })
    long countWarehouseReferences(@Param("id") Long id);

}
