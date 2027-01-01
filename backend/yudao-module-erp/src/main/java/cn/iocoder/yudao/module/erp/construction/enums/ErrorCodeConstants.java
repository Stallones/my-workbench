package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * erp 错误码枚举类
 *
 * erp 系统，使用 1-031-000-000 段
 */
public interface ErrorCodeConstants {

    // ========== 项目（1-031-001-000） ==========
    ErrorCode PROJECT_NOT_EXISTS = new ErrorCode(1_031_001_000, "项目不存在");
    ErrorCode PROJECT_NO_EXISTS = new ErrorCode(1_031_001_001, "项目编号({})已存在");
    ErrorCode PROJECT_DELETE_FAIL = new ErrorCode(1_031_001_002, "项目({})删除失败");
    ErrorCode PROJECT_DELETE_FAIL_CONTRACT_EXISTS = new ErrorCode(1_031_001_003, "项目({})存在合同，无法删除");
    ErrorCode PROJECT_STATUS_INVALID = new ErrorCode(1_031_001_004, "项目状态({})不合法");
    ErrorCode PROJECT_DELETE_FAIL_WORK_LOG_EXISTS = new ErrorCode(1_031_001_005, "项目({})存在记工单，无法删除");
    ErrorCode PROJECT_TYPE_INVALID = new ErrorCode(1_031_001_006, "项目类型({})不合法");
    ErrorCode PROJECT_OVERHEAD_DEFAULT_FORBIDDEN = new ErrorCode(1_031_001_007, "公司公共费用项目不能设为默认项目");
    ErrorCode PROJECT_OVERHEAD_DELETE_FORBIDDEN = new ErrorCode(1_031_001_008, "公司公共费用项目不能删除");
    ErrorCode PROJECT_OVERHEAD_OPERATION_FORBIDDEN = new ErrorCode(1_031_001_009, "公司公共费用项目不支持该工程业务操作");
    ErrorCode PROJECT_OVERHEAD_NOT_EXISTS = new ErrorCode(1_031_001_010, "未配置公司公共费用项目");

    // ========== 合同（1-031-002-000） ==========
    ErrorCode CONTRACT_NOT_EXISTS = new ErrorCode(1_031_002_000, "合同不存在");
    ErrorCode CONTRACT_NO_EXISTS = new ErrorCode(1_031_002_001, "合同编号({})已存在");
    ErrorCode CONTRACT_DELETE_FAIL = new ErrorCode(1_031_002_002, "合同({})删除失败");
    ErrorCode CONTRACT_RETENTION_RATE_INVALID = new ErrorCode(1_031_002_003, "合同质保金比例必须在 0 到 1 之间");
    ErrorCode CONTRACT_PARENT_INVALID = new ErrorCode(1_031_002_004, "父合同({})不存在或不属于同一项目");
    ErrorCode CONTRACT_STATUS_INVALID = new ErrorCode(1_031_002_005, "合同状态({})不合法");
    ErrorCode CONTRACT_TYPE_INVALID = new ErrorCode(1_031_002_006, "合同类型({})不合法");
    ErrorCode CONTRACT_PARTY_TYPE_INVALID = new ErrorCode(1_031_002_007, "合同相对方类型({})不合法");
    ErrorCode CONTRACT_PRICING_METHOD_INVALID = new ErrorCode(1_031_002_008, "合同计价方式({})不合法");
    ErrorCode CONTRACT_PARENT_SELF = new ErrorCode(1_031_002_009, "父合同不能是合同自身");
    ErrorCode CONTRACT_DELETE_FAIL_CHILD_EXISTS = new ErrorCode(1_031_002_010, "合同({})存在子合同，无法删除");
    ErrorCode CONTRACT_UPDATE_FAIL_CHILD_EXISTS = new ErrorCode(1_031_002_011, "合同({})存在子合同，无法变更所属项目");
    ErrorCode CONTRACT_SUPPLIER_REQUIRED = new ErrorCode(1_031_002_012, "供应商合同必须选择供应商");
    ErrorCode CONTRACT_DELETE_FAIL_REFERENCE = new ErrorCode(1_031_002_013, "合同({})已被台班或机械月结引用，无法删除");
    ErrorCode CONTRACT_UPDATE_FAIL_REFERENCE = new ErrorCode(1_031_002_014, "合同({})已被台班或机械月结引用，不能修改项目、合同类型或供应商");
    ErrorCode CONTRACT_TAX_PERCENT_INVALID = new ErrorCode(1_031_002_015, "合同税点必须在 0 到 100 之间");

    // ========== 项目成员（1-031-003-000） ==========
    ErrorCode PROJECT_MEMBER_NOT_EXISTS = new ErrorCode(1_031_003_000, "项目成员不存在");
    ErrorCode PROJECT_MEMBER_EXISTS = new ErrorCode(1_031_003_001, "项目({})下用户({})已是成员");
    ErrorCode PROJECT_MEMBER_USER_NOT_EXISTS = new ErrorCode(1_031_003_002, "系统用户({})不存在");

    // ========== 项目现场仓（1-031-004-000） ==========
    ErrorCode PROJECT_WAREHOUSE_NOT_EXISTS = new ErrorCode(1_031_004_000, "项目现场仓映射不存在");
    ErrorCode PROJECT_WAREHOUSE_EXISTS = new ErrorCode(1_031_004_001, "项目({})已关联仓库({})");
    ErrorCode PROJECT_WAREHOUSE_DEFAULT_EXISTS = new ErrorCode(1_031_004_002, "项目({})已存在默认仓");
    ErrorCode PROJECT_WAREHOUSE_ERP_WAREHOUSE_NOT_EXISTS = new ErrorCode(1_031_004_003, "ERP 仓库({})不存在");
    ErrorCode PROJECT_WAREHOUSE_BOUND_OTHER_PROJECT = new ErrorCode(1_031_004_004, "仓库({})已关联其他项目({})，请先解除原关联");

    // ========== ERP 单据关联（1-031-005-000） ==========
    ErrorCode PROJECT_ERP_DOC_NOT_EXISTS = new ErrorCode(1_031_005_000, "ERP 单据关联不存在");
    ErrorCode PROJECT_ERP_DOC_EXISTS = new ErrorCode(1_031_005_001, "ERP 单据({}/{})已被项目关联");

    // ========== 工种（1-031-010-000） ==========
    ErrorCode WORK_TYPE_NOT_EXISTS = new ErrorCode(1_031_010_000, "工种不存在");
    ErrorCode WORK_TYPE_CODE_EXISTS = new ErrorCode(1_031_010_001, "工种编码({})已存在");
    ErrorCode WORK_TYPE_STATUS_INVALID = new ErrorCode(1_031_010_002, "工种状态({})不合法");
    ErrorCode WORK_TYPE_DAILY_WAGE_INVALID = new ErrorCode(1_031_010_003, "工种默认日工价({})不合法，不能为负");
    ErrorCode WORK_TYPE_DELETE_HAS_REFERENCE = new ErrorCode(1_031_010_004, "工种({})已被业务单据引用，无法删除，请改为停用");

    // ========== 工人（1-031-011-000） ==========
    ErrorCode WORKER_NOT_EXISTS = new ErrorCode(1_031_011_000, "工人不存在");
    ErrorCode WORKER_NO_EXISTS = new ErrorCode(1_031_011_001, "工人编号({})已存在");
    ErrorCode WORKER_ID_CARD_EXISTS = new ErrorCode(1_031_011_002, "身份证号已存在");
    ErrorCode WORKER_STATUS_INVALID = new ErrorCode(1_031_011_003, "工人状态({})不合法");
    ErrorCode WORKER_ID_CARD_REQUIRED = new ErrorCode(1_031_011_004, "身份证号不能为空");
    ErrorCode WORKER_TAX_TYPE_INVALID = new ErrorCode(1_031_011_005, "个税类型({})不合法");
    ErrorCode WORKER_LEAVE_HAS_LOAN = new ErrorCode(1_031_011_006, "工人({})存在未结清借支，无法办理退场");
    ErrorCode WORKER_DAILY_WAGE_INVALID = new ErrorCode(1_031_011_007, "工人默认日工价({})不合法，不能为负");
    ErrorCode WORKER_DELETE_HAS_REFERENCE = new ErrorCode(1_031_011_008, "工人({})已被业务单据引用，无法删除，请改为停用");
    ErrorCode WORKER_PAY_MODE_INVALID = new ErrorCode(1_031_011_009, "工人计薪方式({})不合法");
    ErrorCode WORKER_MONTHLY_SALARY_REQUIRED = new ErrorCode(1_031_011_010, "固定月薪人员的默认月薪必须大于 0");

    // ========== 班组（1-031-012-000） ==========
    ErrorCode TEAM_NOT_EXISTS = new ErrorCode(1_031_012_000, "班组不存在");
    ErrorCode TEAM_NO_EXISTS = new ErrorCode(1_031_012_001, "班组编号({})已存在");
    ErrorCode TEAM_STATUS_INVALID = new ErrorCode(1_031_012_002, "班组状态({})不合法");
    ErrorCode TEAM_MEMBER_NOT_EXISTS = new ErrorCode(1_031_012_003, "班组成员不存在");
    ErrorCode TEAM_MEMBER_EXISTS = new ErrorCode(1_031_012_004, "班组({})下工人({})已是成员");
    ErrorCode TEAM_MEMBER_LEADER_INVALID = new ErrorCode(1_031_012_005, "班组长({})必须是班组成员");
    ErrorCode TEAM_DELETE_HAS_REFERENCE = new ErrorCode(1_031_012_006, "班组({})已被业务单据引用，无法删除，请改为停用");

    // ========== 工价（1-031-013-000） ==========
    ErrorCode WORK_RATE_NOT_EXISTS = new ErrorCode(1_031_013_000, "工价不存在");
    ErrorCode WORK_RATE_DUPLICATE = new ErrorCode(1_031_013_001, "工价已存在（范围 {}/{}/{}，生效日期 {}）");
    ErrorCode WORK_RATE_SCOPE_INVALID = new ErrorCode(1_031_013_002, "工价范围({}/{})不合法");
    ErrorCode WORK_RATE_AMOUNT_INVALID = new ErrorCode(1_031_013_003, "工价单价必须大于 0，加班倍率必须大于 0");
    ErrorCode WORK_RATE_EFFECTIVE_INVALID = new ErrorCode(1_031_013_004, "工价生效区间不合法");
    ErrorCode WORK_RATE_NOT_FOUND = new ErrorCode(1_031_013_005, "未找到有效工价（工人 {}，班组 {}，工种 {}，项目 {}，日期 {}）");

    // ========== 记工（1-031-014-000） ==========
    ErrorCode WORK_LOG_NOT_EXISTS = new ErrorCode(1_031_014_000, "记工单不存在");
    ErrorCode WORK_LOG_EXISTS = new ErrorCode(1_031_014_001, "记工单已存在（项目 {}，日期 {}）");
    ErrorCode WORK_LOG_STATUS_INVALID = new ErrorCode(1_031_014_002, "记工单状态({})不合法");
    ErrorCode WORK_LOG_ITEM_EMPTY = new ErrorCode(1_031_014_003, "记工明细不能为空");
    ErrorCode WORK_LOG_ITEM_WORKER_DUPLICATE = new ErrorCode(1_031_014_004, "记工明细中工人({})重复");
    ErrorCode WORK_LOG_ITEM_HOURS_INVALID = new ErrorCode(1_031_014_005, "记工工时不能为负，且正常工时与加班工时之和必须大于 0");
    ErrorCode WORK_LOG_UPDATE_FAIL_NOT_DRAFT = new ErrorCode(1_031_014_006, "记工单({})不是草稿，无法修改");
    ErrorCode WORK_LOG_DELETE_FAIL_NOT_DRAFT = new ErrorCode(1_031_014_007, "记工单({})不是草稿，无法删除");
    ErrorCode WORK_LOG_CONFIRM_FAIL_STATUS = new ErrorCode(1_031_014_008, "记工单({})当前状态不允许确认");
    ErrorCode WORK_LOG_VOID_FAIL_STATUS = new ErrorCode(1_031_014_009, "记工单({})当前状态不允许作废");
    ErrorCode WORK_LOG_VOID_FAIL_PAYROLL_EXISTS = new ErrorCode(1_031_014_010, "记工单({})的明细已进入工资单，无法作废");
    ErrorCode WORK_LOG_VOID_FAIL_PAYROLL_PAID = new ErrorCode(1_031_014_011, "记工单({})关联的工资单已部分/全额付款，无法作废");
    ErrorCode WORK_LOG_ATTENDANCE_TYPE_INVALID = new ErrorCode(1_031_014_011, "出勤类型({})不合法");
    ErrorCode WORK_LOG_ITEM_DAILY_WAGE_INVALID = new ErrorCode(1_031_014_012, "记工明细日工价({})不合法，不能为负；工人和工种都未配置默认日工价时不能记工");
    ErrorCode WORK_LOG_CHECK_IN_WORKER_EMPTY = new ErrorCode(1_031_014_013, "签到工人不能为空");
    ErrorCode WORK_LOG_CHECK_IN_FAIL_STATUS = new ErrorCode(1_031_014_014, "记工单({})当前状态不允许签到");
    ErrorCode WORK_LOG_ITEM_UPDATE_FAIL_PAYROLL = new ErrorCode(1_031_014_015, "记工明细({})已进入工资单，无法修改");
    ErrorCode WORK_LOG_ITEM_NOT_EXISTS = new ErrorCode(1_031_014_016, "记工明细不存在");
    ErrorCode WORK_LOG_RETURN_FAIL_STATUS = new ErrorCode(1_031_014_017, "记工单({})当前状态不允许退回，仅待确认单据可退回");
    ErrorCode WORK_LOG_ATTACHMENT_NOT_EXISTS = new ErrorCode(1_031_014_018, "记工附件不存在");
    ErrorCode WORK_LOG_ATTACHMENT_STATUS_INVALID = new ErrorCode(1_031_014_019, "记工单({})当前状态不允许新增/删除附件");
    ErrorCode WORK_LOG_ATTACHMENT_BIZ_REQUIRED = new ErrorCode(1_031_014_020, "记工附件必须指定记工单");
    ErrorCode WORK_LOG_ITEM_OVERTIME_MULTIPLIER_INVALID = new ErrorCode(1_031_014_021, "记工明细加班倍率({})必须大于 0");

