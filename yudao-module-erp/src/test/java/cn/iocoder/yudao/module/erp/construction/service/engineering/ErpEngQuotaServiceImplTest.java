package cn.iocoder.yudao.module.erp.construction.service.engineering;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.quota.EngQuotaSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngQuotaDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngChangeOrderItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngQuotaMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngReworkItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpContractService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_CODE_SPEC_DUPLICATE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_CONTRACT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_IN_USE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_PROJECT_CONTRACT_LOCKED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_PROJECT_CONTRACT_REQUIRED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpEngQuotaServiceImpl} 的单元测试
 *
 * 覆盖：项目/合同必填与有效性、合同内编码+规格唯一、已计量/引用锁定、金额计算与累计量回扣下限。
 */
@ExtendWith(MockitoExtension.class)
class ErpEngQuotaServiceImplTest {

    private static final Long PROJECT_ID = 10L;
    private static final Long CONTRACT_ID = 20L;
    private static final Long QUOTA_ID = 30L;

    @Mock
    private ErpEngQuotaMapper quotaMapper;
    @Mock
    private ErpFinMeasurementItemMapper measurementItemMapper;
    @Mock
    private ErpEngChangeOrderItemMapper changeOrderItemMapper;
    @Mock
    private ErpEngReworkItemMapper reworkItemMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpContractMapper contractMapper;
    @Mock
    private ErpContractService contractService;
    @Mock
    private ErpProjectService projectService;

    @InjectMocks
    private ErpEngQuotaServiceImpl quotaService;

