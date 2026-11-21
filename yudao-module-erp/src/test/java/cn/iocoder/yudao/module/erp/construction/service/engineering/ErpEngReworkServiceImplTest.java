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
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.enums.EngReworkLiabilityEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpBoqItemService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_DEDUCT_EXCEED_TOTAL;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_NOT_OWNER_LIABILITY;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_SUPPLIER_REQUIRED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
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

    @Mock
    private ErpEngReworkMapper reworkMapper;
    @Mock
    private ErpEngReworkItemMapper reworkItemMapper;
    @Mock
    private ErpEngQuotaMapper quotaMapper;
    @Mock
    private ErpFinAttachmentMapper attachmentMapper;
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
        reqVO.setSourceType("OTHER_ENTRY");
        reqVO.setSourceId(910L);
        reqVO.setAmount(new BigDecimal(amount));
        reqVO.setNote("供应商现金赔付");
        return reqVO;
    }

}
