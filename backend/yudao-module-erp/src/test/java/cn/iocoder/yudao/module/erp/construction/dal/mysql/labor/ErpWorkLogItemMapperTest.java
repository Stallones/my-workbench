package cn.iocoder.yudao.module.erp.construction.dal.mysql.labor;

import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogItemPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogItemDO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link ErpWorkLogItemMapper} 查询条件构造的单元测试
 */
class ErpWorkLogItemMapperTest {

    static {
        // 纯单元测试没有 MyBatis-Plus 启动流程，需要手动初始化实体的 TableInfo 供 LambdaQueryWrapper 使用
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpWorkLogItemDO.class);
    }

    private static final Long WORKER_ID = 11L;
    private static final Integer CONFIRMED_STATUS = 10;

    @Test
    void buildPageByWorkerIdQuery_withoutLogStatus_filtersDeletedParentLogOnly() {
        WorkLogItemPageReqVO reqVO = new WorkLogItemPageReqVO();
        reqVO.setWorkerId(WORKER_ID);

        LambdaQueryWrapper<ErpWorkLogItemDO> wrapper =
                ErpWorkLogItemMapper.buildPageByWorkerIdQuery(reqVO);

        // 不传状态时也要排除父记工单已逻辑删除的明细，但不能叠加状态条件
        assertThat(wrapper.getSqlSegment())
                .contains("worker_id")
                .containsIgnoringCase("exists")
                .contains("erp_work_log")
                .contains("wl.deleted = 0")
                .doesNotContain("wl.status");
        assertThat(wrapper.getParamNameValuePairs())
                .containsValue(WORKER_ID)
                .doesNotContainValue(CONFIRMED_STATUS);
    }

    @Test
    void buildPageByWorkerIdQuery_withLogStatus_filtersByParentLogStatus() {
        WorkLogItemPageReqVO reqVO = new WorkLogItemPageReqVO();
        reqVO.setWorkerId(WORKER_ID);
        reqVO.setLogStatus(CONFIRMED_STATUS);

        LambdaQueryWrapper<ErpWorkLogItemDO> wrapper =
                ErpWorkLogItemMapper.buildPageByWorkerIdQuery(reqVO);

        // 只返回父记工单为指定状态且未逻辑删除的明细
        assertThat(wrapper.getSqlSegment())
                .contains("worker_id")
                .containsIgnoringCase("exists")
                .contains("erp_work_log")
                .contains("wl.id = erp_work_log_item.log_id")
                .contains("wl.deleted = 0")
                .contains("wl.status");
        assertThat(wrapper.getParamNameValuePairs())
                .containsValue(WORKER_ID)
                .containsValue(CONFIRMED_STATUS);
    }

    @Test
    void buildPageByWorkerIdQuery_ordersByWorkDateAndIdDesc() {
        WorkLogItemPageReqVO reqVO = new WorkLogItemPageReqVO();
        reqVO.setWorkerId(WORKER_ID);

        LambdaQueryWrapper<ErpWorkLogItemDO> wrapper =
                ErpWorkLogItemMapper.buildPageByWorkerIdQuery(reqVO);

        assertThat(wrapper.getExpression().getOrderBy().getSqlSegment())
                .containsIgnoringCase("work_date DESC")
                .containsIgnoringCase("id DESC");
    }

}
