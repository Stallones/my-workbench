package cn.iocoder.yudao.module.erp.construction.service.engineering;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogMaterialRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogRespVO;
import cn.iocoder.yudao.module.erp.construction.enums.ConstructionLogMaterialColumnEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ConstructionLogWeatherEnum;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.Chunk;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfTemplate;
import com.lowagie.text.pdf.PdfWriter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CONSTRUCTION_LOG_PDF_EXPORT_FAIL;

/**
 * 施工日志双页 PDF 导出服务（1:1 还原甲方无水印模版）
 */
@Service
@Slf4j
public class ErpConstructionLogPdfService {

    private static final Color RED_TEXT = new Color(217, 48, 37);
    private static final Color BORDER_COLOR = new Color(60, 60, 60);
    private static final DateTimeFormatter CN_DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy年MM月dd日");

    @Value("${erp.construction-log.pdf-font-path:}")
    private String configuredFontPath;

    /** 缓存已加载入内存的中文字体，避免每次渲染对字体文件做随机磁盘 I/O */
    private volatile BaseFont cachedBaseFont;

    public byte[] renderPdf(ConstructionLogRespVO data) {
        if (data == null) {
            throw exception(CONSTRUCTION_LOG_PDF_EXPORT_FAIL, "施工日志数据为空");
        }
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 46, 46, 40, 40);
            PdfWriter writer = PdfWriter.getInstance(document, baos);
            document.open();

            BaseFont baseFont = loadCjkBaseFont();
            Font titleFont = new Font(baseFont, 20f, Font.BOLD, Color.BLACK);
            Font subTitleFont = new Font(baseFont, 13f, Font.BOLD, Color.BLACK);
            Font normalFont = new Font(baseFont, 10.5f, Font.NORMAL, Color.BLACK);
            Font labelBoldFont = new Font(baseFont, 10.5f, Font.NORMAL, Color.BLACK);
            Font redFont = new Font(baseFont, 10.5f, Font.NORMAL, RED_TEXT);
            Font tableHeaderFont = new Font(baseFont, 9.5f, Font.BOLD, Color.BLACK);
            Font tableCellFont = new Font(baseFont, 9.5f, Font.NORMAL, Color.BLACK);
            Font tableCellRedFont = new Font(baseFont, 9.5f, Font.NORMAL, RED_TEXT);

            // 第 1 页：施工日志主表
            renderPage1(document, writer, data, titleFont, normalFont, labelBoldFont, redFont);

            // 第 2 页：材料构配件设备到货情况汇总表
            document.newPage();
            renderPage2(document, data, subTitleFont, tableHeaderFont, tableCellFont, tableCellRedFont);

