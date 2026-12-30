package cn.iocoder.yudao.module.erp.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * ERP 错误码枚举类
 * <p>
 * erp 系统，使用 1-030-000-000 段
 */
public interface ErrorCodeConstants {

    // ========== ERP 供应商（1-030-100-000） ==========
    ErrorCode SUPPLIER_NOT_EXISTS = new ErrorCode(1_030_100_000, "供应商不存在");
    ErrorCode SUPPLIER_NOT_ENABLE = new ErrorCode(1_030_100_000, "供应商({})未启用");
    ErrorCode SUPPLIER_TYPE_INVALID = new ErrorCode(1_030_100_002, "供应商类型({})不合法");
    ErrorCode SUPPLIER_DELETE_HAS_REFERENCE = new ErrorCode(1_030_100_003, "供应商({})已被业务单据引用，无法删除，请改为停用");

    // ========== ERP 采购订单（1-030-101-000） ==========
    ErrorCode PURCHASE_ORDER_NOT_EXISTS = new ErrorCode(1_030_101_000, "采购订单不存在");
    ErrorCode PURCHASE_ORDER_DELETE_FAIL_APPROVE = new ErrorCode(1_030_101_001, "采购订单({})已审核，无法删除");
    ErrorCode PURCHASE_ORDER_PROCESS_FAIL = new ErrorCode(1_030_101_002, "反审核失败，只有已审核的采购订单才能反审核");
    ErrorCode PURCHASE_ORDER_APPROVE_FAIL = new ErrorCode(1_030_101_003, "审核失败，只有未审核的采购订单才能审核");
    ErrorCode PURCHASE_ORDER_NO_EXISTS = new ErrorCode(1_030_101_004, "生成采购单号失败，请重新提交");
    ErrorCode PURCHASE_ORDER_UPDATE_FAIL_APPROVE = new ErrorCode(1_030_101_005, "采购订单({})已审核，无法修改");
    ErrorCode PURCHASE_ORDER_NOT_APPROVE = new ErrorCode(1_030_101_006, "采购订单未审核，无法操作");
    ErrorCode PURCHASE_ORDER_ITEM_IN_FAIL_PRODUCT_EXCEED = new ErrorCode(1_030_101_007, "采购订单项({})超过最大允许入库数量({})");
    ErrorCode PURCHASE_ORDER_PROCESS_FAIL_EXISTS_IN = new ErrorCode(1_030_101_008, "反审核失败，已存在对应的采购入库单");
ErrorCode PURCHASE_ORDER_ITEM_RETURN_FAIL_IN_EXCEED = new ErrorCode(1_030_101_009, "采购订单项({})超过最大允许退货数量({})");
    ErrorCode PURCHASE_ORDER_PROCESS_FAIL_EXISTS_RETURN = new ErrorCode(1_030_101_010, "反审核失败，已存在对应的采购退货单");
    ErrorCode PURCHASE_ORDER_ITEM_EMPTY = new ErrorCode(1_030_101_011, "采购订单项不能为空");
    ErrorCode PURCHASE_ORDER_ITEM_BOQ_DUPLICATE = new ErrorCode(1_030_101_012, "采购订单中材料项({})重复");
    ErrorCode PURCHASE_ORDER_ITEM_NOT_EXISTS = new ErrorCode(1_030_101_013, "采购订单项不存在");
    ErrorCode PURCHASE_ORDER_ITEM_UPDATE_FAIL_APPROVE = new ErrorCode(1_030_101_014, "采购订单已审核，不能增删改明细");
    ErrorCode PURCHASE_ORDER_ITEM_NAME_REQUIRED = new ErrorCode(1_030_101_015, "采购订单项名称不能为空");
    ErrorCode PURCHASE_ORDER_ITEM_UNIT_REQUIRED = new ErrorCode(1_030_101_016, "采购订单项单位不能为空");
    ErrorCode PURCHASE_ORDER_ITEM_COUNT_INVALID = new ErrorCode(1_030_101_017, "采购订单项数量必须大于 0");
    ErrorCode PURCHASE_ORDER_ITEM_PRICE_INVALID = new ErrorCode(1_030_101_018, "采购订单项单价不能为负");
    ErrorCode PURCHASE_ORDER_INVOICE_TYPE_INVALID = new ErrorCode(1_030_101_019, "发票类型({})不合法");
    ErrorCode PURCHASE_ORDER_TAX_PERCENT_INVALID = new ErrorCode(1_030_101_020, "税率({})必须在 0 到 100 之间");
    ErrorCode PURCHASE_ORDER_HEADER_LOCKED_BY_ITEMS = new ErrorCode(1_030_101_021, "采购订单已有明细，不能修改项目/合同/现场仓/供应商");
    ErrorCode PURCHASE_ORDER_PROCESS_FAIL_IN_APPROVED = new ErrorCode(1_030_101_022, "反审核失败，关联采购入库单({})已审核，请先反审核入库单");
    ErrorCode PURCHASE_ORDER_DELETE_FAIL_EXISTS_IN = new ErrorCode(1_030_101_023, "删除失败，采购订单存在关联的采购入库单，请先删除入库单");
    ErrorCode PURCHASE_ORDER_DELETE_FAIL_EXISTS_RETURN = new ErrorCode(1_030_101_024, "删除失败，采购订单存在关联的采购退货单，请先删除退货单");
    ErrorCode PURCHASE_ORDER_PAYMENT_PROOF_REQUIRED = new ErrorCode(1_030_101_025, "请先上传支付截图后再审批");
    ErrorCode PURCHASE_ORDER_DISCOUNT_PRICE_INVALID = new ErrorCode(1_030_101_026, "优惠/抹零金额({})不能小于 0 且不能超过含税原价合计({})");

