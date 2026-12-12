package cn.iocoder.yudao.module.erp.construction.service.engineering;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogDefaultsRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogMaterialSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpConstructionLogDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpConstructionLogMaterialDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpConstructionLogMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpConstructionLogMaterialMapper;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockInItemMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpConstructionLogServiceImpl} 单元测试
 */
@ExtendWith(MockitoExtension.class)
class ErpConstructionLogServiceImplTest {

    private static final Long PROJECT_ID = 2L;

    @Mock
    private ErpConstructionLogMapper constructionLogMapper;
    @Mock
    private ErpConstructionLogMaterialMapper constructionLogMaterialMapper;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpStockInItemMapper stockInItemMapper;

    @InjectMocks
    private ErpConstructionLogServiceImpl service;

    @Test
    void getDefaults_noHistory_returnsFallbackAndPullsOwnerSuppliedMaterials() {
        LocalDate logDate = LocalDate.of(2026, 12, 9);
        ErpProjectDO project = ErpProjectDO.builder().id(PROJECT_ID).name("亨峰隆 车间钢架平台").build();
        when(projectService.validateProjectExists(PROJECT_ID)).thenReturn(project);
        when(constructionLogMapper.selectLatestByProjectId(PROJECT_ID)).thenReturn(null);

        ErpStockInItemMapper.OwnerSuppliedArrivalItem prevItem = new ErpStockInItemMapper.OwnerSuppliedArrivalItem();
        prevItem.setStockInId(10L);
        prevItem.setStockInItemId(101L);
        prevItem.setArrivalDate(LocalDate.of(2026, 8, 18));
        prevItem.setItemName("循环水泵");
        prevItem.setPositionNo("P1003A/B");
        prevItem.setUnit("台");
        prevItem.setCount(new BigDecimal("2.000000"));
        prevItem.setQualityCertStatus("有");
        prevItem.setStrikethrough(true);
        prevItem.setChangeNote("型号已变更");

        ErpStockInItemMapper.OwnerSuppliedArrivalItem todayItem = new ErpStockInItemMapper.OwnerSuppliedArrivalItem();
        todayItem.setStockInId(11L);
        todayItem.setStockInItemId(102L);
        todayItem.setInTime(LocalDateTime.of(2026, 12, 9, 9, 30));
        todayItem.setItemName("不锈钢无缝钢管");
        todayItem.setSpec("DN50");
        todayItem.setUnit("批");
        todayItem.setCount(new BigDecimal("1.000000"));
        todayItem.setQualityCertStatus("有");

        when(stockInItemMapper.selectOwnerSuppliedArrivalItemsUpToDate(PROJECT_ID, logDate))
                .thenReturn(List.of(prevItem, todayItem));

        ConstructionLogDefaultsRespVO defaults = service.getDefaults(PROJECT_ID, logDate);

        assertThat(defaults.getLogNo()).isEqualTo(ErpConstructionLogServiceImpl.DEFAULT_LOG_NO);
        assertThat(defaults.getEngineeringName()).isEqualTo("亨峰隆 车间钢架平台");
        assertThat(defaults.getConstructionUnit()).isEqualTo(ErpConstructionLogServiceImpl.DEFAULT_CONSTRUCTION_UNIT);
        assertThat(defaults.getDailyArrivalText()).contains("1. 不锈钢无缝钢管（DN50） 1 批");
        assertThat(defaults.getMaterials()).hasSize(2);
        assertThat(defaults.getMaterials().get(0).getArrivalDateText()).isEqualTo("2026.8.18 型号已变更");
        assertThat(defaults.getMaterials().get(0).getStrikethrough()).isTrue();
        assertThat(defaults.getMaterials().get(0).getIsDailyArrival()).isFalse();
        assertThat(defaults.getMaterials().get(1).getIsDailyArrival()).isTrue();
    }