    // ========== 工资（1-031-015-000） ==========
    ErrorCode PAYROLL_NOT_EXISTS = new ErrorCode(1_031_015_000, "工资单不存在");
    ErrorCode PAYROLL_NO_WORK_LOG = new ErrorCode(1_031_015_001, "所选范围内没有可生成工资的已确认记工");
    ErrorCode PAYROLL_STATUS_INVALID = new ErrorCode(1_031_015_002, "工资单状态({})不合法");
    ErrorCode PAYROLL_UPDATE_FAIL_NOT_DRAFT = new ErrorCode(1_031_015_003, "工资单({})不是草稿，无法修改");
    ErrorCode PAYROLL_DELETE_FAIL_NOT_DRAFT = new ErrorCode(1_031_015_004, "工资单({})不是草稿，无法删除");
    ErrorCode PAYROLL_CONFIRM_FAIL_STATUS = new ErrorCode(1_031_015_005, "工资单({})当前状态不允许确认");
    ErrorCode PAYROLL_VOID_FAIL_STATUS = new ErrorCode(1_031_015_006, "工资单({})当前状态不允许作废");
    ErrorCode PAYROLL_LOAN_OFFSET_EXCEED = new ErrorCode(1_031_015_007, "工人({})借支冲销金额超过未结清借支余额");
    ErrorCode PAYROLL_LOAN_OFFSET_INVALID = new ErrorCode(1_031_015_008, "借支冲销、扣款、税额不能为负");
    ErrorCode PAYROLL_NET_AMOUNT_NEGATIVE = new ErrorCode(1_031_015_009, "工人({})实发金额不能为负");
    ErrorCode PAYROLL_SCOPE_INVALID = new ErrorCode(1_031_015_010, "工资单范围({}/{})不合法");
    ErrorCode PAYROLL_PERIOD_INVALID = new ErrorCode(1_031_015_011, "工资月份({})不合法，应为 yyyy-MM");
    ErrorCode PAYROLL_VOID_FAIL_PAID = new ErrorCode(1_031_015_012, "工资单({})已发生付款，无法作废");
    ErrorCode PAYROLL_WORK_LOG_CHANGED = new ErrorCode(1_031_015_013, "记工明细已被其他工资单占用，请刷新后重试");
    ErrorCode PAYROLL_REIMBURSE_ITEM_NOT_MATCHED = new ErrorCode(1_031_015_014, "随工资报销({})的明细（工人 {}，项目 {}）找不到对应的工资明细");
    ErrorCode PAYROLL_WORK_LOG_PAYROLL_LOCKED = new ErrorCode(1_031_015_015, "记工单({})关联的工资单已付款，无法回滚");
    ErrorCode PAYROLL_WORK_LOG_WITHDRAW_NET_NEGATIVE = new ErrorCode(1_031_015_016, "记工单({})退出工资单后工人({})实发为负，请先调整借支冲销/扣款");
    ErrorCode PAYROLL_DRAFT_EXISTS = new ErrorCode(1_031_015_017, "该月项目已有草稿工资单({})，记工确认会自动归集；如需重算请先删除草稿");
    ErrorCode PAYROLL_REIMBURSE_SCOPE_NOT_MATCHED = new ErrorCode(1_031_015_018, "随工资报销的工人({})、项目({})、班组({})不在工资单范围内");
    ErrorCode PAYROLL_ALLOC_NOT_EDITABLE = new ErrorCode(1_031_015_019, "记工来源的项目拆解金额不可手工修改，请通过记工单调整");
    ErrorCode PAYROLL_ALLOC_AMOUNT_INVALID = new ErrorCode(1_031_015_020, "月薪金额不能为负");

    // ========== 借支（1-031-016-000） ==========
    ErrorCode LOAN_NOT_EXISTS = new ErrorCode(1_031_016_000, "借支不存在");
    ErrorCode LOAN_STATUS_INVALID = new ErrorCode(1_031_016_001, "借支状态({})不合法");
    ErrorCode LOAN_AMOUNT_INVALID = new ErrorCode(1_031_016_002, "借款金额必须大于 0");
    ErrorCode LOAN_BORROWER_INVALID = new ErrorCode(1_031_016_003, "借款人({}/{})不合法");
    ErrorCode LOAN_UPDATE_FAIL_STATUS = new ErrorCode(1_031_016_004, "借支({})不是待放款状态，无法修改");
    ErrorCode LOAN_DELETE_FAIL_STATUS = new ErrorCode(1_031_016_005, "借支({})不是待放款状态，无法删除");
    ErrorCode LOAN_PAY_FAIL_STATUS = new ErrorCode(1_031_016_006, "借支({})当前状态不允许放款");
    ErrorCode LOAN_OFFSET_EXCEED = new ErrorCode(1_031_016_007, "借支冲销金额({})超过未结清余额({})");
    ErrorCode LOAN_BALANCE_NEGATIVE = new ErrorCode(1_031_016_008, "借支余额不能为负");
    ErrorCode LOAN_BORROWER_TYPE_INVALID = new ErrorCode(1_031_016_009, "借款人类型({})不合法");

    // ========== 报销（1-031-050-000） ==========
    ErrorCode REIMBURSE_NOT_EXISTS = new ErrorCode(1_031_050_000, "报销单不存在");
    ErrorCode REIMBURSE_ITEM_EMPTY = new ErrorCode(1_031_050_001, "报销明细不能为空");
    ErrorCode REIMBURSE_ITEM_AMOUNT_INVALID = new ErrorCode(1_031_050_002, "报销明细金额必须大于 0，税额必须在 0 到金额之间");
    ErrorCode REIMBURSE_TOTAL_AMOUNT_INVALID = new ErrorCode(1_031_050_003, "报销总金额必须大于 0");
    ErrorCode REIMBURSE_UPDATE_FAIL_NOT_DRAFT = new ErrorCode(1_031_050_004, "报销单({})不是草稿，无法修改");
    ErrorCode REIMBURSE_DELETE_FAIL_NOT_DRAFT = new ErrorCode(1_031_050_005, "报销单({})不是草稿，无法删除");
    ErrorCode REIMBURSE_APPROVE_FAIL_STATUS = new ErrorCode(1_031_050_006, "报销单({})当前状态不允许审批");
    ErrorCode REIMBURSE_APPROVED_AMOUNT_INVALID = new ErrorCode(1_031_050_007, "审批金额({})必须在 0 到报销总金额({})之间");
    ErrorCode REIMBURSE_LOAN_OFFSET_INVALID = new ErrorCode(1_031_050_008, "冲借支金额({})必须在 0 到审批金额({})之间");
    ErrorCode REIMBURSE_VOID_FAIL_STATUS = new ErrorCode(1_031_050_009, "报销单({})当前状态不允许作废");
    ErrorCode REIMBURSE_VOID_FAIL_PAID = new ErrorCode(1_031_050_010, "报销单({})已发生付款，无法作废");
    ErrorCode REIMBURSE_VOID_FAIL_PAYROLL = new ErrorCode(1_031_050_011, "报销单({})已进入工资单，无法作废");
    ErrorCode REIMBURSE_APPLICANT_TYPE_INVALID = new ErrorCode(1_031_050_012, "报销申请人类型({})不合法");
    ErrorCode REIMBURSE_APPLICANT_INVALID = new ErrorCode(1_031_050_013, "报销申请人({}/{})不合法");
    ErrorCode REIMBURSE_EXPENSE_CATEGORY_INVALID = new ErrorCode(1_031_050_014, "报销费用类型({})不合法");
    ErrorCode REIMBURSE_PAY_WITH_SALARY_ITEM_INVALID = new ErrorCode(1_031_050_015, "随工资发放的报销明细必须填写工人");
    ErrorCode REIMBURSE_PAY_WITH_SALARY_APPLICANT_INVALID = new ErrorCode(1_031_050_016, "随工资发放的报销申请人必须是工人");
    ErrorCode REIMBURSE_PAY_WITH_SALARY_PAYMENT_NOT_ALLOWED = new ErrorCode(1_031_050_017, "报销单({})随工资发放，不允许单独付款");
    ErrorCode REIMBURSE_LOAN_OFFSET_APPLICANT_NOT_WORKER = new ErrorCode(1_031_050_018, "只有工人类型的报销申请单可以冲借支");
    ErrorCode REIMBURSE_ATTACHMENT_NOT_EXISTS = new ErrorCode(1_031_050_019, "报销附件不存在");
    ErrorCode REIMBURSE_PAYROLL_LINK_FAILED = new ErrorCode(1_031_050_020, "报销单({})已被其他工资单占用，请刷新后重试");
    ErrorCode REIMBURSE_PAY_WITH_SALARY_PROJECT_REQUIRED = new ErrorCode(1_031_050_021, "随工资发放的报销单必须填写项目");
    ErrorCode REIMBURSE_MACHINE_COST_INCLUDED_CONFLICT = new ErrorCode(1_031_050_022, "报销明细({})关联的机械({})租金已{}，请确认是否重复计费并填写覆盖原因");
    ErrorCode REIMBURSE_MACHINE_OVERRIDE_REASON_REQUIRED = new ErrorCode(1_031_050_023, "报销明细({})覆盖机械含油/含修标记时必须填写原因");
    ErrorCode REIMBURSE_APPROVE_ATTACHMENT_REQUIRED = new ErrorCode(1_031_050_024, "报销单({})必须至少上传 1 张付款截图凭证才允许审批");
    ErrorCode REIMBURSE_ATTACHMENT_STATUS_INVALID = new ErrorCode(1_031_050_025, "报销单({})当前状态不允许新增/删除附件");
    ErrorCode REIMBURSE_ATTACHMENT_BIZ_REQUIRED = new ErrorCode(1_031_050_026, "报销附件必须指定报销单");
    ErrorCode REIMBURSE_CLAIMANT_INVALID = new ErrorCode(1_031_050_027, "报销人({}/{})不合法");
    ErrorCode REIMBURSE_PURCHASE_IN_INVALID = new ErrorCode(1_031_050_028, "关联采购入库单({})不存在或未结清");
    ErrorCode REIMBURSE_PURCHASE_IN_AMOUNT_INVALID = new ErrorCode(1_031_050_029, "关联采购入库单可核销金额不足：需要 {}，可用 {}");
    ErrorCode REIMBURSE_SETTLE_FAIL_STATUS = new ErrorCode(1_031_050_030, "报销单({})当前状态不允许核销");
    ErrorCode REIMBURSE_SETTLE_ACCOUNT_REQUIRED = new ErrorCode(1_031_050_031, "账户打款核销必须选择出款账户");
    ErrorCode REIMBURSE_SETTLE_LOAN_OFFSET_INVALID = new ErrorCode(1_031_050_032, "冲借支金额({})超过报销金额或未结清借支余额");
    ErrorCode REIMBURSE_SETTLE_LOAN_OFFSET_NOT_WORKER = new ErrorCode(1_031_050_033, "只有工人报销可以冲抵个人借支");
    ErrorCode REIMBURSE_UNSETTLE_FAIL_STATUS = new ErrorCode(1_031_050_034, "报销单({})当前状态不允许取消核销");
    ErrorCode REIMBURSE_SETTLE_PAY_WITH_SALARY_NOT_ALLOWED = new ErrorCode(1_031_050_035, "随工资发放的报销单({})请在工资单中结清");
    ErrorCode REIMBURSE_PAY_CHANNEL_INVALID = new ErrorCode(1_031_050_036, "原私下支付方式({})不合法");
    ErrorCode REIMBURSE_SETTLE_CLAIMANT_MISMATCH = new ErrorCode(1_031_050_037, "批量核销的报销记录必须属于同一报销人");
    ErrorCode REIMBURSE_EXPENSE_DATE_REQUIRED = new ErrorCode(1_031_050_038, "快捷报销的实际消费日期不能为空");
    ErrorCode REIMBURSE_SUMMARY_REQUIRED = new ErrorCode(1_031_050_039, "快捷报销的摘要/事由不能为空");
    ErrorCode REIMBURSE_PURCHASE_LINK_CATEGORY_INVALID = new ErrorCode(1_031_050_040, "只有采购垫付类别的报销可以关联采购入库单");
    ErrorCode REIMBURSE_PAY_WITH_SALARY_PROJECT_MISMATCH = new ErrorCode(1_031_050_041, "随工资发放的报销明细项目({})必须与报销单项目({})一致");
    ErrorCode REIMBURSE_PAY_WITH_SALARY_TEAM_MISMATCH = new ErrorCode(1_031_050_042, "同一张随工资发放的报销单，其明细必须属于同一班组");
    ErrorCode REIMBURSE_PAY_WITH_SALARY_PAYROLL_CLOSED = new ErrorCode(1_031_050_043, "报销单({})所属月份的工资单已确认或发放，请改由下期工资发放");
    ErrorCode REIMBURSE_BATCH_APPROVE_EMPTY = new ErrorCode(1_031_050_044, "批量审批的报销单不能为空");
    ErrorCode REIMBURSE_BATCH_APPROVE_STATUS = new ErrorCode(1_031_050_045, "报销单({})不是待审批状态，无法批量审批");
    ErrorCode REIMBURSE_BATCH_APPROVE_MACHINE_CONFLICT = new ErrorCode(1_031_050_046, "报销单({})存在机械租金含油/含修冲突：{}，请先处理后再批量审批");
    ErrorCode REIMBURSE_CLAIMANT_NAME_MISMATCH = new ErrorCode(1_031_050_047, "报销人姓名({})与所选{}档案({})的姓名({})不一致");

