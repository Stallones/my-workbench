package cn.iocoder.yudao.module.erp.construction.dal.mysql.labor;

import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class ErpAttendanceMealMatrixMapperTest {

    static {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, ErpWorkLogDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpMealRecordDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpWorkerDO.class);
    }

    private static final Long PROJECT_ID = 1L;
    private static final LocalDate START_DATE = LocalDate.of(2026, 11, 1);
    private static final LocalDate END_DATE = LocalDate.of(2026, 11, 30);

    @Test
    void buildAttendanceMatrixQuery_filtersDailyWorkLogsAndExcludesVoided() {
        LambdaQueryWrapper<ErpWorkLogDO> wrapper =
                ErpWorkLogMapper.buildAttendanceMatrixQuery(PROJECT_ID, START_DATE, END_DATE);

        assertThat(wrapper.getSqlSegment())
                .contains("project_id")
                .containsIgnoringCase("team_id IS NULL")
                .contains("status <>")
                .containsIgnoringCase("work_date >=")
                .containsIgnoringCase("work_date <=");
        assertThat(wrapper.getParamNameValuePairs())
                .containsValue(PROJECT_ID)
                .containsValue(START_DATE)
                .containsValue(END_DATE);
    }

    @Test
    void buildAttendanceMatrixQuery_withoutEndDateHasNoUpperBound() {
        LambdaQueryWrapper<ErpWorkLogDO> wrapper =
                ErpWorkLogMapper.buildAttendanceMatrixQuery(PROJECT_ID, START_DATE, null);

        assertThat(wrapper.getSqlSegment())
                .containsIgnoringCase("work_date >=")
                .doesNotContain("<=");
        assertThat(wrapper.getParamNameValuePairs())
                .containsValue(PROJECT_ID)
                .containsValue(START_DATE);
    }

    @Test
    void buildAttendanceMatrixQueryForWorker_filtersEntryAndLeaveOverlap() {
        LambdaQueryWrapper<ErpWorkerDO> wrapper =
                ErpWorkerMapper.buildAttendanceMatrixQuery(START_DATE, END_DATE);

        assertThat(wrapper.getSqlSegment())
                .contains("entry_date IS NOT NULL")
                .contains("entry_date <=")
                .contains("leave_date IS NULL")
                .contains("leave_date >=");
        assertThat(wrapper.getParamNameValuePairs())
                .containsValue(START_DATE)
                .containsValue(END_DATE);
    }

    @Test
    void buildLatestDateQueryForMeal_filtersProjectAndRangeWithoutStatus() {
        LambdaQueryWrapper<ErpMealRecordDO> wrapper =
                ErpMealRecordMapper.buildLatestDateQuery(PROJECT_ID, START_DATE, END_DATE);

        assertThat(wrapper.getSqlSegment())
                .contains("project_id")
                .containsIgnoringCase("meal_date >=")
                .containsIgnoringCase("meal_date <=")
                .doesNotContain("status");
        assertThat(wrapper.getParamNameValuePairs())
                .containsValue(PROJECT_ID)
                .containsValue(START_DATE)
                .containsValue(END_DATE);
    }

    @Test
    void buildLatestDateQueryForMeal_withoutEndDateHasNoUpperBound() {
        LambdaQueryWrapper<ErpMealRecordDO> wrapper =
                ErpMealRecordMapper.buildLatestDateQuery(PROJECT_ID, START_DATE, null);

        assertThat(wrapper.getSqlSegment())
                .contains("project_id")
                .containsIgnoringCase("meal_date >=")
                .doesNotContain("<=");
        assertThat(wrapper.getParamNameValuePairs())
                .containsValue(PROJECT_ID)
                .containsValue(START_DATE);
    }

}
