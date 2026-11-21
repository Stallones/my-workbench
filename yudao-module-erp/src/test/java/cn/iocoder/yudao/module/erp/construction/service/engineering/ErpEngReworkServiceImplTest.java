package cn.iocoder.yudao.module.erp.construction.service.engineering;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkLinkDeductReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngReworkDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngQuotaMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngReworkItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngReworkMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAttachmentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.enums.EngReworkLiabilityEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpBoqItemService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_DEDUCT_EXCEED_TOTAL;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_DEDUCT_SOURCE_MANUAL_FORBIDDEN;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_HAS_DEDUCT_CANNOT_CHANGE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_NOT_OWNER_LIABILITY;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_SUPPLIER_REQUIRED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link ErpEngReworkServiceImpl} 的单元测试
 *
 * 覆盖：供应商责任必填供应商、非甲方原因不可计量抢占、关联扣款累计不超核算金额。
 */
@ExtendWith(MockitoExtension.class)
class ErpEngReworkServiceImplTest {

    private static final Long PROJECT_ID = 100L;
    private static final Long CONTRACT_ID = 200L;
    private static final Long REWORK_ID = 500L;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpEngReworkDO.class);
    }

    @Mock
    private ErpEngReworkMapper reworkMapper;
    @Mock
    private ErpEngReworkItemMapper reworkItemMapper;
    @Mock
    private ErpEngQuotaMapper quotaMapper;
    @Mock
    private ErpFinAttachmentMapper attachmentMapper;
    @Mock
    private ErpFinMeasurementMapper measurementMapper;
    @Mock
    private ErpBoqItemService boqItemService;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpContractMapper contractMapper;
    @Mock
    private ErpTeamService teamService;
    @Mock
    private ErpWorkerService workerService;
    @Mock
    private ErpMasterDataAdapter erpAdapter;
    @Mock
    private ErpNoRedisDAO noRedisDAO;

    @InjectMocks
    private ErpEngReworkServiceImpl reworkService;

    @Test
    void createRework_supplierWithoutSupplier_throws() {
        EngReworkSaveReqVO reqVO = reworkReq(EngReworkLiabilityEnum.SUPPLIER.getType());
        reqVO.setSupplierId(null);

        assertThatThrownBy(() -> reworkService.createRework(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", REWORK_SUPPLIER_REQUIRED.getCode());
        verifyNoInteractions(reworkMapper);
    }

    @Test
    void createRework_negotiatedLineWithoutBoqOrQuota() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(
                cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO.builder()
                        .id(CONTRACT_ID)
                        .projectId(PROJECT_ID)
                        .contractType(cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum.OWNER.getType())
                        .status(cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum.EFFECTIVE.getStatus())
                        .build());
        when(noRedisDAO.generate(ErpNoRedisDAO.REWORK_NO_PREFIX)).thenReturn("FG20261121000001");
        doAnswer(invocation -> {
            ErpEngReworkDO rework = invocation.getArgument(0);
            rework.setId(REWORK_ID);
            return 1;
        }).when(reworkMapper).insert(any(ErpEngReworkDO.class));

        EngReworkSaveReqVO reqVO = new EngReworkSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setContractId(CONTRACT_ID);
        reqVO.setLiabilityType(EngReworkLiabilityEnum.OWNER.getType());
        reqVO.setTitle("甲方原因返工");
        reqVO.setOccurDate(LocalDate.of(2026, 11, 20));
        reqVO.setPeriodYm("2026-11");
        EngReworkItemSaveReqVO item = new EngReworkItemSaveReqVO();
        item.setPricingSource("NEGOTIATED");
        item.setQuantity(new BigDecimal("1"));
        item.setItemName("不锈钢法兰更换");
        item.setUnit("项");
        item.setUnitPrice(new BigDecimal("800"));
        reqVO.setItems(List.of(item));

        Long id = reworkService.createRework(reqVO);

        assertThat(id).isEqualTo(REWORK_ID);
        org.mockito.ArgumentCaptor<ErpEngReworkDO> reworkCaptor =
                org.mockito.ArgumentCaptor.forClass(ErpEngReworkDO.class);
        verify(reworkMapper).insert(reworkCaptor.capture());
        assertThat(reworkCaptor.getValue().getTotalAmount()).isEqualByComparingTo("800.00");
        org.mockito.ArgumentCaptor<cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngReworkItemDO>
                itemCaptor = org.mockito.ArgumentCaptor.forClass(
                cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngReworkItemDO.class);
        verify(reworkItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getPricingSource()).isEqualTo("NEGOTIATED");
        assertThat(itemCaptor.getValue().getBoqItemId()).isNull();
        assertThat(itemCaptor.getValue().getQuotaId()).isNull();
        assertThat(itemCaptor.getValue().getAmount()).isEqualByComparingTo("800.00");
    }

    @Test
    void claimForMeasurement_notOwnerLiability_throws() {
        when(reworkMapper.selectByIdForUpdate(REWORK_ID)).thenReturn(ErpEngReworkDO.builder()
                .id(REWORK_ID)
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .liabilityType(EngReworkLiabilityEnum.SELF.getType())
                .status(10)
                .totalAmount(new BigDecimal("100.00"))
                .build());

        assertThatThrownBy(() -> reworkService.claimForMeasurement(REWORK_ID, 900L,
                CONTRACT_ID, PROJECT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", REWORK_NOT_OWNER_LIABILITY.getCode());
        verify(reworkMapper, never()).claimForMeasurement(anyLong(), anyLong(), anyLong(), anyLong());
    }

    @Test
    void linkDeduct_exceedTotal_throws() {
        when(reworkMapper.selectByIdForUpdate(REWORK_ID)).thenReturn(reworkDO(
                "100.00", "80.00"));
        EngReworkLinkDeductReqVO reqVO = linkDeductReq("50.00");

        assertThatThrownBy(() -> reworkService.linkDeduct(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", REWORK_DEDUCT_EXCEED_TOTAL.getCode());
        verify(reworkMapper, never()).update(any(), any());
    }

    @Test
    void linkDeduct_otherEntryManually_throws() {
        when(reworkMapper.selectByIdForUpdate(REWORK_ID)).thenReturn(reworkDO(
                "100.00", "0.00"));
        EngReworkLinkDeductReqVO reqVO = linkDeductReq("10.00");
        reqVO.setSourceType("OTHER_ENTRY");

        assertThatThrownBy(() -> reworkService.linkDeduct(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        REWORK_DEDUCT_SOURCE_MANUAL_FORBIDDEN.getCode());
        verify(reworkMapper, never()).update(any(), any());
    }

    @Test
    void unconfirmRework_withDeduct_throws() {
        when(reworkMapper.selectByIdForUpdate(REWORK_ID)).thenReturn(ErpEngReworkDO.builder()
                .id(REWORK_ID)
                .liabilityType(EngReworkLiabilityEnum.SUPPLIER.getType())
                .status(10)
                .totalAmount(new BigDecimal("100.00"))
                .deductAmount(new BigDecimal("30.00"))
                .build());

        assertThatThrownBy(() -> reworkService.unconfirmRework(REWORK_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", REWORK_HAS_DEDUCT_CANNOT_CHANGE.getCode());
        verify(reworkMapper, never()).update(any(), any());
    }

    @Test
    void deleteRework_withDeduct_throws() {
        when(reworkMapper.selectByIdForUpdate(REWORK_ID)).thenReturn(ErpEngReworkDO.builder()
                .id(REWORK_ID)
                .liabilityType(EngReworkLiabilityEnum.SUPPLIER.getType())
                .status(0)
                .totalAmount(new BigDecimal("100.00"))
                .deductAmount(new BigDecimal("30.00"))
                .build());

        assertThatThrownBy(() -> reworkService.deleteRework(REWORK_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", REWORK_HAS_DEDUCT_CANNOT_CHANGE.getCode());
        verify(reworkMapper, never()).deleteById(anyLong());
    }

    @Test
    void addDeductClaim_secondOtherEntry_keepsTypeAndAllowsDifferentSourceId() {
        ErpEngReworkDO rework = reworkDO("100.00", "40.00");
        rework.setDeductSourceType("OTHER_ENTRY");
        rework.setDeductSourceId(910L);
        when(reworkMapper.selectByIdForUpdate(REWORK_ID)).thenReturn(rework);

        reworkService.addDeductClaim(REWORK_ID, "OTHER_ENTRY", 911L, new BigDecimal("10.00"));

        verify(reworkMapper).update(isNull(), any());
    }

    @Test
    void reverseDeductClaim_secondOtherEntry_allowsDifferentSourceId() {
        ErpEngReworkDO rework = reworkDO("100.00", "40.00");
        rework.setDeductSourceType("OTHER_ENTRY");
        rework.setDeductSourceId(911L);
        when(reworkMapper.selectByIdForUpdate(REWORK_ID)).thenReturn(rework);

        reworkService.reverseDeductClaim(REWORK_ID, "OTHER_ENTRY", 910L, new BigDecimal("10.00"));

        verify(reworkMapper).update(isNull(), any());
    }

    private static ErpEngReworkDO reworkDO(String totalAmount, String deductAmount) {
        return ErpEngReworkDO.builder()
                .id(REWORK_ID)
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .liabilityType(EngReworkLiabilityEnum.SUPPLIER.getType())
                .status(10)
                .totalAmount(new BigDecimal(totalAmount))
                .deductAmount(new BigDecimal(deductAmount))
                .build();
    }

    private static EngReworkSaveReqVO reworkReq(String liabilityType) {
        EngReworkSaveReqVO reqVO = new EngReworkSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setLiabilityType(liabilityType);
        reqVO.setTitle("管道焊口返工");
        reqVO.setOccurDate(LocalDate.of(2026, 11, 20));
        reqVO.setPeriodYm("2026-11");
        EngReworkItemSaveReqVO item = new EngReworkItemSaveReqVO();
        item.setPricingSource("QUOTA");
        item.setQuotaId(77L);
        item.setQuantity(new BigDecimal("1"));
        reqVO.setItems(List.of(item));
        return reqVO;
    }

    private static EngReworkLinkDeductReqVO linkDeductReq(String amount) {
        EngReworkLinkDeductReqVO reqVO = new EngReworkLinkDeductReqVO();
        reqVO.setReworkId(REWORK_ID);
        reqVO.setSourceType("PAYROLL");
        reqVO.setSourceId(910L);
        reqVO.setAmount(new BigDecimal(amount));
        reqVO.setNote("工资扣款");
        return reqVO;
    }

}