    // ========== 付款（1-031-060-000） ==========
    ErrorCode PAYMENT_NOT_EXISTS = new ErrorCode(1_031_060_000, "付款单不存在");
    ErrorCode PAYMENT_ITEM_EMPTY = new ErrorCode(1_031_060_001, "付款明细不能为空");
    ErrorCode PAYMENT_ITEM_AMOUNT_INVALID = new ErrorCode(1_031_060_002, "付款明细金额必须大于 0");
    ErrorCode PAYMENT_ITEM_EXCEED_PAYABLE = new ErrorCode(1_031_060_003, "付款明细金额({})超过可付金额({})");
    ErrorCode PAYMENT_ITEM_BIZ_TYPE_INVALID = new ErrorCode(1_031_060_004, "付款明细业务类型({})不合法");
    ErrorCode PAYMENT_ITEM_DUPLICATE = new ErrorCode(1_031_060_005, "付款明细({}/{})重复");
    ErrorCode PAYMENT_TYPE_INVALID = new ErrorCode(1_031_060_006, "付款类型({})不合法");
    ErrorCode PAYEE_TYPE_INVALID = new ErrorCode(1_031_060_007, "收款对象类型({})不合法");
    ErrorCode PAYMENT_METHOD_INVALID = new ErrorCode(1_031_060_008, "付款方式({})不合法");
    ErrorCode PAYMENT_UPDATE_FAIL_NOT_DRAFT = new ErrorCode(1_031_060_009, "付款单({})不是草稿，无法修改");
    ErrorCode PAYMENT_DELETE_FAIL_NOT_DRAFT = new ErrorCode(1_031_060_010, "付款单({})不是草稿，无法删除");
    ErrorCode PAYMENT_APPROVE_FAIL_STATUS = new ErrorCode(1_031_060_011, "付款单({})当前状态不允许审批");
    ErrorCode PAYMENT_POST_FAIL_STATUS = new ErrorCode(1_031_060_012, "付款单({})当前状态不允许过账");
    ErrorCode PAYMENT_VOID_FAIL_STATUS = new ErrorCode(1_031_060_013, "付款单({})当前状态不允许作废");
    ErrorCode PAYMENT_VOID_FAIL_POSTED = new ErrorCode(1_031_060_014, "付款单({})已过账，无法作废");
    ErrorCode PAYMENT_SOURCE_NOT_PAYABLE = new ErrorCode(1_031_060_015, "源单({}/{})当前状态不允许付款");
    ErrorCode PAYMENT_SOURCE_AMOUNT_CHANGED = new ErrorCode(1_031_060_016, "源单({}/{})应付金额已变化，请刷新后重试");
    ErrorCode PAYMENT_REIMBURSE_PAY_WITH_SALARY = new ErrorCode(1_031_060_017, "报销单({})随工资发放，不允许单独付款");
    ErrorCode PAYMENT_LOAN_AMOUNT_MISMATCH = new ErrorCode(1_031_060_018, "借支({})不支持部分放款，付款金额必须等于借支金额({})");
    ErrorCode PAYMENT_PROJECT_REQUIRED_FOR_COST = new ErrorCode(1_031_060_019, "付款单({})未指定项目，无法写入费用成本");
    ErrorCode PAYMENT_ITEM_NOT_EXISTS = new ErrorCode(1_031_060_020, "付款明细不存在");
    ErrorCode PAYMENT_ITEM_FAIL_STATUS = new ErrorCode(1_031_060_021, "付款明细({})当前状态不允许标记失败");
    ErrorCode PAYMENT_FAIL_SOURCE_NOT_REVERSIBLE = new ErrorCode(1_031_060_022, "付款明细({})的源单已发生变化，无法回滚");
    ErrorCode PAYMENT_POST_NO_RETRY_ITEM = new ErrorCode(1_031_060_023, "付款单({})没有待重试的付款明细");
    ErrorCode PAYMENT_TOTAL_AMOUNT_INVALID = new ErrorCode(1_031_060_024, "付款总金额必须大于 0");
    ErrorCode PAYMENT_ITEM_SOURCE_NOT_EXISTS = new ErrorCode(1_031_060_025, "付款源单({}/{})不存在");
    ErrorCode PAYMENT_FAIL_LOAN_OFFSET_EXISTS = new ErrorCode(1_031_060_026, "借支({})已发生冲销，请先作废相关工资单/报销单后再标记付款失败");
    // 阶段一：统一付款引擎（采购入/退、跨项目分摊）
    ErrorCode PAYMENT_ITEM_RETURN_AMOUNT_INVALID = new ErrorCode(1_031_060_027, "采购退货付款明细金额必须小于 0 且绝对值不超过可退余额({})");
    ErrorCode PAYMENT_PURCHASE_PAYEE_INVALID = new ErrorCode(1_031_060_028, "采购付款的收款对象必须为供应商");
    ErrorCode PAYMENT_PURCHASE_ITEM_TYPE_INVALID = new ErrorCode(1_031_060_029, "采购付款明细只能包含采购入库或采购退货");
    ErrorCode PAYMENT_PURCHASE_SUPPLIER_MISMATCH = new ErrorCode(1_031_060_030, "付款明细源单({}/{})的供应商与收款供应商不一致");
    ErrorCode PAYMENT_ITEM_NEGATIVE_NOT_ALLOWED = new ErrorCode(1_031_060_031, "付款明细({}/{})金额必须大于 0");
    ErrorCode PAYMENT_ALLOCATION_SUM_MISMATCH = new ErrorCode(1_031_060_032, "付款明细({})项目分摊合计({})与付款金额({})不一致");
    ErrorCode PAYMENT_ALLOCATION_AMOUNT_INVALID = new ErrorCode(1_031_060_033, "付款项目分摊金额必须大于 0");
    ErrorCode PAYMENT_SOURCE_NOT_APPROVED = new ErrorCode(1_031_060_034, "源单({}/{})未审核，不允许付款");
    ErrorCode PAYMENT_SOURCE_INVALID = new ErrorCode(1_031_060_035, "付款源单({}/{})不存在或不合法");
    ErrorCode PAYMENT_MACHINE_PAYEE_INVALID = new ErrorCode(1_031_060_036, "机械付款的收款对象必须为供应商");
    ErrorCode PAYMENT_MACHINE_ITEM_TYPE_INVALID = new ErrorCode(1_031_060_037, "机械付款明细只能包含机械月结或机械台班");
    ErrorCode PAYMENT_SOURCE_PROJECT_MISMATCH = new ErrorCode(1_031_060_038, "付款明细源单({}/{})的项目与付款单头项目({})不一致，跨项目付款请清空单头项目按源单分摊");
    ErrorCode PAYMENT_NET_AMOUNT_NOT_POSITIVE = new ErrorCode(1_031_060_039, "付款单({})剩余成功/待过账明细净额({})必须大于 0，不能只保留采购退货负数明细");
    ErrorCode PAYMENT_ACCOUNT_REQUIRED = new ErrorCode(1_031_060_040, "付款单({})确认过账前必须选择付款账户");
    ErrorCode PAYMENT_DRAFT_RESERVED_EXCEED = new ErrorCode(1_031_060_041, "源单({})已被待确认付款单({})占用：本次({}) + 待确认({}) 超过可付余额({})，请前往「收付款管理」确认过账或退回");
    ErrorCode PAYMENT_RETURN_FAIL_STATUS = new ErrorCode(1_031_060_042, "付款单({})仅待确认（草稿/已审批）可以退回");
    ErrorCode PAYMENT_CONFIRM_POST_FAIL_STATUS = new ErrorCode(1_031_060_043, "付款单({})当前状态不允许出纳确认过账");
    ErrorCode PAYMENT_MEAL_ITEM_TYPE_INVALID = new ErrorCode(1_031_060_044, "餐费付款明细只能包含餐费汇总或餐费统计");

    // ========== 资金台账（1-031-080-000） ==========
    ErrorCode FIN_ACCOUNT_OPENING_NOT_EXISTS = new ErrorCode(1_031_080_000, "账户期初不存在");
    ErrorCode FIN_LEDGER_DATE_RANGE_INVALID = new ErrorCode(1_031_080_001, "资金台账查询日期区间不合法");
    ErrorCode FIN_ACCOUNT_OPENING_BALANCE_INVALID = new ErrorCode(1_031_080_002, "账户期初余额不能为空");
    ErrorCode FIN_ACCOUNT_TRANSFER_AMOUNT_INVALID = new ErrorCode(1_031_080_003, "账户转账金额必须大于 0");
    ErrorCode FIN_ACCOUNT_TRANSFER_SAME_ACCOUNT = new ErrorCode(1_031_080_004, "转出账户与转入账户不能相同");
    ErrorCode FIN_ACCOUNT_TRANSFER_NOT_EXISTS = new ErrorCode(1_031_080_005, "账户转账不存在");
    ErrorCode FIN_ACCOUNT_TRANSFER_VOID_FAIL_STATUS = new ErrorCode(1_031_080_006, "账户转账({})当前状态不允许作废");
    ErrorCode FIN_OTHER_ENTRY_NOT_EXISTS = new ErrorCode(1_031_080_007, "其他收支不存在");
    ErrorCode FIN_OTHER_ENTRY_AMOUNT_INVALID = new ErrorCode(1_031_080_008, "其他收支金额必须大于 0");
    ErrorCode FIN_OTHER_ENTRY_DIRECTION_INVALID = new ErrorCode(1_031_080_009, "其他收支方向({})不合法");
    ErrorCode FIN_OTHER_ENTRY_VOID_FAIL_STATUS = new ErrorCode(1_031_080_010, "其他收支({})当前状态不允许作废");
    // 阶段一：入成本开关与供应商现金退款
    ErrorCode FIN_OTHER_ENTRY_COST_PROJECT_REQUIRED = new ErrorCode(1_031_080_011, "计入成本的其他支出必须指定项目");
    ErrorCode FIN_OTHER_ENTRY_COST_TYPE_INVALID = new ErrorCode(1_031_080_012, "计入成本的类型({})不合法，仅限 LABOR/MATERIAL/MACHINE/EXPENSE/TAX/OTHER");
    ErrorCode FIN_OTHER_ENTRY_BIZ_TYPE_INVALID = new ErrorCode(1_031_080_013, "关联业务类型({})不合法");
    ErrorCode FIN_OTHER_ENTRY_BIZ_REQUIRED = new ErrorCode(1_031_080_014, "关联业务({})必须指定业务单据");
    ErrorCode FIN_OTHER_ENTRY_REFUND_EXCEED = new ErrorCode(1_031_080_015, "现金退款({})超过采购退货单可退余额({})");
    ErrorCode FIN_OTHER_ENTRY_REFUND_BIZ_INVALID = new ErrorCode(1_031_080_016, "关联采购退货单({})不存在或未审核");
    ErrorCode FIN_PUBLIC_ACCOUNT_BALANCE_INSUFFICIENT = new ErrorCode(1_031_080_017,
            "公户「{}」余额不足：本次支出 {}，可用余额 {}");
    ErrorCode FIN_ACCOUNT_TRANSFER_FEE_INVALID = new ErrorCode(1_031_080_018, "转账手续费不能为负");
    ErrorCode FIN_BIZ_DATE_BEFORE_ACCOUNT_OPENING = new ErrorCode(1_031_080_019,
            "账户「{}」期初日期为 {}，业务日期 {} 早于期初日期，禁止过账；请调整业务日期或期初日期");
    ErrorCode FIN_ACCOUNT_OPENING_DATE_AFTER_POSTED_FLOWS = new ErrorCode(1_031_080_020,
            "账户「{}」在 {} 之前已存在 {} 笔已过账资金流水（如 {}，日期 {}），期初日期不能晚于最早流水日期");

