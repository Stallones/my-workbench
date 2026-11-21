package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 返工附件 Response VO")
@Data
public class EngReworkAttachmentRespVO {

    @Schema(description = "附件编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "业务类型", example = "REWORK")
    private String bizType;

    @Schema(description = "返工单编号", example = "2048")
    private Long bizId;

    @Schema(description = "文件编号", example = "4096")
    private Long fileId;

    @Schema(description = "文件访问地址", example = "https://example.com/defect.jpg")
    private String fileUrl;

    @Schema(description = "文件名", example = "缺陷照片.jpg")
    private String fileName;

    @Schema(description = "文件大小，单位：字节", example = "10240")
    private Long fileSize;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
