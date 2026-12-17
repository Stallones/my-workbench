package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordCandidateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PaymentReservationQuery;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkTypeDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealRecordItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealRecordMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpArchiveLookupMapper;
import cn.iocoder.yudao.module.erp.construction.enums.AttendanceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.MealRecordStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MealTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.MEAL_RECORD_DELETE_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.MEAL_RECORD_OVER_PAID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.MEAL_RECORD_PAID_CANNOT_UNCONFIRM;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.MEAL_RECORD_PENDING_PAYMENT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.MEAL_RECORD_REVERSE_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.MEAL_RECORD_UPDATE_FAIL_STATUS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpMealRecordServiceImpl} 单元测试
 */
@ExtendWith(MockitoExtension.class)
class ErpMealRecordServiceImplTest {

    static {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, ErpMealRecordDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpMealRecordItemDO.class);
    }

    private static final Long PROJECT_ID = 1L;
    private static final Long RECORD_ID = 100L;
    private static final LocalDate MEAL_DATE = LocalDate.of(2026, 12, 15);

    @Mock
    private ErpMealRecordMapper mealRecordMapper;
    @Mock
    private ErpMealRecordItemMapper mealRecordItemMapper;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpWorkerService workerService;
    @Mock
    private ErpWorkTypeService workTypeService;
    @Mock
    private ErpWorkLogMapper workLogMapper;
    @Mock
    private ErpWorkLogItemMapper workLogItemMapper;
    @Mock
    private ErpProjectCostService projectCostService;
    @Mock
    private ErpDocumentEventService documentEventService;
    @Mock
    private PaymentReservationQuery paymentReservationQuery;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpArchiveLookupMapper archiveLookupMapper;

    @InjectMocks
    private ErpMealRecordServiceImpl mealRecordService;

    @Test
    void getCandidates_marksCheckedInTodayExcludingLeave() {
        when(workerService.getCheckInWorkerList(MEAL_DATE)).thenReturn(List.of(
                ErpWorkerDO.builder().id(11L).no("GR001").name("张三").workTypeId(1L).build(),
                ErpWorkerDO.builder().id(12L).no("GR002").name("李四").workTypeId(1L).build()));
        when(workTypeService.getWorkTypeList(anyCollection()))
                .thenReturn(List.of(ErpWorkTypeDO.builder().id(1L).name("普工").build()));
        when(workLogMapper.selectByUnique(PROJECT_ID, MEAL_DATE))
                .thenReturn(ErpWorkLogDO.builder().id(200L).build());
        when(workLogItemMapper.selectListByLogId(200L)).thenReturn(List.of(
                ErpWorkLogItemDO.builder().workerId(11L).attendanceType(AttendanceTypeEnum.FULL.getType()).build(),
                ErpWorkLogItemDO.builder().workerId(12L).attendanceType(AttendanceTypeEnum.LEAVE.getType()).build()));

        List<MealRecordCandidateRespVO> candidates = mealRecordService.getCandidates(PROJECT_ID, MEAL_DATE);

        assertThat(candidates).hasSize(2);
        assertThat(candidates.get(0).getCheckedInToday()).isTrue();
        assertThat(candidates.get(1).getCheckedInToday()).isFalse();
    }

    @Test
    void getMealRecord_refreshesWorkerAndWorkTypeFromIncludingDeletedArchives() {
        when(mealRecordMapper.selectById(RECORD_ID)).thenReturn(ErpMealRecordDO.builder()
                .id(RECORD_ID)
                .projectId(PROJECT_ID)
                .mealDate(MEAL_DATE)
                .mealType(MealTypeEnum.LUNCH.getType())
                .totalAmount(new BigDecimal("20"))
                .paidAmount(BigDecimal.ZERO)
                .build());
        when(mealRecordItemMapper.selectListByRecordId(RECORD_ID)).thenReturn(List.of(
                ErpMealRecordItemDO.builder()
                        .id(1L)
                        .recordId(RECORD_ID)
                        .workerId(11L)
                        .workTypeId(21L)
                        .mealPortions(1)
                        .build()));
        when(archiveLookupMapper.selectWorkersIncludingDeleted(anyCollection())).thenReturn(List.of(
                archiveRow(11L, "张三（改名）", "GR001", 1)));
        when(archiveLookupMapper.selectWorkTypesIncludingDeleted(anyCollection())).thenReturn(List.of(
                archiveRow(21L, "管工（改名）", null, 1)));

        var detail = mealRecordService.getMealRecord(RECORD_ID);

        assertThat(detail.getItems()).singleElement().satisfies(item -> {
            assertThat(item.getWorkerName()).isEqualTo("张三（改名）");
            assertThat(item.getWorkerNo()).isEqualTo("GR001");
            assertThat(item.getWorkTypeName()).isEqualTo("管工（改名）");
        });
    }

    @Test
    void saveAndConfirmMealRecord_createsRecordAndPostsExpenseCost() {
        AtomicReference<ErpMealRecordDO> store = new AtomicReference<>();
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(
                ErpWorkerDO.builder().id(11L).name("张三").workTypeId(1L).build(),
                ErpWorkerDO.builder().id(12L).name("李四").workTypeId(1L).build()));
        when(mealRecordMapper.selectByUnique(PROJECT_ID, MEAL_DATE, MealTypeEnum.LUNCH.getType()))
                .thenReturn(null);
        when(noRedisDAO.generate(ErpNoRedisDAO.MEAL_RECORD_NO_PREFIX)).thenReturn("CF20261215000001");
        doAnswer(invocation -> {
            ErpMealRecordDO entity = invocation.getArgument(0);
            entity.setId(RECORD_ID);
            store.set(entity);
            return 1;
        }).when(mealRecordMapper).insert(any(ErpMealRecordDO.class));
        when(mealRecordMapper.selectByIdForUpdate(RECORD_ID)).thenAnswer(invocation -> store.get());
        when(mealRecordMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);

        MealRecordSaveReqVO reqVO = new MealRecordSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setMealDate(MEAL_DATE);
        reqVO.setMealType(MealTypeEnum.LUNCH.getType());
        reqVO.setUnitPrice(new BigDecimal("20"));
        reqVO.setItems(List.of(
                item(11L, 1),
                item(12L, 2)));

        Long id = mealRecordService.saveAndConfirmMealRecord(reqVO);

        assertThat(id).isEqualTo(RECORD_ID);
        assertThat(store.get().getMealCount()).isEqualTo(3);
        assertThat(store.get().getTotalAmount()).isEqualByComparingTo("60.000000");

        ArgumentCaptor<ProjectCostSaveReqVO> costCaptor = ArgumentCaptor.forClass(ProjectCostSaveReqVO.class);
        verify(projectCostService).repostCost(costCaptor.capture());
        ProjectCostSaveReqVO cost = costCaptor.getValue();
        assertThat(cost.getCostType()).isEqualTo(CostTypeEnum.EXPENSE.getCostType());
        assertThat(cost.getSourceType()).isEqualTo(DocumentBizTypeConstants.MEAL_RECORD);
        assertThat(cost.getSourceId()).isEqualTo(RECORD_ID);
        assertThat(cost.getAmount()).isEqualByComparingTo("60.000000");
        assertThat(cost.getBusinessDate()).isEqualTo(MEAL_DATE);
    }

    @Test
    void saveMealRecord_whenConfirmed_rejectsUpdate() {
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(
                ErpWorkerDO.builder().id(11L).name("张三").workTypeId(1L).build()));
        when(mealRecordMapper.selectByUnique(PROJECT_ID, MEAL_DATE, MealTypeEnum.LUNCH.getType()))
                .thenReturn(ErpMealRecordDO.builder().id(RECORD_ID).status(MealRecordStatusEnum.CONFIRMED.getStatus()).build());
        when(mealRecordMapper.selectByIdForUpdate(RECORD_ID))
                .thenReturn(ErpMealRecordDO.builder().id(RECORD_ID).status(MealRecordStatusEnum.CONFIRMED.getStatus()).build());

        MealRecordSaveReqVO reqVO = new MealRecordSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setMealDate(MEAL_DATE);
        reqVO.setMealType(MealTypeEnum.LUNCH.getType());
        reqVO.setUnitPrice(new BigDecimal("20"));
        reqVO.setItems(List.of(item(11L, 1)));

        assertThatThrownBy(() -> mealRecordService.saveMealRecord(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MEAL_RECORD_UPDATE_FAIL_STATUS.getCode());
    }

    @Test
    void unconfirmMealRecord_reversesCostAndRejectsWhenPendingOrPaid() {
        ErpMealRecordDO confirmed = ErpMealRecordDO.builder()
                .id(RECORD_ID)
                .status(MealRecordStatusEnum.CONFIRMED.getStatus())
                .totalAmount(new BigDecimal("100.000000"))
                .paidAmount(BigDecimal.ZERO)
                .build();
        when(mealRecordMapper.selectByIdForUpdate(RECORD_ID)).thenReturn(confirmed);
        when(paymentReservationQuery.hasPendingPayment(
                PaymentItemBizTypeEnum.MEAL_RECORD.getBizType(), RECORD_ID))
                .thenReturn(false);
        when(mealRecordMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);

        mealRecordService.unconfirmMealRecord(RECORD_ID);

        verify(projectCostService).reverseCost(DocumentBizTypeConstants.MEAL_RECORD, RECORD_ID);

        when(paymentReservationQuery.hasPendingPayment(
                PaymentItemBizTypeEnum.MEAL_RECORD.getBizType(), RECORD_ID))
                .thenReturn(true);
        assertThatThrownBy(() -> mealRecordService.unconfirmMealRecord(RECORD_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MEAL_RECORD_PENDING_PAYMENT_EXISTS.getCode());

        confirmed.setPaidAmount(new BigDecimal("20.000000"));
        when(paymentReservationQuery.hasPendingPayment(
                PaymentItemBizTypeEnum.MEAL_RECORD.getBizType(), RECORD_ID))
                .thenReturn(false);
        assertThatThrownBy(() -> mealRecordService.unconfirmMealRecord(RECORD_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MEAL_RECORD_PAID_CANNOT_UNCONFIRM.getCode());
    }

    @Test
    void deleteMealRecord_allowsDraftAndRejectsConfirmed() {
        when(mealRecordMapper.selectByIdForUpdate(RECORD_ID)).thenReturn(
                ErpMealRecordDO.builder().id(RECORD_ID).status(MealRecordStatusEnum.DRAFT.getStatus()).build());
        mealRecordService.deleteMealRecord(RECORD_ID);
        verify(mealRecordItemMapper).deleteByRecordId(RECORD_ID);
        verify(mealRecordMapper).deleteById(RECORD_ID);

        when(mealRecordMapper.selectByIdForUpdate(RECORD_ID)).thenReturn(
                ErpMealRecordDO.builder().id(RECORD_ID).status(MealRecordStatusEnum.CONFIRMED.getStatus()).build());
        assertThatThrownBy(() -> mealRecordService.deleteMealRecord(RECORD_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MEAL_RECORD_DELETE_FAIL_STATUS.getCode());
    }

    @Test
    void applyAndReversePayment_validatesBounds() {
        ErpMealRecordDO confirmed = ErpMealRecordDO.builder()
                .id(RECORD_ID)
                .status(MealRecordStatusEnum.CONFIRMED.getStatus())
                .totalAmount(new BigDecimal("100.000000"))
                .paidAmount(new BigDecimal("40.000000"))
                .build();
        when(mealRecordMapper.selectByIdForUpdate(RECORD_ID)).thenReturn(confirmed);
        when(mealRecordMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);

        mealRecordService.applyPayment(RECORD_ID, new BigDecimal("60"), 1L);
        verify(mealRecordMapper).update(isNull(), any(LambdaUpdateWrapper.class));

        assertThatThrownBy(() -> mealRecordService.applyPayment(RECORD_ID, new BigDecimal("61"), 1L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MEAL_RECORD_OVER_PAID.getCode());

        mealRecordService.reversePayment(RECORD_ID, new BigDecimal("40"), 1L);
        assertThatThrownBy(() -> mealRecordService.reversePayment(RECORD_ID, new BigDecimal("41"), 1L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MEAL_RECORD_REVERSE_AMOUNT_INVALID.getCode());
    }

    private static MealRecordItemSaveReqVO item(Long workerId, int portions) {
        MealRecordItemSaveReqVO vo = new MealRecordItemSaveReqVO();
        vo.setWorkerId(workerId);
        vo.setMealPortions(portions);
        return vo;
    }

    private static ErpArchiveLookupMapper.ArchiveNameRow archiveRow(
            Long id, String name, String no, Integer deleted) {
        ErpArchiveLookupMapper.ArchiveNameRow row = new ErpArchiveLookupMapper.ArchiveNameRow();
        row.setId(id);
        row.setName(name);
        row.setNo(no);
        row.setDeleted(deleted);
        return row;
    }

}