    // ========== ERP 采购入库（1-030-102-000） ==========
    ErrorCode PURCHASE_IN_NOT_EXISTS = new ErrorCode(1_030_102_000, "采购入库单不存在");
    ErrorCode PURCHASE_IN_DELETE_FAIL_APPROVE = new ErrorCode(1_030_102_001, "采购入库单({})已审核，无法删除");
    ErrorCode PURCHASE_IN_PROCESS_FAIL = new ErrorCode(1_030_102_002, "反审核失败，只有已审核的入库单才能反审核");
    ErrorCode PURCHASE_IN_APPROVE_FAIL = new ErrorCode(1_030_102_003, "审核失败，只有未审核的入库单才能审核");
    ErrorCode PURCHASE_IN_NO_EXISTS = new ErrorCode(1_030_102_004, "生成入库单失败，请重新提交");
    ErrorCode PURCHASE_IN_UPDATE_FAIL_APPROVE = new ErrorCode(1_030_102_005, "采购入库单({})已审核，无法修改");
    ErrorCode PURCHASE_IN_NOT_APPROVE = new ErrorCode(1_030_102_006, "采购入库单未审核，无法操作");
    ErrorCode PURCHASE_IN_FAIL_PAYMENT_PRICE_EXCEED = new ErrorCode(1_030_102_007, "付款金额({})超过采购入库单总金额({})");
    ErrorCode PURCHASE_IN_PROCESS_FAIL_EXISTS_PAYMENT = new ErrorCode(1_030_102_008, "反审核失败，已存在对应的付款单");
    ErrorCode PURCHASE_IN_ITEM_EMPTY = new ErrorCode(1_030_102_009, "采购入库项不能为空");
    ErrorCode PURCHASE_IN_ITEM_BOQ_DUPLICATE = new ErrorCode(1_030_102_010, "采购入库单中材料项({})重复");
    ErrorCode PURCHASE_IN_ITEM_ORDER_MISMATCH = new ErrorCode(1_030_102_011, "采购入库项({})不属于采购订单或材料项不一致");
    ErrorCode PURCHASE_IN_ORDER_HEADER_MISMATCH = new ErrorCode(1_030_102_012, "采购入库单的项目/合同/现场仓必须与采购订单一致");
    ErrorCode PURCHASE_IN_COST_INVALID = new ErrorCode(1_030_102_013, "采购入库成本分摊结果与单据总金额不一致");
    ErrorCode PURCHASE_IN_INVOICE_TYPE_INVALID = new ErrorCode(1_030_102_014, "发票类型({})不合法");
    ErrorCode PURCHASE_IN_INVOICE_STATUS_INVALID = new ErrorCode(1_030_102_015, "收票状态({})不合法");
    ErrorCode PURCHASE_IN_REGISTER_INVOICE_FAIL_STATUS = new ErrorCode(1_030_102_016, "采购入库单({})未审核，不能登记收票");
    ErrorCode PURCHASE_IN_ORDER_ALREADY_EXISTS = new ErrorCode(1_030_102_017, "采购订单({})已存在对应的采购入库单({})");
    ErrorCode PURCHASE_IN_ITEM_IN_KEY_DUPLICATE = new ErrorCode(1_030_102_018, "采购入库明细唯一标识({})重复");
    ErrorCode PURCHASE_IN_SETTLEMENT_MODE_INVALID = new ErrorCode(1_030_102_019, "采购入库结算方式({})不合法");
    ErrorCode PURCHASE_IN_PROCESS_FAIL_EXISTS_REIMBURSE = new ErrorCode(1_030_102_020, "反审核失败，采购入库单({})已被报销单关联，请先作废或删除报销单");
    ErrorCode PURCHASE_IN_REFERENCED_BY_RETURN = new ErrorCode(1_030_102_021, "采购入库单({})存在关联的采购退货单({})，请先删除退货单");
    ErrorCode PURCHASE_IN_PROCESS_FAIL_PENDING_PAYMENT = new ErrorCode(1_030_102_022, "采购入库单({})存在待出纳确认付款单，请先在收付款管理退回");
    ErrorCode PURCHASE_IN_DISCOUNT_PRICE_INVALID = new ErrorCode(1_030_102_023, "优惠/抹零金额({})不能小于 0 且不能超过含税原价合计({})");

