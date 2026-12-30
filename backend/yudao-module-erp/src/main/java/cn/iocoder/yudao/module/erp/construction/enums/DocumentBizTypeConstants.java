package cn.iocoder.yudao.module.erp.construction.enums;

/**
 * erp 单据业务类型常量
 *
 * 用于 {@link cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpDocumentEventDO} 的 bizType
 */
public interface DocumentBizTypeConstants {

    String PROJECT = "PROJECT";
    String CONTRACT = "CONTRACT";
    String WORK_LOG = "WORK_LOG";
    String PAYROLL = "PAYROLL";
    String LOAN = "LOAN";
    String REIMBURSE = "REIMBURSE";
    String PAYMENT = "PAYMENT";

    // ========== P2 甲方财务 ==========
    String BOQ_ITEM = "BOQ_ITEM";
    String MEASUREMENT = "MEASUREMENT";
    String RECEIVABLE = "RECEIVABLE";
    String OWNER_RECEIPT = "OWNER_RECEIPT";
    String RETENTION_RELEASE = "RETENTION_RELEASE";
    String RETENTION_ADJUSTMENT = "RETENTION_ADJUSTMENT";
    String PAYMENT_PLAN = "PAYMENT_PLAN";
    String RECONCILIATION = "RECONCILIATION";

    // ========== P0b 账户与总账 ==========
    String ACCOUNT_TRANSFER = "ACCOUNT_TRANSFER";
    String OTHER_ENTRY = "OTHER_ENTRY";

    // ========== 阶段一：统一应付与成本过账 ==========
    String PURCHASE_ORDER = "PURCHASE_ORDER";
    String PURCHASE_ORDER_PAYMENT_PROOF = "PURCHASE_ORDER_PAYMENT_PROOF";
    String PURCHASE_IN = "PURCHASE_IN";
    String PURCHASE_IN_PAYMENT_PROOF = "PURCHASE_IN_PAYMENT_PROOF";
    String PURCHASE_RETURN = "PURCHASE_RETURN";
    String PURCHASE_RETURN_DIFF = "PURCHASE_RETURN_DIFF";
    String MACHINE_SETTLEMENT = "MACHINE_SETTLEMENT";
    String MACHINE_SHIFT = "MACHINE_SHIFT";

    // ========== 阶段三：工程计量增强 ==========
    String CHANGE_ORDER = "CHANGE_ORDER";
    String REWORK = "REWORK";
    String DAILY_MEASURE = "DAILY_MEASURE";

    // ========== 财务管理优化：发票与税费 ==========
    String FIN_INVOICE = "FIN_INVOICE";

    // ========== 劳务管理：餐费统计 ==========
    String MEAL_RECORD = "MEAL_RECORD";
    String MEAL_SETTLEMENT = "MEAL_SETTLEMENT";

}
