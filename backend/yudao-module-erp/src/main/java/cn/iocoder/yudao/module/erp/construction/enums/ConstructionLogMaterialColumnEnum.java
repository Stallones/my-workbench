package cn.iocoder.yudao.module.erp.construction.enums;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogMaterialRespVO;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 施工日志第 2 页材料汇总表可扩展可选列注册表
 */
@Getter
@AllArgsConstructor
public enum ConstructionLogMaterialColumnEnum {

    POSITION_NO("positionNo", "位号", 13f, Placement.AFTER_NAME),
    OWNER_CODE("ownerCode", "甲方编码", 15f, Placement.AFTER_NAME),
    SPEC("spec", "规格型号", 15f, Placement.AFTER_NAME),
    QUALITY_CERT_STATUS("qualityCertStatus", "质量证明文件", 13f, Placement.AFTER_QUANTITY),
    REMARK("remark", "备注", 16f, Placement.AFTER_DATE);

    public enum Placement {
        AFTER_NAME,
        AFTER_QUANTITY,
        AFTER_DATE
    }

    /**
     * V66 迁移前历史日志（material_optional_columns 为 NULL）默认启用的可选列
     */
    public static final List<String> DEFAULT_LEGACY_CODES = List.of(
            POSITION_NO.getCode(),
            QUALITY_CERT_STATUS.getCode()
    );

    private final String code;
    private final String label;
    private final float pdfWeight;
    private final Placement placement;

    public static ConstructionLogMaterialColumnEnum of(String code) {
        if (StrUtil.isBlank(code)) {
            return null;
        }
        String trimmed = code.trim();
        for (ConstructionLogMaterialColumnEnum col : values()) {
            if (col.code.equalsIgnoreCase(trimmed)) {
                return col;
            }
        }
        return null;
    }

    /**
     * 解析启用的可选列（保持注册表规范顺序并去重）：
     * - codes == null：按历史兼容默认（位号、质量证明文件）
     * - codes != null（含空集合）：严格按传入列表解析（空集合即不启用任何可选列）
     */
    public static List<ConstructionLogMaterialColumnEnum> resolveEnabledColumns(List<String> codes) {
        if (codes == null) {
            return List.of(POSITION_NO, QUALITY_CERT_STATUS);
        }
        if (codes.isEmpty()) {
            return Collections.emptyList();
        }
        Set<ConstructionLogMaterialColumnEnum> enabled = new LinkedHashSet<>();
        for (String raw : codes) {
            ConstructionLogMaterialColumnEnum col = of(raw);
            if (col != null) {
                enabled.add(col);
            }
        }
        List<ConstructionLogMaterialColumnEnum> ordered = new ArrayList<>();
        for (ConstructionLogMaterialColumnEnum col : values()) {
            if (enabled.contains(col)) {
                ordered.add(col);
            }
        }
        return ordered;
    }

    /**
     * 读取材料行对应可选列展示值（固定字段直读，其余扩展列从 extraFields 读取）
     */
    public String extractValue(ConstructionLogMaterialRespVO item) {
        if (item == null) {
            return "";
        }
        return switch (this) {
            case POSITION_NO -> StrUtil.nullToEmpty(item.getPositionNo());
            case QUALITY_CERT_STATUS -> StrUtil.nullToEmpty(item.getQualityCertStatus());
            case REMARK -> StrUtil.nullToEmpty(item.getRemark());
            default -> {
                Map<String, String> extra = item.getExtraFields();
                yield extra != null ? StrUtil.nullToEmpty(extra.get(this.code)) : "";
            }
        };
    }

}