    // ========== ERP 采购退货（1-030-103-000） ==========
    ErrorCode PURCHASE_RETURN_NOT_EXISTS = new ErrorCode(1_030_103_000, "采购退货单不存在");
    ErrorCode PURCHASE_RETURN_DELETE_FAIL_APPROVE = new ErrorCode(1_030_103_001, "采购退货单({})已审核，无法删除");
    ErrorCode PURCHASE_RETURN_PROCESS_FAIL = new ErrorCode(1_030_103_002, "反审核失败，只有已审核的退货单才能反审核");
    ErrorCode PURCHASE_RETURN_APPROVE_FAIL = new ErrorCode(1_030_103_003, "审核失败，只有未审核的退货单才能审核");
    ErrorCode PURCHASE_RETURN_NO_EXISTS = new ErrorCode(1_030_103_004, "生成退货单失败，请重新提交");
    ErrorCode PURCHASE_RETURN_UPDATE_FAIL_APPROVE = new ErrorCode(1_030_103_005, "采购退货单({})已审核，无法修改");
    ErrorCode PURCHASE_RETURN_NOT_APPROVE = new ErrorCode(1_030_103_006, "采购退货单未审核，无法操作");
    ErrorCode PURCHASE_RETURN_FAIL_REFUND_PRICE_EXCEED = new ErrorCode(1_030_103_007, "退款金额({})超过采购退货单总金额({})");
    ErrorCode PURCHASE_RETURN_PROCESS_FAIL_EXISTS_REFUND = new ErrorCode(1_030_103_008, "反审核失败，已存在对应的退款单");
    ErrorCode PURCHASE_RETURN_ITEM_EMPTY = new ErrorCode(1_030_103_009, "采购退货项不能为空");
    ErrorCode PURCHASE_RETURN_ITEM_BOQ_DUPLICATE = new ErrorCode(1_030_103_010, "采购退货单中材料项({})重复");
    ErrorCode PURCHASE_RETURN_SOURCE_INVALID = new ErrorCode(1_030_103_011, "采购退货行({})引用的原采购入库行无效");
    ErrorCode PURCHASE_RETURN_HEADER_MISMATCH = new ErrorCode(1_030_103_012, "采购退货单的项目/合同/现场仓必须与原采购入库单一致");
    ErrorCode PURCHASE_RETURN_PROCESS_FAIL_PENDING_PAYMENT = new ErrorCode(1_030_103_013, "采购退货单({})存在待出纳确认付款单，请先在收付款管理退回");

    // ========== ERP 采购清单（1-030-104-000） ==========
    ErrorCode PURCHASE_CATALOG_NOT_EXISTS = new ErrorCode(1_030_104_000, "采购清单项不存在");
    ErrorCode PURCHASE_CATALOG_DUPLICATE = new ErrorCode(1_030_104_001, "同一供应商下名称/规格/单位已存在");
    ErrorCode PURCHASE_CATALOG_DELETE_FAIL_REFERENCED = new ErrorCode(1_030_104_002, "采购清单项已被采购订单引用，请改为停用");
    ErrorCode PURCHASE_CATALOG_STATUS_INVALID = new ErrorCode(1_030_104_003, "采购清单状态({})不合法");
    ErrorCode PURCHASE_CATALOG_SUPPLIER_REQUIRED = new ErrorCode(1_030_104_004, "采购清单供应商不能为空");
    ErrorCode PURCHASE_CATALOG_NAME_REQUIRED = new ErrorCode(1_030_104_005, "采购清单名称不能为空");
    ErrorCode PURCHASE_CATALOG_UNIT_REQUIRED = new ErrorCode(1_030_104_006, "采购清单单位不能为空");
    ErrorCode PURCHASE_CATALOG_PRICE_INVALID = new ErrorCode(1_030_104_007, "采购清单参考单价不能为负");
    ErrorCode PURCHASE_CATALOG_TAX_INVALID = new ErrorCode(1_030_104_008, "采购清单税率({})必须在 0 到 100 之间");
    ErrorCode PURCHASE_CATALOG_INVOICE_TYPE_INVALID = new ErrorCode(1_030_104_009, "采购清单发票类型({})不合法");
    ErrorCode PURCHASE_CATALOG_DISABLED = new ErrorCode(1_030_104_010, "物料清单项({})已停用");
    ErrorCode PURCHASE_CATALOG_CATEGORY_INVALID = new ErrorCode(1_030_104_011, "物料清单分类({})长度不能超过 32 个字符");
    ErrorCode PURCHASE_CATALOG_DELETE_FAIL_REFERENCED_DETAIL = new ErrorCode(1_030_104_012, "物料清单已被{}引用，无法删除（可改为停用）");

