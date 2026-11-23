package cn.iocoder.yudao.module.erp.construction.service.finance.pricing;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import cn.iocoder.yudao.module.erp.construction.enums.PricingCategoryEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PricingSpecModeEnum;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 合同清单项 -> 统一口径计价清单规则解析器
 *
 * <p>纯函数实现，保证与 V48 SQL 迁移初始化规则完全一致。</p>
 */
public final class ErpPricingItemParser {

    private static final Pattern DOUBLE_DN_PATTERN = Pattern.compile("(\\d+)\\s*/\\s*(\\d+)\\s*mm");
    private static final Pattern DIAMETER_DN_PATTERN = Pattern.compile("直径\\s*(\\d+)\\s*mm");
    private static final Pattern EXPLICIT_DN_PATTERN = Pattern.compile("DN\\s*(\\d+)", Pattern.CASE_INSENSITIVE);

    private ErpPricingItemParser() {
    }

    public record ParsedFields(
            String category,
            String specMode,
            String name,
            String material,
            String materialGrade,
            String connMethod,
            String dn,
            String description
    ) {
    }

    public static ParsedFields parse(ErpBoqItemDO boqItem) {
        String rawCat = trimOrEmpty(boqItem.getCategory());
        String rawName = trimOrEmpty(boqItem.getItemName());
        String rawSpec = trimOrEmpty(boqItem.getSpec());
        String rawMat = trimOrEmpty(boqItem.getMaterial());
        String rawGroup = trimOrEmpty(boqItem.getGroupName());

        PricingCategoryEnum category = resolveCategory(rawCat, rawName);
        String specMode = category.getDefaultSpecMode().getSpecMode();
        String name = normalizeName(rawName, rawSpec, category);
        MaterialSplit materialSplit = splitMaterial(rawMat, rawSpec);
        String connMethod = extractConnMethod(rawSpec, rawGroup);
        String dn = PricingSpecModeEnum.STANDARD.getSpecMode().equals(specMode)
                ? extractDn(rawSpec)
                : "";
        String description = buildDescription(rawName, rawSpec);
        return new ParsedFields(
                category.getCategory(),
                specMode,
                name,
                materialSplit.material(),
                materialSplit.grade(),
                connMethod,
                dn,
                description
        );
    }

    private static PricingCategoryEnum resolveCategory(String rawCat, String rawName) {
        return switch (rawCat) {
            case "ELECTRIC_INSTRUMENT" -> PricingCategoryEnum.ELECTRIC_INSTRUMENT;
            case "EQUIPMENT" -> PricingCategoryEnum.EQUIPMENT;
            case "OTHER" -> resolveOtherCategory(rawName);
            case "LOW_PRESSURE", "NON_METAL" -> resolveLowPressureCategory(rawName);
            case "MID_PRESSURE" -> resolveMidPressureCategory(rawName);
            default -> PricingCategoryEnum.OTHER;
        };
    }

    private static PricingCategoryEnum resolveOtherCategory(String rawName) {
        if (rawName.contains("UPVC")) {
            if (rawName.contains("三通") || rawName.contains("弯头") || rawName.contains("管件")) {
                return PricingCategoryEnum.LOW_PRESSURE_FITTING;
            }
            if (rawName.contains("管")) {
                return PricingCategoryEnum.LOW_PRESSURE_PIPE;
            }
        }
        return PricingCategoryEnum.OTHER;
    }

    private static PricingCategoryEnum resolveLowPressureCategory(String rawName) {
        if (rawName.contains("拍片") || rawName.contains("支架")) {
            return PricingCategoryEnum.OTHER;
        }
        if (rawName.contains("法兰")) {
            return PricingCategoryEnum.LOW_PRESSURE_FLANGE;
        }
        if (rawName.contains("阀")) {
            return PricingCategoryEnum.LOW_PRESSURE_VALVE;
        }
        if (rawName.contains("管件") || rawName.contains("弯头") || rawName.contains("三通")) {
            return PricingCategoryEnum.LOW_PRESSURE_FITTING;
        }
        if (rawName.contains("管")) {
            return PricingCategoryEnum.LOW_PRESSURE_PIPE;
        }
        return PricingCategoryEnum.OTHER;
    }

