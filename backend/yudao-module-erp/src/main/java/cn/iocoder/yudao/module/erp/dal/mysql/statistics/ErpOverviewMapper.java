package cn.iocoder.yudao.module.erp.dal.mysql.statistics;

import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * ERP 概览聚合统计 Mapper
 */
@Mapper
public interface ErpOverviewMapper {

    List<KeyCountDTO> selectProjectCountByStatus();

    Long selectActiveWorkerCount();

    Integer selectTodayAttendance(@Param("today") LocalDate today,
                                  @Param("projectId") Long projectId);

    List<DateCountDTO> selectAttendanceTrend(@Param("startDate") LocalDate startDate,
                                             @Param("endDate") LocalDate endDate,
                                             @Param("projectId") Long projectId);

    PurchaseSummaryDTO selectMonthPurchaseInSummary(@Param("monthStart") LocalDateTime monthStart,
                                                    @Param("nextMonthStart") LocalDateTime nextMonthStart,
                                                    @Param("projectId") Long projectId);

    BigDecimal selectMonthShiftDays(@Param("monthStart") LocalDate monthStart,
                                    @Param("nextMonthStart") LocalDate nextMonthStart,
                                    @Param("projectId") Long projectId);

    BigDecimal selectMonthDailyMeasureAmount(@Param("monthStart") LocalDate monthStart,
                                             @Param("nextMonthStart") LocalDate nextMonthStart,
                                             @Param("projectId") Long projectId);

    List<KeyCountDTO> selectTodoCounts(@Param("projectId") Long projectId);

    Long selectAiGatewayPendingCount(@Param("gatewayUserId") String gatewayUserId,
                                     @Param("projectId") Long projectId);

    List<ProjectRowDTO> selectActiveProjects(@Param("today") LocalDate today,
                                             @Param("monthStart") LocalDate monthStart,
                                             @Param("nextMonthStart") LocalDate nextMonthStart);

    List<KeyCountDTO> selectStockItemCounts(@Param("projectId") Long projectId);

    @Data
    class KeyCountDTO {
        private String bizKey;
        private Long count;
    }

    @Data
    class DateCountDTO {
        private LocalDate bizDate;
        private Integer headcount;
    }

    @Data
    class PurchaseSummaryDTO {
        private Long count;
        private BigDecimal totalAmount;
    }

    @Data
    class ProjectRowDTO {
        private Long id;
        private String name;
        private Integer status;
        private LocalDate startDate;
        private Integer todayAttendance;
        private BigDecimal monthDailyMeasureAmount;
        private Long pendingCount;
    }

}