    // ========== 成本科目（1-031-070-000） ==========
    ErrorCode COST_CODE_NOT_EXISTS = new ErrorCode(1_031_070_000, "成本科目不存在");
    ErrorCode COST_CODE_EXISTS = new ErrorCode(1_031_070_001, "成本科目编码({})已存在");
    ErrorCode COST_CODE_PARENT_INVALID = new ErrorCode(1_031_070_002, "父科目({})不存在、不是一级科目或存在子科目");
    ErrorCode COST_CODE_DELETE_FAIL_HAS_CHILDREN = new ErrorCode(1_031_070_003, "成本科目({})存在子科目，无法删除");
    ErrorCode COST_CODE_DELETE_FAIL_HAS_COST = new ErrorCode(1_031_070_004, "成本科目({})已被项目成本引用，无法删除");
    ErrorCode COST_CODE_STATUS_INVALID = new ErrorCode(1_031_070_005, "成本科目状态({})不合法");
    ErrorCode COST_CODE_COST_TYPE_INVALID = new ErrorCode(1_031_070_006, "成本类型({})不合法");

    // ========== 项目成本（1-031-070-010） ==========
    ErrorCode PROJECT_COST_COST_TYPE_INVALID = new ErrorCode(1_031_070_010, "成本类型({})不合法");
    ErrorCode PROJECT_COST_AMOUNT_INVALID = new ErrorCode(1_031_070_011, "成本金额必须大于 0");
    // 阶段一：成本版本化与负向原分录
    ErrorCode PROJECT_COST_SOURCE_VERSION_INVALID = new ErrorCode(1_031_070_012, "成本来源({}/{})过账版本({})不合法");
    ErrorCode PROJECT_COST_SOURCE_ITEM_INVALID = new ErrorCode(1_031_070_013, "成本来源明细({})不合法");
    ErrorCode PROJECT_COST_REVERSAL_DUPLICATE = new ErrorCode(1_031_070_014, "成本({})已被反冲，不能重复反冲");

    // ========== BOQ 清单项（1-031-090-000） ==========
    ErrorCode BOQ_ITEM_NOT_EXISTS = new ErrorCode(1_031_090_000, "BOQ 清单项不存在");
    ErrorCode BOQ_ITEM_NO_EXISTS = new ErrorCode(1_031_090_001, "BOQ 清单项编号({})已存在");
    ErrorCode BOQ_ITEM_ITEM_CODE_EXISTS = new ErrorCode(1_031_090_002, "合同({})下清单编码({})已存在");
    ErrorCode BOQ_ITEM_CONTRACT_INVALID = new ErrorCode(1_031_090_003, "合同({})不满足合同清单条件（须为生效的业主/补充合同）");
    ErrorCode BOQ_ITEM_AMOUNT_INVALID = new ErrorCode(1_031_090_004, "BOQ 数量、单价不能为负");
    ErrorCode BOQ_ITEM_UPDATE_FAIL_MEASURED = new ErrorCode(1_031_090_005, "BOQ 清单项({})已有审定量，不能修改清单编码/单价或把数量降到已计量以下");
    ErrorCode BOQ_ITEM_DELETE_FAIL_MEASURED = new ErrorCode(1_031_090_006, "BOQ 清单项({})已有审定量，无法删除");
    ErrorCode BOQ_ITEM_OVER_MEASURE = new ErrorCode(1_031_090_007, "BOQ 清单项({})累计计量数量超过清单数量");
    ErrorCode BOQ_ITEM_STATUS_INVALID = new ErrorCode(1_031_090_008, "BOQ 清单项状态({})不合法");
    ErrorCode BOQ_ITEM_LEAF_REQUIRED = new ErrorCode(1_031_090_009, "BOQ 清单项({})不是启用的叶子项，不能计量");
    ErrorCode BOQ_ITEM_PARENT_INVALID = new ErrorCode(1_031_090_010, "父清单项({})不存在或不属于同一合同");
    ErrorCode BOQ_ITEM_DELETE_FAIL_CHILDREN = new ErrorCode(1_031_090_011, "BOQ 清单项({})存在子项，无法删除");
    ErrorCode BOQ_ITEM_PARENT_MEASURED = new ErrorCode(1_031_090_012, "父清单项({})已有审定量，不能挂启用子项");
    ErrorCode BOQ_ITEM_CONTRACT_CHANGE_HAS_CHILDREN = new ErrorCode(1_031_090_013, "BOQ 清单项({})存在子项，不能修改合同/项目");
    ErrorCode BOQ_ITEM_DELETE_FAIL_REFERENCED = new ErrorCode(1_031_090_014, "BOQ 清单项({})已被计量单引用，无法删除");
    ErrorCode BOQ_ITEM_TYPE_INVALID = new ErrorCode(1_031_090_015, "BOQ 清单项类型({})不合法，必须为 WORK/MATERIAL");
    ErrorCode BOQ_ITEM_STOCK_UNIT_REQUIRED = new ErrorCode(1_031_090_016, "材料项({})必须填写单位和库存单位");
    ErrorCode BOQ_ITEM_STOCK_UNIT_MISMATCH = new ErrorCode(1_031_090_017, "材料项({})库存单位({})与单位({})不一致，P1 不支持换算");
    ErrorCode BOQ_ITEM_STOCK_REFERENCED = new ErrorCode(1_031_090_018, "材料项({})已被采购/甲供/批次/库存/消耗/变更/返工引用，不能删除、停用或修改项目/合同/编码/单位/类型");
    ErrorCode BOQ_ITEM_TYPE_IMMUTABLE = new ErrorCode(1_031_090_019, "BOQ 清单项({})已被业务引用，不能修改类型");
    ErrorCode BOQ_ITEM_MATERIAL_NOT_MEASURABLE = new ErrorCode(1_031_090_020, "材料项({})不能作为计量行");
    ErrorCode BOQ_ITEM_PROJECT_INVALID = new ErrorCode(1_031_090_021, "BOQ 清单项({})不属于项目({})");
    ErrorCode BOQ_ITEM_DISABLED = new ErrorCode(1_031_090_022, "BOQ 清单项({})未启用");
    ErrorCode BOQ_ITEM_CATEGORY_INVALID = new ErrorCode(1_031_090_023, "合同清单分类({})不合法");
    // 阶段一：材料清单维护
    ErrorCode BOQ_ITEM_MATERIAL_ITEM_ONLY = new ErrorCode(1_031_090_024, "材料清单仅维护 MATERIAL 类型清单项，清单项({})类型为({})");
    ErrorCode BOQ_ITEM_MATERIAL_ITEM_CREATE_LOCKED = new ErrorCode(1_031_090_025, "材料清单固定项目级：parent_id=0、contract_id 只能为 0 或当前项目合同");
    ErrorCode BOQ_ITEM_MATERIAL_SOURCE_INVALID = new ErrorCode(1_031_090_026, "物料来源({})不合法");
    ErrorCode BOQ_ITEM_CONTRACT_READONLY = new ErrorCode(1_031_090_027, "合同清单物料({})只能只读展示，维护入口在项目管理 → 合同清单");
    ErrorCode BOQ_ITEM_PURCHASE_STATUS_ONLY = new ErrorCode(1_031_090_028, "采购辅材({})仅允许启用/停用，编码/名称/规格/单位由采购订单维护");

    // ========== 月度计量（1-031-091-000） ==========
    ErrorCode MEASUREMENT_NOT_EXISTS = new ErrorCode(1_031_091_000, "月度计量单不存在");
    ErrorCode MEASUREMENT_PERIOD_EXISTS = new ErrorCode(1_031_091_001, "合同({})在期间({})已存在有效计量单");
    ErrorCode MEASUREMENT_STATUS_INVALID = new ErrorCode(1_031_091_002, "月度计量单状态({})不合法");
    ErrorCode MEASUREMENT_ITEM_EMPTY = new ErrorCode(1_031_091_003, "计量明细不能为空");
    ErrorCode MEASUREMENT_ITEM_INVALID = new ErrorCode(1_031_091_004, "计量明细({})不合法");
    ErrorCode MEASUREMENT_ITEM_DUPLICATE = new ErrorCode(1_031_091_005, "计量明细中 BOQ 行({})重复");
    ErrorCode MEASUREMENT_UPDATE_FAIL_NOT_DRAFT = new ErrorCode(1_031_091_006, "月度计量单({})不是草稿，无法修改");
    ErrorCode MEASUREMENT_DELETE_FAIL_NOT_DRAFT = new ErrorCode(1_031_091_007, "月度计量单({})不是草稿，无法删除");
    ErrorCode MEASUREMENT_SUBMIT_FAIL_STATUS = new ErrorCode(1_031_091_008, "月度计量单({})当前状态不允许提交");
    ErrorCode MEASUREMENT_APPROVE_FAIL_STATUS = new ErrorCode(1_031_091_009, "月度计量单({})当前状态不允许审定");
    ErrorCode MEASUREMENT_APPROVED_EXCEED_DECLARED = new ErrorCode(1_031_091_010, "审定数量或金额超过申报");
    ErrorCode MEASUREMENT_DEDUCTION_INVALID = new ErrorCode(1_031_091_011, "扣款金额不能为负");
    ErrorCode MEASUREMENT_VOID_FAIL_STATUS = new ErrorCode(1_031_091_012, "月度计量单({})当前状态不允许作废");
    ErrorCode MEASUREMENT_VOID_FAIL_RECEIVED = new ErrorCode(1_031_091_013, "月度计量单({})生成的应收已收款，无法作废");
    ErrorCode MEASUREMENT_PERIOD_INVALID = new ErrorCode(1_031_091_014, "计量期间({})不合法，应为 yyyy-MM");
    ErrorCode MEASUREMENT_CONTRACT_INVALID = new ErrorCode(1_031_091_015, "合同({})不满足计量条件");
    ErrorCode MEASUREMENT_APPROVE_ITEM_MISMATCH = new ErrorCode(1_031_091_016, "审定明细与计量明细不匹配");
    ErrorCode MEASUREMENT_NET_NEGATIVE = new ErrorCode(1_031_091_017, "计量净额不能为负");
    ErrorCode MEASUREMENT_CONSUMPTION_ITEM_INVALID = new ErrorCode(1_031_091_018, "材料消耗行({})不合法");
    ErrorCode MEASUREMENT_CONSUMPTION_APPROVED_ZERO = new ErrorCode(1_031_091_019, "计量行({})有材料消耗，审定数量必须大于 0");
    ErrorCode MEASUREMENT_CONSUMPTION_STOCK_SHORTAGE = new ErrorCode(1_031_091_020, "材料({})货主({})库存不足：需求 {}，可用 {}");
    ErrorCode MEASUREMENT_CONSUMPTION_UPDATE_FAIL_STATUS = new ErrorCode(1_031_091_021, "计量单({})当前状态不允许修改材料消耗");
    ErrorCode MEASUREMENT_CONSUMPTION_DUPLICATE = new ErrorCode(1_031_091_022, "同一计量行的材料/货主/仓库({})重复");
    ErrorCode MEASUREMENT_CONSUMPTION_NOT_FOUND = new ErrorCode(1_031_091_023, "材料消耗行({})不存在");
    ErrorCode MEASUREMENT_CONSUMPTION_REVERSE_FAIL = new ErrorCode(1_031_091_024, "材料消耗反冲失败：原流水({})不存在或已反冲");
    ErrorCode MEASUREMENT_CONSUMPTION_CORRECTION_INVALID = new ErrorCode(1_031_091_025, "材料消耗更正数量不合法");
    ErrorCode MEASUREMENT_CONSUMPTION_SOURCE_INVALID = new ErrorCode(1_031_091_026, "项目({})材料消耗来源为({})，不允许按月度计量扣料");
    ErrorCode MEASUREMENT_CONSUMPTION_WAREHOUSE_MISSING = new ErrorCode(1_031_091_027, "项目({})未配置唯一现场仓，无法扣减材料");
    ErrorCode MEASUREMENT_CONSUMPTION_ITEM_MISMATCH = new ErrorCode(1_031_091_028, "材料消耗行({})不属于当前计量单或计量行");
    ErrorCode MEASUREMENT_CONSUMPTION_STATUS_INVALID = new ErrorCode(1_031_091_029, "材料消耗行({})状态({})不允许操作");
    ErrorCode MEASUREMENT_CONSUMPTION_WAREHOUSE_MISMATCH = new ErrorCode(1_031_091_030, "同一计量单的材料消耗必须使用同一现场仓({}/{})");
    ErrorCode MEASUREMENT_CONSUMPTION_CORRECTION_STATUS = new ErrorCode(1_031_091_031, "计量单({})或材料消耗行({})当前状态不允许更正");
    ErrorCode MEASUREMENT_CONSUMPTION_CORRECTION_VOID_BLOCKED = new ErrorCode(1_031_091_032, "计量单({})已做材料消耗更正，不允许作废");
    ErrorCode MEASUREMENT_WORK_CATEGORY_INVALID = new ErrorCode(1_031_091_033, "计量明细业务分类({})不合法");
    ErrorCode MEASUREMENT_ITEM_PRICING_SOURCE_INVALID = new ErrorCode(1_031_091_034, "计量明细计价来源({})不合法");
    ErrorCode MEASUREMENT_ITEM_BOQ_OR_QUOTA_REQUIRED = new ErrorCode(1_031_091_035, "计量明细({})必须选择合同清单项或定额");
    ErrorCode MEASUREMENT_QUOTA_NOT_EXISTS = new ErrorCode(1_031_091_036, "定额({})不存在或已停用");
    ErrorCode MEASUREMENT_APPROVED_PRICE_LOCKED = new ErrorCode(1_031_091_037, "合同清单内装新行审定单价必须等于合同单价，不允许改价");
    ErrorCode MEASUREMENT_ITEM_PRICE_NEGATIVE = new ErrorCode(1_031_091_037, "审定单价不能为负");
    ErrorCode MEASUREMENT_ITEM_QUANTITY_INVALID = new ErrorCode(1_031_091_038, "计量明细({})数量({})不合法");
    ErrorCode MEASUREMENT_APPROVED_SIGN_INVALID = new ErrorCode(1_031_091_039, "审定数量({})与申报数量({})正负方向不一致");
    ErrorCode MEASUREMENT_SOURCE_DOC_LOCKED = new ErrorCode(1_031_091_040, "来源单据({}/{})不可导入：未确认、已被计量或不属于本合同");
    ErrorCode MEASUREMENT_SOURCE_DOC_ITEM_INVALID = new ErrorCode(1_031_091_041, "来源单据({}/{})明细数据不完整");
    ErrorCode MEASUREMENT_SUM_MISMATCH = new ErrorCode(1_031_091_042, "计量单分类汇总与明细合计不一致");
    ErrorCode MEASUREMENT_DECLARED_NEGATIVE = new ErrorCode(1_031_091_043, "计量单申报净额({})不能为负，请拆入有足够产值的月份");
    ErrorCode MEASUREMENT_APPROVED_NEGATIVE = new ErrorCode(1_031_091_044, "计量单审定净额({})不能为负，请调整审定数量或单价");
    ErrorCode MEASUREMENT_APPROVED_PRICE_EXCEED_BOQ = new ErrorCode(1_031_091_045, "装新清单价审定单价({})不能超过合同清单单价({})");