    @Test
    void getDefaults_withHistory_inheritsLatestLogNoEngineeringAndUnit() {
        LocalDate logDate = LocalDate.of(2026, 12, 9);
        when(projectService.validateProjectExists(PROJECT_ID))
                .thenReturn(ErpProjectDO.builder().id(PROJECT_ID).name("项目A").build());
        ErpConstructionLogDO latest = ErpConstructionLogDO.builder()
                .id(88L)
                .logNo("HFL-WX-2026-V2")
                .engineeringName("二期车间改造")
                .constructionUnit("万兴安装分公司")
                .build();
        when(constructionLogMapper.selectLatestByProjectId(PROJECT_ID)).thenReturn(latest);
        when(stockInItemMapper.selectOwnerSuppliedArrivalItemsUpToDate(PROJECT_ID, logDate))
                .thenReturn(Collections.emptyList());

        ConstructionLogDefaultsRespVO defaults = service.getDefaults(PROJECT_ID, logDate);

        assertThat(defaults.getLogNo()).isEqualTo("HFL-WX-2026-V2");
        assertThat(defaults.getEngineeringName()).isEqualTo("二期车间改造");
        assertThat(defaults.getConstructionUnit()).isEqualTo("万兴安装分公司");
        assertThat(defaults.getDailyArrivalText()).isEqualTo("/");
        assertThat(defaults.getMaterials()).isEmpty();
    }

    @Test
    void createConstructionLog_aiWithoutMaterials_autoSnapshotsOwnerSuppliedItems() {
        LocalDate logDate = LocalDate.of(2026, 12, 9);
        when(projectService.validateProjectExists(PROJECT_ID))
                .thenReturn(ErpProjectDO.builder().id(PROJECT_ID).name("亨峰隆 车间钢架平台").build());
        when(constructionLogMapper.selectLatestByProjectId(PROJECT_ID)).thenReturn(null);

        ErpStockInItemMapper.OwnerSuppliedArrivalItem item = new ErpStockInItemMapper.OwnerSuppliedArrivalItem();
        item.setStockInId(12L);
        item.setStockInItemId(105L);
        item.setArrivalDate(logDate);
        item.setItemName("阀门");
        item.setUnit("台");
        item.setCount(new BigDecimal("3"));
        item.setQualityCertStatus("有");
        when(stockInItemMapper.selectOwnerSuppliedArrivalItemsUpToDate(PROJECT_ID, logDate))
                .thenReturn(List.of(item));

        doAnswer(inv -> {
            ErpConstructionLogDO arg = inv.getArgument(0);
            arg.setId(501L);
            return 1;
        }).when(constructionLogMapper).insert(any(ErpConstructionLogDO.class));

        ConstructionLogSaveReqVO reqVO = new ConstructionLogSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setLogDate(logDate);
        reqVO.setWeatherTypes(List.of("SUNNY", "阴"));
        reqVO.setWorkerCount(12);
        reqVO.setManagerCount(3);
        reqVO.setSourceType("AI");

        Long id = service.createConstructionLog(reqVO);

        assertThat(id).isEqualTo(501L);
        ArgumentCaptor<ErpConstructionLogDO> logCaptor = ArgumentCaptor.forClass(ErpConstructionLogDO.class);
        verify(constructionLogMapper).insert(logCaptor.capture());
        assertThat(logCaptor.getValue().getLogNo()).isEqualTo("HFL-WX-2026-001");
        assertThat(logCaptor.getValue().getWeatherTypes()).isEqualTo("SUNNY,CLOUDY");
        assertThat(logCaptor.getValue().getSourceType()).isEqualTo("AI");
        assertThat(logCaptor.getValue().getDailyArrivalText()).contains("1. 阀门 3 台");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ErpConstructionLogMaterialDO>> matCaptor = ArgumentCaptor.forClass(List.class);
        verify(constructionLogMaterialMapper).insertBatch(matCaptor.capture());
        assertThat(matCaptor.getValue()).hasSize(1);
        assertThat(matCaptor.getValue().get(0).getLogId()).isEqualTo(501L);
        assertThat(matCaptor.getValue().get(0).getMaterialName()).isEqualTo("阀门");
    }

    @Test
    void createConstructionLog_invalidWeather_throwsValidationException() {
        when(projectService.validateProjectExists(PROJECT_ID))
                .thenReturn(ErpProjectDO.builder().id(PROJECT_ID).name("项目").build());

        ConstructionLogSaveReqVO reqVO = new ConstructionLogSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setLogDate(LocalDate.of(2026, 12, 9));
        reqVO.setWeatherTypes(List.of("TYPHOON"));

        assertThatThrownBy(() -> service.createConstructionLog(reqVO))
                .isInstanceOf(ServiceException.class);
        verify(constructionLogMapper, never()).insert(any(ErpConstructionLogDO.class));
    }

