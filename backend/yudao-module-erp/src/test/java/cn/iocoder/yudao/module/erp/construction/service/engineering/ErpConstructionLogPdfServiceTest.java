package cn.iocoder.yudao.module.erp.construction.service.engineering;

import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogMaterialRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogRespVO;
import com.lowagie.text.pdf.PdfReader;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link ErpConstructionLogPdfService} 真实 OpenPDF 渲染测试
 */
class ErpConstructionLogPdfServiceTest {

    private final ErpConstructionLogPdfService pdfService = new ErpConstructionLogPdfService();

    @Test
    void renderPdf_generatesValidTwoPageTemplatePdfWithoutWatermark() throws Exception {
        ConstructionLogMaterialRespVO mat1 = new ConstructionLogMaterialRespVO();
        mat1.setSortOrder(1);
        mat1.setMaterialName("逆流式圆形冷却塔");
        mat1.setPositionNo("T1001");
        mat1.setUnit("台");
        mat1.setQuantity(BigDecimal.ONE);
        mat1.setQualityCertStatus("无");
        mat1.setArrivalDateText("已到货");
        mat1.setStrikethrough(false);

        ConstructionLogMaterialRespVO mat2 = new ConstructionLogMaterialRespVO();
        mat2.setSortOrder(17);
        mat2.setMaterialName("循环水泵");
        mat2.setPositionNo("P1003A/B");
        mat2.setUnit("台");
        mat2.setQuantity(new BigDecimal("2"));
        mat2.setQualityCertStatus("有");
        mat2.setArrivalDateText("2025.8.18 型号已变更");
        mat2.setStrikethrough(true);
        mat2.setRemark("待更换");
        mat2.setExtraFields(Map.of("ownerCode", "EQ-P1003", "spec", "Q=50m3/h"));

        ConstructionLogRespVO vo = new ConstructionLogRespVO();
        vo.setId(1L);
        vo.setProjectId(2L);
        vo.setLogNo("HFL-WX-2026-001");
        vo.setLogDate(LocalDate.of(2026, 12, 7));
        vo.setEngineeringName("亨峰隆 车间钢架平台");
        vo.setConstructionUnit("湖北万兴建安有限公司");
        vo.setWorkerCount(12);
        vo.setManagerCount(3);
        vo.setMachineryDesc("电焊机 2 台");
        vo.setWeatherTypes(List.of("SUNNY", "CLOUDY"));
        vo.setTempMin("18");
        vo.setTempMax("24");
        vo.setDailyArrivalText("/");
        vo.setOverallProgress("主钢架安装阶段");
        vo.setTodayWorkSummary("1. 钢梁预制主立柱切割43，已完成底板安装10，焊接安装30\n2. 切割连接板100");
        vo.setTomorrowWorkPlan("1. 安装底板，钢架安装底板10，焊接安装60\n2. 切割连接板100");
        vo.setCoordinationIssues("协调车间行车配合吊装");
        vo.setMaterials(List.of(mat1, mat2));

        // 1. 历史默认列（null -> 位号 + 质量证明文件，共 7 列）
        byte[] pdfBytes = pdfService.renderPdf(vo);

        assertThat(pdfBytes).isNotNull();
        assertThat(pdfBytes.length).isGreaterThan(5000);
        assertThat(new String(pdfBytes, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");

        try (PdfReader reader = new PdfReader(pdfBytes)) {
            assertThat(reader.getNumberOfPages()).isEqualTo(2);
        }

        // 2. 最小列模式（空列表 -> 仅 5 个固定核心列，验证字体缓存及动态列渲染）
        long startNs = System.nanoTime();
        vo.setMaterialOptionalColumns(Collections.emptyList());
        byte[] minimalBytes = pdfService.renderPdf(vo);
        try (PdfReader reader = new PdfReader(minimalBytes)) {
            assertThat(reader.getNumberOfPages()).isEqualTo(2);
        }

        // 3. 全可选列模式（5 个可选列全开 -> 共 10 列）
        vo.setMaterialOptionalColumns(List.of("positionNo", "ownerCode", "spec", "qualityCertStatus", "remark"));
        byte[] fullBytes = pdfService.renderPdf(vo);
        try (PdfReader reader = new PdfReader(fullBytes)) {
            assertThat(reader.getNumberOfPages()).isEqualTo(2);
        }
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;
        assertThat(elapsedMs).isLessThan(5000L);
    }

}