    // ========== 应收（1-031-092-000） ==========
    ErrorCode RECEIVABLE_NOT_EXISTS = new ErrorCode(1_031_092_000, "应收不存在");
    ErrorCode RECEIVABLE_AMOUNT_INVALID = new ErrorCode(1_031_092_001, "应收金额必须大于 0");
    ErrorCode RECEIVABLE_SOURCE_TYPE_INVALID = new ErrorCode(1_031_092_002, "应收来源类型({})不合法");
    ErrorCode RECEIVABLE_STATUS_INVALID = new ErrorCode(1_031_092_003, "应收状态({})不合法");
    ErrorCode RECEIVABLE_UPDATE_FAIL_RECEIVED = new ErrorCode(1_031_092_004, "应收({})已收款，不能修改金额/到期日");
    ErrorCode RECEIVABLE_DELETE_FAIL_RECEIVED = new ErrorCode(1_031_092_005, "应收({})已收款或已有分配，无法删除");
    ErrorCode RECEIVABLE_VOID_FAIL_RECEIVED = new ErrorCode(1_031_092_006, "应收({})已收款或已有分配，无法作废");
    ErrorCode RECEIVABLE_SOURCE_EXISTS = new ErrorCode(1_031_092_007, "应收来源({}/{})已生成应收");
    ErrorCode RECEIVABLE_DUE_DATE_INVALID = new ErrorCode(1_031_092_008, "应收到期日不能为空");
    ErrorCode RECEIVABLE_VOID_FAIL_SOURCE = new ErrorCode(1_031_092_009, "自动来源应收必须通过源单作废");
    ErrorCode RECEIVABLE_PROJECT_MISMATCH = new ErrorCode(1_031_092_010, "应收与合同/项目不匹配");
    ErrorCode RECEIVABLE_STATUS_NOT_ALLOW_ALLOCATE = new ErrorCode(1_031_092_011, "应收({})当前状态不允许核销");
    ErrorCode RECEIVABLE_RECEIVED_AMOUNT_INVALID = new ErrorCode(1_031_092_012, "应收已收金额不合法");
    ErrorCode RECEIVABLE_UPDATE_FAIL_IMMUTABLE = new ErrorCode(1_031_092_013, "应收({})的项目/合同/来源/应收日期创建后不可修改");
    ErrorCode RECEIVABLE_RETURN_FAIL_SOURCE = new ErrorCode(1_031_092_014, "仅计量单自动生成的应收支持退回源单；手工应收请直接修改或删除");
    ErrorCode RECEIVABLE_RETURN_FAIL_RECEIVED = new ErrorCode(1_031_092_015, "应收({})已收款或存在待出纳确认收款单，请先在收付款管理退回");
    ErrorCode RECEIVABLE_RETURN_MUST_USE_RECEIVABLE = new ErrorCode(1_031_092_016, "计量单已审定并进入应收台账，请由财务在应收台账退回");
    ErrorCode RECEIVABLE_RETURN_REASON_REQUIRED = new ErrorCode(1_031_092_017, "退回原因不能为空");

    // ========== 甲方收款/核销（1-031-093-000） ==========
    ErrorCode OWNER_RECEIPT_NOT_EXISTS = new ErrorCode(1_031_093_000, "甲方收款单不存在");
    ErrorCode OWNER_RECEIPT_AMOUNT_INVALID = new ErrorCode(1_031_093_001, "收款金额必须大于 0");
    ErrorCode OWNER_RECEIPT_TYPE_INVALID = new ErrorCode(1_031_093_002, "收款类型({})不合法");
    ErrorCode OWNER_RECEIPT_SETTLEMENT_TYPE_INVALID = new ErrorCode(1_031_093_003, "结算方式({})不合法");
    ErrorCode OWNER_RECEIPT_ACCOUNT_REQUIRED = new ErrorCode(1_031_093_004, "现金/银行到账收款必须指定资金账户");
    ErrorCode OWNER_RECEIPT_ACCOUNT_NOT_ALLOWED = new ErrorCode(1_031_093_005, "当前结算方式不允许指定资金账户");
    ErrorCode OWNER_RECEIPT_UPDATE_FAIL_NOT_DRAFT = new ErrorCode(1_031_093_006, "甲方收款单({})不是草稿，无法修改");
    ErrorCode OWNER_RECEIPT_DELETE_FAIL_NOT_DRAFT = new ErrorCode(1_031_093_007, "甲方收款单({})不是草稿，无法删除");
    ErrorCode OWNER_RECEIPT_POST_FAIL_STATUS = new ErrorCode(1_031_093_008, "甲方收款单({})当前状态不允许过账");
    ErrorCode OWNER_RECEIPT_VOID_FAIL_STATUS = new ErrorCode(1_031_093_009, "甲方收款单({})当前状态不允许作废");
    ErrorCode RECEIPT_ALLOCATION_EMPTY = new ErrorCode(1_031_093_010, "收款核销明细不能为空");
    ErrorCode RECEIPT_ALLOCATION_AMOUNT_INVALID = new ErrorCode(1_031_093_011, "核销金额必须大于 0");
    ErrorCode RECEIPT_ALLOCATION_EXCEED_UNALLOCATED = new ErrorCode(1_031_093_012, "核销金额超过收款未分配余额");
    ErrorCode RECEIPT_ALLOCATION_EXCEED_UNRECEIVED = new ErrorCode(1_031_093_013, "应收({})核销金额超过其未收金额");
    ErrorCode RECEIPT_ALLOCATION_DUPLICATE = new ErrorCode(1_031_093_014, "收款与应收({})已存在正常核销分配");
    ErrorCode RECEIPT_ALLOCATION_RECEIVABLE_INVALID = new ErrorCode(1_031_093_015, "核销应收({})不存在或当前状态不允许核销");
    ErrorCode RECEIPT_ALLOCATION_PROJECT_MISMATCH = new ErrorCode(1_031_093_016, "核销应收({})与收款不属于同一项目");
    ErrorCode RECEIPT_ALLOCATION_CONTRACT_MISMATCH = new ErrorCode(1_031_093_017, "核销应收({})与收款合同不一致");
    ErrorCode OWNER_RECEIPT_QUAL_DEDUCT_INVALID = new ErrorCode(1_031_093_018, "收款毛额({})必须等于银行实收净额({}) + 资质扣税({}) + 资质管理费({})，且各项不能为负");
    ErrorCode OWNER_RECEIPT_RETURN_FAIL_STATUS = new ErrorCode(1_031_093_019, "甲方收款单({})仅待确认草稿可以退回");
    ErrorCode OWNER_RECEIPT_CONFIRM_POST_FAIL_STATUS = new ErrorCode(1_031_093_020, "甲方收款单({})当前状态不允许出纳确认过账");
    ErrorCode RECEIPT_ALLOCATION_DRAFT_RESERVED_EXCEED = new ErrorCode(1_031_093_021, "应收({})已被待确认收款单({})占用：本次({}) + 待确认({}) 超过未收金额({})，请前往「收付款管理」确认过账或退回");

    // ========== 质保金（1-031-094-000） ==========
    ErrorCode RETENTION_NOT_EXISTS = new ErrorCode(1_031_094_000, "质保金台账不存在");
    ErrorCode RETENTION_RATE_NOT_EXISTS = new ErrorCode(1_031_094_001, "当月质保金比率不存在");
    ErrorCode RETENTION_RATE_INVALID = new ErrorCode(1_031_094_002, "质保金比率必须在 0 到 1 之间");
    ErrorCode RETENTION_RATE_EXISTS = new ErrorCode(1_031_094_003, "期间({})的质保金比率已存在");
    ErrorCode RETENTION_BALANCE_NEGATIVE = new ErrorCode(1_031_094_004, "质保金余额不能为负");
    ErrorCode RETENTION_RELEASE_NOT_EXISTS = new ErrorCode(1_031_094_005, "质保金释放单不存在");
    ErrorCode RETENTION_RELEASE_AMOUNT_INVALID = new ErrorCode(1_031_094_006, "质保金释放金额必须大于 0");
    ErrorCode RETENTION_RELEASE_EXCEED_BALANCE = new ErrorCode(1_031_094_007, "质保金释放金额({})超过可释放余额({})");
    ErrorCode RETENTION_RELEASE_STATUS_INVALID = new ErrorCode(1_031_094_008, "质保金释放单({})当前状态不允许操作");
    ErrorCode RETENTION_RELEASE_VOID_FAIL_RECEIVED = new ErrorCode(1_031_094_009, "质保金释放单({})生成的应收已收款，无法作废");
    ErrorCode RETENTION_ADJUSTMENT_NOT_EXISTS = new ErrorCode(1_031_094_010, "质保金调整单不存在");
    ErrorCode RETENTION_ADJUSTMENT_AMOUNT_INVALID = new ErrorCode(1_031_094_011, "质保金调整金额不能为 0");
    ErrorCode RETENTION_ADJUSTMENT_STATUS_INVALID = new ErrorCode(1_031_094_012, "质保金调整单({})当前状态不允许操作");
    ErrorCode RETENTION_SETTLE_AMOUNT_INVALID = new ErrorCode(1_031_094_013, "最终结算金额必须大于 0");
    ErrorCode RETENTION_SETTLE_FAIL_RELEASED = new ErrorCode(1_031_094_014, "质保金台账({})已发生释放，无法结算");
    ErrorCode RETENTION_RELEASE_RECEIVABLE_EXISTS = new ErrorCode(1_031_094_015, "质保金释放单({})已生成应收，不能重复审批");
    ErrorCode RETENTION_ADJUSTMENT_APPROVED_NOT_VOIDABLE = new ErrorCode(1_031_094_016, "已审批的质保金调整单不能作废");
    ErrorCode RETENTION_SETTLE_FAIL_STATUS = new ErrorCode(1_031_094_017, "质保金台账({})当前状态不允许结算");
    ErrorCode RETENTION_TARGET_INVALID = new ErrorCode(1_031_094_018, "质保金目标金额计算不合法");
    ErrorCode RETENTION_ADJUSTMENT_TYPE_INVALID = new ErrorCode(1_031_094_019, "质保金调整类型({})不合法，手工调整仅支持 MANUAL");
    ErrorCode RETENTION_ADJUSTMENT_REASON_REQUIRED = new ErrorCode(1_031_094_020, "质保金调整原因不能为空");
    ErrorCode RETENTION_RELEASE_FULL_AMOUNT_INVALID = new ErrorCode(1_031_094_021, "全部释放金额({})必须等于当前可释放余额({})");
    ErrorCode RETENTION_RELEASE_TYPE_INVALID = new ErrorCode(1_031_094_022, "质保金释放类型({})不合法");
    ErrorCode RETENTION_RELEASE_FAIL_NOT_SETTLED = new ErrorCode(1_031_094_023, "质保金台账({})未结算，不能释放");
    ErrorCode RETENTION_SETTLEMENT_ADJUSTMENT_LOCKED = new ErrorCode(1_031_094_024, "竣工结算生成的调整单({})不能修改/删除/作废，请审批或重新结算");
    ErrorCode RETENTION_RELEASE_FAIL_SETTLEMENT_PENDING = new ErrorCode(1_031_094_025, "质保金台账({})存在未审批的竣工结算调整，不能释放");

