package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.OwnerReceiptPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.OwnerReceiptConfirmReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.OwnerReceiptRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.OwnerReceiptSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.ReceiptAllocationReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.ReceiptAllocationSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement.CashSettlementReturnReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOwnerReceiptDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceiptAllocationDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOwnerReceiptMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceiptAllocationMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceivableMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.ContractPartyTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.OwnerReceiptStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceiptAllocationStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.SettlementTypeEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link ErpFinOwnerReceiptServiceImpl} 的单元测试
 *
 * 覆盖：多对多分配、超付/超未收/重复、草稿不改应收、过账应用、过账后追加分配、
 * 作废反冲、CASH/非 CASH 账户校验、分页/详情名称填充。
 */
@ExtendWith(MockitoExtension.class)
class ErpFinOwnerReceiptServiceImplTest {

    static {
        // 纯单元测试没有 MyBatis-Plus 启动流程，需要手动初始化实体的 TableInfo 供 LambdaUpdateWrapper 使用
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpFinOwnerReceiptDO.class);
    }

    private static final Long PROJECT_ID = 1L;
    private static final Long CONTRACT_ID = 2L;
    private static final Long CUSTOMER_ID = 3L;
    private static final Long ACCOUNT_ID = 9L;
    private static final Long RECEIPT_ID = 7L;
    private static final Long R1 = 101L;
    private static final Long R2 = 102L;
    private static final LocalDate RECEIPT_DATE = LocalDate.of(2026, 11, 18);
    private static final LocalDate DUE_DATE = LocalDate.of(2026, 12, 18);

    @Mock
    private ErpFinOwnerReceiptMapper ownerReceiptMapper;
    @Mock
    private ErpFinReceiptAllocationMapper receiptAllocationMapper;
    @Mock
    private ErpFinReceivableMapper receivableMapper;
    @Mock
    private ErpContractMapper contractMapper;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpMasterDataAdapter erpAdapter;
    @Mock
    private ErpDocumentEventService documentEventService;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpFinReceivableService receivableService;
    @Mock
    private ErpProjectCostService projectCostService;
    @Mock
    private ErpFundBalanceGuard fundBalanceGuard;

    @InjectMocks
    private ErpFinOwnerReceiptServiceImpl ownerReceiptService;

    // ========== create ==========

    @Test
    void createOwnerReceipt_multiAllocation_draftDoesNotTouchReceivable() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        when(noRedisDAO.generate(ErpNoRedisDAO.OWNER_RECEIPT_NO_PREFIX))
                .thenReturn("SK20261118000001");
        when(receivableMapper.selectById(R1))
                .thenReturn(receivable(R1, "100000", "0", ReceivableStatusEnum.PENDING.getStatus()));
        when(receivableMapper.selectById(R2))
                .thenReturn(receivable(R2, "50000", "0", ReceivableStatusEnum.PENDING.getStatus()));
        doAnswer(invocation -> {
            ErpFinOwnerReceiptDO receipt = invocation.getArgument(0);
            receipt.setId(RECEIPT_ID);
            return 1;
        }).when(ownerReceiptMapper).insert(any(ErpFinOwnerReceiptDO.class));
        OwnerReceiptSaveReqVO reqVO = saveReq(SettlementTypeEnum.CASH.getSettlementType(), "120000");
        reqVO.setAllocations(List.of(allocation(R1, "80000"), allocation(R2, "40000")));

        Long id = ownerReceiptService.createOwnerReceipt(reqVO);

        assertThat(id).isEqualTo(RECEIPT_ID);
        ArgumentCaptor<ErpFinOwnerReceiptDO> receiptCaptor =
                ArgumentCaptor.forClass(ErpFinOwnerReceiptDO.class);
        verify(ownerReceiptMapper).insert(receiptCaptor.capture());
        ErpFinOwnerReceiptDO receipt = receiptCaptor.getValue();
        assertThat(receipt.getNo()).isEqualTo("SK20261118000001");
        assertThat(receipt.getCustomerId()).isEqualTo(CUSTOMER_ID);
        assertThat(receipt.getAmount()).isEqualByComparingTo("120000.000000");
        assertThat(receipt.getAllocatedAmount()).isEqualByComparingTo("120000.000000");
        assertThat(receipt.getUnallocatedAmount()).isEqualByComparingTo("0.000000");
        assertThat(receipt.getStatus()).isEqualTo(OwnerReceiptStatusEnum.DRAFT.getStatus());
        // 草稿分配行落库 status=0，但不更新应收
        ArgumentCaptor<ErpFinReceiptAllocationDO> allocationCaptor =
                ArgumentCaptor.forClass(ErpFinReceiptAllocationDO.class);
        verify(receiptAllocationMapper, times(2)).insert(allocationCaptor.capture());
        assertThat(allocationCaptor.getAllValues()).extracting(ErpFinReceiptAllocationDO::getReceivableId)
                .containsExactly(R1, R2);
        assertThat(allocationCaptor.getAllValues()).allSatisfy(item -> {
            assertThat(item.getReceiptId()).isEqualTo(RECEIPT_ID);
            assertThat(item.getProjectId()).isEqualTo(PROJECT_ID);
            assertThat(item.getStatus()).isEqualTo(ReceiptAllocationStatusEnum.NORMAL.getStatus());
        });
        verify(receivableMapper, never()).updateById(any(ErpFinReceivableDO.class));
        verifyNoInteractions(receivableService);
        verify(documentEventService).record(DocumentBizTypeConstants.OWNER_RECEIPT, RECEIPT_ID, "CREATE",
                null, OwnerReceiptStatusEnum.DRAFT.getStatus(), null, null, null);
    }

    @Test
    void createOwnerReceipt_emptyAllocations_allowedAsAdvance() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        when(noRedisDAO.generate(ErpNoRedisDAO.OWNER_RECEIPT_NO_PREFIX))
                .thenReturn("SK20261118000002");
        OwnerReceiptSaveReqVO reqVO = saveReq(SettlementTypeEnum.CASH.getSettlementType(), "100000");

        ownerReceiptService.createOwnerReceipt(reqVO);

        ArgumentCaptor<ErpFinOwnerReceiptDO> captor =
                ArgumentCaptor.forClass(ErpFinOwnerReceiptDO.class);
        verify(ownerReceiptMapper).insert(captor.capture());
        assertThat(captor.getValue().getAllocatedAmount()).isEqualByComparingTo("0.000000");
        assertThat(captor.getValue().getUnallocatedAmount()).isEqualByComparingTo("100000.000000");
        verify(receiptAllocationMapper, never()).insert(any(ErpFinReceiptAllocationDO.class));
        verify(receivableMapper, never()).updateById(any(ErpFinReceivableDO.class));
    }

    @Test
    void createOwnerReceipt_cash_validatesAccount() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        when(noRedisDAO.generate(ErpNoRedisDAO.OWNER_RECEIPT_NO_PREFIX))
                .thenReturn("SK20261118000003");

        ownerReceiptService.createOwnerReceipt(
                saveReq(SettlementTypeEnum.CASH.getSettlementType(), "1000"));

        verify(erpAdapter).validateAccount(ACCOUNT_ID);
    }

    @Test
    void createOwnerReceipt_cashWithoutAccount_allowedForTellerConfirmation() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        when(noRedisDAO.generate(ErpNoRedisDAO.OWNER_RECEIPT_NO_PREFIX))
                .thenReturn("SK20261118000005");
        OwnerReceiptSaveReqVO reqVO = saveReq(SettlementTypeEnum.CASH.getSettlementType(), "1000");
        reqVO.setAccountId(null);

        ownerReceiptService.createOwnerReceipt(reqVO);

        ArgumentCaptor<ErpFinOwnerReceiptDO> captor =
                ArgumentCaptor.forClass(ErpFinOwnerReceiptDO.class);
        verify(ownerReceiptMapper).insert(captor.capture());
        assertThat(captor.getValue().getAccountId()).isNull();
        verify(erpAdapter, never()).validateAccount(any());
    }

    @Test
    void createOwnerReceipt_nonCashWithAccount_throws() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        OwnerReceiptSaveReqVO reqVO = saveReq(
                SettlementTypeEnum.OWNER_DIRECT_PAY.getSettlementType(), "1000");
        reqVO.setAccountId(ACCOUNT_ID);

        assertThatThrownBy(() -> ownerReceiptService.createOwnerReceipt(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", OWNER_RECEIPT_ACCOUNT_NOT_ALLOWED.getCode());
        verify(erpAdapter, never()).validateAccount(any());
    }

    @Test
    void createOwnerReceipt_invalidType_throws() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        OwnerReceiptSaveReqVO reqVO = saveReq(SettlementTypeEnum.CASH.getSettlementType(), "1000");
        reqVO.setReceiptType("UNKNOWN");

        assertThatThrownBy(() -> ownerReceiptService.createOwnerReceipt(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", OWNER_RECEIPT_TYPE_INVALID.getCode());
    }

    @Test
    void createOwnerReceipt_invalidSettlementType_throws() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        OwnerReceiptSaveReqVO reqVO = saveReq("UNKNOWN", "1000");

        assertThatThrownBy(() -> ownerReceiptService.createOwnerReceipt(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", OWNER_RECEIPT_SETTLEMENT_TYPE_INVALID.getCode());
    }

    @Test
    void createOwnerReceipt_zeroAmount_throws() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        OwnerReceiptSaveReqVO reqVO = saveReq(SettlementTypeEnum.CASH.getSettlementType(), "0");

        assertThatThrownBy(() -> ownerReceiptService.createOwnerReceipt(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", OWNER_RECEIPT_AMOUNT_INVALID.getCode());
    }

    @Test
    void createOwnerReceipt_amountRoundsToZero_throws() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        // 0.0000004 归一化后为 0，不能生成 0 元已过账收款
        OwnerReceiptSaveReqVO reqVO = saveReq(SettlementTypeEnum.CASH.getSettlementType(),
                "0.0000004");

        assertThatThrownBy(() -> ownerReceiptService.createOwnerReceipt(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", OWNER_RECEIPT_AMOUNT_INVALID.getCode());
    }

    @Test
    void createOwnerReceipt_duplicateReceivable_throws() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        when(receivableMapper.selectById(R1))
                .thenReturn(receivable(R1, "100000", "0", ReceivableStatusEnum.PENDING.getStatus()));
        OwnerReceiptSaveReqVO reqVO = saveReq(SettlementTypeEnum.CASH.getSettlementType(), "100000");
        reqVO.setAllocations(List.of(allocation(R1, "10000"), allocation(R1, "20000")));

        assertThatThrownBy(() -> ownerReceiptService.createOwnerReceipt(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIPT_ALLOCATION_DUPLICATE.getCode());
        verify(ownerReceiptMapper, never()).insert(any(ErpFinOwnerReceiptDO.class));
    }

    @Test
    void createOwnerReceipt_allocationSumExceedReceipt_throws() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        when(receivableMapper.selectById(R1))
                .thenReturn(receivable(R1, "100000", "0", ReceivableStatusEnum.PENDING.getStatus()));
        when(receivableMapper.selectById(R2))
                .thenReturn(receivable(R2, "50000", "0", ReceivableStatusEnum.PENDING.getStatus()));
        OwnerReceiptSaveReqVO reqVO = saveReq(SettlementTypeEnum.CASH.getSettlementType(), "100000");
        reqVO.setAllocations(List.of(allocation(R1, "80000"), allocation(R2, "40000")));

        assertThatThrownBy(() -> ownerReceiptService.createOwnerReceipt(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIPT_ALLOCATION_EXCEED_UNALLOCATED.getCode());
        verify(ownerReceiptMapper, never()).insert(any(ErpFinOwnerReceiptDO.class));
    }

    @Test
    void createOwnerReceipt_allocationExceedUnreceived_throws() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        when(receivableMapper.selectById(R1))
                .thenReturn(receivable(R1, "100000", "90000", ReceivableStatusEnum.PARTIAL.getStatus()));
        OwnerReceiptSaveReqVO reqVO = saveReq(SettlementTypeEnum.CASH.getSettlementType(), "100000");
        reqVO.setAllocations(List.of(allocation(R1, "20000")));

        assertThatThrownBy(() -> ownerReceiptService.createOwnerReceipt(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIPT_ALLOCATION_EXCEED_UNRECEIVED.getCode());
    }

    @Test
    void createOwnerReceipt_receivableStatusInvalid_throws() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        when(receivableMapper.selectById(R1))
                .thenReturn(receivable(R1, "100000", "100000", ReceivableStatusEnum.RECEIVED.getStatus()));
        OwnerReceiptSaveReqVO reqVO = saveReq(SettlementTypeEnum.CASH.getSettlementType(), "100000");
        reqVO.setAllocations(List.of(allocation(R1, "1000")));

        assertThatThrownBy(() -> ownerReceiptService.createOwnerReceipt(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIPT_ALLOCATION_RECEIVABLE_INVALID.getCode());
    }

    @Test
    void createOwnerReceipt_projectMismatch_throws() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        ErpFinReceivableDO receivable = receivable(R1, "100000", "0",
                ReceivableStatusEnum.PENDING.getStatus());
        receivable.setProjectId(99L);
        when(receivableMapper.selectById(R1)).thenReturn(receivable);
        OwnerReceiptSaveReqVO reqVO = saveReq(SettlementTypeEnum.CASH.getSettlementType(), "100000");
        reqVO.setAllocations(List.of(allocation(R1, "1000")));

        assertThatThrownBy(() -> ownerReceiptService.createOwnerReceipt(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIPT_ALLOCATION_PROJECT_MISMATCH.getCode());
    }

    @Test
    void createOwnerReceipt_contractMismatch_throws() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        ErpFinReceivableDO receivable = receivable(R1, "100000", "0",
                ReceivableStatusEnum.PENDING.getStatus());
        receivable.setContractId(99L);
        when(receivableMapper.selectById(R1)).thenReturn(receivable);
        OwnerReceiptSaveReqVO reqVO = saveReq(SettlementTypeEnum.CASH.getSettlementType(), "100000");
        reqVO.setAllocations(List.of(allocation(R1, "1000")));

        assertThatThrownBy(() -> ownerReceiptService.createOwnerReceipt(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIPT_ALLOCATION_CONTRACT_MISMATCH.getCode());
    }

    // ========== 一步创建并过账 ==========

    @Test
    void createAndPostOwnerReceipt_success_createsDraftThenPosts() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        when(noRedisDAO.generate(ErpNoRedisDAO.OWNER_RECEIPT_NO_PREFIX))
                .thenReturn("SK20261118000001");
        doAnswer(invocation -> {
            ErpFinOwnerReceiptDO receipt = invocation.getArgument(0);
            receipt.setId(RECEIPT_ID);
            return 1;
        }).when(ownerReceiptMapper).insert(any(ErpFinOwnerReceiptDO.class));
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(draftReceipt());
        when(receiptAllocationMapper.selectListByReceiptId(RECEIPT_ID))
                .thenReturn(Collections.emptyList());

        Long id = ownerReceiptService.createAndPostOwnerReceipt(
                saveReq(SettlementTypeEnum.CASH.getSettlementType(), "100000"));

        assertThat(id).isEqualTo(RECEIPT_ID);
        // 先以草稿插入
        ArgumentCaptor<ErpFinOwnerReceiptDO> insertCaptor =
                ArgumentCaptor.forClass(ErpFinOwnerReceiptDO.class);
        verify(ownerReceiptMapper).insert(insertCaptor.capture());
        assertThat(insertCaptor.getValue().getStatus())
                .isEqualTo(OwnerReceiptStatusEnum.DRAFT.getStatus());
        // 过账后更新为已过账
        ArgumentCaptor<ErpFinOwnerReceiptDO> updateCaptor =
                ArgumentCaptor.forClass(ErpFinOwnerReceiptDO.class);
        verify(ownerReceiptMapper).updateById(updateCaptor.capture());
        assertThat(updateCaptor.getValue().getStatus())
                .isEqualTo(OwnerReceiptStatusEnum.POSTED.getStatus());
        assertThat(updateCaptor.getValue().getPostedTime()).isNotNull();
        // 单据事件依次包含 CREATE 与 POST
        InOrder ordered = inOrder(documentEventService);
        ordered.verify(documentEventService).record(DocumentBizTypeConstants.OWNER_RECEIPT, RECEIPT_ID,
                "CREATE", null, OwnerReceiptStatusEnum.DRAFT.getStatus(), null, null, null);
        ordered.verify(documentEventService).record(DocumentBizTypeConstants.OWNER_RECEIPT, RECEIPT_ID,
                "POST", OwnerReceiptStatusEnum.DRAFT.getStatus(),
                OwnerReceiptStatusEnum.POSTED.getStatus(), null, null, null);
    }

    @Test
    void createAndPostOwnerReceipt_postFails_propagatesException() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        when(noRedisDAO.generate(ErpNoRedisDAO.OWNER_RECEIPT_NO_PREFIX))
                .thenReturn("SK20261118000002");
        doAnswer(invocation -> {
            ErpFinOwnerReceiptDO receipt = invocation.getArgument(0);
            receipt.setId(RECEIPT_ID);
            return 1;
        }).when(ownerReceiptMapper).insert(any(ErpFinOwnerReceiptDO.class));
        // 模拟过账时读取到非草稿状态，过账失败
        ErpFinOwnerReceiptDO posted = draftReceipt();
        posted.setStatus(OwnerReceiptStatusEnum.POSTED.getStatus());
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(posted);

        assertThatThrownBy(() -> ownerReceiptService.createAndPostOwnerReceipt(
                saveReq(SettlementTypeEnum.CASH.getSettlementType(), "100000")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", OWNER_RECEIPT_POST_FAIL_STATUS.getCode());

        // 创建步骤已执行；POST 事件未写入，真实运行时外层事务会整体回滚
        verify(documentEventService).record(DocumentBizTypeConstants.OWNER_RECEIPT, RECEIPT_ID, "CREATE",
                null, OwnerReceiptStatusEnum.DRAFT.getStatus(), null, null, null);
        verify(documentEventService, never()).record(DocumentBizTypeConstants.OWNER_RECEIPT, RECEIPT_ID,
                "POST", OwnerReceiptStatusEnum.DRAFT.getStatus(),
                OwnerReceiptStatusEnum.POSTED.getStatus(), null, null, null);
        verify(ownerReceiptMapper, never()).updateById(any(ErpFinOwnerReceiptDO.class));
    }

    @Test
    void createAndPostOwnerReceipt_declaresTransactionalWithRollbackForException()
            throws NoSuchMethodException {
        Method method = ErpFinOwnerReceiptServiceImpl.class.getMethod(
                "createAndPostOwnerReceipt", OwnerReceiptSaveReqVO.class);
        Transactional transactional = method.getAnnotation(Transactional.class);

        assertThat(transactional).isNotNull();
        assertThat(transactional.rollbackFor()).contains(Exception.class);
    }

    // ========== update / delete ==========

    @Test
    void updateOwnerReceipt_draft_rebuildsAllocationsWithoutTouchingReceivable() {
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(draftReceipt());
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        when(receivableMapper.selectById(R1))
                .thenReturn(receivable(R1, "100000", "0", ReceivableStatusEnum.PENDING.getStatus()));
        when(ownerReceiptMapper.update(any(ErpFinOwnerReceiptDO.class),
                any(LambdaUpdateWrapper.class))).thenReturn(1);
        OwnerReceiptSaveReqVO reqVO = saveReq(SettlementTypeEnum.CASH.getSettlementType(), "50000");
        reqVO.setId(RECEIPT_ID);
        reqVO.setAllocations(List.of(allocation(R1, "30000")));

        ownerReceiptService.updateOwnerReceipt(reqVO);

        ArgumentCaptor<ErpFinOwnerReceiptDO> captor =
                ArgumentCaptor.forClass(ErpFinOwnerReceiptDO.class);
        verify(ownerReceiptMapper).update(captor.capture(), any(LambdaUpdateWrapper.class));
        assertThat(captor.getValue().getAllocatedAmount()).isEqualByComparingTo("30000.000000");
        assertThat(captor.getValue().getUnallocatedAmount()).isEqualByComparingTo("20000.000000");
        verify(receiptAllocationMapper).deleteByReceiptId(RECEIPT_ID);
        verify(receiptAllocationMapper).insert(any(ErpFinReceiptAllocationDO.class));
        verify(receivableMapper, never()).updateById(any(ErpFinReceivableDO.class));
        verifyNoInteractions(receivableService);
        verify(ownerReceiptMapper, never()).updateById(any(ErpFinOwnerReceiptDO.class));
    }

    @Test
    void updateOwnerReceipt_nullableFieldsExplicitlyCleared() {
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(draftReceipt());
        when(ownerReceiptMapper.update(any(ErpFinOwnerReceiptDO.class),
                any(LambdaUpdateWrapper.class))).thenReturn(1);
        OwnerReceiptSaveReqVO reqVO = saveReq(
                SettlementTypeEnum.OWNER_DIRECT_PAY.getSettlementType(), "50000");
        reqVO.setId(RECEIPT_ID);
        reqVO.setContractId(null);
        reqVO.setCustomerId(null);
        reqVO.setAccountId(null);
        reqVO.setBankTxnNo(null);
        reqVO.setRemark(null);

        ownerReceiptService.updateOwnerReceipt(reqVO);

        ArgumentCaptor<LambdaUpdateWrapper<ErpFinOwnerReceiptDO>> wrapperCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(ownerReceiptMapper).update(any(ErpFinOwnerReceiptDO.class), wrapperCaptor.capture());
        String sqlSet = wrapperCaptor.getValue().getSqlSet();
        assertThat(sqlSet).contains("contract_id", "customer_id", "account_id", "bank_txn_no", "remark");
        verify(receiptAllocationMapper).deleteByReceiptId(RECEIPT_ID);
    }

    @Test
    void updateOwnerReceipt_notDraft_throws() {
        ErpFinOwnerReceiptDO posted = draftReceipt();
        posted.setStatus(OwnerReceiptStatusEnum.POSTED.getStatus());
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(posted);
        OwnerReceiptSaveReqVO reqVO = saveReq(SettlementTypeEnum.CASH.getSettlementType(), "1000");
        reqVO.setId(RECEIPT_ID);

        assertThatThrownBy(() -> ownerReceiptService.updateOwnerReceipt(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", OWNER_RECEIPT_UPDATE_FAIL_NOT_DRAFT.getCode());
        verify(receiptAllocationMapper, never()).deleteByReceiptId(any());
    }

    @Test
    void updateOwnerReceipt_cashDraftWithoutAccount_allowed() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(draftReceipt());
        when(ownerReceiptMapper.update(any(ErpFinOwnerReceiptDO.class),
                any(LambdaUpdateWrapper.class))).thenReturn(1);
        OwnerReceiptSaveReqVO reqVO = saveReq(SettlementTypeEnum.CASH.getSettlementType(), "50000");
        reqVO.setId(RECEIPT_ID);
        reqVO.setAccountId(null);

        ownerReceiptService.updateOwnerReceipt(reqVO);

        verify(ownerReceiptMapper).update(any(ErpFinOwnerReceiptDO.class),
                any(LambdaUpdateWrapper.class));
        verify(erpAdapter, never()).validateAccount(any());
    }

    @Test
    void deleteOwnerReceipt_draft_deletesHeaderAndAllocations() {
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(draftReceipt());
        when(ownerReceiptMapper.delete(any(LambdaQueryWrapper.class))).thenReturn(1);

        ownerReceiptService.deleteOwnerReceipt(RECEIPT_ID);

        verify(ownerReceiptMapper).delete(any(LambdaQueryWrapper.class));
        verify(receiptAllocationMapper).deleteByReceiptId(RECEIPT_ID);
        verify(documentEventService).record(DocumentBizTypeConstants.OWNER_RECEIPT, RECEIPT_ID, "DELETE",
                OwnerReceiptStatusEnum.DRAFT.getStatus(), null, null, null, null);
    }

    @Test
    void deleteOwnerReceipt_notDraft_throws() {
        ErpFinOwnerReceiptDO posted = draftReceipt();
        posted.setStatus(OwnerReceiptStatusEnum.POSTED.getStatus());
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(posted);

        assertThatThrownBy(() -> ownerReceiptService.deleteOwnerReceipt(RECEIPT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", OWNER_RECEIPT_DELETE_FAIL_NOT_DRAFT.getCode());
        verify(receiptAllocationMapper, never()).deleteByReceiptId(any());
    }

    // ========== post ==========

    @Test
    void postOwnerReceipt_appliesAllocationsInReceivableIdOrder() {
        ErpFinOwnerReceiptDO receipt = draftReceipt();
        receipt.setAmount(new BigDecimal("120000"));
        receipt.setAllocatedAmount(new BigDecimal("120000"));
        receipt.setUnallocatedAmount(new BigDecimal("0"));
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(receipt);
        when(receiptAllocationMapper.selectListByReceiptId(RECEIPT_ID)).thenReturn(List.of(
                allocationDO(22L, R2, "40000"),
                allocationDO(21L, R1, "80000")));
        when(receivableMapper.selectByIdForUpdate(R1))
                .thenReturn(receivable(R1, "100000", "0", ReceivableStatusEnum.PENDING.getStatus()));
        when(receivableMapper.selectByIdForUpdate(R2))
                .thenReturn(receivable(R2, "50000", "0", ReceivableStatusEnum.PENDING.getStatus()));

        ownerReceiptService.postOwnerReceipt(RECEIPT_ID);

        verify(erpAdapter).validateAccount(ACCOUNT_ID);
        InOrder inOrder = inOrder(receivableService);
        inOrder.verify(receivableService).applyReceiptAllocation(R1, new BigDecimal("80000.000000"));
        inOrder.verify(receivableService).applyReceiptAllocation(R2, new BigDecimal("40000.000000"));
        ArgumentCaptor<ErpFinOwnerReceiptDO> captor =
                ArgumentCaptor.forClass(ErpFinOwnerReceiptDO.class);
        verify(ownerReceiptMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(OwnerReceiptStatusEnum.POSTED.getStatus());
        assertThat(captor.getValue().getAllocatedAmount()).isEqualByComparingTo("120000.000000");
        assertThat(captor.getValue().getUnallocatedAmount()).isEqualByComparingTo("0.000000");
        assertThat(captor.getValue().getPostedTime()).isNotNull();
        verify(documentEventService).record(DocumentBizTypeConstants.OWNER_RECEIPT, RECEIPT_ID, "POST",
                OwnerReceiptStatusEnum.DRAFT.getStatus(), OwnerReceiptStatusEnum.POSTED.getStatus(),
                null, null, null);
    }

    // ========== 资质扣点净额 ==========

    @Test
    void createOwnerReceipt_qualDeduct_savesNetAndDeductionFields() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        when(noRedisDAO.generate(ErpNoRedisDAO.OWNER_RECEIPT_NO_PREFIX))
                .thenReturn("SK20261118000002");
        OwnerReceiptSaveReqVO reqVO = saveReq(SettlementTypeEnum.CASH.getSettlementType(), "100000");
        reqVO.setNetCashAmount(new BigDecimal("95000"));
        reqVO.setQualTaxDeductAmount(new BigDecimal("3000"));
        reqVO.setQualMgmtFeeAmount(new BigDecimal("2000"));

        ownerReceiptService.createOwnerReceipt(reqVO);

        ArgumentCaptor<ErpFinOwnerReceiptDO> captor =
                ArgumentCaptor.forClass(ErpFinOwnerReceiptDO.class);
        verify(ownerReceiptMapper).insert(captor.capture());
        assertThat(captor.getValue().getAmount()).isEqualByComparingTo("100000.000000");
        assertThat(captor.getValue().getNetCashAmount()).isEqualByComparingTo("95000.000000");
        assertThat(captor.getValue().getQualTaxDeductAmount()).isEqualByComparingTo("3000.000000");
        assertThat(captor.getValue().getQualMgmtFeeAmount()).isEqualByComparingTo("2000.000000");
    }

    @Test
    void createOwnerReceipt_qualDeductSumMismatch_throws() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        OwnerReceiptSaveReqVO reqVO = saveReq(SettlementTypeEnum.CASH.getSettlementType(), "100000");
        reqVO.setNetCashAmount(new BigDecimal("95000"));
        reqVO.setQualTaxDeductAmount(new BigDecimal("3000"));
        reqVO.setQualMgmtFeeAmount(new BigDecimal("1000"));

        assertThatThrownBy(() -> ownerReceiptService.createOwnerReceipt(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", OWNER_RECEIPT_QUAL_DEDUCT_INVALID.getCode());
        verify(ownerReceiptMapper, never()).insert(any(ErpFinOwnerReceiptDO.class));
    }

    @Test
    void createOwnerReceipt_zeroNetCash_cashWithoutAccountAllowed() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        when(noRedisDAO.generate(ErpNoRedisDAO.OWNER_RECEIPT_NO_PREFIX))
                .thenReturn("SK20261118000003");
        OwnerReceiptSaveReqVO reqVO = saveReq(SettlementTypeEnum.CASH.getSettlementType(), "50000");
        reqVO.setAccountId(null);
        reqVO.setNetCashAmount(BigDecimal.ZERO);
        reqVO.setQualTaxDeductAmount(new BigDecimal("50000"));

        ownerReceiptService.createOwnerReceipt(reqVO);

        ArgumentCaptor<ErpFinOwnerReceiptDO> captor =
                ArgumentCaptor.forClass(ErpFinOwnerReceiptDO.class);
        verify(ownerReceiptMapper).insert(captor.capture());
        assertThat(captor.getValue().getNetCashAmount()).isEqualByComparingTo("0");
        assertThat(captor.getValue().getQualTaxDeductAmount()).isEqualByComparingTo("50000.000000");
        verify(erpAdapter, never()).validateAccount(any());
    }

    @Test
    void createOwnerReceipt_legacyAmountOnly_defaultsNetToAmount() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        when(noRedisDAO.generate(ErpNoRedisDAO.OWNER_RECEIPT_NO_PREFIX))
                .thenReturn("SK20261118000004");

        ownerReceiptService.createOwnerReceipt(
                saveReq(SettlementTypeEnum.CASH.getSettlementType(), "10000"));

        ArgumentCaptor<ErpFinOwnerReceiptDO> captor =
                ArgumentCaptor.forClass(ErpFinOwnerReceiptDO.class);
        verify(ownerReceiptMapper).insert(captor.capture());
        assertThat(captor.getValue().getNetCashAmount()).isEqualByComparingTo("10000.000000");
        assertThat(captor.getValue().getQualTaxDeductAmount()).isEqualByComparingTo("0");
        assertThat(captor.getValue().getQualMgmtFeeAmount()).isEqualByComparingTo("0");
    }

    @Test
    void postOwnerReceipt_qualDeduct_postsTaxAndExpenseCosts() {
        ErpFinOwnerReceiptDO receipt = draftReceipt();
        receipt.setNetCashAmount(new BigDecimal("95000"));
        receipt.setQualTaxDeductAmount(new BigDecimal("3000"));
        receipt.setQualMgmtFeeAmount(new BigDecimal("2000"));
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(receipt);
        when(receiptAllocationMapper.selectListByReceiptId(RECEIPT_ID)).thenReturn(Collections.emptyList());

        ownerReceiptService.postOwnerReceipt(RECEIPT_ID);

        ArgumentCaptor<ProjectCostSaveReqVO> captor =
                ArgumentCaptor.forClass(ProjectCostSaveReqVO.class);
        verify(projectCostService, times(2)).repostCost(captor.capture());
        List<ProjectCostSaveReqVO> costs = captor.getAllValues();
        assertThat(costs.get(0).getCostType()).isEqualTo("TAX");
        assertThat(costs.get(0).getSourceItemId()).isEqualTo(1L);
        assertThat(costs.get(0).getAmount()).isEqualByComparingTo("3000.000000");
        assertThat(costs.get(0).getPostingVersion()).isZero();
        assertThat(costs.get(1).getCostType()).isEqualTo("EXPENSE");
        assertThat(costs.get(1).getSourceItemId()).isEqualTo(2L);
        assertThat(costs.get(1).getAmount()).isEqualByComparingTo("2000.000000");
    }

    @Test
    void postOwnerReceipt_zeroAllocations_allowedAsAdvance() {
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(draftReceipt());
        when(receiptAllocationMapper.selectListByReceiptId(RECEIPT_ID)).thenReturn(Collections.emptyList());

        ownerReceiptService.postOwnerReceipt(RECEIPT_ID);

        ArgumentCaptor<ErpFinOwnerReceiptDO> captor =
                ArgumentCaptor.forClass(ErpFinOwnerReceiptDO.class);
        verify(ownerReceiptMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(OwnerReceiptStatusEnum.POSTED.getStatus());
        assertThat(captor.getValue().getAllocatedAmount()).isEqualByComparingTo("0.000000");
        assertThat(captor.getValue().getUnallocatedAmount()).isEqualByComparingTo("100000.000000");
        verifyNoInteractions(receivableService);
    }

    @Test
    void postOwnerReceipt_notDraft_throws() {
        ErpFinOwnerReceiptDO posted = draftReceipt();
        posted.setStatus(OwnerReceiptStatusEnum.POSTED.getStatus());
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(posted);

        assertThatThrownBy(() -> ownerReceiptService.postOwnerReceipt(RECEIPT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", OWNER_RECEIPT_POST_FAIL_STATUS.getCode());
        verifyNoInteractions(receivableService);
    }

    @Test
    void postOwnerReceipt_cashWithoutAccount_stillThrows() {
        ErpFinOwnerReceiptDO receipt = draftReceipt();
        receipt.setAccountId(null);
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(receipt);

        assertThatThrownBy(() -> ownerReceiptService.postOwnerReceipt(RECEIPT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", OWNER_RECEIPT_ACCOUNT_REQUIRED.getCode());
        verify(ownerReceiptMapper, never()).updateById(any(ErpFinOwnerReceiptDO.class));
    }

    // ========== 出纳确认 / 退回 ==========

    @Test
    void confirmPostOwnerReceipt_updatesTellerFieldsAndPosts() {
        ErpFinOwnerReceiptDO receipt = draftReceipt();
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(receipt);
        when(receiptAllocationMapper.selectListByReceiptId(RECEIPT_ID))
                .thenReturn(Collections.emptyList());
        OwnerReceiptConfirmReqVO reqVO = confirmReq("3000", "2000");

        ownerReceiptService.confirmPostOwnerReceipt(reqVO);

        assertThat(receipt.getNetCashAmount()).isEqualByComparingTo("95000.000000");
        assertThat(receipt.getQualTaxDeductAmount()).isEqualByComparingTo("3000.000000");
        assertThat(receipt.getQualMgmtFeeAmount()).isEqualByComparingTo("2000.000000");
        assertThat(receipt.getBankTxnNo()).isEqualTo("TXN20261124001");
        assertThat(receipt.getStatus()).isEqualTo(OwnerReceiptStatusEnum.POSTED.getStatus());
        verify(ownerReceiptMapper, times(2)).updateById(receipt);
        verify(erpAdapter, times(2)).validateAccount(ACCOUNT_ID);
        verify(fundBalanceGuard).validateAccountFlowDate(ACCOUNT_ID, RECEIPT_DATE);
        verify(documentEventService).record(DocumentBizTypeConstants.OWNER_RECEIPT, RECEIPT_ID,
                "POST", OwnerReceiptStatusEnum.DRAFT.getStatus(),
                OwnerReceiptStatusEnum.POSTED.getStatus(), null, null, null);
    }

    @Test
    void postOwnerReceipt_nonCashOrZeroNetCash_skipsAccountOpeningDateGuard() {
        ErpFinOwnerReceiptDO nonCash = draftReceipt();
        nonCash.setSettlementType(SettlementTypeEnum.OWNER_DIRECT_PAY.getSettlementType());
        nonCash.setAccountId(null);
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(nonCash);
        when(receiptAllocationMapper.selectListByReceiptId(RECEIPT_ID)).thenReturn(Collections.emptyList());

        ownerReceiptService.postOwnerReceipt(RECEIPT_ID);

        verifyNoInteractions(fundBalanceGuard);

        ErpFinOwnerReceiptDO zeroNet = draftReceipt();
        zeroNet.setNetCashAmount(BigDecimal.ZERO);
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(zeroNet);

        ownerReceiptService.postOwnerReceipt(RECEIPT_ID);

        verifyNoInteractions(fundBalanceGuard);
    }

    @Test
    void confirmPostOwnerReceipt_notDraft_throws() {
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(postedReceipt());

        assertThatThrownBy(() -> ownerReceiptService.confirmPostOwnerReceipt(confirmReq("0", "0")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        OWNER_RECEIPT_CONFIRM_POST_FAIL_STATUS.getCode());
        verify(ownerReceiptMapper, never()).updateById(any(ErpFinOwnerReceiptDO.class));
    }

    @Test
    void confirmPostOwnerReceipt_deductionsExceedAmount_throws() {
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(draftReceipt());

        assertThatThrownBy(() -> ownerReceiptService.confirmPostOwnerReceipt(
                confirmReq("90000", "20000")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", OWNER_RECEIPT_QUAL_DEDUCT_INVALID.getCode());
        verify(ownerReceiptMapper, never()).updateById(any(ErpFinOwnerReceiptDO.class));
        verifyNoInteractions(receivableService);
    }

    @Test
    void confirmPostOwnerReceipt_cashWithoutAccount_throwsBeforePosting() {
        ErpFinOwnerReceiptDO receipt = draftReceipt();
        receipt.setAccountId(null);
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(receipt);
        OwnerReceiptConfirmReqVO reqVO = confirmReq("0", "0");
        reqVO.setAccountId(null);

        assertThatThrownBy(() -> ownerReceiptService.confirmPostOwnerReceipt(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", OWNER_RECEIPT_ACCOUNT_REQUIRED.getCode());
        verify(ownerReceiptMapper, never()).updateById(any(ErpFinOwnerReceiptDO.class));
    }

    @Test
    void returnOwnerReceipt_draft_deletesDraftAndRecordsReason() {
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(draftReceipt());
        when(ownerReceiptMapper.delete(any())).thenReturn(1);
        CashSettlementReturnReqVO reqVO = new CashSettlementReturnReqVO();
        reqVO.setId(RECEIPT_ID);
        reqVO.setReturnReason("账户信息不符");

        ownerReceiptService.returnOwnerReceipt(reqVO);

        verify(receiptAllocationMapper).deleteByReceiptId(RECEIPT_ID);
        verify(ownerReceiptMapper).delete(any());
        verifyNoInteractions(receivableService);
        verify(documentEventService).record(DocumentBizTypeConstants.OWNER_RECEIPT, RECEIPT_ID,
                "RETURN", OwnerReceiptStatusEnum.DRAFT.getStatus(),
                null, null, "账户信息不符", null);
    }

    @Test
    void returnOwnerReceipt_posted_reversesAllocationsAndReturnsToDraft() {
        ErpFinOwnerReceiptDO receipt = postedReceipt();
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(receipt);
        when(receiptAllocationMapper.selectListByReceiptId(RECEIPT_ID)).thenReturn(List.of(
                allocationDO(22L, R2, "40000"),
                allocationDO(21L, R1, "60000")));
        when(ownerReceiptMapper.update(isNull(), any())).thenReturn(1);
        CashSettlementReturnReqVO reqVO = new CashSettlementReturnReqVO();
        reqVO.setId(RECEIPT_ID);
        reqVO.setReturnReason("过账科目有误");

        ownerReceiptService.returnOwnerReceipt(reqVO);

        verify(receivableService).reverseReceiptAllocation(R1, new BigDecimal("60000.000000"));
        verify(receivableService).reverseReceiptAllocation(R2, new BigDecimal("40000.000000"));
        verify(projectCostService).reverseCost(DocumentBizTypeConstants.OWNER_RECEIPT, RECEIPT_ID);
        verify(ownerReceiptMapper).update(isNull(), any());
        verify(documentEventService).record(DocumentBizTypeConstants.OWNER_RECEIPT, RECEIPT_ID,
                "RETURN", OwnerReceiptStatusEnum.POSTED.getStatus(),
                OwnerReceiptStatusEnum.DRAFT.getStatus(), null, "过账科目有误", null);
    }

    @Test
    void postOwnerReceipt_receivableAlreadyReceived_throws() {
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(draftReceipt());
        when(receiptAllocationMapper.selectListByReceiptId(RECEIPT_ID)).thenReturn(List.of(
                allocationDO(21L, R1, "10000")));
        when(receivableMapper.selectByIdForUpdate(R1))
                .thenReturn(receivable(R1, "100000", "100000", ReceivableStatusEnum.RECEIVED.getStatus()));

        assertThatThrownBy(() -> ownerReceiptService.postOwnerReceipt(RECEIPT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIPT_ALLOCATION_RECEIVABLE_INVALID.getCode());
        verify(receivableService, never()).applyReceiptAllocation(any(), any());
        verify(ownerReceiptMapper, never()).updateById(any(ErpFinOwnerReceiptDO.class));
    }

    // ========== allocate ==========

    @Test
    void allocateOwnerReceipt_posted_appliesAndUpdatesSummary() {
        ErpFinOwnerReceiptDO receipt = postedReceipt();
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(receipt);
        when(receiptAllocationMapper.selectListByReceiptId(RECEIPT_ID)).thenReturn(List.of(
                allocationDO(21L, R1, "60000")));
        when(receivableMapper.selectByIdForUpdate(R2))
                .thenReturn(receivable(R2, "50000", "0", ReceivableStatusEnum.PENDING.getStatus()));
        ReceiptAllocationReqVO reqVO = new ReceiptAllocationReqVO();
        reqVO.setReceiptId(RECEIPT_ID);
        reqVO.setItems(List.of(allocation(R2, "40000")));

        ownerReceiptService.allocateOwnerReceipt(reqVO);

        ArgumentCaptor<ErpFinReceiptAllocationDO> allocationCaptor =
                ArgumentCaptor.forClass(ErpFinReceiptAllocationDO.class);
        verify(receiptAllocationMapper).insert(allocationCaptor.capture());
        assertThat(allocationCaptor.getValue().getReceiptId()).isEqualTo(RECEIPT_ID);
        assertThat(allocationCaptor.getValue().getReceivableId()).isEqualTo(R2);
        assertThat(allocationCaptor.getValue().getProjectId()).isEqualTo(PROJECT_ID);
        assertThat(allocationCaptor.getValue().getAmount()).isEqualByComparingTo("40000.000000");
        assertThat(allocationCaptor.getValue().getStatus())
                .isEqualTo(ReceiptAllocationStatusEnum.NORMAL.getStatus());
        verify(receivableService).applyReceiptAllocation(R2, new BigDecimal("40000.000000"));
        ArgumentCaptor<ErpFinOwnerReceiptDO> receiptCaptor =
                ArgumentCaptor.forClass(ErpFinOwnerReceiptDO.class);
        verify(ownerReceiptMapper).updateById(receiptCaptor.capture());
        assertThat(receiptCaptor.getValue().getAllocatedAmount()).isEqualByComparingTo("100000.000000");
        assertThat(receiptCaptor.getValue().getUnallocatedAmount()).isEqualByComparingTo("0.000000");
        assertThat(receiptCaptor.getValue().getStatus()).isEqualTo(OwnerReceiptStatusEnum.POSTED.getStatus());
        verify(documentEventService).record(DocumentBizTypeConstants.OWNER_RECEIPT, RECEIPT_ID, "ALLOCATE",
                OwnerReceiptStatusEnum.POSTED.getStatus(), OwnerReceiptStatusEnum.POSTED.getStatus(),
                null, null, null);
    }

    @Test
    void allocateOwnerReceipt_exceedUnallocated_throws() {
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(postedReceipt());
        when(receiptAllocationMapper.selectListByReceiptId(RECEIPT_ID)).thenReturn(Collections.emptyList());
        ReceiptAllocationReqVO reqVO = new ReceiptAllocationReqVO();
        reqVO.setReceiptId(RECEIPT_ID);
        reqVO.setItems(List.of(allocation(R2, "40001")));

        assertThatThrownBy(() -> ownerReceiptService.allocateOwnerReceipt(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIPT_ALLOCATION_EXCEED_UNALLOCATED.getCode());
        verify(receiptAllocationMapper, never()).insert(any(ErpFinReceiptAllocationDO.class));
        verify(receivableService, never()).applyReceiptAllocation(any(), any());
    }

    @Test
    void allocateOwnerReceipt_duplicateWithExisting_throws() {
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(postedReceipt());
        when(receiptAllocationMapper.selectListByReceiptId(RECEIPT_ID)).thenReturn(List.of(
                allocationDO(21L, R1, "60000")));
        ReceiptAllocationReqVO reqVO = new ReceiptAllocationReqVO();
        reqVO.setReceiptId(RECEIPT_ID);
        reqVO.setItems(List.of(allocation(R1, "10000")));

        assertThatThrownBy(() -> ownerReceiptService.allocateOwnerReceipt(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIPT_ALLOCATION_DUPLICATE.getCode());
        verify(receiptAllocationMapper, never()).insert(any(ErpFinReceiptAllocationDO.class));
    }

    @Test
    void allocateOwnerReceipt_duplicateWithinRequest_throws() {
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(postedReceipt());
        when(receiptAllocationMapper.selectListByReceiptId(RECEIPT_ID)).thenReturn(Collections.emptyList());
        ReceiptAllocationReqVO reqVO = new ReceiptAllocationReqVO();
        reqVO.setReceiptId(RECEIPT_ID);
        reqVO.setItems(List.of(allocation(R2, "10000"), allocation(R2, "10000")));

        assertThatThrownBy(() -> ownerReceiptService.allocateOwnerReceipt(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIPT_ALLOCATION_DUPLICATE.getCode());
    }

    @Test
    void allocateOwnerReceipt_emptyItems_throws() {
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(postedReceipt());
        ReceiptAllocationReqVO reqVO = new ReceiptAllocationReqVO();
        reqVO.setReceiptId(RECEIPT_ID);
        reqVO.setItems(Collections.emptyList());

        assertThatThrownBy(() -> ownerReceiptService.allocateOwnerReceipt(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIPT_ALLOCATION_EMPTY.getCode());
    }

    @Test
    void allocateOwnerReceipt_notPosted_throws() {
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(draftReceipt());
        ReceiptAllocationReqVO reqVO = new ReceiptAllocationReqVO();
        reqVO.setReceiptId(RECEIPT_ID);
        reqVO.setItems(List.of(allocation(R2, "10000")));

        assertThatThrownBy(() -> ownerReceiptService.allocateOwnerReceipt(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", OWNER_RECEIPT_POST_FAIL_STATUS.getCode());
    }

    @Test
    void createOwnerReceipt_draftReservedExceed_throwsWithReceiptNo() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        when(receivableMapper.selectById(R1)).thenReturn(
                receivable(R1, "100000", "0", ReceivableStatusEnum.PENDING.getStatus()));
        ErpFinReceiptAllocationDO existingAllocation = allocationDO(31L, R1, "60000");
        existingAllocation.setReceiptId(888L);
        when(receiptAllocationMapper.selectListByReceivableId(R1))
                .thenReturn(List.of(existingAllocation));
        ErpFinOwnerReceiptDO occupyingReceipt = draftReceipt();
        occupyingReceipt.setId(888L);
        occupyingReceipt.setNo("SK20261118000888");
        when(ownerReceiptMapper.selectBatchIds(anyCollection()))
                .thenReturn(List.of(occupyingReceipt));

        OwnerReceiptSaveReqVO reqVO = saveReq(SettlementTypeEnum.CASH.getSettlementType(), "50000");
        reqVO.setAllocations(List.of(allocation(R1, "50000")));

        assertThatThrownBy(() -> ownerReceiptService.createOwnerReceipt(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIPT_ALLOCATION_DRAFT_RESERVED_EXCEED.getCode())
                .hasMessageContaining("YS" + R1)
                .hasMessageContaining("SK20261118000888");
        verify(ownerReceiptMapper, never()).insert(any(ErpFinOwnerReceiptDO.class));
    }

    // ========== void ==========

    @Test
    void voidOwnerReceipt_posted_reversesAllocationsInReceivableIdOrder() {
        ErpFinOwnerReceiptDO receipt = postedReceipt();
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(receipt);
        when(receiptAllocationMapper.selectListByReceiptId(RECEIPT_ID)).thenReturn(List.of(
                allocationDO(22L, R2, "40000"),
                allocationDO(21L, R1, "60000")));

        ownerReceiptService.voidOwnerReceipt(RECEIPT_ID);

        InOrder inOrder = inOrder(receivableService);
        inOrder.verify(receivableService).reverseReceiptAllocation(R1, new BigDecimal("60000.000000"));
        inOrder.verify(receivableService).reverseReceiptAllocation(R2, new BigDecimal("40000.000000"));
        ArgumentCaptor<ErpFinReceiptAllocationDO> allocationCaptor =
                ArgumentCaptor.forClass(ErpFinReceiptAllocationDO.class);
        verify(receiptAllocationMapper, times(2)).updateById(allocationCaptor.capture());
        assertThat(allocationCaptor.getAllValues()).allSatisfy(allocation ->
                assertThat(allocation.getStatus()).isEqualTo(ReceiptAllocationStatusEnum.VOID.getStatus()));
        ArgumentCaptor<ErpFinOwnerReceiptDO> captor =
                ArgumentCaptor.forClass(ErpFinOwnerReceiptDO.class);
        verify(ownerReceiptMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(OwnerReceiptStatusEnum.VOID.getStatus());
        verify(projectCostService).reverseCost(
                DocumentBizTypeConstants.OWNER_RECEIPT, RECEIPT_ID);
        verify(documentEventService).record(DocumentBizTypeConstants.OWNER_RECEIPT, RECEIPT_ID, "VOID",
                OwnerReceiptStatusEnum.POSTED.getStatus(), OwnerReceiptStatusEnum.VOID.getStatus(),
                null, null, null);
    }

    @Test
    void voidOwnerReceipt_draft_marksAllocationsVoidWithoutReversal() {
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(draftReceipt());
        when(receiptAllocationMapper.selectListByReceiptId(RECEIPT_ID)).thenReturn(List.of(
                allocationDO(21L, R1, "60000")));

        ownerReceiptService.voidOwnerReceipt(RECEIPT_ID);

        verifyNoInteractions(receivableService);
        ArgumentCaptor<ErpFinReceiptAllocationDO> allocationCaptor =
                ArgumentCaptor.forClass(ErpFinReceiptAllocationDO.class);
        verify(receiptAllocationMapper).updateById(allocationCaptor.capture());
        assertThat(allocationCaptor.getValue().getStatus())
                .isEqualTo(ReceiptAllocationStatusEnum.VOID.getStatus());
        ArgumentCaptor<ErpFinOwnerReceiptDO> captor =
                ArgumentCaptor.forClass(ErpFinOwnerReceiptDO.class);
        verify(ownerReceiptMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(OwnerReceiptStatusEnum.VOID.getStatus());
        verify(documentEventService).record(DocumentBizTypeConstants.OWNER_RECEIPT, RECEIPT_ID, "VOID",
                OwnerReceiptStatusEnum.DRAFT.getStatus(), OwnerReceiptStatusEnum.VOID.getStatus(),
                null, null, null);
    }

    @Test
    void voidOwnerReceipt_alreadyVoid_throws() {
        ErpFinOwnerReceiptDO receipt = postedReceipt();
        receipt.setStatus(OwnerReceiptStatusEnum.VOID.getStatus());
        when(ownerReceiptMapper.selectByIdForUpdate(RECEIPT_ID)).thenReturn(receipt);

        assertThatThrownBy(() -> ownerReceiptService.voidOwnerReceipt(RECEIPT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", OWNER_RECEIPT_VOID_FAIL_STATUS.getCode());
        verifyNoInteractions(receivableService);
        verify(ownerReceiptMapper, never()).updateById(any(ErpFinOwnerReceiptDO.class));
    }

    // ========== get / page ==========

    @Test
    void getOwnerReceipt_fillsNamesAndAllocations() {
        ErpFinOwnerReceiptDO receipt = postedReceipt();
        when(ownerReceiptMapper.selectById(RECEIPT_ID)).thenReturn(receipt);
        when(projectService.getProjectList(anyCollection())).thenReturn(List.of(
                ErpProjectDO.builder().id(PROJECT_ID).name("某某工程").build()));
        when(contractMapper.selectByIds(anyCollection())).thenReturn(List.of(customerContract()));
        when(erpAdapter.getCustomerMap(anyCollection())).thenReturn(Map.of(
                CUSTOMER_ID, ErpCustomerDO.builder().id(CUSTOMER_ID).name("某某建设集团").build()));
        when(erpAdapter.getAccount(ACCOUNT_ID)).thenReturn(
                ErpAccountDO.builder().id(ACCOUNT_ID).name("基本户").build());
        when(receiptAllocationMapper.selectListByReceiptId(RECEIPT_ID)).thenReturn(List.of(
                allocationDO(21L, R1, "60000")));
        when(receivableMapper.selectByIds(anyCollection())).thenReturn(List.of(
                receivable(R1, "100000", "60000", ReceivableStatusEnum.PARTIAL.getStatus())));

        OwnerReceiptRespVO respVO = ownerReceiptService.getOwnerReceipt(RECEIPT_ID);

        assertThat(respVO.getProjectName()).isEqualTo("某某工程");
        assertThat(respVO.getContractName()).isEqualTo("某某工程业主合同");
        assertThat(respVO.getCustomerName()).isEqualTo("某某建设集团");
        assertThat(respVO.getAccountName()).isEqualTo("基本户");
        assertThat(respVO.getAllocations()).hasSize(1);
        assertThat(respVO.getAllocations().get(0).getReceivableNo()).isEqualTo("YS" + R1);
        assertThat(respVO.getAllocations().get(0).getDueDate()).isEqualTo(DUE_DATE);
    }

    @Test
    void getOwnerReceiptPage_fillsNames() {
        when(ownerReceiptMapper.selectPage(any(OwnerReceiptPageReqVO.class)))
                .thenReturn(new PageResult<>(List.of(postedReceipt()), 1L));
        when(projectService.getProjectList(anyCollection())).thenReturn(List.of(
                ErpProjectDO.builder().id(PROJECT_ID).name("某某工程").build()));
        when(contractMapper.selectByIds(anyCollection())).thenReturn(List.of(customerContract()));
        when(erpAdapter.getCustomerMap(anyCollection())).thenReturn(Map.of(
                CUSTOMER_ID, ErpCustomerDO.builder().id(CUSTOMER_ID).name("某某建设集团").build()));
        when(erpAdapter.getAccount(ACCOUNT_ID)).thenReturn(
                ErpAccountDO.builder().id(ACCOUNT_ID).name("基本户").build());

        PageResult<OwnerReceiptRespVO> result = ownerReceiptService.getOwnerReceiptPage(
                new OwnerReceiptPageReqVO());

        assertThat(result.getTotal()).isEqualTo(1L);
        assertThat(result.getList().get(0).getProjectName()).isEqualTo("某某工程");
        assertThat(result.getList().get(0).getContractName()).isEqualTo("某某工程业主合同");
        assertThat(result.getList().get(0).getCustomerName()).isEqualTo("某某建设集团");
        assertThat(result.getList().get(0).getAccountName()).isEqualTo("基本户");
    }

    // ========== 构造辅助 ==========

    private static OwnerReceiptSaveReqVO saveReq(String settlementType, String amount) {
        OwnerReceiptSaveReqVO reqVO = new OwnerReceiptSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setContractId(CONTRACT_ID);
        reqVO.setReceiptType("PROGRESS");
        reqVO.setSettlementType(settlementType);
        reqVO.setAccountId(SettlementTypeEnum.CASH.getSettlementType().equals(settlementType)
                ? ACCOUNT_ID : null);
        reqVO.setReceiptDate(RECEIPT_DATE);
        reqVO.setAmount(new BigDecimal(amount));
        return reqVO;
    }

    private static ReceiptAllocationSaveReqVO allocation(Long receivableId, String amount) {
        ReceiptAllocationSaveReqVO reqVO = new ReceiptAllocationSaveReqVO();
        reqVO.setReceivableId(receivableId);
        reqVO.setAmount(new BigDecimal(amount));
        return reqVO;
    }

    private static OwnerReceiptConfirmReqVO confirmReq(String taxDeduct, String mgmtFee) {
        OwnerReceiptConfirmReqVO reqVO = new OwnerReceiptConfirmReqVO();
        reqVO.setId(RECEIPT_ID);
        reqVO.setAccountId(ACCOUNT_ID);
        reqVO.setReceiptDate(RECEIPT_DATE);
        reqVO.setSettlementType(SettlementTypeEnum.CASH.getSettlementType());
        reqVO.setBankTxnNo("TXN20261124001");
        reqVO.setQualTaxDeductAmount(new BigDecimal(taxDeduct));
        reqVO.setQualMgmtFeeAmount(new BigDecimal(mgmtFee));
        reqVO.setRemark("出纳核对无误");
        return reqVO;
    }

    private static ErpContractDO customerContract() {
        return ErpContractDO.builder()
                .id(CONTRACT_ID)
                .projectId(PROJECT_ID)
                .partyType(ContractPartyTypeEnum.CUSTOMER.getPartyType())
                .partyId(CUSTOMER_ID)
                .name("某某工程业主合同")
                .build();
    }

    private static ErpFinOwnerReceiptDO draftReceipt() {
        return ErpFinOwnerReceiptDO.builder()
                .id(RECEIPT_ID)
                .no("SK20261118000001")
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .customerId(CUSTOMER_ID)
                .receiptType("PROGRESS")
                .settlementType(SettlementTypeEnum.CASH.getSettlementType())
                .accountId(ACCOUNT_ID)
                .receiptDate(RECEIPT_DATE)
                .amount(new BigDecimal("100000"))
                .allocatedAmount(new BigDecimal("0"))
                .unallocatedAmount(new BigDecimal("100000"))
                .status(OwnerReceiptStatusEnum.DRAFT.getStatus())
                .build();
    }

    private static ErpFinOwnerReceiptDO postedReceipt() {
        ErpFinOwnerReceiptDO receipt = draftReceipt();
        receipt.setAllocatedAmount(new BigDecimal("60000"));
        receipt.setUnallocatedAmount(new BigDecimal("40000"));
        receipt.setStatus(OwnerReceiptStatusEnum.POSTED.getStatus());
        return receipt;
    }

    private static ErpFinReceiptAllocationDO allocationDO(Long id, Long receivableId, String amount) {
        return ErpFinReceiptAllocationDO.builder()
                .id(id)
                .receiptId(RECEIPT_ID)
                .receivableId(receivableId)
                .projectId(PROJECT_ID)
                .amount(new BigDecimal(amount))
                .status(ReceiptAllocationStatusEnum.NORMAL.getStatus())
                .build();
    }

    private static ErpFinReceivableDO receivable(Long id, String amount, String received,
                                                       Integer status) {
        BigDecimal totalAmount = new BigDecimal(amount);
        BigDecimal receivedAmount = new BigDecimal(received);
        return ErpFinReceivableDO.builder()
                .id(id)
                .no("YS" + id)
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .amount(totalAmount)
                .receivedAmount(receivedAmount)
                .unreceivedAmount(totalAmount.subtract(receivedAmount))
                .status(status)
                .dueDate(DUE_DATE)
                .build();
    }

}
