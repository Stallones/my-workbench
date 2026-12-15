package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 报销单新增/修改 Request VO")
@Data
public class ReimburseSaveReqVO {

    @Schema(description = "报销单编号", example = "1024")
    private Long id;

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "申请人类型：WORKER/TEAM/EMPLOYEE/OTHER（历史字段，未传时取 claimantType）", example = "WORKER")
    private String applicantType;

    @Schema(description = "申请人编号（历史字段，未传时取 claimantId）", example = "2048")
    private Long applicantId;

    @Schema(description = "报销日期（兼容历史字段，未传时取 expenseDate）", example = "2026-11-18")
    private LocalDate reimburseDate;

    @Schema(description = "是否随工资发放", example = "false")
    private Boolean payWithSalary;

    @Schema(description = "冲借支金额，单位：元（审批时可覆盖）", example = "0.000000")
    private BigDecimal loanOffsetAmount;

    @Schema(description = "备注", example = "备注")
    private String remark;

    // ========== V52 流水账式快捷报销 ==========

    @Schema(description = "实际消费日期", example = "2025-05-11")
    private LocalDate expenseDate;

    @Schema(description = "报销人类型：WORKER/TEAM/EMPLOYEE/OTHER", example = "WORKER")
    private String claimantType;

    @Schema(description = "报销人编号；自由输入姓名时为空", example = "2048")
    private Long claimantId;

    @Schema(description = "报销人姓名，支持自由输入", example = "张三")
    private String claimantName;

    @Schema(description = "费用类别：FUEL/PURCHASE_ADVANCE/WORKER_TRAVEL/MEAL/REPAIR/OFFICE/OTHER", example = "FUEL")
    private String expenseCategory;

    @Schema(description = "关联机械编号（快捷报销油料/维修可选；为空表示公共/未指定机械）", example = "8192")
    private Long machineId;

    @Schema(description = "含油/含修冲突时是否显式覆盖（快捷报销）", example = "false")
    private Boolean allowIncludedOverride;

    @Schema(description = "摘要/事由", example = "工程车加油")
    private String summary;

    @Schema(description = "单条报销金额，单位：元；未传 items 时按本字段生成单条明细", example = "200.00")
    private BigDecimal amount;

    @Schema(description = "原私下支付方式：WECHAT/ALIPAY/PERSONAL_CARD/CASH", example = "WECHAT")
    private String originalPayChannel;

    @Schema(description = "支付截图/票据 URL 列表")
    private List<String> proofImages;

    @Schema(description = "关联采购入库单编号列表（采购私户垫付）")
    private List<Long> purchaseInIds;

    @Schema(description = "报销明细（历史主子表模式；快捷报销可不传）")
    @Valid
    private List<ReimburseItemSaveReqVO> items;

    @Schema(description = "付款截图凭证；新增时随单落库，修改时非 null 才整体替换（null 保持原附件）")
    @Valid
    private List<ReimburseAttachmentSaveReqVO> attachments;

}
