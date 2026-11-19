package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 报销附件新增 Request VO")
@Data
public class ReimburseAttachmentSaveReqVO {

    @Schema(description = "报销单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "报销单编号不能为空")
    private Long bizId;

    @Schema(description = "文件编号", example = "2048")
    private Long fileId;

    @Schema(description = "文件访问地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "https://example.com/a.pdf")
    @NotEmpty(message = "文件访问地址不能为空")
    private String fileUrl;

    @Schema(description = "文件名", example = "发票.pdf")
    private String fileName;

    @Schema(description = "文件大小，单位：字节", example = "10240")
    private Long fileSize;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