    // ========== ERP 客户（1-030-200-000）==========
    ErrorCode CUSTOMER_NOT_EXISTS = new ErrorCode(1_020_200_000, "客户不存在");
    ErrorCode CUSTOMER_NOT_ENABLE = new ErrorCode(1_020_200_001, "客户({})未启用");
    ErrorCode CUSTOMER_DELETE_HAS_REFERENCE = new ErrorCode(1_020_200_002, "客户({})已被业务单据引用，无法删除，请改为停用");

    // ========== ERP 销售订单（1-030-201-000） ==========
    ErrorCode SALE_ORDER_NOT_EXISTS = new ErrorCode(1_020_201_000, "销售订单不存在");
    ErrorCode SALE_ORDER_DELETE_FAIL_APPROVE = new ErrorCode(1_020_201_001, "销售订单({})已审核，无法删除");
    ErrorCode SALE_ORDER_PROCESS_FAIL = new ErrorCode(1_020_201_002, "反审核失败，只有已审核的销售订单才能反审核");
    ErrorCode SALE_ORDER_APPROVE_FAIL = new ErrorCode(1_020_201_003, "审核失败，只有未审核的销售订单才能审核");
    ErrorCode SALE_ORDER_NO_EXISTS = new ErrorCode(1_020_201_004, "生成销售单号失败，请重新提交");
    ErrorCode SALE_ORDER_UPDATE_FAIL_APPROVE = new ErrorCode(1_020_201_005, "销售订单({})已审核，无法修改");
    ErrorCode SALE_ORDER_NOT_APPROVE = new ErrorCode(1_020_201_006, "销售订单未审核，无法操作");
    ErrorCode SALE_ORDER_ITEM_OUT_FAIL_PRODUCT_EXCEED = new ErrorCode(1_020_201_007, "销售订单项({})超过最大允许出库数量({})");
    ErrorCode SALE_ORDER_PROCESS_FAIL_EXISTS_OUT = new ErrorCode(1_020_201_008, "反审核失败，已存在对应的销售出库单");
    ErrorCode SALE_ORDER_ITEM_RETURN_FAIL_OUT_EXCEED = new ErrorCode(1_020_201_009, "销售订单项({})超过最大允许退货数量({})");
    ErrorCode SALE_ORDER_PROCESS_FAIL_EXISTS_RETURN = new ErrorCode(1_020_201_010, "反审核失败，已存在对应的销售退货单");

    // ========== ERP 销售出库（1-030-202-000） ==========
    ErrorCode SALE_OUT_NOT_EXISTS = new ErrorCode(1_020_202_000, "销售出库单不存在");
    ErrorCode SALE_OUT_DELETE_FAIL_APPROVE = new ErrorCode(1_020_202_001, "销售出库单({})已审核，无法删除");
    ErrorCode SALE_OUT_PROCESS_FAIL = new ErrorCode(1_020_202_002, "反审核失败，只有已审核的出库单才能反审核");
    ErrorCode SALE_OUT_APPROVE_FAIL = new ErrorCode(1_020_202_003, "审核失败，只有未审核的出库单才能审核");
    ErrorCode SALE_OUT_NO_EXISTS = new ErrorCode(1_020_202_004, "生成出库单失败，请重新提交");
    ErrorCode SALE_OUT_UPDATE_FAIL_APPROVE = new ErrorCode(1_020_202_005, "销售出库单({})已审核，无法修改");
    ErrorCode SALE_OUT_NOT_APPROVE = new ErrorCode(1_020_202_006, "销售出库单未审核，无法操作");
    ErrorCode SALE_OUT_FAIL_RECEIPT_PRICE_EXCEED = new ErrorCode(1_020_202_007, "收款金额({})超过销售出库单总金额({})");
    ErrorCode SALE_OUT_PROCESS_FAIL_EXISTS_RECEIPT = new ErrorCode(1_020_202_008, "反审核失败，已存在对应的收款单");