    // ========== 付款计划（1-031-095-000） ==========
    ErrorCode PAYMENT_PLAN_NOT_EXISTS = new ErrorCode(1_031_095_000, "付款计划不存在");
    ErrorCode PAYMENT_PLAN_AMOUNT_INVALID = new ErrorCode(1_031_095_001, "付款计划金额不能为负");
    ErrorCode PAYMENT_PLAN_STAGE_INVALID = new ErrorCode(1_031_095_002, "付款计划阶段({})不合法");
    ErrorCode PAYMENT_PLAN_STATUS_INVALID = new ErrorCode(1_031_095_003, "付款计划({})当前状态不允许操作");
    ErrorCode PAYMENT_PLAN_UPDATE_FAIL_LINKED = new ErrorCode(1_031_095_004, "付款计划({})已生成应收，无法修改");
    ErrorCode PAYMENT_PLAN_DELETE_FAIL_LINKED = new ErrorCode(1_031_095_005, "付款计划({})已生成应收，无法删除");
    ErrorCode PAYMENT_PLAN_DUE_DATE_INVALID = new ErrorCode(1_031_095_006, "付款计划到期日不能为空");
    ErrorCode PAYMENT_PLAN_GENERATE_FAIL_STATUS = new ErrorCode(1_031_095_007, "付款计划({})当前状态不允许生成应收");
    ErrorCode PAYMENT_PLAN_CONTRACT_INVALID = new ErrorCode(1_031_095_008, "合同({})不满足付款计划条件");

    // ========== 对账（1-031-096-000） ==========
    ErrorCode RECONCILIATION_NOT_EXISTS = new ErrorCode(1_031_096_000, "对账单不存在");
    ErrorCode RECONCILIATION_PERIOD_INVALID = new ErrorCode(1_031_096_001, "对账期间不合法，开始日期不能晚于结束日期");
    ErrorCode RECONCILIATION_PERIOD_EXISTS = new ErrorCode(1_031_096_002, "合同({})在期间({})已存在对账单");
    ErrorCode RECONCILIATION_PERIOD_OVERLAP = new ErrorCode(1_031_096_003, "合同({})对账期间({})与已有对账单期间重叠");
    ErrorCode RECONCILIATION_STATUS_INVALID = new ErrorCode(1_031_096_004, "对账单({})当前状态不允许操作");
    ErrorCode RECONCILIATION_UPDATE_FAIL_CONFIRMED = new ErrorCode(1_031_096_005, "对账单({})已确认，无法修改");
    ErrorCode RECONCILIATION_DELETE_FAIL_CONFIRMED = new ErrorCode(1_031_096_006, "对账单({})已确认，无法删除");
    ErrorCode RECONCILIATION_CONFIRM_FAIL_STATUS = new ErrorCode(1_031_096_007, "对账单({})当前状态不允许确认");
    ErrorCode RECONCILIATION_ITEM_EMPTY = new ErrorCode(1_031_096_008, "对账明细不能为空");
    ErrorCode RECONCILIATION_ITEM_AMOUNT_INVALID = new ErrorCode(1_031_096_009, "对账明细金额不合法");
    ErrorCode RECONCILIATION_ITEM_BIZ_TYPE_INVALID = new ErrorCode(1_031_096_010, "对账明细业务类型({})不合法");
    ErrorCode RECONCILIATION_BALANCE_MISMATCH = new ErrorCode(1_031_096_011, "对账余额与明细汇总不一致");
    ErrorCode RECONCILIATION_VOID_FAIL_CONFIRMED = new ErrorCode(1_031_096_012, "对账单({})已确认，无法作废");
    ErrorCode RECONCILIATION_ITEM_DUPLICATE = new ErrorCode(1_031_096_013, "对账明细({})重复");
    ErrorCode RECONCILIATION_CONTRACT_INVALID = new ErrorCode(1_031_096_014, "合同({})不满足对账条件");

    // ========== 应收账龄（1-031-097-000） ==========
    ErrorCode RECEIVABLE_AGING_DATE_INVALID = new ErrorCode(1_031_097_000, "账龄截止日期({})不合法");
    ErrorCode RECEIVABLE_AGING_DATE_REQUIRED = new ErrorCode(1_031_097_001, "账龄截止日期不能为空");

    // ========== 统一应付 / 项目毛利报表（1-031-098-000） ==========
    ErrorCode PAYABLE_SOURCE_TYPE_INVALID = new ErrorCode(1_031_098_000, "应付来源类型({})不合法");
    ErrorCode PAYABLE_QUERY_DATE_INVALID = new ErrorCode(1_031_098_001, "应付查询日期区间不合法");
    ErrorCode PROJECT_PROFIT_PROJECT_REQUIRED = new ErrorCode(1_031_098_002, "项目毛利报表必须指定项目或导出范围");
    ErrorCode PROJECT_PROFIT_REPORT_NOT_EXISTS = new ErrorCode(1_031_098_003, "项目毛利报表项目({})不存在");
    ErrorCode PAYABLE_RETURN_SOURCE_NOT_SUPPORTED = new ErrorCode(1_031_098_004, "应付来源类型({})不支持从应付台账退回");
    ErrorCode PAYABLE_RETURN_FAIL_PENDING_PAYMENT = new ErrorCode(1_031_098_005, "单据存在待出纳确认付款单，请先在收付款管理退回");
    ErrorCode PAYABLE_RETURN_MUST_USE_PAYABLE = new ErrorCode(1_031_098_006, "该单据已进入应付台账，请由财务在应付台账退回");
    ErrorCode PAYABLE_RETURN_REASON_REQUIRED = new ErrorCode(1_031_098_007, "退回原因不能为空");

    // ========== 收付款出纳池（1-031-103-000） ==========
    ErrorCode CASH_SETTLEMENT_DIRECTION_INVALID = new ErrorCode(1_031_103_000, "收付款方向({})不合法");

    // ========== 机械档案（1-031-100-000） ==========
    ErrorCode MACHINE_NOT_EXISTS = new ErrorCode(1_031_100_000, "机械不存在");
    ErrorCode MACHINE_DISABLED = new ErrorCode(1_031_100_001, "机械({})已停用");
    ErrorCode MACHINE_OWNERSHIP_INVALID = new ErrorCode(1_031_100_002, "机械权属类型({})不合法");
    ErrorCode MACHINE_OWNERSHIP_SUPPLIER_MISMATCH = new ErrorCode(1_031_100_003, "外租机械必须选择供应商，自有机械不能选择供应商");
    ErrorCode MACHINE_SUPPLIER_REQUIRED = new ErrorCode(1_031_100_004, "外租机械必须选择供应商");
    ErrorCode MACHINE_SUPPLIER_NOT_ALLOWED = new ErrorCode(1_031_100_005, "自有机械不能选择供应商");
    ErrorCode MACHINE_DAILY_RATE_INVALID = new ErrorCode(1_031_100_006, "机械默认日租单价不能为负");
    ErrorCode MACHINE_BILLING_UNIT_INVALID = new ErrorCode(1_031_100_007, "机械计费方式({})不合法，当前仅支持 DAY");
    ErrorCode MACHINE_STATUS_INVALID = new ErrorCode(1_031_100_008, "机械状态({})不合法");
    ErrorCode MACHINE_UPDATE_OWNERSHIP_HAS_SHIFT = new ErrorCode(1_031_100_009, "机械({})已有台班记录，不能修改权属类型");
    ErrorCode MACHINE_DELETE_HAS_REFERENCE = new ErrorCode(1_031_100_010, "机械({})已被台班或报销引用，请改为停用");
    ErrorCode MACHINE_COST_QUERY_DATE_INVALID = new ErrorCode(1_031_100_011, "机械成本统计日期区间不合法");
    ErrorCode MACHINE_UPDATE_SUPPLIER_HAS_SHIFT = new ErrorCode(1_031_100_012, "机械({})已被台班或月结引用，不能修改供应商");

    // ========== 机械台班（1-031-101-000） ==========
    ErrorCode MACHINE_SHIFT_NOT_EXISTS = new ErrorCode(1_031_101_000, "机械台班不存在");
    ErrorCode MACHINE_SHIFT_OWNED_NOT_ALLOWED = new ErrorCode(1_031_101_001, "自有机械({})不允许录入台班");
    ErrorCode MACHINE_SHIFT_STATUS_INVALID = new ErrorCode(1_031_101_002, "机械台班({})当前状态({})不允许操作");
    ErrorCode MACHINE_SHIFT_ALREADY_SETTLED = new ErrorCode(1_031_101_003, "机械台班({})已被月结单占用，不能修改/删除/反确认/作废");
    ErrorCode MACHINE_SHIFT_DAYS_INVALID = new ErrorCode(1_031_101_004, "台班天数必须大于 0，日租单价不能为负");
    ErrorCode MACHINE_SHIFT_DAILY_EXCEED_ONE_DAY = new ErrorCode(1_031_101_005, "机械({})在 {} 的台班累计超过 1 天，请勾选加班确认并填写原因");
    ErrorCode MACHINE_SHIFT_CONTRACT_MISMATCH = new ErrorCode(1_031_101_006, "租赁合同({})与台班的项目或供应商不一致");
    ErrorCode MACHINE_SHIFT_CONTRACT_INVALID = new ErrorCode(1_031_101_007, "合同({})不是有效的机械租赁合同");
    ErrorCode MACHINE_SHIFT_SUPPLIER_MISMATCH = new ErrorCode(1_031_101_008, "台班({})的供应商与机械档案供应商不一致");
    ErrorCode MACHINE_SHIFT_UPDATE_FAIL_STATUS = new ErrorCode(1_031_101_009, "台班({})不是草稿，无法修改");
    ErrorCode MACHINE_SHIFT_DELETE_FAIL_STATUS = new ErrorCode(1_031_101_010, "台班({})不是草稿，无法删除");
    ErrorCode MACHINE_SHIFT_CONFIRM_FAIL_STATUS = new ErrorCode(1_031_101_011, "台班({})当前状态不允许确认");
    ErrorCode MACHINE_SHIFT_VOID_FAIL_STATUS = new ErrorCode(1_031_101_012, "台班({})当前状态不允许作废");
    ErrorCode MACHINE_SHIFT_UNCONFIRM_FAIL_STATUS = new ErrorCode(1_031_101_013, "台班({})当前状态不允许反确认");
    ErrorCode MACHINE_SHIFT_DATE_INVALID = new ErrorCode(1_031_101_014, "台班作业日期不能为空");
    ErrorCode MACHINE_SHIFT_BATCH_EMPTY = new ErrorCode(1_031_101_015, "批量录入的台班不能为空");
    ErrorCode MACHINE_SHIFT_CONTRACT_STATUS_INVALID = new ErrorCode(1_031_101_016, "租赁合同({})未生效，不允许录入台班");
    ErrorCode MACHINE_SHIFT_PROJECT_REQUIRED = new ErrorCode(1_031_101_017, "台班必须填写项目");
    ErrorCode MACHINE_SHIFT_AMOUNT_INVALID = new ErrorCode(1_031_101_018, "台班金额计算不合法");
    ErrorCode MACHINE_SHIFT_PAID_CANNOT_VOID = new ErrorCode(1_031_101_019, "台班({})已发生付款，不能作废或反确认");
    ErrorCode MACHINE_SHIFT_APPLY_PAYMENT_STATUS = new ErrorCode(1_031_101_020, "台班({})当前状态不允许付款");
    ErrorCode MACHINE_SHIFT_OVER_PAID = new ErrorCode(1_031_101_021, "台班({})付款金额超过未付余额({})");
    ErrorCode MACHINE_SHIFT_REVERSE_AMOUNT_INVALID = new ErrorCode(1_031_101_022, "台班({})回滚付款金额({})超过已付金额({})");
    ErrorCode MACHINE_SHIFT_PENDING_PAYMENT_EXISTS = new ErrorCode(1_031_101_023, "台班({})存在待确认付款，请先到「收付款管理」退回后再操作");

