package cn.iocoder.yudao.module.erp.enums.stock;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * ERP 库存明细 - 业务类型枚举
 *
 * @author 芋道源码
 */
@RequiredArgsConstructor
@Getter
public enum ErpStockRecordBizTypeEnum implements ArrayValuable<Integer> {

    OTHER_IN(10, "其它入库"),
    OTHER_IN_CANCEL(11, "其它入库（作废）"),

    OTHER_OUT(20, "其它出库"),
    OTHER_OUT_CANCEL(21, "其它出库（作废）"),

    MOVE_IN(30, "调拨入库"),
    MOVE_IN_CANCEL(31, "调拨入库（作废）"),
    MOVE_OUT(32, "调拨出库"),
    MOVE_OUT_CANCEL(33, "调拨出库（作废）"),

    CHECK_MORE_IN(40, "盘盈入库"),
    CHECK_MORE_IN_CANCEL(41, "盘盈入库（作废）"),
    CHECK_LESS_OUT(42, "盘亏出库"),
    CHECK_LESS_OUT_CANCEL(43, "盘亏出库（作废）"),

    SALE_OUT(50, "销售出库"),
    SALE_OUT_CANCEL(51, "销售出库（作废）"),

    SALE_RETURN(60, "销售退货入库"),
    SALE_RETURN_CANCEL(61, "销售退货入库（作废）"),

    PURCHASE_IN(70, "采购入库"),
    PURCHASE_IN_CANCEL(71, "采购入库（作废）"),

    PURCHASE_RETURN(80, "采购退货出库"),
    PURCHASE_RETURN_CANCEL(81, "采购退货出库（作废）"),

    OWNER_SUPPLIED_IN(90, "甲供入库"),
    OWNER_SUPPLIED_IN_CANCEL(91, "甲供入库（作废）"),

    MEASUREMENT_CONSUME(100, "工程量消耗"),
    MEASUREMENT_CONSUME_CANCEL(101, "工程量消耗（作废）"),
    PROGRESS_CONSUME(102, "进度工程量消耗"),
    PROGRESS_CONSUME_CANCEL(103, "进度工程量消耗（作废）"),
    CONSUME_CORRECTION(104, "工程量消耗更正"),
    CONSUME_CORRECTION_CANCEL(105, "工程量消耗更正（作废）"),

    OWNER_RETURN(110, "甲供退回"),
    OWNER_RETURN_CANCEL(111, "甲供退回（作废）"),

    OPENING(120, "期初入库"),
    OPENING_CANCEL(121, "期初入库（作废）"),

    AUX_CONSUME(130, "乙供辅材核销"),
    AUX_CONSUME_CANCEL(131, "乙供辅材核销（作废）"),

    DAILY_MEASURE_CONSUME(140, "每日计量消耗"),
    DAILY_MEASURE_CONSUME_CANCEL(141, "每日计量消耗（作废）"),
    ;

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ErpStockRecordBizTypeEnum::getType).toArray(Integer[]::new);

    /**
     * 类型
     */
    private final Integer type;
    /**
     * 名字
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