    // ========== ERP 销售退货（1-030-203-000） ==========
    ErrorCode SALE_RETURN_NOT_EXISTS = new ErrorCode(1_020_203_000, "销售退货单不存在");
    ErrorCode SALE_RETURN_DELETE_FAIL_APPROVE = new ErrorCode(1_020_203_001, "销售退货单({})已审核，无法删除");
    ErrorCode SALE_RETURN_PROCESS_FAIL = new ErrorCode(1_020_203_002, "反审核失败，只有已审核的退货单才能反审核");
    ErrorCode SALE_RETURN_APPROVE_FAIL = new ErrorCode(1_020_203_003, "审核失败，只有未审核的退货单才能审核");
    ErrorCode SALE_RETURN_NO_EXISTS = new ErrorCode(1_020_203_004, "生成退货单失败，请重新提交");
    ErrorCode SALE_RETURN_UPDATE_FAIL_APPROVE = new ErrorCode(1_020_203_005, "销售退货单({})已审核，无法修改");
    ErrorCode SALE_RETURN_NOT_APPROVE = new ErrorCode(1_020_203_006, "销售退货单未审核，无法操作");
    ErrorCode SALE_RETURN_FAIL_REFUND_PRICE_EXCEED = new ErrorCode(1_020_203_007, "退款金额({})超过销售退货单总金额({})");
    ErrorCode SALE_RETURN_PROCESS_FAIL_EXISTS_REFUND = new ErrorCode(1_020_203_008, "反审核失败，已存在对应的退款单");

    // ========== ERP 仓库 1-030-400-000 ==========
    ErrorCode WAREHOUSE_NOT_EXISTS = new ErrorCode(1_030_400_000, "仓库不存在");
    ErrorCode WAREHOUSE_NOT_ENABLE = new ErrorCode(1_030_400_001, "仓库({})未启用");
    ErrorCode WAREHOUSE_DELETE_HAS_REFERENCE = new ErrorCode(1_030_400_002, "仓库({})已被业务单据引用，无法删除，请改为停用");

    // ========== ERP 其它入库单 1-030-401-000 ==========
    ErrorCode STOCK_IN_NOT_EXISTS = new ErrorCode(1_030_401_000, "其它入库单不存在");
    ErrorCode STOCK_IN_DELETE_FAIL_APPROVE = new ErrorCode(1_030_401_001, "其它入库单({})已审核，无法删除");
    ErrorCode STOCK_IN_PROCESS_FAIL = new ErrorCode(1_030_401_002, "反审核失败，只有已审核的入库单才能反审核");
    ErrorCode STOCK_IN_APPROVE_FAIL = new ErrorCode(1_030_401_003, "审核失败，只有未审核的入库单才能审核");
    ErrorCode STOCK_IN_NO_EXISTS = new ErrorCode(1_030_401_004, "生成入库单失败，请重新提交");
    ErrorCode STOCK_IN_UPDATE_FAIL_APPROVE = new ErrorCode(1_030_401_005, "其它入库单({})已审核，无法修改");
    ErrorCode STOCK_IN_DELETE_FAIL_USED_BY_CONSTRUCTION_LOG = new ErrorCode(1_030_401_006, "甲供入库单({})已被施工日志引用，无法删除");

    // ========== ERP 其它出库单 1-030-402-000 ==========
    ErrorCode STOCK_OUT_NOT_EXISTS = new ErrorCode(1_030_402_000, "其它出库单不存在");
    ErrorCode STOCK_OUT_DELETE_FAIL_APPROVE = new ErrorCode(1_030_402_001, "其它出库单({})已审核，无法删除");
    ErrorCode STOCK_OUT_PROCESS_FAIL = new ErrorCode(1_030_402_002, "反审核失败，只有已审核的出库单才能反审核");
    ErrorCode STOCK_OUT_APPROVE_FAIL = new ErrorCode(1_030_402_003, "审核失败，只有未审核的出库单才能审核");
    ErrorCode STOCK_OUT_NO_EXISTS = new ErrorCode(1_030_402_004, "生成出库单失败，请重新提交");
    ErrorCode STOCK_OUT_UPDATE_FAIL_APPROVE = new ErrorCode(1_030_402_005, "其它出库单({})已审核，无法修改");