    // ========== 机械月结（1-031-102-000） ==========
    ErrorCode MACHINE_SETTLEMENT_NOT_EXISTS = new ErrorCode(1_031_102_000, "机械月结单不存在");
    ErrorCode MACHINE_SETTLEMENT_STATUS_INVALID = new ErrorCode(1_031_102_001, "机械月结单({})当前状态({})不允许操作");
    ErrorCode MACHINE_SETTLEMENT_ITEMS_EMPTY = new ErrorCode(1_031_102_002, "机械月结明细不能为空");
    ErrorCode MACHINE_SETTLEMENT_PAYABLE_NOT_POSITIVE = new ErrorCode(1_031_102_003, "机械月结应付金额必须大于 0");
    ErrorCode MACHINE_SETTLEMENT_SUPPLIER_MISMATCH = new ErrorCode(1_031_102_004, "台班({})的供应商与月结单供应商不一致");
    ErrorCode MACHINE_SETTLEMENT_ALREADY_PAID_CANNOT_VOID = new ErrorCode(1_031_102_005, "机械月结单({})已发生付款，无法作废");
    ErrorCode MACHINE_SETTLEMENT_OVER_PAID = new ErrorCode(1_031_102_006, "机械月结单({})付款金额超过未付余额({})");
    ErrorCode MACHINE_SETTLEMENT_ITEM_INVALID = new ErrorCode(1_031_102_007, "机械月结明细({})不合法");
    ErrorCode MACHINE_SETTLEMENT_SHIFT_NOT_SETTLEABLE = new ErrorCode(1_031_102_008, "台班({})不是已确认待结算状态");
    ErrorCode MACHINE_SETTLEMENT_SHIFT_ALREADY_SETTLED = new ErrorCode(1_031_102_009, "台班({})已被其他月结单占用");
    ErrorCode MACHINE_SETTLEMENT_UPDATE_FAIL_STATUS = new ErrorCode(1_031_102_010, "机械月结单({})不是草稿，无法修改");
    ErrorCode MACHINE_SETTLEMENT_DELETE_FAIL_STATUS = new ErrorCode(1_031_102_011, "机械月结单({})不是草稿，无法删除");
    ErrorCode MACHINE_SETTLEMENT_CONFIRM_FAIL_STATUS = new ErrorCode(1_031_102_012, "机械月结单({})当前状态不允许确认");
    ErrorCode MACHINE_SETTLEMENT_VOID_FAIL_STATUS = new ErrorCode(1_031_102_013, "机械月结单({})当前状态不允许作废");
    ErrorCode MACHINE_SETTLEMENT_PAYMENT_EXISTS_CANNOT_VOID = new ErrorCode(1_031_102_014, "机械月结单({})存在有效付款记录，无法作废");
    ErrorCode MACHINE_SETTLEMENT_PROJECT_REQUIRED = new ErrorCode(1_031_102_015, "机械月结明细必须填写项目");
    ErrorCode MACHINE_SETTLEMENT_CONTRACT_INVALID = new ErrorCode(1_031_102_016, "租赁合同({})与月结单供应商不一致或不是机械租赁合同");
    ErrorCode MACHINE_SETTLEMENT_ADJUST_AMOUNT_INVALID = new ErrorCode(1_031_102_017, "机械月结调整金额不能为 0");
    ErrorCode MACHINE_SETTLEMENT_PERIOD_INVALID = new ErrorCode(1_031_102_018, "机械月结月份格式必须为 YYYY-MM");
    ErrorCode MACHINE_SETTLEMENT_APPLY_PAYMENT_STATUS = new ErrorCode(1_031_102_019, "机械月结单({})当前状态不允许付款");
    ErrorCode MACHINE_SETTLEMENT_REVERSE_PAYMENT_STATUS = new ErrorCode(1_031_102_020, "机械月结单({})当前状态不允许回滚付款");
    ErrorCode MACHINE_SETTLEMENT_ITEM_DUPLICATE = new ErrorCode(1_031_102_021, "机械月结明细中的台班({})重复");
    ErrorCode MACHINE_SETTLEMENT_SHIFT_SUPPLIER_MISMATCH = new ErrorCode(1_031_102_022, "台班({})的供应商与月结单不一致");
    ErrorCode MACHINE_SETTLEMENT_SETTLE_DATE_REQUIRED = new ErrorCode(1_031_102_023, "机械月结结算日期不能为空");
    ErrorCode MACHINE_SETTLEMENT_PROJECT_MISMATCH = new ErrorCode(1_031_102_024, "机械月结明细项目({})与台班({})归属项目不一致");
    ErrorCode MACHINE_SETTLEMENT_PAYABLE_NEGATIVE = new ErrorCode(1_031_102_025, "机械月结应付金额不能为负数({})");
    ErrorCode MACHINE_SETTLEMENT_REVERSE_AMOUNT_INVALID = new ErrorCode(1_031_102_026, "机械月结单({})回滚付款金额({})超过已付金额({})");
    ErrorCode MACHINE_SETTLEMENT_CONTRACT_STATUS_INVALID = new ErrorCode(1_031_102_027, "租赁合同({})未生效，不允许月结");
    ErrorCode MACHINE_SETTLEMENT_ADJUST_MACHINE_INVALID = new ErrorCode(1_031_102_028, "调整项机械({})必须为外租且供应商与月结单一致");

    // ========== 变更签证（1-031-110-000） ==========
    ErrorCode CHANGE_ORDER_NOT_EXISTS = new ErrorCode(1_031_110_000, "变更签证单不存在");
    ErrorCode CHANGE_ORDER_STATUS_INVALID = new ErrorCode(1_031_110_001, "变更签证单({})当前状态({})不允许操作");
    ErrorCode CHANGE_ORDER_ALREADY_MEASURED = new ErrorCode(1_031_110_002, "变更签证单({})已导入计量单，不能修改/反确认/作废");
    ErrorCode CHANGE_ORDER_CONTRACT_MISMATCH = new ErrorCode(1_031_110_003, "变更签证单({})与项目或合同不匹配");
    ErrorCode CHANGE_ORDER_ITEMS_EMPTY = new ErrorCode(1_031_110_004, "变更签证明细不能为空");
    ErrorCode CHANGE_ORDER_ITEM_INVALID = new ErrorCode(1_031_110_005, "变更签证明细({})不合法");
    ErrorCode CHANGE_ORDER_UPDATE_FAIL_STATUS = new ErrorCode(1_031_110_006, "变更签证单({})不是草稿，无法修改");
    ErrorCode CHANGE_ORDER_DELETE_FAIL_STATUS = new ErrorCode(1_031_110_007, "变更签证单({})不是草稿，无法删除");
    ErrorCode CHANGE_ORDER_CONFIRM_FAIL_STATUS = new ErrorCode(1_031_110_008, "变更签证单({})当前状态不允许确认");
    ErrorCode CHANGE_ORDER_VOID_FAIL_STATUS = new ErrorCode(1_031_110_009, "变更签证单({})当前状态不允许作废");
    ErrorCode CHANGE_ORDER_UNCONFIRM_FAIL_STATUS = new ErrorCode(1_031_110_010, "变更签证单({})当前状态不允许反确认");
    ErrorCode CHANGE_ORDER_MEASUREMENT_CLAIM_FAILED = new ErrorCode(1_031_110_011, "变更签证单({})已被其他计量单占用");
    ErrorCode CHANGE_ORDER_CONTRACT_INVALID = new ErrorCode(1_031_110_012, "合同({})不是有效的业主合同或补充协议");
    ErrorCode CHANGE_ORDER_ITEM_DIRECTION_INVALID = new ErrorCode(1_031_110_013, "变更签证明细增减方向({})不合法");
    ErrorCode CHANGE_ORDER_AMOUNT_INVALID = new ErrorCode(1_031_110_014, "变更签证金额计算不合法");
    ErrorCode CHANGE_ORDER_ATTACHMENT_STATUS_INVALID = new ErrorCode(1_031_110_015, "变更签证单({})当前状态不允许新增/删除附件");

    // ========== 返工单（1-031-111-000） ==========
    ErrorCode REWORK_NOT_EXISTS = new ErrorCode(1_031_111_000, "返工单不存在");
    ErrorCode REWORK_STATUS_INVALID = new ErrorCode(1_031_111_001, "返工单({})当前状态({})不允许操作");
    ErrorCode REWORK_ALREADY_MEASURED = new ErrorCode(1_031_111_002, "返工单({})已导入计量单，不能修改/反确认/作废");
    ErrorCode REWORK_NOT_OWNER_LIABILITY = new ErrorCode(1_031_111_003, "返工单({})不是甲方原因，不允许导入计量");
    ErrorCode REWORK_SUPPLIER_REQUIRED = new ErrorCode(1_031_111_004, "供应商责任返工必须选择责任供应商");
    ErrorCode REWORK_LIABILITY_INVALID = new ErrorCode(1_031_111_005, "返工责任归属({})不合法");
    ErrorCode REWORK_ITEMS_EMPTY = new ErrorCode(1_031_111_006, "返工明细不能为空");
    ErrorCode REWORK_ITEM_INVALID = new ErrorCode(1_031_111_007, "返工明细({})不合法");
    ErrorCode REWORK_UPDATE_FAIL_STATUS = new ErrorCode(1_031_111_008, "返工单({})不是草稿，无法修改");
    ErrorCode REWORK_DELETE_FAIL_STATUS = new ErrorCode(1_031_111_009, "返工单({})不是草稿，无法删除");
    ErrorCode REWORK_CONFIRM_FAIL_STATUS = new ErrorCode(1_031_111_010, "返工单({})当前状态不允许确认");
    ErrorCode REWORK_VOID_FAIL_STATUS = new ErrorCode(1_031_111_011, "返工单({})当前状态不允许作废");
    ErrorCode REWORK_UNCONFIRM_FAIL_STATUS = new ErrorCode(1_031_111_012, "返工单({})当前状态不允许反确认");
    ErrorCode REWORK_MEASUREMENT_CLAIM_FAILED = new ErrorCode(1_031_111_013, "返工单({})已被其他计量单占用");
    ErrorCode REWORK_CONTRACT_REQUIRED = new ErrorCode(1_031_111_014, "甲方原因返工必须选择业主合同");
    ErrorCode REWORK_DEDUCT_AMOUNT_INVALID = new ErrorCode(1_031_111_015, "返工扣款/追偿金额必须大于 0");
    ErrorCode REWORK_DEDUCT_EXCEED_TOTAL = new ErrorCode(1_031_111_016, "返工累计扣款/追偿({})超过返工核算金额({})");
    ErrorCode REWORK_DEDUCT_SOURCE_INVALID = new ErrorCode(1_031_111_017, "返工扣款来源({}/{})不合法");
    ErrorCode REWORK_DEDUCT_SOURCE_MISMATCH = new ErrorCode(1_031_111_018, "返工扣款来源({}/{})与已登记来源不一致");
    ErrorCode REWORK_HAS_DEDUCT_CANNOT_CHANGE = new ErrorCode(1_031_111_019, "返工单({})已登记赔款/扣款，请先作废关联收支单");
    ErrorCode REWORK_DEDUCT_SOURCE_MANUAL_FORBIDDEN = new ErrorCode(1_031_111_020, "返工扣款来源 OTHER_ENTRY 只能由其他收支单登记，禁止手工关联");
    ErrorCode REWORK_DEDUCT_STATUS_INVALID = new ErrorCode(1_031_111_021, "返工单({})未确认或已作废，不允许登记扣款/追偿");
    ErrorCode REWORK_DEDUCT_LIABILITY_INVALID = new ErrorCode(1_031_111_022, "返工单({})责任归属({})不允许登记扣款/追偿，仅限本方或供应商责任");
    ErrorCode REWORK_ATTACHMENT_STATUS_INVALID = new ErrorCode(1_031_111_023, "返工单({})当前状态不允许新增/删除附件");

    // ========== 定额库（1-031-112-000） ==========
    ErrorCode QUOTA_NOT_EXISTS = new ErrorCode(1_031_112_000, "定额不存在");
    ErrorCode QUOTA_CODE_SPEC_DUPLICATE = new ErrorCode(1_031_112_001, "定额编码({})＋规格({})已存在");
    ErrorCode QUOTA_DISABLED = new ErrorCode(1_031_112_002, "定额({})已停用");
    ErrorCode QUOTA_IN_USE = new ErrorCode(1_031_112_003, "定额({})已被计量或变更单引用，请改为停用");
    ErrorCode QUOTA_STATUS_INVALID = new ErrorCode(1_031_112_004, "定额状态({})不合法");
    ErrorCode QUOTA_PRICE_INVALID = new ErrorCode(1_031_112_005, "定额单价不能为负");
    ErrorCode QUOTA_PROJECT_CONTRACT_REQUIRED = new ErrorCode(1_031_112_006, "定额必须选择项目和业主合同");
    ErrorCode QUOTA_CONTRACT_INVALID = new ErrorCode(1_031_112_007, "合同({})不是该项目的有效业主合同或补充协议");
    ErrorCode QUOTA_PROJECT_CONTRACT_LOCKED = new ErrorCode(1_031_112_008, "定额({})已被计量引用或已有审定量，不能变更项目/合同");
    ErrorCode QUOTA_NOT_BELONG_CONTRACT = new ErrorCode(1_031_112_009, "定额({})不属于当前项目/合同");