    private static PricingCategoryEnum resolveMidPressureCategory(String rawName) {
        if (rawName.contains("法兰")) {
            return PricingCategoryEnum.MID_PRESSURE_FLANGE;
        }
        if (rawName.contains("阀")) {
            return PricingCategoryEnum.MID_PRESSURE_VALVE;
        }
        if (rawName.contains("管件") || rawName.contains("弯头") || rawName.contains("三通")) {
            return PricingCategoryEnum.MID_PRESSURE_FITTING;
        }
        if (rawName.contains("管")) {
            return PricingCategoryEnum.MID_PRESSURE_PIPE;
        }
        return PricingCategoryEnum.OTHER;
    }

    private static String normalizeName(String rawName, String rawSpec, PricingCategoryEnum category) {
        if (category.getDefaultSpecMode() != PricingSpecModeEnum.STANDARD) {
            return rawName;
        }
        if ("无缝管".equals(rawName)) {
            return "无缝钢管";
        }
        if ("法兰".equals(rawName)) {
            if (rawSpec.contains("WN")) {
                return "对焊法兰(WN)";
            }
            if (rawSpec.contains("PL") || rawSpec.contains("SO")) {
                return "平焊法兰(PL/SO)";
            }
            return "法兰";
        }
        if ("管件".equals(rawName) && rawSpec.contains("弯头") && rawSpec.contains("三通")) {
            return "弯头三通";
        }
        return rawName;
    }

    private record MaterialSplit(String material, String grade) {
    }

    private static MaterialSplit splitMaterial(String rawMat, String rawSpec) {
        String upper = rawMat.toUpperCase(Locale.ROOT);
        if ("20#".equals(upper)) {
            return new MaterialSplit("碳钢", "20#");
        }
        if ("Q235B".equals(upper) || "Q235".equals(upper)) {
            return new MaterialSplit("碳钢", "Q235B");
        }
        if ("304".equals(upper) || "304L".equals(upper) || "316L".equals(upper) || "316".equals(upper)) {
            return new MaterialSplit("不锈钢", upper);
        }
        if ("2205".equals(upper)) {
            return new MaterialSplit("双相不锈钢", "2205");
        }
        if ("PP".equals(upper) || "PPR".equals(upper) || "UPVC".equals(upper)) {
            return new MaterialSplit(upper, upper);
        }
        if (rawMat.isEmpty()) {
            if (rawSpec.contains("碳钢")) {
                return new MaterialSplit("碳钢", "");
            }
            if (rawSpec.contains("不锈钢")) {
                return new MaterialSplit("不锈钢", "");
            }
        }
        return new MaterialSplit(rawMat, "");
    }

    private static String extractConnMethod(String rawSpec, String rawGroup) {
        String combined = rawSpec + " " + rawGroup;
        if (combined.contains("氩电联焊")) {
            return "氩电联焊";
        }
        if (combined.contains("电弧焊")) {
            return "电弧焊";
        }
        if (combined.contains("热风焊")) {
            return "热风焊";
        }
        if (combined.contains("热熔")) {
            return "热熔连接";
        }
        if (rawSpec.contains("法兰连接")) {
            return "法兰连接";
        }
        if (combined.contains("螺纹")) {
            return "螺纹连接";
        }
        if (rawSpec.contains("丝接")) {
            return "丝接";
        }
        if (combined.contains("粘接")) {
            return "粘接";
        }
        return "";
    }

    private static String extractDn(String rawSpec) {
        if (rawSpec.isEmpty()) {
            return "";
        }
        Matcher doubleMatcher = DOUBLE_DN_PATTERN.matcher(rawSpec);
        if (doubleMatcher.find()) {
            int first = Integer.parseInt(doubleMatcher.group(1));
            int second = Integer.parseInt(doubleMatcher.group(2));
            return Math.max(first, second) + "mm";
        }
        Matcher diameterMatcher = DIAMETER_DN_PATTERN.matcher(rawSpec);
        if (diameterMatcher.find()) {
            return diameterMatcher.group(1) + "mm";
        }
        Matcher explicitMatcher = EXPLICIT_DN_PATTERN.matcher(rawSpec);
        if (explicitMatcher.find()) {
            return explicitMatcher.group(1) + "mm";
        }
        return "";
    }

    private static String buildDescription(String rawName, String rawSpec) {
        if (rawSpec.isEmpty()) {
            return rawName;
        }
        return rawName + "-" + rawSpec;
    }

    private static String trimOrEmpty(String value) {
        return StrUtil.trimToEmpty(value);
    }

}