    @Test
    void updateConstructionLog_withNullMaterials_preservesExistingSnapshot() {
        LocalDate logDate = LocalDate.of(2026, 12, 9);
        ErpConstructionLogDO existing = ErpConstructionLogDO.builder()
                .id(601L)
                .projectId(PROJECT_ID)
                .logNo("HFL-WX-2026-001")
                .logDate(logDate)
                .engineeringName("原工程")
                .constructionUnit("湖北万兴建安有限公司")
                .dailyArrivalText("1. 阀门 3 台")
                .sourceType("MANUAL")
                .build();
        when(constructionLogMapper.selectById(601L)).thenReturn(existing);
        when(projectService.validateProjectExists(PROJECT_ID))
                .thenReturn(ErpProjectDO.builder().id(PROJECT_ID).name("原工程").build());

        ConstructionLogSaveReqVO reqVO = new ConstructionLogSaveReqVO();
        reqVO.setId(601L);
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setLogDate(logDate);
        reqVO.setTodayWorkSummary("更新今日工作内容");

        service.updateConstructionLog(reqVO);

        verify(constructionLogMapper).updateById(any(ErpConstructionLogDO.class));
        verify(constructionLogMaterialMapper, never()).deleteByLogId(any());
        verify(constructionLogMaterialMapper, never()).insertBatch(anyList());
    }

    @Test
    void getConstructionLog_returnsDetailWithOrderedMaterials() {
        ErpConstructionLogDO existing = ErpConstructionLogDO.builder()
                .id(701L)
                .projectId(PROJECT_ID)
                .logNo("HFL-WX-2026-001")
                .logDate(LocalDate.of(2026, 12, 7))
                .engineeringName("亨峰隆 车间钢架平台")
                .constructionUnit("湖北万兴建安有限公司")
                .weatherTypes("SUNNY,CLOUDY")
                .build();
        when(constructionLogMapper.selectById(701L)).thenReturn(existing);
        when(projectService.getProjectList(Collections.singleton(PROJECT_ID)))
                .thenReturn(List.of(ErpProjectDO.builder().id(PROJECT_ID).name("亨峰隆项目").build()));
        ErpConstructionLogMaterialDO mat = ErpConstructionLogMaterialDO.builder()
                .id(1L).logId(701L).sortOrder(1).materialName("冷却塔").positionNo("T1001").build();
        when(constructionLogMaterialMapper.selectListByLogId(701L)).thenReturn(List.of(mat));

        ConstructionLogRespVO detail = service.getConstructionLog(701L);

        assertThat(detail.getProjectName()).isEqualTo("亨峰隆项目");
        assertThat(detail.getWeatherTypes()).containsExactly("SUNNY", "CLOUDY");
        assertThat(detail.getMaterials()).hasSize(1);
        assertThat(detail.getMaterials().get(0).getPositionNo()).isEqualTo("T1001");
    }

    @Test
    void updateConstructionLog_withExplicitMaterials_replacesSnapshot() {
        LocalDate logDate = LocalDate.of(2026, 12, 9);
        ErpConstructionLogDO existing = ErpConstructionLogDO.builder()
                .id(801L)
                .projectId(PROJECT_ID)
                .logNo("HFL-WX-2026-001")
                .logDate(logDate)
                .sourceType("MANUAL")
                .build();
        when(constructionLogMapper.selectById(801L)).thenReturn(existing);
        when(projectService.validateProjectExists(PROJECT_ID))
                .thenReturn(ErpProjectDO.builder().id(PROJECT_ID).name("工程").build());

        ConstructionLogMaterialSaveReqVO matReq = new ConstructionLogMaterialSaveReqVO();
        matReq.setMaterialName("空气缓冲罐");
        matReq.setUnit("台");
        matReq.setQuantity(BigDecimal.ONE);
        matReq.setQualityCertStatus("有");
        matReq.setArrivalDateText("2026.12.9");

        ConstructionLogSaveReqVO reqVO = new ConstructionLogSaveReqVO();
        reqVO.setId(801L);
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setLogDate(logDate);
        reqVO.setMaterials(List.of(matReq));

        service.updateConstructionLog(reqVO);

        verify(constructionLogMaterialMapper).deleteByLogId(801L);
        verify(constructionLogMaterialMapper).insertBatch(anyList());
    }

}