    // ========== 发票与税费（1-031-113-000） ==========
    ErrorCode FIN_INVOICE_NOT_EXISTS = new ErrorCode(1_031_113_000, "发票台账记录不存在");
    ErrorCode FIN_INVOICE_DIRECTION_INVALID = new ErrorCode(1_031_113_001, "发票方向({})不合法");
    ErrorCode FIN_INVOICE_RECEIVER_INVALID = new ErrorCode(1_031_113_002, "发票受票方({}/{})不合法");
    ErrorCode FIN_INVOICE_TYPE_INVALID = new ErrorCode(1_031_113_003, "发票类型({})不合法");
    ErrorCode FIN_INVOICE_AMOUNT_INVALID = new ErrorCode(1_031_113_004, "发票金额/税率不合法：含税金额必须大于 0，且含税 = 不含税 + 税额");
    ErrorCode FIN_INVOICE_SELF_TAX_INVALID = new ErrorCode(1_031_113_005, "个体实缴税额({})仅允许在「个体开给资质」发票中填写");
    ErrorCode FIN_INVOICE_COST_FLAG_INVALID = new ErrorCode(1_031_113_006, "只有个体开给资质且实缴税额大于 0 的发票才能计入项目税金成本");
    ErrorCode FIN_INVOICE_STATUS_INVALID = new ErrorCode(1_031_113_007, "发票({})当前状态不允许该操作");
    ErrorCode FIN_INVOICE_SYNCED_LOCKED = new ErrorCode(1_031_113_008, "采购入库同步发票({})只允许修改抬头归属，金额/票号请回到采购入库操作");
    ErrorCode FIN_INVOICE_SYNCED_CANNOT_VOID = new ErrorCode(1_031_113_009, "采购入库同步发票({})不能直接作废，请到采购入库反审核或改为未收票");
    ErrorCode FIN_INVOICE_CONTRACT_MISMATCH = new ErrorCode(1_031_113_010, "合同({})不存在或不属于该项目");
    ErrorCode FIN_INVOICE_PERIOD_INVALID = new ErrorCode(1_031_113_011, "发票归属月份({})格式不合法，应为 YYYY-MM");

    // ========== 统一口径计价清单（1-031-114-000） ==========
    ErrorCode PRICING_ITEM_NOT_EXISTS = new ErrorCode(1_031_114_000, "计价清单项不存在");
    ErrorCode PRICING_ITEM_DISABLED = new ErrorCode(1_031_114_001, "计价清单项({})已停用");
    ErrorCode PRICING_ITEM_CATEGORY_INVALID = new ErrorCode(1_031_114_002, "计价清单分类({})不合法");
    ErrorCode PRICING_ITEM_SPEC_MODE_INVALID = new ErrorCode(1_031_114_003, "计价清单口径模式({})不合法");
    ErrorCode PRICING_ITEM_PRICE_OR_QTY_INVALID = new ErrorCode(1_031_114_004, "计价清单单价和数量不能为负");
    ErrorCode PRICING_ITEM_CONTRACT_REQUIRED = new ErrorCode(1_031_114_005, "请选择有效的项目与业主合同/补充协议");
    ErrorCode PRICING_ITEM_CODE_DUPLICATE = new ErrorCode(1_031_114_006, "同合同下同范围编号({})与描述({})已存在");
    ErrorCode PRICING_ITEM_CONTRACT_IN_LOCKED_FIELDS = new ErrorCode(1_031_114_007, "计价清单项({})已被业务引用，已锁定项目、合同、范围、编码、单位、数量及单价");
    ErrorCode PRICING_ITEM_CONTRACT_IN_DELETE_FORBIDDEN = new ErrorCode(1_031_114_008, "计价清单项({})不允许删除");
    ErrorCode PRICING_ITEM_IN_USE = new ErrorCode(1_031_114_009, "计价清单项({})已被计量/每日计量/变更/返工/库存引用，不能删除或变更商业字段");
    ErrorCode PRICING_ITEM_NOT_BELONG_CONTRACT = new ErrorCode(1_031_114_010, "计价清单项({})不属于当前项目/合同");
    ErrorCode PRICING_ITEM_STATUS_INVALID = new ErrorCode(1_031_114_011, "计价清单状态({})不合法");
    ErrorCode PRICING_ITEM_STANDARD_FIELDS_REQUIRED = new ErrorCode(1_031_114_012, "统一口径计价项必须完整填写名称、材质、牌号、连接方式、DN 及单位");
    ErrorCode PRICING_ITEM_STANDARD_SPEC_DUPLICATE = new ErrorCode(1_031_114_013, "同合同下已存在相同统一口径规格（编号：{}，{}），不允许重复添加");
    ErrorCode PRICING_ITEM_CUSTOM_FIELDS_REQUIRED = new ErrorCode(1_031_114_014, "非标计价项必须填写名称、描述及单位");
    ErrorCode PRICING_ITEM_SCOPE_TYPE_INVALID = new ErrorCode(1_031_114_015, "计价清单范围类型({})不合法");

    // ========== 每日计量（1-031-115-000） ==========
    ErrorCode DAILY_MEASURE_NOT_EXISTS = new ErrorCode(1_031_115_000, "每日计量单不存在");
    ErrorCode DAILY_MEASURE_STATUS_INVALID = new ErrorCode(1_031_115_001, "每日计量单({})当前状态({})不允许操作");
    ErrorCode DAILY_MEASURE_ALREADY_MEASURED = new ErrorCode(1_031_115_002, "每日计量单({})已导入月度计量单，不能修改/反确认/作废");
    ErrorCode DAILY_MEASURE_CONTRACT_MISMATCH = new ErrorCode(1_031_115_003, "每日计量单({})与项目或合同不匹配");
    ErrorCode DAILY_MEASURE_ITEMS_EMPTY = new ErrorCode(1_031_115_004, "每日计量明细不能为空");
    ErrorCode DAILY_MEASURE_ITEM_INVALID = new ErrorCode(1_031_115_005, "每日计量明细({})不合法");
    ErrorCode DAILY_MEASURE_UPDATE_FAIL_STATUS = new ErrorCode(1_031_115_006, "每日计量单({})不是草稿，无法修改");
    ErrorCode DAILY_MEASURE_DELETE_FAIL_STATUS = new ErrorCode(1_031_115_007, "每日计量单({})不是草稿，无法删除");
    ErrorCode DAILY_MEASURE_CONFIRM_FAIL_STATUS = new ErrorCode(1_031_115_008, "每日计量单({})当前状态不允许确认");
    ErrorCode DAILY_MEASURE_VOID_FAIL_STATUS = new ErrorCode(1_031_115_009, "每日计量单({})当前状态不允许作废");
    ErrorCode DAILY_MEASURE_UNCONFIRM_FAIL_STATUS = new ErrorCode(1_031_115_010, "每日计量单({})当前状态不允许反确认");
    ErrorCode DAILY_MEASURE_MEASUREMENT_CLAIM_FAILED = new ErrorCode(1_031_115_011, "每日计量单({})已被其他计量单占用");
    ErrorCode DAILY_MEASURE_CONTRACT_INVALID = new ErrorCode(1_031_115_012, "合同({})不是有效的业主合同或补充协议");
    ErrorCode DAILY_MEASURE_WAREHOUSE_INVALID = new ErrorCode(1_031_115_013, "现场仓({})未绑定当前项目({})");
    ErrorCode DAILY_MEASURE_STOCK_INSUFFICIENT = new ErrorCode(1_031_115_014, "甲供项({})可用库存不足（需要 {}，可用 {}）");
    ErrorCode DAILY_MEASURE_ITEM_DUPLICATE = new ErrorCode(1_031_115_015, "同一每日计量单下装新计价项({})重复");

    // ========== 施工日志（1-031-116-000） ==========
    ErrorCode CONSTRUCTION_LOG_NOT_EXISTS = new ErrorCode(1_031_116_000, "施工日志不存在");
    ErrorCode CONSTRUCTION_LOG_WEATHER_INVALID = new ErrorCode(1_031_116_001, "施工日志天气类型({})不合法，仅支持 SUNNY/CLOUDY/RAINY/SNOWY");
    ErrorCode CONSTRUCTION_LOG_PDF_EXPORT_FAIL = new ErrorCode(1_031_116_002, "施工日志 PDF 导出失败：{}");
    ErrorCode CONSTRUCTION_LOG_MATERIAL_FIELD_REQUIRED = new ErrorCode(1_031_116_003, "第 {} 行材料明细缺少必填项：{}");

    // ========== 餐费统计（1-031-117-000） ==========
    ErrorCode MEAL_RECORD_NOT_EXISTS = new ErrorCode(1_031_117_000, "餐费记录不存在");
    ErrorCode MEAL_RECORD_MEAL_TYPE_INVALID = new ErrorCode(1_031_117_001, "餐次类型({})不合法，仅支持 LUNCH/DINNER");
    ErrorCode MEAL_RECORD_ITEMS_EMPTY = new ErrorCode(1_031_117_002, "用餐工人明细不能为空");
    ErrorCode MEAL_RECORD_WORKER_NOT_EXISTS = new ErrorCode(1_031_117_003, "工人({})不存在");
    ErrorCode MEAL_RECORD_WORKER_DUPLICATE = new ErrorCode(1_031_117_004, "同一餐次下工人({})不能重复");
    ErrorCode MEAL_RECORD_PORTIONS_INVALID = new ErrorCode(1_031_117_005, "工人({})餐份数必须为大于等于 1 的整数");
    ErrorCode MEAL_RECORD_UNIT_PRICE_INVALID = new ErrorCode(1_031_117_006, "餐标单价必须大于 0");
    ErrorCode MEAL_RECORD_UPDATE_FAIL_STATUS = new ErrorCode(1_031_117_007, "餐费记录({})已入应付，请先退回后再修改");
    ErrorCode MEAL_RECORD_DELETE_FAIL_STATUS = new ErrorCode(1_031_117_008, "餐费记录({})已入应付，不能删除");
    ErrorCode MEAL_RECORD_CONFIRM_FAIL_STATUS = new ErrorCode(1_031_117_009, "餐费记录({})当前状态不允许确认");
    ErrorCode MEAL_RECORD_UNCONFIRM_FAIL_STATUS = new ErrorCode(1_031_117_010, "餐费记录({})当前状态不允许退回");
    ErrorCode MEAL_RECORD_PENDING_PAYMENT_EXISTS = new ErrorCode(1_031_117_011, "餐费记录({})存在待确认付款，请先到「收付款管理」退回后再操作");
    ErrorCode MEAL_RECORD_PAID_CANNOT_UNCONFIRM = new ErrorCode(1_031_117_012, "餐费记录({})已发生付款，不能退回");
    ErrorCode MEAL_RECORD_APPLY_PAYMENT_STATUS = new ErrorCode(1_031_117_013, "餐费记录({})当前状态不允许付款");
    ErrorCode MEAL_RECORD_OVER_PAID = new ErrorCode(1_031_117_014, "餐费记录({})付款金额超过未付余额({})");
    ErrorCode MEAL_RECORD_REVERSE_AMOUNT_INVALID = new ErrorCode(1_031_117_015, "餐费记录({})回滚付款金额({})超过已付金额({})");
    ErrorCode MEAL_SETTLEMENT_NOT_EXISTS = new ErrorCode(1_031_117_016, "餐费汇总单不存在");
    ErrorCode MEAL_SETTLEMENT_RETURN_FAIL_STATUS = new ErrorCode(1_031_117_017, "餐费汇总单({})当前状态不允许退回");
    ErrorCode MEAL_SETTLEMENT_PENDING_PAYMENT_EXISTS = new ErrorCode(1_031_117_018, "餐费汇总单({})存在待确认付款，请先到「收付款管理」退回后再操作");
    ErrorCode MEAL_SETTLEMENT_PAID_CANNOT_RETURN = new ErrorCode(1_031_117_019, "餐费汇总单({})已发生付款，不能退回");
    ErrorCode MEAL_SETTLEMENT_APPLY_PAYMENT_STATUS = new ErrorCode(1_031_117_020, "餐费汇总单({})当前状态不允许付款");
    ErrorCode MEAL_SETTLEMENT_OVER_PAID = new ErrorCode(1_031_117_021, "餐费汇总单({})付款金额超过未付余额({})");
    ErrorCode MEAL_SETTLEMENT_REVERSE_AMOUNT_INVALID = new ErrorCode(1_031_117_022, "餐费汇总单({})回滚付款金额({})超过已付金额({})");
    ErrorCode MEAL_RECORD_SETTLED_USE_SETTLEMENT_RETURN = new ErrorCode(1_031_117_023, "餐费记录({})已归入汇总应付单({})，请按汇总单退回");

    // ========== 考勤就餐汇总矩阵（1-031-118-000） ==========
    ErrorCode ATTENDANCE_MEAL_MATRIX_PROJECT_START_DATE_MISSING = new ErrorCode(1_031_118_000, "项目({})未配置开工日期，无法查询考勤就餐汇总矩阵");
    ErrorCode ATTENDANCE_MEAL_MATRIX_PROJECT_PERIOD_INVALID = new ErrorCode(1_031_118_001, "项目({})开工日期({})晚于竣工日期({})");
    ErrorCode ATTENDANCE_MEAL_MATRIX_MONTH_INVALID = new ErrorCode(1_031_118_002, "查询月份({})格式不合法，应为 yyyy-MM");
    ErrorCode ATTENDANCE_MEAL_MATRIX_MONTH_OUT_OF_RANGE = new ErrorCode(1_031_118_003, "查询月份({})超出可查询月份范围（{} 至 {}）");

}
