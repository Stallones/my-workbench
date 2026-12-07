package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 合同清单分类枚举
 *
 * 对应 Excel 样板六个 sheet：低压/中压/非金属/电气仪表/其他/设备
 */
@RequiredArgsConstructor
@Getter
public enum BoqCategoryEnum implements ArrayValuable<String> {

    LOW_PRESSURE("LOW_PRESSURE", "低压"),
    MID_PRESSURE("MID_PRESSURE", "中压"),
    NON_METAL("NON_METAL", "非金属"),
    ELECTRIC_INSTRUMENT("ELECTRIC_INSTRUMENT", "电气仪表"),
    OTHER("OTHER", "其他"),
    EQUIPMENT("EQUIPMENT", "设备");

    public static final String[] ARRAYS = Arrays.stream(values()).map(BoqCategoryEnum::getCategory).toArray(String[]::new);

    /**
     * 分类编码
     */
    private final String category;
    /**
     * 分类名称
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String category) {
        return category != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(category));
    }

}