    @Test
    void createQuota_missingProjectContract_throws() {
        EngQuotaSaveReqVO reqVO = buildReqVO();
        reqVO.setContractId(null);

        assertThatThrownBy(() -> quotaService.createQuota(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", QUOTA_PROJECT_CONTRACT_REQUIRED.getCode());
        verify(quotaMapper, never()).insert(any(ErpEngQuotaDO.class));
    }

    @Test
    void createQuota_contractNotEffectiveOwner_throws() {
        when(contractService.validateContractExists(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID).projectId(PROJECT_ID)
                .contractType(ContractTypeEnum.SUPPLIER.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus())
                .build());

        assertThatThrownBy(() -> quotaService.createQuota(buildReqVO()))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", QUOTA_CONTRACT_INVALID.getCode());
    }

    @Test
    void createQuota_sameContractCodeSpecDuplicate_throws() {
        when(contractService.validateContractExists(CONTRACT_ID)).thenReturn(ownerContract());
        EngQuotaSaveReqVO reqVO = buildReqVO();
        reqVO.setCode("DE-001");
        reqVO.setSpec("DN100");
        when(quotaMapper.selectByContractCodeSpec(CONTRACT_ID, "DE-001", "DN100"))
                .thenReturn(ErpEngQuotaDO.builder().id(99L).build());

        assertThatThrownBy(() -> quotaService.createQuota(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", QUOTA_CODE_SPEC_DUPLICATE.getCode());
    }

    @Test
    void createQuota_computesAmountAndDefaults() {
        when(contractService.validateContractExists(CONTRACT_ID)).thenReturn(ownerContract());
        when(noRedisDAO.generate(ErpNoRedisDAO.QUOTA_NO_PREFIX)).thenReturn("DE20261121000001");
        EngQuotaSaveReqVO reqVO = buildReqVO();
        reqVO.setQuantity(new BigDecimal("12.5"));
        reqVO.setUnitPrice(new BigDecimal("88.5"));
        reqVO.setCategory(null);
        doInsertAnswer();

        Long id = quotaService.createQuota(reqVO);

        assertThat(id).isEqualTo(QUOTA_ID);
        ArgumentCaptor<ErpEngQuotaDO> captor = ArgumentCaptor.forClass(ErpEngQuotaDO.class);
        verify(quotaMapper).insert(captor.capture());
        ErpEngQuotaDO quota = captor.getValue();
        assertThat(quota.getProjectId()).isEqualTo(PROJECT_ID);
        assertThat(quota.getContractId()).isEqualTo(CONTRACT_ID);
        assertThat(quota.getCategory()).isEqualTo("OTHER");
        assertThat(quota.getQuantity()).isEqualByComparingTo("12.500000");
        assertThat(quota.getAmount()).isEqualByComparingTo("1106.250000");
        assertThat(quota.getMeasuredQuantity()).isEqualByComparingTo("0");
        assertThat(quota.getMeasuredAmount()).isEqualByComparingTo("0");
    }

    @Test
    void updateQuota_lockedProjectContract_throws() {
        when(quotaMapper.selectById(QUOTA_ID)).thenReturn(ErpEngQuotaDO.builder()
                .id(QUOTA_ID).projectId(PROJECT_ID).contractId(CONTRACT_ID)
                .measuredQuantity(new BigDecimal("1.5"))
                .code("DE-001").spec("").quantity(BigDecimal.ZERO).unitPrice(BigDecimal.ZERO)
                .status(0).sort(0).build());
        EngQuotaSaveReqVO reqVO = buildReqVO();
        reqVO.setId(QUOTA_ID);
        reqVO.setContractId(999L);
        when(contractService.validateContractExists(999L)).thenReturn(ErpContractDO.builder()
                .id(999L).projectId(PROJECT_ID)
                .contractType(ContractTypeEnum.OWNER.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus())
                .build());

        assertThatThrownBy(() -> quotaService.updateQuota(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", QUOTA_PROJECT_CONTRACT_LOCKED.getCode());
    }

    @Test
    void deleteQuota_measuredOrReferenced_throws() {
        when(quotaMapper.selectById(QUOTA_ID)).thenReturn(ErpEngQuotaDO.builder()
                .id(QUOTA_ID).projectId(PROJECT_ID).contractId(CONTRACT_ID)
                .measuredQuantity(new BigDecimal("2"))
                .build());

        assertThatThrownBy(() -> quotaService.deleteQuota(QUOTA_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", QUOTA_IN_USE.getCode());
        verify(quotaMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void accumulateMeasured_voidBelowZero_floorsAtZero() {
        when(quotaMapper.selectByIdForUpdate(QUOTA_ID)).thenReturn(ErpEngQuotaDO.builder()
                .id(QUOTA_ID)
                .measuredQuantity(new BigDecimal("3"))
                .measuredAmount(new BigDecimal("300"))
                .build());

        quotaService.accumulateMeasured(QUOTA_ID,
                new BigDecimal("-5"), new BigDecimal("-500"));

        ArgumentCaptor<ErpEngQuotaDO> captor = ArgumentCaptor.forClass(ErpEngQuotaDO.class);
        verify(quotaMapper).updateById(captor.capture());
        assertThat(captor.getValue().getMeasuredQuantity()).isEqualByComparingTo("0");
        assertThat(captor.getValue().getMeasuredAmount()).isEqualByComparingTo("0");
    }

    @Test
    void accumulateMeasured_approveAddsAmounts() {
        when(quotaMapper.selectByIdForUpdate(QUOTA_ID)).thenReturn(ErpEngQuotaDO.builder()
                .id(QUOTA_ID)
                .measuredQuantity(new BigDecimal("3"))
                .measuredAmount(new BigDecimal("300"))
                .build());

        quotaService.accumulateMeasured(QUOTA_ID,
                new BigDecimal("2"), new BigDecimal("220"));

        ArgumentCaptor<ErpEngQuotaDO> captor = ArgumentCaptor.forClass(ErpEngQuotaDO.class);
        verify(quotaMapper).updateById(captor.capture());
        assertThat(captor.getValue().getMeasuredQuantity()).isEqualByComparingTo("5.000000");
        assertThat(captor.getValue().getMeasuredAmount()).isEqualByComparingTo("520.000000");
    }

    private void doInsertAnswer() {
        org.mockito.Mockito.doAnswer(invocation -> {
            ErpEngQuotaDO quota = invocation.getArgument(0);
            quota.setId(QUOTA_ID);
            return 1;
        }).when(quotaMapper).insert(any(ErpEngQuotaDO.class));
    }

    private static EngQuotaSaveReqVO buildReqVO() {
        EngQuotaSaveReqVO reqVO = new EngQuotaSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setContractId(CONTRACT_ID);
        reqVO.setName("旧件拆除");
        reqVO.setSpec("");
        reqVO.setUnit("项");
        reqVO.setUnitPrice(new BigDecimal("100"));
        return reqVO;
    }

    private static ErpContractDO ownerContract() {
        return ErpContractDO.builder()
                .id(CONTRACT_ID).projectId(PROJECT_ID)
                .contractType(ContractTypeEnum.OWNER.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus())
                .build();
    }

}
