package cn.iocoder.yudao.module.mcp.service.vision;

import cn.iocoder.yudao.module.mcp.controller.admin.vision.vo.AiVisionPurchaseExtractRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.vision.vo.AiVisionReimburseExtractRespVO;
import org.springframework.web.multipart.MultipartFile;

/**
 * AI 视觉识图自动填表 Service 接口
 */
public interface AiVisionExtractService {

    /**
     * 识别支付截图/票据并抽取报销单结构化字段
     *
     * @param file      图片文件
     * @param projectId 可选项目编号
     * @return 结构化报销字段及落盘原图 URL
     */
    AiVisionReimburseExtractRespVO extractReimburse(MultipartFile file, Long projectId);

    /**
     * 识别采购送货单/清单并抽取采购订单结构化字段与明细
     *
     * @param file      图片文件
     * @param projectId 可选项目编号
     * @return 结构化采购字段、供应商匹配结果及金额核对警告
     */
    AiVisionPurchaseExtractRespVO extractPurchase(MultipartFile file, Long projectId);

}