    // ========== ERP 库存调拨单 1-030-403-000 ==========
    ErrorCode STOCK_MOVE_NOT_EXISTS = new ErrorCode(1_030_402_000, "库存调拨单不存在");
    ErrorCode STOCK_MOVE_DELETE_FAIL_APPROVE = new ErrorCode(1_030_402_001, "库存调拨单({})已审核，无法删除");
    ErrorCode STOCK_MOVE_PROCESS_FAIL = new ErrorCode(1_030_402_002, "反审核失败，只有已审核的调拨单才能反审核");
    ErrorCode STOCK_MOVE_APPROVE_FAIL = new ErrorCode(1_030_402_003, "审核失败，只有未审核的调拨单才能审核");
    ErrorCode STOCK_MOVE_NO_EXISTS = new ErrorCode(1_030_402_004, "生成调拨号失败，请重新提交");
    ErrorCode STOCK_MOVE_UPDATE_FAIL_APPROVE = new ErrorCode(1_030_402_005, "库存调拨单({})已审核，无法修改");

    // ========== ERP 库存盘点单 1-030-403-000 ==========
    ErrorCode STOCK_CHECK_NOT_EXISTS = new ErrorCode(1_030_403_000, "库存盘点单不存在");
    ErrorCode STOCK_CHECK_DELETE_FAIL_APPROVE = new ErrorCode(1_030_403_001, "库存盘点单({})已审核，无法删除");
    ErrorCode STOCK_CHECK_PROCESS_FAIL = new ErrorCode(1_030_403_002, "反审核失败，只有已审核的盘点单才能反审核");
    ErrorCode STOCK_CHECK_APPROVE_FAIL = new ErrorCode(1_030_403_003, "审核失败，只有未审核的盘点单才能审核");
    ErrorCode STOCK_CHECK_NO_EXISTS = new ErrorCode(1_030_403_004, "生成盘点号失败，请重新提交");
    ErrorCode STOCK_CHECK_UPDATE_FAIL_APPROVE = new ErrorCode(1_030_403_005, "库存盘点单({})已审核，无法修改");

    // ========== ERP 产品库存 1-030-404-000 ==========
    ErrorCode STOCK_COUNT_NEGATIVE = new ErrorCode(1_030_404_000, "操作失败，产品({})所在仓库({})的库存：{}，小于变更数量：{}");
    ErrorCode STOCK_COUNT_NEGATIVE2 = new ErrorCode(1_030_404_001, "操作失败，产品({})所在仓库({})的库存不足");
    ErrorCode STOCK_BATCH_NOT_EXISTS = new ErrorCode(1_030_404_002, "库存批次({})不存在");
    ErrorCode STOCK_BATCH_STATUS_INVALID = new ErrorCode(1_030_404_003, "库存批次({})当前状态({})不允许操作");
    ErrorCode STOCK_BATCH_REMAIN_INSUFFICIENT = new ErrorCode(1_030_404_004, "材料({})货主({})批次({})库存不足：需求 {}，剩余 {}");
    ErrorCode STOCK_BATCH_SOURCE_EXISTS = new ErrorCode(1_030_404_005, "来源单据({}/{})已存在有效批次");
    ErrorCode STOCK_BATCH_ITEM_DUPLICATE = new ErrorCode(1_030_404_006, "同一批次中材料项({})重复");
    ErrorCode STOCK_LEDGER_UNIT_MISMATCH = new ErrorCode(1_030_404_007, "材料项({})单位({})与库存单位({})不一致");
    ErrorCode STOCK_LEDGER_BOQ_ITEM_INVALID = new ErrorCode(1_030_404_008, "材料项({})不是启用的 MATERIAL 类型");
    ErrorCode STOCK_LEDGER_SOURCE_INVALID = new ErrorCode(1_030_404_009, "库存来源单据({}/{})不合法");
    ErrorCode STOCK_LEDGER_IDEMPOTENT = new ErrorCode(1_030_404_010, "库存流水幂等键冲突：来源单据重复过账");
    ErrorCode STOCK_BATCH_COST_INVALID = new ErrorCode(1_030_404_011, "批次成本金额不合法");
    ErrorCode STOCK_BATCH_WAREHOUSE_INVALID = new ErrorCode(1_030_404_012, "仓库({})不属于项目({})的现场仓");
    ErrorCode STOCK_BATCH_NUMBER_GENERATE_FAIL = new ErrorCode(1_030_404_013, "生成库存批次号失败，请重试");
    ErrorCode STOCK_LEDGER_SOURCE_ITEM_INVALID = new ErrorCode(1_030_404_014, "库存来源明细({})不合法");
    ErrorCode STOCK_LEDGER_REVERSE_NOT_FOUND = new ErrorCode(1_030_404_015, "原库存流水不存在或已反冲：{}/{}/{}");
    ErrorCode OWNER_STOCK_ITEM_EMPTY = new ErrorCode(1_030_404_016, "甲供入库/退回明细不能为空");
    ErrorCode OWNER_STOCK_ITEM_DUPLICATE = new ErrorCode(1_030_404_017, "甲供单据中材料项({})重复");
    ErrorCode OWNER_STOCK_BATCH_INVALID = new ErrorCode(1_030_404_018, "甲供退回批次({})不属于本项目现场仓或货主 A");
    ErrorCode STOCK_AUX_CONSUME_NOT_EXISTS = new ErrorCode(1_030_404_019, "辅材核销单不存在");
    ErrorCode STOCK_AUX_CONSUME_OWNER_INVALID = new ErrorCode(1_030_404_020, "材料({})不是乙供（B）辅材，禁止走辅材核销；甲供料只能走计量消耗或甲供退回");
    ErrorCode STOCK_AUX_CONSUME_QUANTITY_INVALID = new ErrorCode(1_030_404_021, "材料({})实盘余量({})必须大于等于 0 且小于账面结存({})");
    ErrorCode STOCK_AUX_CONSUME_STATUS_INVALID = new ErrorCode(1_030_404_022, "辅材核销单({})状态({})不允许该操作");
    ErrorCode STOCK_AUX_CONSUME_BOOK_EMPTY = new ErrorCode(1_030_404_023, "材料({})当前账面结存为 0，无需核销");
    ErrorCode STOCK_AUX_CONSUME_ITEM_EMPTY = new ErrorCode(1_030_404_024, "辅材核销明细不能为空");
    ErrorCode STOCK_AUX_CONSUME_ITEM_DUPLICATE = new ErrorCode(1_030_404_025, "辅材核销明细中材料({})重复");
    ErrorCode STOCK_AUX_CONSUME_ITEM_INVALID = new ErrorCode(1_030_404_026, "辅材核销明细({})不属于本次采购入库的乙供材料");
    ErrorCode STOCK_AUX_CONSUME_OP_INVALID = new ErrorCode(1_030_404_027, "辅材核销方式({})不合法");