            document.close();
            return baos.toByteArray();
        } catch (Exception ex) {
            log.error("[renderPdf][施工日志({}) PDF 生成失败]", data.getId(), ex);
            throw exception(CONSTRUCTION_LOG_PDF_EXPORT_FAIL, ex.getMessage());
        }
    }

    private void renderPage1(Document document, PdfWriter writer, ConstructionLogRespVO data,
                             Font titleFont, Font normalFont, Font labelBoldFont, Font redFont) throws Exception {
        Paragraph title = new Paragraph("施工日志", titleFont);
        title.setAlignment(Element.ALIGN_CENTER);
        title.setSpacingAfter(14f);
        document.add(title);

        // 顶部编号 + 日期无边框行
        PdfPTable metaTable = new PdfPTable(new float[]{55f, 45f});
        metaTable.setWidthPercentage(100);
        metaTable.setSpacingAfter(4f);

        PdfPCell noCell = new PdfPCell(new Phrase("编号：" + StrUtil.blankToDefault(data.getLogNo(), "HFL-WX-2026-001"), normalFont));
        noCell.setBorder(Rectangle.NO_BORDER);
        noCell.setPadding(2f);
        noCell.setHorizontalAlignment(Element.ALIGN_LEFT);
        metaTable.addCell(noCell);

        String dateStr = data.getLogDate() != null ? data.getLogDate().format(CN_DATE_FORMATTER) : "";
        PdfPCell dateCell = new PdfPCell(new Phrase("日期：" + dateStr, normalFont));
        dateCell.setBorder(Rectangle.NO_BORDER);
        dateCell.setPadding(2f);
        dateCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        metaTable.addCell(dateCell);
        document.add(metaTable);

        // 主表 4 列
        PdfPTable table = new PdfPTable(new float[]{18f, 34f, 16f, 32f});
        table.setWidthPercentage(100);

        addLabelCell(table, "工程名称", labelBoldFont, 26f);
        addSpanValueCell(table, StrUtil.nullToEmpty(data.getEngineeringName()), normalFont,
                Element.ALIGN_CENTER, Element.ALIGN_MIDDLE, 26f);

        addLabelCell(table, "施工单位", labelBoldFont, 26f);
        addSpanValueCell(table, StrUtil.nullToEmpty(data.getConstructionUnit()), normalFont,
                Element.ALIGN_CENTER, Element.ALIGN_MIDDLE, 26f);

        addLabelCell(table, "施工人员", labelBoldFont, 26f);
        String workerText = data.getWorkerCount() != null ? data.getWorkerCount() + "人" : "";
        addSingleValueCell(table, workerText, normalFont, Element.ALIGN_CENTER, 26f);

        addLabelCell(table, "管理人员", labelBoldFont, 26f);
        String managerText = data.getManagerCount() != null ? data.getManagerCount() + "人" : "";
        addSingleValueCell(table, managerText, normalFont, Element.ALIGN_CENTER, 26f);

        addLabelCell(table, "施工机械", labelBoldFont, 26f);
        String machinery = StrUtil.nullToEmpty(data.getMachineryDesc());
        int machineryAlign = machinery.contains("\n") ? Element.ALIGN_LEFT : Element.ALIGN_CENTER;
        addSpanValueCell(table, machinery, normalFont, machineryAlign, Element.ALIGN_MIDDLE, 26f);

        // 天气行：复选框 + 气温区间
        addLabelCell(table, "天气", labelBoldFont, 28f);
        PdfPCell weatherCell = new PdfPCell(buildWeatherPhrase(writer, data, normalFont));
        weatherCell.setColspan(3);
        weatherCell.setMinimumHeight(28f);
        weatherCell.setPaddingLeft(8f);
        weatherCell.setPaddingRight(8f);
        weatherCell.setPaddingTop(6f);
        weatherCell.setPaddingBottom(6f);
        weatherCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        weatherCell.setHorizontalAlignment(Element.ALIGN_LEFT);
        weatherCell.setBorderColor(BORDER_COLOR);
        weatherCell.setBorderWidth(0.6f);
        table.addCell(weatherCell);

        // 当日到货材料设备
        addLabelCell(table, "当日到货\n材料设备", labelBoldFont, 62f);
        String arrival = StrUtil.blankToDefault(StrUtil.trim(data.getDailyArrivalText()), "/");
        int arrivalHAlign = "/".equals(arrival) ? Element.ALIGN_CENTER : Element.ALIGN_LEFT;
        int arrivalVAlign = "/".equals(arrival) ? Element.ALIGN_MIDDLE : Element.ALIGN_TOP;
        addSpanValueCell(table, arrival, normalFont, arrivalHAlign, arrivalVAlign, 62f);

        // 总体进度
        addLabelCell(table, "总体进度", labelBoldFont, 62f);
        addSpanValueCell(table, StrUtil.nullToEmpty(data.getOverallProgress()), normalFont,
                Element.ALIGN_LEFT, Element.ALIGN_TOP, 62f);

        // 今日工作完成情况
        addLabelCell(table, "今日工作\n完成情况", labelBoldFont, 112f);
        addSpanValueCell(table, StrUtil.nullToEmpty(data.getTodayWorkSummary()), normalFont,
                Element.ALIGN_LEFT, Element.ALIGN_TOP, 112f);

        // 明日工作计划
        addLabelCell(table, "明日\n工作计划", labelBoldFont, 96f);
        addSpanValueCell(table, StrUtil.nullToEmpty(data.getTomorrowWorkPlan()), normalFont,
                Element.ALIGN_LEFT, Element.ALIGN_TOP, 96f);

        // 现场需协调解决事项及紧前工作（红字）
        addLabelCell(table, "现场需协调\n解决事项及\n紧前工作", redFont, 84f);
        addSpanValueCell(table, StrUtil.nullToEmpty(data.getCoordinationIssues()), normalFont,
                Element.ALIGN_LEFT, Element.ALIGN_TOP, 84f);

        document.add(table);
    }

    private void renderPage2(Document document, ConstructionLogRespVO data,
                             Font subTitleFont, Font headerFont, Font cellFont, Font redCellFont) throws Exception {
        Paragraph title = new Paragraph("材料构配件设备到货情况汇总表", subTitleFont);
        title.setAlignment(Element.ALIGN_CENTER);
        title.setSpacingAfter(8f);
        document.add(title);

        List<Page2Col> colSpecs = buildPage2Columns(data.getMaterialOptionalColumns());
        float[] widths = new float[colSpecs.size()];
        for (int i = 0; i < colSpecs.size(); i++) {
            widths[i] = colSpecs.get(i).weight();
        }
        PdfPTable table = new PdfPTable(widths);
        table.setWidthPercentage(100);
        table.setHeaderRows(1);

        for (Page2Col col : colSpecs) {
            PdfPCell cell = new PdfPCell(new Phrase(col.title(), headerFont));
            cell.setHorizontalAlignment(Element.ALIGN_CENTER);
            cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            cell.setMinimumHeight(24f);
            cell.setPadding(4f);
            cell.setBorderColor(BORDER_COLOR);
            cell.setBorderWidth(0.6f);
            table.addCell(cell);
        }

        List<ConstructionLogMaterialRespVO> materials = data.getMaterials();
        if (CollUtil.isEmpty(materials)) {
            PdfPCell emptyCell = new PdfPCell(new Phrase("暂无材料到货记录", cellFont));
            emptyCell.setColspan(colSpecs.size());
            emptyCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            emptyCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            emptyCell.setMinimumHeight(32f);
            emptyCell.setPadding(6f);
            emptyCell.setBorderColor(BORDER_COLOR);
            emptyCell.setBorderWidth(0.6f);
            table.addCell(emptyCell);
        } else {
            for (int i = 0; i < materials.size(); i++) {
                ConstructionLogMaterialRespVO item = materials.get(i);
                boolean strike = Boolean.TRUE.equals(item.getStrikethrough());
                Font rowFont = strike ? redCellFont : cellFont;
                String seq = String.valueOf(i + 1);

                for (Page2Col col : colSpecs) {
                    if (col.optional() != null) {
                        ConstructionLogMaterialColumnEnum opt = col.optional();
                        String val = opt.extractValue(item);
                        Font cellSpecificFont = (opt == ConstructionLogMaterialColumnEnum.QUALITY_CERT_STATUS
                                && (strike || "有".equals(val.trim())))
                                ? redCellFont
                                : rowFont;
                        addMaterialCell(table, val, cellSpecificFont, strike, Element.ALIGN_CENTER);
                    } else {
                        String val = switch (col.fixedKey()) {
                            case "seq" -> seq;
                            case "name" -> StrUtil.nullToEmpty(item.getMaterialName());
                            case "unit" -> StrUtil.nullToEmpty(item.getUnit());
                            case "qty" -> formatQuantity(item.getQuantity());
                            case "date" -> StrUtil.nullToEmpty(item.getArrivalDateText());
                            default -> "";
                        };
                        addMaterialCell(table, val, rowFont, strike, Element.ALIGN_CENTER);
                    }
                }
            }
        }
        document.add(table);
    }

    private record Page2Col(String fixedKey, String title, float weight, ConstructionLogMaterialColumnEnum optional) {
    }

    private static List<Page2Col> buildPage2Columns(List<String> optionalColumnCodes) {
        List<ConstructionLogMaterialColumnEnum> enabled =
                ConstructionLogMaterialColumnEnum.resolveEnabledColumns(optionalColumnCodes);
        List<Page2Col> cols = new java.util.ArrayList<>();
        cols.add(new Page2Col("seq", "序号", 7f, null));
        cols.add(new Page2Col("name", "名称", 24f, null));
        for (ConstructionLogMaterialColumnEnum opt : enabled) {
            if (opt.getPlacement() == ConstructionLogMaterialColumnEnum.Placement.AFTER_NAME) {
                cols.add(new Page2Col(opt.getCode(), opt.getLabel(), opt.getPdfWeight(), opt));
            }
        }
        cols.add(new Page2Col("unit", "单位", 8f, null));
        cols.add(new Page2Col("qty", "数量", 9f, null));
        for (ConstructionLogMaterialColumnEnum opt : enabled) {
            if (opt.getPlacement() == ConstructionLogMaterialColumnEnum.Placement.AFTER_QUANTITY) {
                cols.add(new Page2Col(opt.getCode(), opt.getLabel(), opt.getPdfWeight(), opt));
            }
        }
        cols.add(new Page2Col("date", "进场日期", 20f, null));
        for (ConstructionLogMaterialColumnEnum opt : enabled) {
            if (opt.getPlacement() == ConstructionLogMaterialColumnEnum.Placement.AFTER_DATE) {
                cols.add(new Page2Col(opt.getCode(), opt.getLabel(), opt.getPdfWeight(), opt));
            }
        }
        return cols;
    }

    private Phrase buildWeatherPhrase(PdfWriter writer, ConstructionLogRespVO data, Font font) throws Exception {
        Set<String> checked = new HashSet<>();
        if (data.getWeatherTypes() != null) {
            for (String w : data.getWeatherTypes()) {
                ConstructionLogWeatherEnum we = ConstructionLogWeatherEnum.of(w);
                if (we != null) {
                    checked.add(we.getCode());
                }
            }
        }
        Phrase phrase = new Phrase();
        for (ConstructionLogWeatherEnum w : ConstructionLogWeatherEnum.values()) {
            phrase.add(buildCheckboxChunk(writer, checked.contains(w.getCode())));
            phrase.add(new Chunk(w.getLabel() + "   ", font));
        }
        phrase.add(new Chunk("  气温：", font));
        String tMin = StrUtil.trimToEmpty(data.getTempMin());
        String tMax = StrUtil.trimToEmpty(data.getTempMax());
        Chunk minChunk = new Chunk(StrUtil.isNotBlank(tMin) ? " " + tMin + " " : "     ", font);
        minChunk.setUnderline(0.6f, -1.5f);
        phrase.add(minChunk);
        phrase.add(new Chunk("℃至", font));
        Chunk maxChunk = new Chunk(StrUtil.isNotBlank(tMax) ? " " + tMax + " " : "     ", font);
        maxChunk.setUnderline(0.6f, -1.5f);
        phrase.add(maxChunk);
        phrase.add(new Chunk("℃", font));
        return phrase;
    }

    private Chunk buildCheckboxChunk(PdfWriter writer, boolean checked) throws Exception {
        PdfContentByte cb = writer.getDirectContent();
        PdfTemplate tpl = cb.createTemplate(9f, 9f);
        tpl.setLineWidth(0.75f);
        tpl.setRGBColorStroke(0, 0, 0);
        tpl.rectangle(0.6f, 0.6f, 7.8f, 7.8f);
        tpl.stroke();
        if (checked) {
            tpl.setLineWidth(1.05f);
            tpl.moveTo(2.0f, 4.4f);
            tpl.lineTo(3.8f, 2.3f);
            tpl.lineTo(7.2f, 6.7f);
            tpl.stroke();
        }
        Image img = Image.getInstance(tpl);
        return new Chunk(img, 0f, -1.2f);
    }

    private static void addLabelCell(PdfPTable table, String text, Font font, float minHeight) {
        Paragraph p = new Paragraph(text, font);
        p.setAlignment(Element.ALIGN_CENTER);
        p.setLeading(14f);
        PdfPCell cell = new PdfPCell(p);
        cell.setMinimumHeight(minHeight);
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setPadding(5f);
        cell.setBorderColor(BORDER_COLOR);
        cell.setBorderWidth(0.6f);
        table.addCell(cell);
    }

    private static void addSingleValueCell(PdfPTable table, String text, Font font, int hAlign, float minHeight) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setMinimumHeight(minHeight);
        cell.setHorizontalAlignment(hAlign);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setPadding(6f);
        cell.setBorderColor(BORDER_COLOR);
        cell.setBorderWidth(0.6f);
        table.addCell(cell);
    }

    private static void addSpanValueCell(PdfPTable table, String text, Font font,
                                         int hAlign, int vAlign, float minHeight) {
        Paragraph p = new Paragraph(text, font);
        p.setAlignment(hAlign);
        p.setLeading(15f);
        PdfPCell cell = new PdfPCell(p);
        cell.setColspan(3);
        cell.setMinimumHeight(minHeight);
        cell.setHorizontalAlignment(hAlign);
        cell.setVerticalAlignment(vAlign);
        cell.setPaddingLeft(8f);
        cell.setPaddingRight(8f);
        cell.setPaddingTop(6f);
        cell.setPaddingBottom(6f);
        cell.setBorderColor(BORDER_COLOR);
        cell.setBorderWidth(0.6f);
        table.addCell(cell);
    }

    private static void addMaterialCell(PdfPTable table, String text, Font font, boolean strikethrough, int align) {
        Chunk chunk = new Chunk(text, font);
        if (strikethrough && StrUtil.isNotBlank(text)) {
            chunk.setUnderline(0.75f, 3.2f);
        }
        Phrase phrase = new Phrase(chunk);
        PdfPCell cell = new PdfPCell(phrase);
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setMinimumHeight(20f);
        cell.setPadding(3.5f);
        cell.setBorderColor(BORDER_COLOR);
        cell.setBorderWidth(0.6f);
        table.addCell(cell);
    }

    private static String formatQuantity(BigDecimal qty) {
        if (qty == null) {
            return "";
        }
        BigDecimal stripped = qty.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0).toPlainString() : stripped.toPlainString();
    }

    private BaseFont loadCjkBaseFont() throws Exception {
        BaseFont cached = this.cachedBaseFont;
        if (cached != null) {
            return cached;
        }
        synchronized (this) {
            if (this.cachedBaseFont != null) {
                return this.cachedBaseFont;
            }
            List<String> candidates = new java.util.ArrayList<>();
            if (StrUtil.isNotBlank(configuredFontPath)) {
                candidates.add(configuredFontPath.trim());
            }
            Collections.addAll(candidates,
                    "/mnt/c/Windows/Fonts/simsun.ttc,0",
                    "C:/Windows/Fonts/simsun.ttc,0",
                    "/mnt/c/Windows/Fonts/simfang.ttf",
                    "C:/Windows/Fonts/simfang.ttf",
                    "/mnt/c/Windows/Fonts/simhei.ttf",
                    "C:/Windows/Fonts/simhei.ttf",
                    "/usr/share/fonts/opentype/noto/NotoSerifCJK-Regular.ttc,0",
                    "/usr/share/fonts/truetype/noto/NotoSerifCJK-Regular.ttc,0",
                    "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc,0",
                    "/usr/share/fonts/truetype/noto/NotoSansCJK-Regular.ttc,0",
                    "/usr/share/fonts/truetype/arphic/uming.ttc,0",
                    "/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc,0"
            );
            for (String candidate : candidates) {
                String filePath = candidate.contains(",") ? candidate.substring(0, candidate.indexOf(',')) : candidate;
                File f = new File(filePath);
                if (f.exists() && f.isFile()) {
                    try {
                        // 一次性顺序读入内存，避免 OpenPDF 子集化时对跨挂载目录（如 /mnt/c）或大字体文件做大量随机 seek/read
                        byte[] fontBytes = Files.readAllBytes(f.toPath());
                        BaseFont font = BaseFont.createFont(
                                candidate, BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, fontBytes, null);
                        this.cachedBaseFont = font;
                        log.info("[loadCjkBaseFont][已加载中文字体到内存缓存: {} ({} KB)]",
                                candidate, fontBytes.length / 1024);
                        return font;
                    } catch (Exception ex) {
                        log.warn("[loadCjkBaseFont][加载字体({})失败，继续尝试下一候选]", candidate, ex);
                    }
                }
            }
            throw new IllegalStateException("未找到可用的中文字体文件（如 simsun.ttc / NotoSerifCJK / uming.ttc / wqy-zenhei）");
        }
    }

}
