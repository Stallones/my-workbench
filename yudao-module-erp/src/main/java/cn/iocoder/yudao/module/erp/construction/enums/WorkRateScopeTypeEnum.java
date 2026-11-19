package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 工价范围类型枚举
 *
 * 优先级：WORKER > TEAM > WORK_TYPE > PROJECT
 */
@RequiredArgsConstructor
@Getter
public enum WorkRateScopeTypeEnum implements ArrayValuable<String> {

    WORKER("WORKER", "工人", 1),
    TEAM("TEAM", "班组", 2),
    WORK_TYPE("WORK_TYPE", "工种", 3),
    PROJECT("PROJECT", "项目", 4);

    public static final String[] ARRAYS = Arrays.stream(values()).map(WorkRateScopeTypeEnum::getType).toArray(String[]::new);

    /**
     * 范围类型
     */
    private final String type;
    /**
     * 类型名
     */
    private final String name;
    /**
     * 解析优先级，数字越小优先级越高
     */
    private final int priority;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String type) {
        return type != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(type));
    }

    /**
     * 获得范围类型对应的解析优先级，非法类型排到最后
     *
     * @param type 范围类型
     * @return 优先级
     */
    public static int getPriority(String type) {
        return Arrays.stream(values()).filter(item -> item.getType().equals(type))
                .findFirst().map(WorkRateScopeTypeEnum::getPriority).orElse(Integer.MAX_VALUE);
    }

}