    // ========== ERP 产品 1-030-500-000 ==========
    ErrorCode PRODUCT_NOT_EXISTS = new ErrorCode(1_030_500_000, "产品不存在");
    ErrorCode PRODUCT_NOT_ENABLE = new ErrorCode(1_030_500_001, "产品({})未启用");
    ErrorCode PRODUCT_DELETE_FAIL_PURCHASE_ORDER_EXISTS = new ErrorCode(1_030_500_002, "产品已被采购订单引用，无法删除");
    ErrorCode PRODUCT_DELETE_FAIL_PURCHASE_IN_EXISTS = new ErrorCode(1_030_500_003, "产品已被采购入库单引用，无法删除");
    ErrorCode PRODUCT_DELETE_FAIL_PURCHASE_RETURN_EXISTS = new ErrorCode(1_030_500_004, "产品已被采购退货单引用，无法删除");
    ErrorCode PRODUCT_DELETE_FAIL_SALE_ORDER_EXISTS = new ErrorCode(1_030_500_005, "产品已被销售订单引用，无法删除");
    ErrorCode PRODUCT_DELETE_FAIL_SALE_OUT_EXISTS = new ErrorCode(1_030_500_006, "产品已被销售出库单引用，无法删除");
    ErrorCode PRODUCT_DELETE_FAIL_SALE_RETURN_EXISTS = new ErrorCode(1_030_500_007, "产品已被销售退货单引用，无法删除");
    ErrorCode PRODUCT_DELETE_FAIL_STOCK_IN_EXISTS = new ErrorCode(1_030_500_008, "产品已被其它入库单引用，无法删除");
    ErrorCode PRODUCT_DELETE_FAIL_STOCK_OUT_EXISTS = new ErrorCode(1_030_500_009, "产品已被其它出库单引用，无法删除");
    ErrorCode PRODUCT_DELETE_FAIL_STOCK_CHECK_EXISTS = new ErrorCode(1_030_500_010, "产品已被盘点单引用，无法删除");

