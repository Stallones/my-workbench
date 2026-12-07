package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

@Schema(description = "管理后台 - 变更签证附件新增 Request VO")
@Data
public class EngChangeOrderAttachmentSaveReqVO {

    @Schema(description = "变更签证单编号（独立新增时必填）", example = "1024")
    private Long bizId;

    @Schema(description = "文件编号", example = "2048")
    private Long fileId;

    @Schema(description = "文件访问地址", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "https://example.com/sign.pdf")
    @NotEmpty(message = "文件访问地址不能为空")
    private String fileUrl;

    @Schema(description = "文件名", example = "甲方签认单.pdf")
    private String fileName;

    @Schema(description = "文件大小，单位：字节", example = "10240")
    private Long fileSize;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
