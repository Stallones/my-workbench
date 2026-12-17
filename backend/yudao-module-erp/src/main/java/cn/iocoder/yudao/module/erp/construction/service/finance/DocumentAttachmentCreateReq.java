package cn.iocoder.yudao.module.erp.construction.service.finance;

/**
 * 通用单据附件写入参数。
 */
public record DocumentAttachmentCreateReq(
        Long fileId,
        String fileUrl,
        String fileName,
        Long fileSize,
        String remark
) {

    public static DocumentAttachmentCreateReq from(Long fileId, String fileUrl, String fileName,
                                                   Long fileSize, String remark) {
        return new DocumentAttachmentCreateReq(fileId, fileUrl, fileName, fileSize, remark);
    }

}