    // ========== ERP 产品分类 1-030-501-000 ==========
    ErrorCode PRODUCT_CATEGORY_NOT_EXISTS = new ErrorCode(1_030_501_000, "产品分类不存在");
    ErrorCode PRODUCT_CATEGORY_EXITS_CHILDREN = new ErrorCode(1_030_501_001, "存在存在子产品分类，无法删除");
    ErrorCode PRODUCT_CATEGORY_PARENT_NOT_EXITS = new ErrorCode(1_030_501_002,"父级产品分类不存在");
    ErrorCode PRODUCT_CATEGORY_PARENT_ERROR = new ErrorCode(1_030_501_003, "不能设置自己为父产品分类");
    ErrorCode PRODUCT_CATEGORY_NAME_DUPLICATE = new ErrorCode(1_030_501_004, "已经存在该分类名称的产品分类");
    ErrorCode PRODUCT_CATEGORY_PARENT_IS_CHILD = new ErrorCode(1_030_501_005, "不能设置自己的子分类为父分类");
    ErrorCode PRODUCT_CATEGORY_EXITS_PRODUCT = new ErrorCode(1_030_502_002, "存在产品使用该分类，无法删除");

    // ========== ERP 产品单位 1-030-502-000 ==========
    ErrorCode PRODUCT_UNIT_NOT_EXISTS = new ErrorCode(1_030_502_000, "产品单位不存在");
    ErrorCode PRODUCT_UNIT_NAME_DUPLICATE = new ErrorCode(1_030_502_001, "已存在该名字的产品单位");
    ErrorCode PRODUCT_UNIT_EXITS_PRODUCT = new ErrorCode(1_030_502_002, "存在产品使用该单位，无法删除");

    // ========== ERP 结算账户 1-030-600-000 ==========
    ErrorCode ACCOUNT_NOT_EXISTS = new ErrorCode(1_030_600_000, "结算账户不存在");
    ErrorCode ACCOUNT_NOT_ENABLE = new ErrorCode(1_030_600_001, "结算账户({})未启用");
    ErrorCode ACCOUNT_TYPE_INVALID = new ErrorCode(1_030_600_002, "账户类型({})不合法，仅支持 PUBLIC/PRIVATE");
    ErrorCode ACCOUNT_HOLDER_NAME_REQUIRED = new ErrorCode(1_030_600_003, "私户必须填写持有人姓名");
    ErrorCode ACCOUNT_DELETE_HAS_REFERENCE = new ErrorCode(1_030_600_004, "结算账户({})已被业务单据引用，无法删除，请改为停用");
    ErrorCode ACCOUNT_PUBLIC_BANK_HOLDER_REQUIRED = new ErrorCode(1_030_600_005, "公户必须填写开户户名");
    ErrorCode ACCOUNT_PUBLIC_BANK_ACCOUNT_NO_REQUIRED = new ErrorCode(1_030_600_006, "公户必须填写银行账号");
    ErrorCode ACCOUNT_PUBLIC_BANK_NAME_REQUIRED = new ErrorCode(1_030_600_007, "公户必须填写开户银行");

    // ========== ERP 付款单 1-030-601-000 ==========
    ErrorCode FINANCE_PAYMENT_NOT_EXISTS = new ErrorCode(1_030_601_000, "付款单不存在");
    ErrorCode FINANCE_PAYMENT_DELETE_FAIL_APPROVE = new ErrorCode(1_030_601_001, "付款单({})已审核，无法删除");
    ErrorCode FINANCE_PAYMENT_PROCESS_FAIL = new ErrorCode(1_030_601_002, "反审核失败，只有已审核的付款单才能反审核");
    ErrorCode FINANCE_PAYMENT_APPROVE_FAIL = new ErrorCode(1_030_601_003, "审核失败，只有未审核的付款单才能审核");
    ErrorCode FINANCE_PAYMENT_NO_EXISTS = new ErrorCode(1_030_601_004, "生成付款单号失败，请重新提交");
    ErrorCode FINANCE_PAYMENT_UPDATE_FAIL_APPROVE = new ErrorCode(1_030_601_005, "付款单({})已审核，无法修改");

    // ========== ERP 收款单 1-030-602-000 ==========
    ErrorCode FINANCE_RECEIPT_NOT_EXISTS = new ErrorCode(1_030_602_000, "收款单不存在");
    ErrorCode FINANCE_RECEIPT_DELETE_FAIL_APPROVE = new ErrorCode(1_030_602_001, "收款单({})已审核，无法删除");
    ErrorCode FINANCE_RECEIPT_PROCESS_FAIL = new ErrorCode(1_030_602_002, "反审核失败，只有已审核的收款单才能反审核");
    ErrorCode FINANCE_RECEIPT_APPROVE_FAIL = new ErrorCode(1_030_602_003, "审核失败，只有未审核的收款单才能审核");
    ErrorCode FINANCE_RECEIPT_NO_EXISTS = new ErrorCode(1_030_602_004, "生成收款单号失败，请重新提交");
    ErrorCode FINANCE_RECEIPT_UPDATE_FAIL_APPROVE = new ErrorCode(1_030_602_005, "收款单({})已审核，无法修改");

}
