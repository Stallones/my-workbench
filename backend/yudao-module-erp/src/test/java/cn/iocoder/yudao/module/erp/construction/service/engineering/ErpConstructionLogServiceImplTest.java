package cn.iocoder.yudao.module.erp.construction.service.engineering;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogDefaultsRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogInboundCandidateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogMaterialSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpConstructionLogDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpConstructionLogMaterialDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpConstructionLogMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpConstructionLogMaterialMapper;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockInDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockInMapper;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockSceneEnum;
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
import java.util.Map;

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
    private ErpStockInMapper stockInMapper;
    @Mock
    private ErpStockInItemMapper stockInItemMapper;
    @Mock
    private ErpPurchaseInMapper purchaseInMapper;
    @Mock
    private ErpPurchaseInItemMapper purchaseInItemMapper;

    @InjectMocks
    private ErpConstructionLogServiceImpl service;

    @Test
    void getDefaults_noHistory_returnsFallbackAndEmptyMaterials() {
        LocalDate logDate = LocalDate.of(2026, 12, 9);
        ErpProjectDO project = ErpProjectDO.builder().id(PROJECT_ID).name("亨峰隆 车间钢架平台").build();
        when(projectService.validateProjectExists(PROJECT_ID)).thenReturn(project);
        when(constructionLogMapper.selectLatestByProjectId(PROJECT_ID)).thenReturn(null);

        ConstructionLogDefaultsRespVO defaults = service.getDefaults(PROJECT_ID, logDate);

        assertThat(defaults.getLatestLogDate()).isNull();
        assertThat(defaults.getLogNo()).isEqualTo(ErpConstructionLogServiceImpl.DEFAULT_LOG_NO);
        assertThat(defaults.getEngineeringName()).isEqualTo("亨峰隆 车间钢架平台");
        assertThat(defaults.getConstructionUnit()).isEqualTo(ErpConstructionLogServiceImpl.DEFAULT_CONSTRUCTION_UNIT);
        assertThat(defaults.getWeatherTypes()).isEmpty();
        assertThat(defaults.getOverallProgress()).isEmpty();
        assertThat(defaults.getTodayWorkSummary()).isEmpty();
        assertThat(defaults.getTomorrowWorkPlan()).isEmpty();
        assertThat(defaults.getCoordinationIssues()).isEmpty();
        assertThat(defaults.getDailyArrivalText()).isEqualTo("/");
        assertThat(defaults.getMaterialOptionalColumns()).isEmpty();
        assertThat(defaults.getMaterials()).isEmpty();
        verify(stockInItemMapper, never()).selectOwnerSuppliedArrivalItemsUpToDate(any(), any());
    }

    @Test
    void getDefaults_withHistory_inheritsLatestLogMaterialsWithDailyFlagReset() {
        LocalDate logDate = LocalDate.of(2026, 12, 9);
        when(projectService.validateProjectExists(PROJECT_ID))
                .thenReturn(ErpProjectDO.builder().id(PROJECT_ID).name("项目A").build());
        ErpConstructionLogDO latest = ErpConstructionLogDO.builder()
                .id(88L)
                .logDate(LocalDate.of(2026, 12, 8))
                .logNo("HFL-WX-2026-V2")
                .engineeringName("二期车间改造")
                .constructionUnit("万兴安装分公司")
                .workerCount(18)
                .managerCount(4)
                .machineryDesc("电焊机 2 台")
                .weatherTypes("SUNNY,CLOUDY")
                .tempMin("6")
                .tempMax("14")
                .overallProgress("钢架安装完成 65%")
                .todayWorkSummary("完成 2 轴钢柱吊装")
                .tomorrowWorkPlan("继续安装屋面檩条")
                .coordinationIssues("请确认消防水箱基础标高")
                .remark("正常施工")
                .materialOptionalColumns("ownerCode,positionNo")
                .build();
        when(constructionLogMapper.selectLatestByProjectId(PROJECT_ID)).thenReturn(latest);

        ErpConstructionLogMaterialDO prevMat1 = ErpConstructionLogMaterialDO.builder()
                .id(1L)
                .logId(88L)
                .sortOrder(99)
                .sourceBillType("OWNER_SUPPLIED_IN")
                .sourceStockInId(10L)
                .sourceStockInItemId(101L)
                .materialName("循环水泵")
                .positionNo("P1003A/B")
                .unit("台")
                .quantity(new BigDecimal("2"))
                .qualityCertStatus("有")
                .arrivalDateText("2026.8.18 型号已变更")
                .isDailyArrival(true)
                .strikethrough(true)
                .extraFields("{\"ownerCode\":\"EQ-1003\"}")
                .build();
        ErpConstructionLogMaterialDO prevMat2 = ErpConstructionLogMaterialDO.builder()
                .id(2L)
                .logId(88L)
                .sortOrder(88)
                .materialName("手工补充阀门")
                .unit("只")
                .quantity(new BigDecimal("4"))
                .isDailyArrival(true)
                .build();
        when(constructionLogMaterialMapper.selectListByLogId(88L)).thenReturn(List.of(prevMat1, prevMat2));

        ConstructionLogDefaultsRespVO defaults = service.getDefaults(PROJECT_ID, logDate);

        assertThat(defaults.getLatestLogDate()).isEqualTo(LocalDate.of(2026, 12, 8));
        assertThat(defaults.getLogNo()).isEqualTo("HFL-WX-2026-V2");
        assertThat(defaults.getEngineeringName()).isEqualTo("二期车间改造");
        assertThat(defaults.getConstructionUnit()).isEqualTo("万兴安装分公司");
        assertThat(defaults.getWorkerCount()).isEqualTo(18);
        assertThat(defaults.getManagerCount()).isEqualTo(4);
        assertThat(defaults.getMachineryDesc()).isEqualTo("电焊机 2 台");
        assertThat(defaults.getWeatherTypes()).containsExactly("SUNNY", "CLOUDY");
        assertThat(defaults.getTempMin()).isEqualTo("6");
        assertThat(defaults.getTempMax()).isEqualTo("14");
        assertThat(defaults.getOverallProgress()).isEqualTo("钢架安装完成 65%");
        assertThat(defaults.getTodayWorkSummary()).isEqualTo("完成 2 轴钢柱吊装");
        assertThat(defaults.getTomorrowWorkPlan()).isEqualTo("继续安装屋面檩条");
        assertThat(defaults.getCoordinationIssues()).isEqualTo("请确认消防水箱基础标高");
        assertThat(defaults.getRemark()).isEqualTo("正常施工");
        assertThat(defaults.getDailyArrivalText()).isEqualTo("/");
        assertThat(defaults.getMaterialOptionalColumns()).containsExactly("positionNo", "ownerCode");
        assertThat(defaults.getMaterials()).hasSize(2);
        assertThat(defaults.getMaterials().get(0).getId()).isNull();
        assertThat(defaults.getMaterials().get(0).getSortOrder()).isEqualTo(1);
        assertThat(defaults.getMaterials().get(0).getIsDailyArrival()).isFalse();
        assertThat(defaults.getMaterials().get(0).getStrikethrough()).isTrue();
        assertThat(defaults.getMaterials().get(0).getPositionNo()).isEqualTo("P1003A/B");
        assertThat(defaults.getMaterials().get(0).getSourceBillType()).isEqualTo("OWNER_SUPPLIED_IN");
        assertThat(defaults.getMaterials().get(0).getExtraFields()).containsEntry("ownerCode", "EQ-1003");
        assertThat(defaults.getMaterials().get(1).getSortOrder()).isEqualTo(2);
        assertThat(defaults.getMaterials().get(1).getIsDailyArrival()).isFalse();
        assertThat(defaults.getMaterials().get(1).getSourceBillType()).isEqualTo("MANUAL");
    }

    @Test
    void getInboundMaterialCandidates_mergesOwnerAndPurchaseAndSupportsFilters() {
        LocalDate logDate = LocalDate.of(2026, 12, 9);
        when(projectService.validateProjectExists(PROJECT_ID))
                .thenReturn(ErpProjectDO.builder().id(PROJECT_ID).name("项目A").build());

        ErpStockInItemMapper.OwnerSuppliedArrivalItem ownerOld = new ErpStockInItemMapper.OwnerSuppliedArrivalItem();
        ownerOld.setStockInId(10L);
        ownerOld.setStockInNo("JGRK-001");
        ownerOld.setStockInItemId(101L);
        ownerOld.setArrivalDate(LocalDate.of(2026, 8, 18));
        ownerOld.setItemName("循环水泵");
        ownerOld.setPositionNo("P1003A/B");
        ownerOld.setUnit("台");
        ownerOld.setCount(new BigDecimal("2"));
        ownerOld.setQualityCertStatus("有");
        ownerOld.setStrikethrough(true);
        ownerOld.setChangeNote("型号已变更");

        ErpPurchaseInItemMapper.PurchaseArrivalItem purchaseToday = new ErpPurchaseInItemMapper.PurchaseArrivalItem();
        purchaseToday.setPurchaseInId(20L);
        purchaseToday.setPurchaseInNo("CGRK-009");
        purchaseToday.setPurchaseInItemId(201L);
        purchaseToday.setInTime(LocalDateTime.of(2026, 12, 9, 10, 0));
        purchaseToday.setItemCode("MAT-DN50");
        purchaseToday.setItemName("不锈钢无缝钢管");
        purchaseToday.setSpec("DN50");
        purchaseToday.setUnit("米");
        purchaseToday.setCount(new BigDecimal("120"));

        when(stockInItemMapper.selectOwnerSuppliedArrivalItemsUpToDate(PROJECT_ID, logDate))
                .thenReturn(List.of(ownerOld));
        when(purchaseInItemMapper.selectPurchaseArrivalItemsUpToDate(PROJECT_ID, logDate))
                .thenReturn(List.of(purchaseToday));

        List<ConstructionLogInboundCandidateRespVO> all =
                service.getInboundMaterialCandidates(PROJECT_ID, logDate, null, false, null);

        assertThat(all).hasSize(2);
        // 当日到货排在最前
        assertThat(all.get(0).getSourceBillType()).isEqualTo("PURCHASE_IN");
        assertThat(all.get(0).getIsDailyArrival()).isTrue();
        assertThat(all.get(0).getBillNo()).isEqualTo("CGRK-009");
        assertThat(all.get(0).getOwnerCode()).isEqualTo("MAT-DN50");
        assertThat(all.get(1).getSourceBillType()).isEqualTo("OWNER_SUPPLIED_IN");
        assertThat(all.get(1).getIsDailyArrival()).isFalse();
        assertThat(all.get(1).getArrivalDateText()).isEqualTo("2026.8.18 型号已变更");

        List<ConstructionLogInboundCandidateRespVO> dailyFiltered =
                service.getInboundMaterialCandidates(PROJECT_ID, logDate, null, true, "MAT-DN50");
        assertThat(dailyFiltered).hasSize(1);
        assertThat(dailyFiltered.get(0).getSourceBillItemId()).isEqualTo(201L);

        List<ConstructionLogInboundCandidateRespVO> ownerOnly =
                service.getInboundMaterialCandidates(PROJECT_ID, logDate, "OWNER_SUPPLIED_IN", false, null);
        assertThat(ownerOnly).hasSize(1);
        assertThat(ownerOnly.get(0).getSourceBillType()).isEqualTo("OWNER_SUPPLIED_IN");
    }

    @Test
    void buildPreviewVO_handlesPartialDraftGracefully() {
        ConstructionLogSaveReqVO draft = new ConstructionLogSaveReqVO();
        draft.setProjectId(PROJECT_ID);
        draft.setWeatherTypes(List.of("SUNNY", "INVALID_IGNORED"));
        ConstructionLogMaterialSaveReqVO mat = new ConstructionLogMaterialSaveReqVO();
        mat.setSourceBillType("PURCHASE_IN");
        mat.setSourceStockInId(20L);
        mat.setSourceStockInItemId(201L);
        mat.setMaterialName("角钢");
        mat.setUnit("吨");
        mat.setQuantity(new BigDecimal("1.5"));
        mat.setIsDailyArrival(true);
        draft.setMaterials(List.of(mat));

        ConstructionLogRespVO preview = service.buildPreviewVO(draft);

        assertThat(preview.getLogNo()).isEqualTo(ErpConstructionLogServiceImpl.DEFAULT_LOG_NO);
        assertThat(preview.getDailyArrivalText()).isEqualTo("/");
        assertThat(preview.getWeatherTypes()).containsExactly("SUNNY");
        assertThat(preview.getMaterials()).hasSize(1);
        assertThat(preview.getMaterials().get(0).getSortOrder()).isEqualTo(1);
        assertThat(preview.getMaterials().get(0).getSourceBillType()).isEqualTo("PURCHASE_IN");
    }

    @Test
    void createConstructionLog_withoutMaterials_doesNotAutoBindOwnerSuppliedItems() {
        LocalDate logDate = LocalDate.of(2026, 12, 9);
        when(projectService.validateConstructionProject(PROJECT_ID))
                .thenReturn(ErpProjectDO.builder().id(PROJECT_ID).name("亨峰隆 车间钢架平台").build());
        when(constructionLogMapper.selectLatestByProjectId(PROJECT_ID)).thenReturn(null);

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
        assertThat(logCaptor.getValue().getDailyArrivalText()).isEqualTo("/");
        verify(stockInItemMapper, never()).selectOwnerSuppliedArrivalItemsUpToDate(any(), any());
        verify(constructionLogMaterialMapper, never()).insertBatch(anyList());
    }

    @Test
    void createConstructionLog_withApprovedOwnerSuppliedMaterial_bindsSourceStockIn() {
        LocalDate logDate = LocalDate.of(2026, 12, 9);
        when(projectService.validateConstructionProject(PROJECT_ID))
                .thenReturn(ErpProjectDO.builder().id(PROJECT_ID).name("项目A").build());
        when(constructionLogMapper.selectLatestByProjectId(PROJECT_ID)).thenReturn(null);
        when(stockInMapper.selectByIds(any())).thenReturn(List.of(
                new ErpStockInDO().setId(12L)
                        .setScene(ErpStockSceneEnum.OWNER_SUPPLIED.getScene())
                        .setStatus(ErpAuditStatus.APPROVE.getStatus())));

        doAnswer(inv -> {
            ErpConstructionLogDO arg = inv.getArgument(0);
            arg.setId(502L);
            return 1;
        }).when(constructionLogMapper).insert(any(ErpConstructionLogDO.class));

        ConstructionLogMaterialSaveReqVO mat = new ConstructionLogMaterialSaveReqVO();
        mat.setSourceBillType("OWNER_SUPPLIED_IN");
        mat.setSourceStockInId(12L);
        mat.setSourceStockInItemId(105L);
        mat.setMaterialName("阀门");
        mat.setUnit("台");
        mat.setQuantity(new BigDecimal("3"));
        mat.setArrivalDateText("2026.12.9");

        ConstructionLogSaveReqVO reqVO = new ConstructionLogSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setLogDate(logDate);
        reqVO.setMaterials(List.of(mat));

        service.createConstructionLog(reqVO);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ErpConstructionLogMaterialDO>> matCaptor = ArgumentCaptor.forClass(List.class);
        verify(constructionLogMaterialMapper).insertBatch(matCaptor.capture());
        ErpConstructionLogMaterialDO saved = matCaptor.getValue().get(0);
        assertThat(saved.getSourceBillType()).isEqualTo("OWNER_SUPPLIED_IN");
        assertThat(saved.getSourceStockInId()).isEqualTo(12L);
        assertThat(saved.getSourceStockInItemId()).isEqualTo(105L);
        assertThat(saved.getSourcePurchaseInId()).isNull();
        assertThat(saved.getSourcePurchaseInItemId()).isNull();
    }

    @Test
    void createConstructionLog_withUnapprovedOwnerSuppliedMaterial_doesNotBindSourceStockIn() {
        LocalDate logDate = LocalDate.of(2026, 12, 9);
        when(projectService.validateConstructionProject(PROJECT_ID))
                .thenReturn(ErpProjectDO.builder().id(PROJECT_ID).name("项目A").build());
        when(constructionLogMapper.selectLatestByProjectId(PROJECT_ID)).thenReturn(null);
        when(stockInMapper.selectByIds(any())).thenReturn(List.of(
                new ErpStockInDO().setId(12L)
                        .setScene(ErpStockSceneEnum.OWNER_SUPPLIED.getScene())
                        .setStatus(ErpAuditStatus.PROCESS.getStatus())));

        doAnswer(inv -> {
            ErpConstructionLogDO arg = inv.getArgument(0);
            arg.setId(503L);
            return 1;
        }).when(constructionLogMapper).insert(any(ErpConstructionLogDO.class));

        ConstructionLogMaterialSaveReqVO mat = new ConstructionLogMaterialSaveReqVO();
        mat.setSourceBillType("OWNER_SUPPLIED_IN");
        mat.setSourceStockInId(12L);
        mat.setSourceStockInItemId(105L);
        mat.setMaterialName("阀门");
        mat.setUnit("台");
        mat.setQuantity(new BigDecimal("3"));
        mat.setArrivalDateText("2026.12.9");

        ConstructionLogSaveReqVO reqVO = new ConstructionLogSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setLogDate(logDate);
        reqVO.setMaterials(List.of(mat));

        service.createConstructionLog(reqVO);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ErpConstructionLogMaterialDO>> matCaptor = ArgumentCaptor.forClass(List.class);
        verify(constructionLogMaterialMapper).insertBatch(matCaptor.capture());
        ErpConstructionLogMaterialDO saved = matCaptor.getValue().get(0);
        assertThat(saved.getSourceBillType()).isEqualTo("OWNER_SUPPLIED_IN");
        assertThat(saved.getSourceStockInId()).isNull();
        assertThat(saved.getSourceStockInItemId()).isNull();
        assertThat(saved.getSourcePurchaseInId()).isNull();
        assertThat(saved.getSourcePurchaseInItemId()).isNull();
    }

    @Test
    void createConstructionLog_invalidWeather_throwsValidationException() {
        when(projectService.validateConstructionProject(PROJECT_ID))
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
        when(projectService.validateConstructionProject(PROJECT_ID))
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
                .materialOptionalColumns("ownerCode,spec")
                .build();
        when(constructionLogMapper.selectById(701L)).thenReturn(existing);
        when(projectService.getProjectList(Collections.singleton(PROJECT_ID)))
                .thenReturn(List.of(ErpProjectDO.builder().id(PROJECT_ID).name("亨峰隆项目").build()));
        ErpConstructionLogMaterialDO mat = ErpConstructionLogMaterialDO.builder()
                .id(1L).logId(701L).sortOrder(1).materialName("冷却塔").positionNo("T1001")
                .extraFields("{\"ownerCode\":\"EQ-T1001\",\"spec\":\"100m3/h\"}").build();
        when(constructionLogMaterialMapper.selectListByLogId(701L)).thenReturn(List.of(mat));

        ConstructionLogRespVO detail = service.getConstructionLog(701L);

        assertThat(detail.getProjectName()).isEqualTo("亨峰隆项目");
        assertThat(detail.getWeatherTypes()).containsExactly("SUNNY", "CLOUDY");
        assertThat(detail.getMaterialOptionalColumns()).containsExactly("ownerCode", "spec");
        assertThat(detail.getMaterials()).hasSize(1);
        assertThat(detail.getMaterials().get(0).getPositionNo()).isEqualTo("T1001");
        assertThat(detail.getMaterials().get(0).getExtraFields()).containsEntry("ownerCode", "EQ-T1001");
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
        when(projectService.validateConstructionProject(PROJECT_ID))
                .thenReturn(ErpProjectDO.builder().id(PROJECT_ID).name("工程").build());
        when(purchaseInMapper.selectByIds(any())).thenReturn(List.of(
                new ErpPurchaseInDO().setId(20L).setStatus(ErpAuditStatus.APPROVE.getStatus())));

        ConstructionLogMaterialSaveReqVO matReq = new ConstructionLogMaterialSaveReqVO();
        matReq.setSortOrder(999);
        matReq.setSourceBillType("PURCHASE_IN");
        matReq.setSourceStockInId(20L);
        matReq.setSourceStockInItemId(201L);
        matReq.setMaterialName("空气缓冲罐");
        matReq.setUnit("台");
        matReq.setQuantity(BigDecimal.ONE);
        matReq.setQualityCertStatus("有");
        matReq.setArrivalDateText("2026.12.9");
        matReq.setExtraFields(Map.of("ownerCode", "EQ-801", "spec", "10m3"));

        ConstructionLogSaveReqVO reqVO = new ConstructionLogSaveReqVO();
        reqVO.setId(801L);
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setLogDate(logDate);
        reqVO.setMaterialOptionalColumns(List.of("ownerCode", "spec"));
        reqVO.setMaterials(List.of(matReq));

        service.updateConstructionLog(reqVO);

        verify(constructionLogMaterialMapper).deleteByLogId(801L);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ErpConstructionLogMaterialDO>> matCaptor = ArgumentCaptor.forClass(List.class);
        verify(constructionLogMaterialMapper).insertBatch(matCaptor.capture());
        assertThat(matCaptor.getValue()).hasSize(1);
        ErpConstructionLogMaterialDO saved = matCaptor.getValue().get(0);
        assertThat(saved.getSortOrder()).isEqualTo(1);
        assertThat(saved.getSourceBillType()).isEqualTo("PURCHASE_IN");
        assertThat(saved.getSourceStockInId()).isNull();
        assertThat(saved.getSourceStockInItemId()).isNull();
        assertThat(saved.getSourcePurchaseInId()).isEqualTo(20L);
        assertThat(saved.getSourcePurchaseInItemId()).isEqualTo(201L);
        assertThat(saved.getExtraFields()).contains("EQ-801").contains("10m3");

        // 验证读回 VO 时保持前后端契约兼容，将 sourcePurchaseIn* 映射回 sourceStockIn*
        when(projectService.getProjectList(Collections.singleton(PROJECT_ID)))
                .thenReturn(List.of(ErpProjectDO.builder().id(PROJECT_ID).name("工程").build()));
        when(constructionLogMaterialMapper.selectListByLogId(801L)).thenReturn(List.of(saved));
        ConstructionLogRespVO detail = service.getConstructionLog(801L);
        assertThat(detail.getMaterials().get(0).getSourceBillType()).isEqualTo("PURCHASE_IN");
        assertThat(detail.getMaterials().get(0).getSourceStockInId()).isEqualTo(20L);
        assertThat(detail.getMaterials().get(0).getSourceStockInItemId()).isEqualTo(201L);
    }

    @Test
    void createConstructionLog_missingRequiredMaterialField_throwsValidationException() {
        when(projectService.validateConstructionProject(PROJECT_ID))
                .thenReturn(ErpProjectDO.builder().id(PROJECT_ID).name("项目").build());

        ConstructionLogMaterialSaveReqVO invalidMat = new ConstructionLogMaterialSaveReqVO();
        invalidMat.setMaterialName("角钢");
        invalidMat.setUnit(" ");

        ConstructionLogSaveReqVO reqVO = new ConstructionLogSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setLogDate(LocalDate.of(2026, 12, 9));
        reqVO.setMaterials(List.of(invalidMat));

        assertThatThrownBy(() -> service.createConstructionLog(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasMessageContaining("单位")
                .hasMessageContaining("数量")
                .hasMessageContaining("进场日期");
        verify(constructionLogMapper, never()).insert(any(ErpConstructionLogDO.class));
    }

}
