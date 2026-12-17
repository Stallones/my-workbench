package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 变更签证单 Response VO")
@Data
public class EngChangeOrderRespVO {

    @Schema(description = "变更签证单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "单号", example = "BG20261121000001")
    private String no;

    @Schema(description = "项目编号", example = "2048")
    private Long projectId;

    @Schema(description = "项目名称", example = "三车间安装工程")
    private String projectName;

    @Schema(description = "合同编号", example = "4096")
    private Long contractId;

    @Schema(description = "合同编码", example = "HT20261121000001")
    private String contractNo;

    @Schema(description = "合同名称", example = "三车间安装工程合同")
    private String contractName;

    @Schema(description = "变更类型", example = "SITE_VISA")
    private String changeType;

    @Schema(description = "变更类型名称", example = "现场签证")
    private String changeTypeName;

    @Schema(description = "变更签证主题", example = "新增设备基础")
    private String title;

    @Schema(description = "每日签证工作内容")
    private String workContent;

    @Schema(description = "工人数")
    private BigDecimal workerCount;

    @Schema(description = "总工时（小时）")
    private BigDecimal workHours;

    @Schema(description = "工时单价")
    private BigDecimal hourlyRate;

    @Schema(description = "现场签证图片 URL 列表")
    private List<String> imageUrls;

    @Schema(description = "发生/签证日期", example = "2026-11-20")
    private LocalDate occurDate;

    @Schema(description = "归属月份 YYYY-MM", example = "2026-11")
    private String periodYm;

    @Schema(description = "带符号估算净额", example = "1000.000000")
    private BigDecimal totalAmount;

    @Schema(description = "变更/签证原因及依据", example = "甲方现场指令")
    private String reason;

    @Schema(description = "状态：0 草稿 / 10 已确认 / 40 已作废", example = "10")
    private Integer status;

    @Schema(description = "状态名称", example = "已确认")
    private String statusName;

    @Schema(description = "已导入的月度计量单编号", example = "5120")
    private Long measurementId;

    @Schema(description = "已导入的月度计量单号", example = "JL20261121000001")
    private String measurementNo;

    @Schema(description = "确认时间")
    private LocalDateTime confirmTime;

    @Schema(description = "确认人", example = "admin")
    private String confirmedBy;

    @Schema(description = "确认人用户编号")
    private Long confirmUserId;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "可选工人档案明细")
    private List<EngChangeOrderWorkerRespVO> workers;

    @Schema(description = "变更签证明细")
    private List<EngChangeOrderItemRespVO> items;

    @Schema(description = "附件列表")
    private List<EngChangeOrderAttachmentRespVO> attachments;

}
