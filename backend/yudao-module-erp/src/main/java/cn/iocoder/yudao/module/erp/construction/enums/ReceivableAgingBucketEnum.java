package cn.iocoder.yudao.module.erp.construction.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * erp 应收账龄桶
 *
 * 按 {@code asOfDate - due_date} 的逾期天数分桶；未到期单独一桶，质保金台账余额不进桶。
 */
@RequiredArgsConstructor
@Getter
public enum ReceivableAgingBucketEnum {

    NOT_DUE("NOT_DUE", "未到期", null, null),
    DAYS_0_30("0_30", "0-30天", 0, 30),
    DAYS_31_60("31_60", "31-60天", 31, 60),
    DAYS_61_90("61_90", "61-90天", 61, 90),
    DAYS_91_180("91_180", "91-180天", 91, 180),
    DAYS_180_PLUS("180_PLUS", "180天以上", 181, null);

    /**
     * 桶编码
     */
    private final String bucket;
    /**
     * 桶名称
     */
    private final String name;
    /**
     * 逾期天数下限（含）
     */
    private final Integer minDays;
    /**
     * 逾期天数上限（含）
     */
    private final Integer maxDays;

    /**
     * 按逾期天数解析账龄桶，逾期天数必须大于等于 0
     *
     * @param overdueDays 逾期天数
     * @return 账龄桶
     */
    public static ReceivableAgingBucketEnum fromOverdueDays(int overdueDays) {
        for (ReceivableAgingBucketEnum bucket : values()) {
            if (bucket == NOT_DUE) {
                continue;
            }
            if (overdueDays >= bucket.minDays
                    && (bucket.maxDays == null || overdueDays <= bucket.maxDays)) {
                return bucket;
            }
        }
        return DAYS_180_PLUS;
    }

}
